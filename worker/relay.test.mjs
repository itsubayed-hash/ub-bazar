import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync, createSign } from 'node:crypto';
import { handleNotify, verifyIdToken } from './relay.js';

const b64 = (b) => Buffer.from(b).toString('base64url');
const PID = 'demo-project';
const NOW = 1_800_000_000;

const idKeys = generateKeyPairSync('rsa', { modulusLength: 2048 });
const saKeys = generateKeyPairSync('rsa', { modulusLength: 2048 });
const jwk = { ...idKeys.publicKey.export({ format: 'jwk' }), kid: 'k1', alg: 'RS256', use: 'sig' };

function idToken(over = {}, kid = 'k1') {
  const head = b64(JSON.stringify({ alg: 'RS256', kid }));
  const body = b64(JSON.stringify({ aud: PID, iss: `https://securetoken.google.com/${PID}`, sub: 'alice', iat: NOW - 10, exp: NOW + 3000, ...over }));
  const sig = createSign('RSA-SHA256').update(head + '.' + body).sign(idKeys.privateKey);
  return `${head}.${body}.${b64(sig)}`;
}

const env = {
  FIREBASE_PROJECT_ID: PID,
  SERVICE_ACCOUNT_JSON: JSON.stringify({ client_email: 'sa@x.iam', private_key: saKeys.privateKey.export({ type: 'pkcs8', format: 'pem' }) })
};

function fakeFetch({ members = ['alice'], tokens = { alice: 'T-alice', bob: 'T-bob' } } = {}) {
  const sent = [];
  const f = async (url, opts = {}) => {
    const res = (o, status = 200) => new Response(JSON.stringify(o), { status });
    if (url.includes('/jwk/')) return res({ keys: [jwk] });
    if (url.includes('oauth2.googleapis.com')) return res({ access_token: 'AT' });
    const m = url.match(/members\/(\w+)$/);
    if (m) return members.includes(m[1]) ? res({}) : res({}, 404);
    if (url.includes('/tokens')) return res({ documents: Object.entries(tokens).map(([u, t]) => ({ name: `x/tokens/${u}`, fields: { token: { stringValue: t } } })) });
    if (url.includes('messages:send')) { sent.push(JSON.parse(opts.body).message); return res({}); }
    return res({}, 404);
  };
  f.sent = sent;
  return f;
}

const req = (token, body, method = 'POST') =>
  new Request('https://relay/notify', { method, headers: { Authorization: `Bearer ${token}` }, body: method === 'POST' ? JSON.stringify(body) : undefined });

const GROUP = 'abcdEFGH12345';

test('valid member: pushes to the others only, data-only with no message text', async () => {
  const f = fakeFetch();
  const r = await handleNotify(req(idToken(), { groupId: GROUP, kind: 'message', senderName: 'Rahim', text: 'secret' }), env, f, NOW);
  assert.equal(r.status, 200);
  assert.equal((await r.json()).sent, 1);
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].token, 'T-bob');
  assert.deepEqual(f.sent[0].data, { kind: 'message', sender: 'Rahim' });
  assert.equal(f.sent[0].notification, undefined);
  assert.ok(!JSON.stringify(f.sent[0]).includes('secret'));
});

test('missing or forged token is rejected', async () => {
  assert.equal((await handleNotify(req('', { groupId: GROUP }), env, fakeFetch(), NOW)).status, 401);
  const other = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const head = b64(JSON.stringify({ alg: 'RS256', kid: 'k1' }));
  const body = b64(JSON.stringify({ aud: PID, iss: `https://securetoken.google.com/${PID}`, sub: 'mallory', iat: NOW, exp: NOW + 100 }));
  const forged = `${head}.${body}.${b64(createSign('RSA-SHA256').update(head + '.' + body).sign(other.privateKey))}`;
  assert.equal((await handleNotify(req(forged, { groupId: GROUP }), env, fakeFetch(), NOW)).status, 401);
});

test('expired token, wrong project, unknown key are rejected', async () => {
  await assert.rejects(verifyIdToken(idToken({ exp: NOW - 1 }), PID, fakeFetch(), NOW));
  await assert.rejects(verifyIdToken(idToken({ aud: 'other' }), PID, fakeFetch(), NOW));
  await assert.rejects(verifyIdToken(idToken({}, 'nope'), PID, fakeFetch(), NOW));
});

test('non-member cannot trigger pushes', async () => {
  const f = fakeFetch({ members: ['someone-else'] });
  const r = await handleNotify(req(idToken(), { groupId: GROUP, kind: 'message', senderName: 'x' }), env, f, NOW);
  assert.equal(r.status, 403);
  assert.equal(f.sent.length, 0);
});

test('bad input and wrong method', async () => {
  assert.equal((await handleNotify(req(idToken(), { groupId: '../x' }), env, fakeFetch(), NOW)).status, 400);
  assert.equal((await handleNotify(req(idToken(), {}, 'GET'), env, fakeFetch(), NOW)).status, 405);
  assert.equal((await handleNotify(req(idToken(), { groupId: GROUP }), { FIREBASE_PROJECT_ID: PID }, fakeFetch(), NOW)).status, 503);
});

test('sender name is trimmed and cleaned', async () => {
  const f = fakeFetch();
  await handleNotify(req(idToken(), { groupId: GROUP, kind: 'request', senderName: 'A\u0000'.repeat(40) }), env, f, NOW);
  assert.equal(f.sent[0].data.kind, 'request');
  assert.ok(f.sent[0].data.sender.length <= 30);
  assert.ok(!f.sent[0].data.sender.includes('\u0000'));
});
