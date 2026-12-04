#!/usr/bin/env python3
"""Cheap static checks for Kotlin files that cannot be compiled without the Android SDK.
 1. every `import com.ub.bazar.X` must point to a declared symbol (or a member of an object);
 2. a well-known simple name (taken from imports used elsewhere in the project) that is used in a file
    but neither imported nor declared in that package is reported as a probable missing import.
It is a safety net, not a compiler. The real check is the CI build."""
import re, sys, pathlib, collections
root = pathlib.Path(__file__).resolve().parent.parent / "app" / "src"
files = [f for f in root.rglob("*.kt")]
decl = collections.defaultdict(set)   # package -> names
members = collections.defaultdict(set)
for f in files:
    t = f.read_text(encoding="utf-8")
    pkg = re.search(r"^package ([\w.]+)", t, re.M).group(1)
    for m in re.finditer(r"^\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:(?:public|private|internal|data|sealed|enum|abstract|open|inline|suspend|const|annotation|value)\s+)*(?:class|object|interface|fun|val|var|typealias)\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?(\w+)", t, re.M):
        decl[pkg].add(m.group(1))
errors = []
known = collections.defaultdict(set)  # simple name -> fqns
for f in files:
    t = f.read_text(encoding="utf-8")
    pkg = re.search(r"^package ([\w.]+)", t, re.M).group(1)
    imports = re.findall(r"^import ([\w.]+)(?: as (\w+))?$", t, re.M)
    for fq, alias in imports:
        known[alias or fq.split(".")[-1]].add(fq)
        if fq.startswith("com.ub.bazar.") and not fq.endswith(".R") and ".BuildConfig" not in fq:
            p, n = fq.rsplit(".", 1)
            if n not in decl.get(p, set()):
                # allow object members: import pkg.Obj.member
                p2, n2 = p.rsplit(".", 1)
                if n2 not in decl.get(p2, set()):
                    errors.append(f"{f.relative_to(root)}: unresolved import {fq}")
for f in files:
    t = f.read_text(encoding="utf-8")
    pkg = re.search(r"^package ([\w.]+)", t, re.M).group(1)
    imported = {(a or fq.split(".")[-1]) for fq, a in re.findall(r"^import ([\w.]+)(?: as (\w+))?$", t, re.M)}
    body = re.sub(r"^(import|package) .*$", "", t, flags=re.M)
    body = re.sub(r'"(?:\\.|[^"\\])*"', '""', body)           # strings
    body = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    body = re.sub(r"//.*", "", body)
    tokens = set(re.findall(r"\b([A-Z]\w+)\b", body)) | set(re.findall(r"\b([a-z]\w+)(?=\s*[({])", body))
    local_decl = decl[pkg]
    for name in sorted(tokens):
        if name in imported or name in local_decl or name not in known or name in {"List", "Set", "Map"}: continue
        if len(known[name]) != 1: continue
        fq = next(iter(known[name]))
        if fq.rsplit(".", 1)[0] == pkg: continue
        # skip names that are declared locally anywhere in this file (params, locals, nested classes)
        if re.search(rf"\b(?:class|object|interface|val|var|fun|enum class)\s+{name}\b", body): continue
        if re.search(rf"\b{name}\s*[:=]", body) and name[0].islower(): continue
        if re.search(rf"[.]{name}\b", body) and not re.search(rf"(?<![.\w]){name}\b", body): continue
        errors.append(f"{f.relative_to(root)}: '{name}' used but not imported (probably {fq})")
for e in errors: print(e)
print(f"{len(files)} files checked, {len(errors)} problem(s)")
sys.exit(1 if errors else 0)
