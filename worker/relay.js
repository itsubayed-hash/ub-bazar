// UB Bazar push relay (Cloudflare Worker, free plan). Sends data-only FCM pushes to the other members of a family group.
// It never sees message text: the app sends only {groupId, kind, senderName}.
// Secrets (set with `wrangler secret put`): SERVICE_ACCOUNT_JSON. Variable: FIREBASE_PROJECT_ID.

const b64urlToBytes = (s) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(s.length / 4) * 4, '=')), (c) => c.charCodeAt(0));
const bytesToB64url = (b) => btoa(String.fromCharCode(...new Uint8Array(b))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const textB64url = (s) => bytesToB64url(new TextEncoder().encode(s));

const JWK_URL = 'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';

export async function verifyIdToken(token, projectId, fetchFn, nowSec) {
  const parts = String(token || '').split('.');
  if (parts.length !== 3) throw new Error('bad token');
  const header = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[0])));
  const claims = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[1])));
  if (header.alg !== 'RS256') throw new Error('bad alg');
  if (claims.aud !== projectId || claims.iss !== `https://securetoken.google.com/${projectId}`) throw new Error('bad audience');
  if (!claims.sub || typeof claims.exp !== 'number' || claims.exp <= nowSec || claims.iat > nowSec + 300) throw new Error('expired');
  const jwks = await (await fetchFn(JWK_URL)).json();
  const jwk = (jwks.keys || []).find((k) => k.kid === header.kid);
  if (!jwk) throw new Error('unknown key');
  const key = await crypto.subtle.importKey('jwk', jwk, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']);
  const ok = await crypto.subtle.verify('RSASSA-PKCS1-v1_5', key, b64urlToBytes(parts[2]), new TextEncoder().encode(parts[0] + '.' + parts[1]));
  if (!ok) throw new Error('bad signature');
  return claims.sub;
}

async function serviceAccountToken(sa, fetchFn, nowSec) {
  const pem = sa.private_key.replace(/-----[^-]+-----/g, '').replace(/\s+/g, '');
  const key = await crypto.subtle.importKey('pkcs8', b64urlToBytes(pem.replace(/\+/g, '-').replace(/\//g, '_')), { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const head = textB64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const body = textB64url(JSON.stringify({
    iss: sa.client_email, sub: sa.client_email, aud: 'https://oauth2.googleapis.com/token', iat: nowSec, exp: nowSec + 3000,
    scope: 'https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging'
  }));
  const sig = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(head + '.' + body));
  const res = await fetchFn('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=${encodeURIComponent('urn:ietf:params:oauth:grant-type:jwt-bearer')}&assertion=${head}.${body}.${bytesToB64url(sig)}`
  });
  if (!res.ok) throw new Error('service account auth failed');
  return (await res.json()).access_token;
}

const DOCS = (pid) => `https://firestore.googleapis.com/v1/projects/${pid}/databases/(default)/documents`;

export async function handleNotify(request, env, fetchFn = fetch, nowSec = Math.floor(Date.now() / 1000)) {
  if (request.method !== 'POST') return json({ error: 'method' }, 405);
  const pid = env.FIREBASE_PROJECT_ID;
  if (!pid || !env.SERVICE_ACCOUNT_JSON) return json({ error: 'not configured' }, 503);
  let uid;
  try {
    uid = await verifyIdToken((request.headers.get('Authorization') || '').replace(/^Bearer /, ''), pid, fetchFn, nowSec);
  } catch (e) {
    return json({ error: 'unauthorized' }, 401);
  }
  let input;
  try { input = await request.json(); } catch (e) { return json({ error: 'bad json' }, 400); }
  const groupId = String(input.groupId || '');
  const kind = input.kind === 'request' ? 'request' : 'message';
  const sender = String(input.senderName || '').replace(/[\u0000-\u001f]/g, '').slice(0, 30);
  if (!/^[A-Za-z0-9]{10,40}$/.test(groupId)) return json({ error: 'bad group' }, 400);

  const sa = JSON.parse(env.SERVICE_ACCOUNT_JSON);
  const access = await serviceAccountToken(sa, fetchFn, nowSec);
  const auth = { Authorization: `Bearer ${access}` };

  // The caller must be a member of the group.
  const mem = await fetchFn(`${DOCS(pid)}/groups/${groupId}/members/${uid}`, { headers: auth });
  if (mem.status !== 200) return json({ error: 'not a member' }, 403);

  const list = await fetchFn(`${DOCS(pid)}/groups/${groupId}/tokens?pageSize=50`, { headers: auth });
  if (!list.ok) return json({ error: 'tokens' }, 502);
  const docs = (await list.json()).documents || [];
  const targets = docs
    .filter((d) => !d.name.endsWith('/' + uid))
    .map((d) => d.fields && d.fields.token && d.fields.token.stringValue)
    .filter(Boolean);

  let sent = 0;
  for (const token of targets) {
    const r = await fetchFn(`https://fcm.googleapis.com/v1/projects/${pid}/messages:send`, {
      method: 'POST', headers: { ...auth, 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: { token, data: { kind, sender }, android: { priority: 'HIGH' } } })
    });
    if (r.ok) sent++;
  }
  return json({ sent }, 200);
}

const json = (obj, status) => new Response(JSON.stringify(obj), { status, headers: { 'Content-Type': 'application/json' } });

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === '/notify') return handleNotify(request, env);
    return json({ ok: true }, 200);
  }
};
