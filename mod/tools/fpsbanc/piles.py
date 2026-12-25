"""Lit les piles du banc (PROFIL=1) : python tools/fpsbanc/piles.py run/fps-banc/<nom> <mesure> [LENT|RENDU|SERVEUR…] [motif]"""
import collections, sys
d, m = sys.argv[1:3]
fil = sys.argv[3] if len(sys.argv) > 3 else None
motif = sys.argv[4] if len(sys.argv) > 4 else ''
incl, feuille, n = collections.Counter(), collections.Counter(), collections.Counter()
for l in open(f'{d}/{m}_piles.txt', encoding='utf8'):
    p, c = l.rsplit(' ', 1)
    c = int(c); f = p.split(';'); n[f[0]] += c
    if (fil and f[0] != fil) or (not fil and f[0].startswith('SERVEUR')) or motif not in p:
        continue
    for x in set(f[1:]):
        incl[x] += c
    feuille[f[-1]] += c
t = sum(v for k, v in n.items() if (k == fil if fil else not k.startswith('SERVEUR'))) or 1
print(m, dict(n))
for k, v in incl.most_common(90):
    if v / t < .97 and v / t > .008:
        print(f'{100 * v / t:5.1f} %  {k}')
