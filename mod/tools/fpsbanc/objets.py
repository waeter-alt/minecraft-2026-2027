"""Qui dessine quoi parmi les objets « globaux » (dessinés même hors de vue) : python tools/fpsbanc/objets.py <dossier> <mesure>"""
import collections, sys
c = collections.Counter(); n = 0
for l in open(f"{sys.argv[1]}/{sys.argv[2]}_piles.txt", encoding="utf-8"):
    if not l.startswith("RENDU;"):
        continue
    st, k = l.rsplit(" ", 1); n += int(k)
    f = st.split(";")
    if "SodiumWorldRenderer.renderGlobalBlockEntities" in f or "SodiumWorldRenderer.renderBlockEntities" in f:
        ou = "global" if "SodiumWorldRenderer.renderGlobalBlockEntities" in f else "vu"
        i = max((j for j, x in enumerate(f) if x.startswith("BlockEntityRenderDispatcher.")), default=None)
        if i is not None and i + 1 < len(f):
            c[ou, " > ".join(f[i + 1:i + 3])] += int(k)
for (ou, s), k in c.most_common(20):
    print(f"{100 * k / n:5.1f} %  {ou:7s} {s}")
