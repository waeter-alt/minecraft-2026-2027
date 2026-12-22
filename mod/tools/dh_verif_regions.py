"""Prouve qu'un préchargement n'a rien régénéré : empreinte des blocs et biomes de chaque chunk d'un monde.

  python -I -X utf8 tools/dh_verif_regions.py photo <monde> <sortie.json>
  python -I -X utf8 tools/dh_verif_regions.py compare <avant.json> <apres.json>

L'empreinte d'un chunk ne prend que ses sections (palette + données des blocs et des biomes) : l'heure de mise à jour,
les entités ou les cartes de hauteur changent dès qu'un serveur ouvre le monde, elles ne comptent pas.
compare sort en erreur (code 1) si un chunk qui existait avant a disparu ou si ses blocs ont changé ;
les chunks neufs sont seulement comptés.
"""
import hashlib, io, json, os, struct, sys, zlib

import nbtlib


def chunks(region_dir):
    for name in sorted(os.listdir(region_dir)):
        if not name.endswith(".mca"):
            continue
        rx, rz = (int(v) for v in name.split(".")[1:3])
        data = open(os.path.join(region_dir, name), "rb").read()
        if len(data) < 8192:
            continue
        for i in range(1024):
            off = struct.unpack(">I", data[i * 4:i * 4 + 4])[0]
            sector, count = off >> 8, off & 0xFF
            if not sector or not count:
                continue
            start = sector * 4096
            length, kind = struct.unpack(">IB", data[start:start + 5])
            raw = data[start + 5:start + 4 + length]
            if kind == 2:
                raw = zlib.decompress(raw)
            elif kind == 1:
                import gzip
                raw = gzip.decompress(raw)
            else:
                continue
            yield (rx * 32 + i % 32, rz * 32 + i // 32), raw


def empreinte(raw):
    tag = nbtlib.File.parse(io.BytesIO(raw))
    status = str(tag.get("Status", ""))
    h = hashlib.sha1()
    for sec in sorted(tag.get("sections", []), key=lambda s: int(s["Y"])):
        h.update(str(int(sec["Y"])).encode())
        for key in ("block_states", "biomes"):
            if key in sec:
                h.update(nbtlib.serialize_tag(sec[key]).encode())
    return status, h.hexdigest()


def photo(monde, sortie):
    out = {}
    region = os.path.join(monde, "region")
    for (x, z), raw in chunks(region):
        out["%d,%d" % (x, z)] = empreinte(raw)
    json.dump(out, open(sortie, "w"), indent=0)
    print("%d chunks photographiés dans %s" % (len(out), region))


def compare(avant, apres):
    a, b = json.load(open(avant)), json.load(open(apres))
    disparus = [k for k in a if k not in b]
    changes = [k for k in a if k in b and a[k][0] == "minecraft:full" and a[k][1] != b[k][1]]
    neufs = [k for k in b if k not in a]
    print("avant : %d chunks, après : %d chunks" % (len(a), len(b)))
    print("neufs : %d, disparus : %d, blocs changés : %d" % (len(neufs), len(disparus), len(changes)))
    for k in (disparus + changes)[:30]:
        print("  !", k, a[k], b.get(k))
    sys.exit(1 if disparus or changes else 0)


if __name__ == "__main__":
    {"photo": photo, "compare": compare}[sys.argv[1]](*sys.argv[2:])
