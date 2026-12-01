"""실험: Stonecutter 분기를 풀어서 "1.21.5 를 Mojang 이름으로" 컴파일할 소스를 만든다.

규칙: 임계값이 26.1 이상인 조건(>=26.1, >=26.2, <26.2 …)은 가상 버전 26.1 로, 그보다 낮은 조건(>=1.21.9 …)은 진짜 버전 1.21.5 로 계산한다.
즉 "이름 체계(Mojang)는 26.x 쪽, 나머지 API 는 1.21.5 쪽" 코드를 고른다. 안 맞는 곳이 컴파일 오류로 드러난다 = 이름이 아닌 진짜 API 차이.
사용: python gen.py   (저장소의 src/client, src/main 을 읽어 ./gen/ 에 쓴다)
"""
import os, re, shutil, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
REAL = tuple(int(x) for x in (sys.argv[1] if len(sys.argv) > 1 else '1.21.5').split('.'))
ERA = (26, 1)


def ver(s):
    return tuple(int(x) for x in s.split('.'))


def atom(a):
    m = re.match(r'(>=|<=|>|<|==|=)\s*([0-9.]+)$', a)
    op, v = m.group(1), ver(m.group(2))
    cur = ERA if v >= (26, 1) else REAL
    # 길이가 다른 튜플 비교를 맞춘다
    n = max(len(cur), len(v))
    c = cur + (0,) * (n - len(cur)); t = v + (0,) * (n - len(v))
    return {'>=': c >= t, '<=': c <= t, '>': c > t, '<': c < t, '==': c == t, '=': c == t}[op]


def pred(cond):
    # 위쪽 한계(<X, X <= 26.1)가 있는 조건은 Yarn 시대 전용 코드다 — Mojang 이름으로 컴파일하는 이 실험에서는 고르지 않는다.
    for a in cond.split():
        m = re.match(r'(<=|<)\s*([0-9.]+)$', a)
        if m and ver(m.group(2)) <= (26, 1) and m.group(1) == '<':
            return False
    return all(atom(a) for a in cond.split())


IF = re.compile(r'^(\s*)//\?\s*if\s+(.+?)\s*\{\s*$')
ELIF = re.compile(r'^(\s*)(\*/)?//\?\}\s*else\s+if\s+(.+?)\s*\{\s*$')
ELSE = re.compile(r'^(\s*)(\*/)?//\?\}\s*else\s*\{\s*$')
END = re.compile(r'^(\s*)(\*/)?//\?\}\s*$')


def uncomment(body, was_commented):
    if not was_commented or not body:
        return body
    first = body[0]
    i = first.find('/*')
    body = list(body)
    body[0] = first[:i] + first[i + 2:]
    return body


def process(lines):
    out = []
    i = 0
    while i < len(lines):
        m = IF.match(lines[i])
        if not m:
            out.append(lines[i]); i += 1; continue
        # 한 사슬(if / else if / else / end)을 모은다
        branches = []  # (cond or None, body, commented)
        cond = m.group(2)
        j = i + 1
        body = []
        depth = 0
        while True:
            line = lines[j]
            e1, e2, e3 = ELIF.match(line), ELSE.match(line), END.match(line)
            if IF.match(line):
                depth += 1
                body.append(line)
            elif (e1 or e2 or e3) and depth > 0:
                if e3:
                    depth -= 1
                body.append(line)
            elif e1 or e2 or e3:
                mm = e1 or e2 or e3
                commented = bool(mm.group(2))
                branches.append((cond, body, commented))
                if e3:
                    j += 1
                    break
                cond = e1.group(3) if e1 else None
                body = []
            else:
                body.append(line)
            j += 1
        chosen = None
        for c, b, com in branches:
            if c is None or pred(c):
                chosen = (b, com); break
        if chosen:
            out.extend(process(uncomment(chosen[0], chosen[1])))
        i = j
    return out


def run_file(src, dst):
    raw = open(src, encoding='utf-8', newline='').read()
    text = raw.replace('\r\n', '\n')
    lines = text.split('\n')
    out = process(lines)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    open(dst, 'w', encoding='utf-8', newline='').write('\n'.join(out))


def main():
    gen = os.path.join(HERE, 'gen')
    if os.path.isdir(gen):
        shutil.rmtree(gen)
    n = 0
    for sset in ('main', 'client'):
        base = os.path.join(ROOT, 'src', sset)
        for dp, _, fns in os.walk(base):
            for fn in fns:
                s = os.path.join(dp, fn)
                rel = os.path.relpath(s, base)
                d = os.path.join(gen, sset, rel)
                if fn.endswith('.java'):
                    run_file(s, d); n += 1
                else:
                    os.makedirs(os.path.dirname(d), exist_ok=True)
                    shutil.copy2(s, d)
    print('generated', n, 'java files ->', gen)


main()
