#!/usr/bin/env python3
"""Memeriksa konsistensi versi: gradle.properties adalah sumber tunggal (SemVer; versionCode = MAJOR*10000+MINOR*100+PATCH)."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
errors = []
props = dict(l.split('=', 1) for l in (root / 'gradle.properties').read_text().splitlines() if '=' in l and not l.startswith('#'))
name = props.get('nexora.versionName', '').strip()
code = props.get('nexora.versionCode', '').strip()
m = re.fullmatch(r'(\d+)\.(\d+)\.(\d+)', name)
if not m: errors.append(f'versionName bukan SemVer: {name!r}')
elif not code.isdigit() or int(code) != int(m[1]) * 10000 + int(m[2]) * 100 + int(m[3]):
    errors.append(f'versionCode {code!r} tidak cocok dengan rumus untuk {name}')
gradle = (root / 'app' / 'build.gradle.kts').read_text()
if re.search(r'versionName\s*=\s*"', gradle) or re.search(r'versionCode\s*=\s*\d', gradle):
    errors.append('app/build.gradle.kts tidak boleh menulis versi secara literal')
if 'nexora.versionName' not in gradle: errors.append('app/build.gradle.kts tidak membaca nexora.versionName')
def need(path, pattern, label):
    f = root / path
    if not f.exists(): errors.append(f'{path} tidak ada'); return
    mm = re.search(pattern, f.read_text(), re.M)
    if not mm: errors.append(f'{path}: {label} tidak ditemukan')
    elif mm.group(1) != name: errors.append(f'{path}: {label} = {mm.group(1)} != {name}')
need('README.md', r'^Versi sumber:\s*(\S+)', '"Versi sumber:"')
need('CHANGELOG.md', r'^## \[(\d+\.\d+\.\d+)\]', 'entri teratas')
need('DEVELOPMENT_PROGRESS.md', r'^Versi:\s*(\S+)', '"Versi:"')
need('ARCHITECTURE.md', r'^Versi:\s*(\S+)', '"Versi:"')
if errors:
    print('\n'.join('VERSI TIDAK KONSISTEN: ' + e for e in errors)); sys.exit(1)
print('versi konsisten:', name, '(code', code + ')')
