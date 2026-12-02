import sys
p=sys.argv[1]
L=open(p,encoding='utf-8').read().split('\n')
i=next(k for k,l in enumerate(L) if l=='  velocity:')
j=i+1
while j<len(L) and L[j].startswith('    '):
    s=L[j].strip()
    if s.startswith('enabled:'): L[j]='    enabled: true'
    elif s.startswith('online-mode:'): L[j]='    online-mode: false'
    elif s.startswith('secret:'): L[j]="    secret: 'testsecret'"
    j+=1
open(p,'w',encoding='utf-8',newline='\n').write('\n'.join(L))
