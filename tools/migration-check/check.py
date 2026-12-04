import re, sqlite3, pathlib, sys
sql = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else 'migration.sql').read_text(encoding='utf-8')
mig, backfill = sql.split('@@BACKFILL\n')
stmts = [s.strip() for s in mig.split('\n;;\n') if s.strip()]
db = sqlite3.connect(':memory:'); db.execute('PRAGMA foreign_keys=ON')
# Version 1 database, exactly as the Phase 1 entities defined it
db.executescript("""
CREATE TABLE shopping_sessions (id TEXT NOT NULL, title TEXT NOT NULL, budgetPoisha INTEGER NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, completedAt INTEGER, PRIMARY KEY(id));
CREATE INDEX index_shopping_sessions_status ON shopping_sessions (status);
CREATE TABLE shopping_items (id TEXT NOT NULL, sessionId TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, quantityMilli INTEGER NOT NULL, unit TEXT NOT NULL, estUnitPricePoisha INTEGER NOT NULL, actualUnitPricePoisha INTEGER, purchased INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(sessionId) REFERENCES shopping_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE);
CREATE INDEX index_shopping_items_sessionId ON shopping_items (sessionId);
INSERT INTO shopping_sessions VALUES ('old1','আজকের বাজার',10000,'COMPLETED',1,2,3);
INSERT INTO shopping_sessions VALUES ('act','আজকের বাজার',0,'ACTIVE',4,4,NULL);
INSERT INTO shopping_items VALUES ('a','old1','আলু','সবজি',2000,'কেজি',3000,3500,1,1,1);
INSERT INTO shopping_items VALUES ('b','old1','পেঁয়াজ','সবজি',1000,'কেজি',6000,NULL,0,1,1);
INSERT INTO shopping_items VALUES ('c','act','ডাল','চাল ও মুদি',1000,'কেজি',12000,NULL,0,5,5);
""")
for s in stmts: db.execute(s)
db.execute(backfill.strip())
db.commit()
# --- 1. data survived, history backfilled with exact numbers
assert db.execute("select count(*) from shopping_items").fetchone()[0]==3
h = db.execute("select sessionId, completedAt, budgetPoisha, estimatedPoisha, spentPoisha, totalItems, purchasedItems from shopping_history").fetchall()
assert h==[('old1',3,10000,12000,7000,2,1)], h
assert db.execute("select note from shopping_sessions where id='old1'").fetchone()[0]==''
assert db.execute("select requestId from shopping_items where id='a'").fetchone()[0] is None
n = db.execute("select count(*) from product_catalog").fetchone()[0]; print("catalog rows:", n)
assert n==79, n
assert db.execute("select count(*) from product_catalog where category='Medicine'").fetchone()[0]==6
# --- 2. schema equals what Entities.kt declares (what Room validates on open)
src = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/java/com/ub/bazar/data/Entities.kt'
src = src.read_text(encoding='utf-8')
tmap={'String':'TEXT','Long':'INTEGER','Int':'INTEGER','Boolean':'INTEGER'}
problems=[]; checked=0
for m in re.finditer(r'@Entity\((.*?)\)\s*\ndata class (\w+)\((.*?)\n\)', src, re.S):
    args, cls, body = m.groups()
    table = re.search(r'tableName = "(\w+)"', args).group(1)
    exp={}
    for fm in re.finditer(r'(@PrimaryKey(?:\(autoGenerate = true\))? )?val (\w+): (\w+)(\?)?', body):
        pk,name,typ,nul = fm.groups()
        exp[name]=(tmap[typ], 0 if nul else 1, 1 if pk else 0)
    got={r[1]:(r[2].upper(), r[3], 1 if r[5] else 0) for r in db.execute(f"pragma table_info({table})")}
    if set(exp)!=set(got): problems.append((table,'columns',set(exp)^set(got)))
    for k,v in exp.items():
        if k in got and got[k]!=v: problems.append((table,k,v,got[k]))
    # indexes declared
    idx_exp=set()
    for im in re.finditer(r'Index\((?:value = \[([^\]]*)\]|("[\w]+"))(?:, unique = true)?\)', args):
        cols = re.findall(r'"(\w+)"', im.group(1) or im.group(2))
        idx_exp.add(f"index_{table}_{'_'.join(cols)}")
    idx_got={r[1] for r in db.execute(f"pragma index_list({table})") if r[1].startswith('index_')}
    if idx_exp!=idx_got: problems.append((table,'indexes',idx_exp,idx_got))
    checked+=1
print("tables checked against Entities.kt:", checked)
print("MISMATCHES:", problems if problems else "none")
fk=db.execute("pragma foreign_key_check").fetchall(); assert fk==[], fk
# --- 3. cascade works
db.execute("delete from shopping_sessions where id='old1'")
assert db.execute("select count(*) from shopping_history").fetchone()[0]==0
assert db.execute("select count(*) from shopping_items where sessionId='old1'").fetchone()[0]==0
print("migration + cascade OK")
sys.exit(1 if problems else 0)
