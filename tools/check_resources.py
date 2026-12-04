#!/usr/bin/env python3
"""Checks that every R.string.* used in Kotlin exists in values/strings.xml (Bangla) and values-en/strings.xml,
that both files define the same names, and that format placeholders match. Run: python3 tools/check_resources.py"""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent / "app" / "src"
used = set()
for f in root.rglob("*.kt"):
    used |= set(re.findall(r"R\.string\.([A-Za-z0-9_]+)", f.read_text(encoding="utf-8")))
def load(p):
    t = p.read_text(encoding="utf-8")
    return dict(re.findall(r'<string name="([^"]+)"[^>]*>(.*?)</string>', t, re.S)), t
bn, bnt = load(root / "main/res/values/strings.xml")
en_path = root / "main/res/values-en/strings.xml"
en, ent = load(en_path) if en_path.exists() else ({}, "")
ok = True
def fail(msg):
    global ok; ok = False; print("FAIL:", msg)
for n in sorted(used - bn.keys()): fail(f"missing in Bangla: {n}")
for n in sorted(used - en.keys()): fail(f"missing in English: {n}")
for n in sorted(bn.keys() ^ en.keys()): fail(f"defined in only one language: {n}")
ph = lambda s: sorted(re.findall(r"%\d\$[sd]|%[sd]", s))
for n in bn.keys() & en.keys():
    if ph(bn[n]) != ph(en[n]): fail(f"placeholder mismatch in {n}: {ph(bn[n])} vs {ph(en[n])}")
for t, name in ((bnt, "bn"), (ent, "en")):
    names = re.findall(r'<string name="([^"]+)"', t)
    d = {x for x in names if names.count(x) > 1}
    if d: fail(f"duplicates in {name}: {sorted(d)}")
    for m in re.finditer(r"(?<!\\)'", "".join(re.findall(r'<string[^>]*>(.*?)</string>', t, re.S))):
        fail(f"unescaped apostrophe in {name} strings"); break
unused = sorted(set(bn) - used)
print(f"used={len(used)} bn={len(bn)} en={len(en)} unused_defined={len(unused)}")
sys.exit(0 if ok else 1)
