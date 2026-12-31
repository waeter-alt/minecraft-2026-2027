"""Un plan de caserne actuel en boîte de blocs, hutte en 0 0 0 (lu par acces.py et chemin.py).
  python -I -X utf8 tools/contrevisite/plan_json.py pagoda/military/barracks2 sortie.json     depuis mod/"""
import gzip, io, json, sys
sys.path.insert(0, 'tools')
import merge_barracks as M
import nbtlib
r = nbtlib.File.parse(io.BytesIO(gzip.decompress(open('src/main/resources/interregne_caserne/%s.blueprint' % sys.argv[1], 'rb').read())))
r = r if 'palette' in r else r['']
flat, (sx, sy, sz) = M.decode(r)
ox, oy, oz = M.offset(r)
pal = [str(p['Name']) + (str(sorted((k, str(v)) for k, v in p['Properties'].items())) if 'Properties' in p else '') for p in r['palette']]
d = {}
for i, p in enumerate(flat):
    v = pal[p]
    if any(a in v for a in M.AIRS):
        continue
    if 'substitution' in v:
        if 'solid' not in v and i // (sx * sz) - oy > -4 + 0 and sys.argv[1].startswith('pagoda') and False:
            continue
        v = 'SUB_' + ('plein' if 'solid' in v else 'garde')
    d['%d %d %d' % (i % sx - ox, i // (sx * sz) - oy, i // sx % sz - oz)] = v
json.dump(d, open(sys.argv[2], 'w'))
print((sx, sy, sz), (ox, oy, oz))
