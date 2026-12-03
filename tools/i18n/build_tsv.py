#!/usr/bin/env python3
"""Merges tools/i18n/tr/*.txt (index<TAB>english, indexes into missing.txt) into assets/i18n/en.tsv."""
import glob, os
miss = open('tools/i18n/missing.txt', encoding='utf-8').read().split('\n')
p = 'assets/i18n/en.tsv'
rows = []
if os.path.exists(p): rows = [l for l in open(p, encoding='utf-8').read().split('\n') if '\t' in l]
have = {r.split('\t', 1)[0] for r in rows}
for f in sorted(glob.glob('tools/i18n/tr/*.txt')):
    for line in open(f, encoding='utf-8').read().split('\n'):
        if '\t' not in line: continue
        i, e = line.split('\t', 1)
        a = miss[int(i) - 1]
        if a in have: continue
        rows.append(a + '\t' + e); have.add(a)
os.makedirs('assets/i18n', exist_ok=True)
open(p, 'w', encoding='utf-8').write('\n'.join(rows) + '\n')
print(len(rows), 'rows')
