"""컴파일 로그에서 오류를 묶어 본다: python errors.py <로그>"""
import re, collections, sys

log = open(sys.argv[1], encoding='utf-8', errors='replace').read().replace(chr(92), '/')
lines = log.split('\n')
errs = set()
for i, l in enumerate(lines):
    m = re.match(r'^\S*?/gen/(?:main|client)/java/(\S+?\.java):(\d+): error: (.*)$', l)
    if m:
        sym = ''
        for k in range(i + 1, min(i + 6, len(lines))):
            mm = re.match(r'\s*symbol:\s+(.*)$', lines[k])
            if mm:
                sym = mm.group(1).strip()
                break
        errs.add((m.group(1), int(m.group(2)), m.group(3).strip(), sym))
print('unique errors', len(errs))
print('by file:', collections.Counter(e[0].split('/')[-1] for e in errs).most_common(15))
for s, n in collections.Counter(e[3] or e[2] for e in errs).most_common(30):
    print(n, s[:120])
