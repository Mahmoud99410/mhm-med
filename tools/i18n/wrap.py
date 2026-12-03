#!/usr/bin/env python3
"""Wraps Arabic string literals in L.t("...") so the UI can run in English.
Skips: comments, static array initializers, //<ar> ... //</ar> regions, literals already inside L.t/L.p,
and literals used for comparisons / string surgery. Writes the list of wrapped strings to strings.txt."""
import re, sys, os, glob
SRC = 'src/com/mahmoud/mhm'
SKIP_FILES = {'L.java', 'Labs.java', 'PdfExport.java', 'Med.java', 'Vitamins.java'}
AR = re.compile(r'[؀-ۿ]')
BAD_PREFIX = re.compile(r'(?:L\.t\(|L\.p\(|\.replace\(|\.split\(|\.equals\(|\.contains\(|\.startsWith\(|\.endsWith\(|\.indexOf\(|equalsIgnoreCase\(|case\s|\.matches\()\s*$')
found = []

def process(path):
    s = open(path, encoding='utf-8').read()
    out = []; i = 0; n = len(s)
    in_static_arr = 0  # brace depth inside a static array initializer
    skip_region = False
    while i < n:
        c = s[i]
        if s.startswith('//<ar>', i): skip_region = True
        if s.startswith('//</ar>', i): skip_region = False
        if s.startswith('//', i):
            j = s.find('\n', i); j = n if j < 0 else j
            out.append(s[i:j]); i = j; continue
        if s.startswith('/*', i):
            j = s.find('*/', i) + 2
            out.append(s[i:j]); i = j; continue
        if c == "'":
            j = i + 1
            while s[j] != "'":
                j += 2 if s[j] == '\\' else 1
            out.append(s[i:j+1]); i = j + 1; continue
        if c == '"':
            j = i + 1
            while s[j] != '"':
                j += 2 if s[j] == '\\' else 1
            lit = s[i:j+1]
            before = ''.join(out)[-40:]
            line_start = ''.join(out).rfind('\n')
            line = ''.join(out)[line_start+1:]
            static_field = re.search(r'static\s+final\s+String(\[\])?\s+\w+\s*=', line) or in_static_arr > 0
            if AR.search(lit) and not skip_region and not static_field and not BAD_PREFIX.search(before):
                out.append('L.t(' + lit + ')')
                found.append(lit)
            else:
                out.append(lit)
            i = j + 1; continue
        # track static array initializers spanning lines
        if c == '{':
            line_start = ''.join(out[-60:]).rfind('\n')
            tail = ''.join(out[-60:])[line_start+1:]
            if in_static_arr > 0 or re.search(r'static\s+final\s+\w+(\[\])+\s+\w+\s*=\s*$', tail):
                in_static_arr += 1
        elif c == '}' and in_static_arr > 0:
            in_static_arr -= 1
        out.append(c); i += 1
    new = ''.join(out)
    if new != s:
        open(path, 'w', encoding='utf-8').write(new)

for f in sorted(glob.glob(SRC + '/*.java')):
    if os.path.basename(f) in SKIP_FILES: continue
    process(f)
uniq = []
for x in found:
    if x not in uniq: uniq.append(x)
open('tools/i18n/strings.txt', 'w', encoding='utf-8').write('\n'.join(uniq) + '\n')
print(len(found), 'wrapped,', len(uniq), 'unique')
