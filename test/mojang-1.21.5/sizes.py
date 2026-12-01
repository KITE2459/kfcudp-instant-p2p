"""Yarn 시대 전용 분기(Mojang 이름으로 통일하면 새로 써야 하는 코드)의 크기 — gui 와 그 밖을 나눠 센다."""
import os, re, sys, collections
sys.argv = ['x']
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gen.py'), encoding='utf-8').read().replace('\nmain()\n', '\n')
exec(src)

IFRE, ELIFRE, ELSERE, ENDRE = IF, ELIF, ELSE, END


def yarn_only(cond):
    for a in cond.split():
        m = re.match(r'<\s*([0-9.]+)$', a)
        if m and ver(m.group(1)) <= (26, 1):
            return True
    return False


def scan(lines):
    """사슬 목록: [(시작줄, [(cond, 본문줄수)...])] (중첩은 바깥만)"""
    i = 0
    res = []
    while i < len(lines):
        m = IFRE.match(lines[i])
        if not m:
            i += 1
            continue
        start = i
        cond = m.group(2)
        j = i + 1
        body = 0
        depth = 0
        br = []
        while True:
            line = lines[j]
            e1, e2, e3 = ELIFRE.match(line), ELSERE.match(line), ENDRE.match(line)
            if IFRE.match(line):
                depth += 1; body += 1
            elif (e1 or e2 or e3) and depth > 0:
                if e3: depth -= 1
                body += 1
            elif e1 or e2 or e3:
                br.append((cond, body))
                if e3:
                    break
                cond = e1.group(3) if e1 else 'else'
                body = 0
            else:
                body += 1
            j += 1
        res.append((start, br))
        i = j + 1
    return res


tot = collections.Counter()
for sset in ('client', 'main'):
    base = os.path.join(ROOT, 'src', sset)
    for dp, _, fns in os.walk(base):
        for fn in fns:
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            lines = open(p, encoding='utf-8').read().replace('\r\n', '\n').split('\n')
            kind = 'gui' if (os.sep + 'gui' + os.sep) in p else 'mixin' if (os.sep + 'mixin' + os.sep) in p else 'other'
            for start, br in scan(lines):
                for cond, n in br:
                    if cond != 'else' and yarn_only(cond):
                        tot[kind + ' yarn-only lines'] += n
                        tot[kind + ' yarn-only blocks'] += 1
                    elif cond == 'else':
                        # else 는 앞 가지들이 26.1 이상이면 Yarn 쪽
                        if any(c != 'else' and not yarn_only(c) and ver(re.findall(r'[0-9.]+', c)[0]) >= (26, 1) for c, _ in br):
                            tot[kind + ' yarn-else lines'] += n
                            tot[kind + ' yarn-else blocks'] += 1
for k in sorted(tot):
    print(f'{tot[k]:6d}  {k}')
