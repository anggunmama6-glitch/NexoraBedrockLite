#!/usr/bin/env python3
"""Audit statis ringan (BUKAN pengganti kompiler): kurung seimbang, import internal ter-resolve, nama tes ganda."""
import re, glob, os, collections, sys
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src')
files = glob.glob(root + '/**/*.kt', recursive=True)

def strip(src):
    src = re.sub(r'"""[\s\S]*?"""(?!")', '""', src)
    src = re.sub(r'/\*[\s\S]*?\*/', '', src)
    out = []; i = 0
    while i < len(src):
        ch = src[i]
        if src.startswith('//', i):
            j = src.find('\n', i); i = len(src) if j < 0 else j; continue
        if ch == "'":
            m = re.match(r"'(\\.|[^'\\])'", src[i:])
            if m: i += m.end(); continue
        if ch == '"':
            j = i + 1; depth = 0
            while j < len(src):
                c = src[j]
                if c == '\\': j += 2; continue
                if src.startswith('${', j): depth += 1; j += 2; continue
                if depth and c == '}': depth -= 1; j += 1; continue
                if c == '"' and depth == 0: break
                j += 1
            i = j + 1; out.append('""'); continue
        out.append(ch); i += 1
    return ''.join(out)

problems = 0
decl = collections.defaultdict(set)
for f in files:
    s = open(f).read()
    pkg = re.search(r'^package\s+([\w.]+)', s, re.M).group(1)
    for m in re.finditer(r'^\s*(?:(?:private|internal|public|data|sealed|enum|abstract|open)\s+)*(?:class|object|interface|typealias)\s+(\w+)', s, re.M): decl[pkg].add(m.group(1))
    for m in re.finditer(r'^(?:private\s+|internal\s+)?(?:const\s+)?(?:fun|val|var)\s+(?:<[^>]+>\s*)?(?:[\w.<>?]+\.)?(\w+)', s, re.M): decl[pkg].add(m.group(1))
for f in sorted(files):
    s = open(f).read(); rel = os.path.relpath(f, root); t = strip(s)
    for a, b in ['{}', '()', '[]']:
        if t.count(a) != t.count(b): print('UNBALANCED', rel, a, t.count(a), b, t.count(b)); problems += 1
    for m in re.finditer(r'^import\s+([\w.]+)\s*$', s, re.M):
        imp = m.group(1); name = imp.split('.')[-1]; pkg = '.'.join(imp.split('.')[:-1])
        if imp.startswith('com.nexora') and name not in decl.get(pkg, set()):
            print('UNRESOLVED IMPORT', rel, imp); problems += 1
    for cls in re.finditer(r'class\s+(\w+Test)\b[\s\S]*?(?=\nclass |\Z)', s):
        names = re.findall(r'@Test(?:\([^)]*\))?\s+fun\s+(\w+)', cls.group(0))
        d = [n for n, c in collections.Counter(names).items() if c > 1]
        if d: print('DUP TEST', rel, d); problems += 1
print('files:', len(files), 'problems:', problems)
sys.exit(1 if problems else 0)
