#!/usr/bin/env python3
"""Lists every Arabic string the app translates at runtime: L.t("…") literals plus label arrays/presets
that are translated where they are shown. Prints those missing from assets/i18n/en.tsv."""
import re, glob, os
SRC = 'src/com/mahmoud/mhm/'
AR = re.compile(r'[؀-ۿ]')
keys = []
def add(k):
    k = k.encode().decode('unicode_escape').encode('latin1').decode('utf-8') if '\\u' in k else k
    k = k.replace('\\n', '\n').replace('\\"', '"')
    if AR.search(k) and k not in keys: keys.append(k)
for f in sorted(glob.glob(SRC + '*.java')):
    s = open(f, encoding='utf-8').read()
    for m in re.finditer(r'L\.t\("((?:[^"\\]|\\.)*)"\)', s): add(m.group(1))
    # static label arrays
    for m in re.finditer(r'static\s+final\s+String\[\]\s+(\w+)\s*=\s*\{(.*?)\};', s, re.S):
        if m.group(1) in ('REPORT_EMOJI', 'BLOOD_GROUPS', 'BUILTIN', 'TAB_ICONS', 'LEVEL_EN'): continue
        for lit in re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(2)): add(lit)
# vitamin presets: name, strength, unit, desc
v = open(SRC + 'Vitamins.java', encoding='utf-8').read()
for m in re.finditer(r'new Preset\("[^"]*", "([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)"', v):
    for g in m.groups(): add(g)
add('أخرى')
existing = {}
p = 'assets/i18n/en.tsv'
if os.path.exists(p):
    for line in open(p, encoding='utf-8'):
        if '\t' in line:
            a, e = line.rstrip('\n').split('\t', 1)
            existing[a.replace('\\n', '\n')] = e
missing = [k for k in keys if k not in existing]
open('tools/i18n/all_keys.txt', 'w', encoding='utf-8').write('\n'.join(k.replace('\n', '\\n') for k in keys) + '\n')
open('tools/i18n/missing.txt', 'w', encoding='utf-8').write('\n'.join(k.replace('\n', '\\n') for k in missing) + '\n')
print(len(keys), 'keys,', len(missing), 'missing')
