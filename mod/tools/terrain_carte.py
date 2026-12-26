"""Lit le sol d'un monde sauvegardé et le mesure, sans lancer le jeu.

  python -X utf8 tools/terrain_carte.py <monde> <x> <z> <rayon> [image.png] [--grille]

Écrit une carte ombrée (4 px par colonne ; bleu = eau, vert sombre = feuillage au-dessus, gris = blocs posés) et affiche : le
dénivelé, les colonnes seules (plus hautes d'au moins 2 que leurs quatre voisines), les troncs et les feuilles sans tronc à
moins de 7 blocs. --grille affiche les hauteurs. Dépend de numpy, nbtlib et Pillow.
"""
import io, os, sys, zlib, gzip, collections
import numpy as np
import nbtlib
from PIL import Image

AIR = {"air", "cave_air", "void_air"}
SOL = {"grass_block", "dirt", "coarse_dirt", "podzol", "rooted_dirt", "mud", "clay", "gravel", "sand", "red_sand", "sandstone", "red_sandstone",
       "stone", "andesite", "diorite", "granite", "deepslate", "tuff", "calcite", "dirt_path", "mycelium", "snow_block", "moss_block", "farmland",
       "cobblestone", "mossy_cobblestone", "bedrock", "dripstone_block", "smooth_basalt", "terracotta", "packed_ice", "ice", "magma_block", "obsidian"}


def sol(n):
    return n in SOL or n.endswith("_ore") or n.endswith("terracotta") or n.startswith("infested_")


class Monde:
    def __init__(self, dossier):
        self.region = os.path.join(dossier, "region")
        self.chunks = {}

    def chunk(self, cx, cz):
        if (cx, cz) in self.chunks:
            return self.chunks[cx, cz]
        res = None
        p = os.path.join(self.region, "r.%d.%d.mca" % (cx >> 5, cz >> 5))
        if os.path.exists(p):
            with open(p, "rb") as f:
                f.seek(4 * ((cx & 31) + 32 * (cz & 31)))
                e = f.read(4)
                off = int.from_bytes(e[:3], "big")
                if off:
                    f.seek(off * 4096)
                    n = int.from_bytes(f.read(4), "big")
                    c = f.read(1)[0]
                    d = f.read(n - 1)
                    d = zlib.decompress(d) if c == 2 else gzip.decompress(d) if c == 1 else d
                    res = self.blocs(nbtlib.File.parse(io.BytesIO(d)))
        self.chunks[cx, cz] = res
        return res

    @staticmethod
    def blocs(t):
        """{y de section: tableau [y][z][x] de noms}"""
        out = {}
        for s in t["sections"]:
            if "block_states" not in s:
                continue
            b = s["block_states"]
            pal = [str(p["Name"]).replace("minecraft:", "") for p in b["palette"]]
            if len(pal) == 1:
                out[int(s["Y"])] = (pal, np.zeros((16, 16, 16), np.int32))
                continue
            bits = max(4, (len(pal) - 1).bit_length())
            par = 64 // bits
            data = np.asarray(b["data"], dtype=np.int64).view(np.uint64)
            i = np.arange(4096)
            v = (data[i // par] >> ((i % par) * bits).astype(np.uint64)) & np.uint64((1 << bits) - 1)
            out[int(s["Y"])] = (pal, v.astype(np.int32).reshape(16, 16, 16))
        return out

    def bloc(self, x, y, z):
        c = self.chunk(x >> 4, z >> 4)
        s = c and c.get(y >> 4)
        return s[0][s[1][y & 15, z & 15, x & 15]] if s else "air"


def releve(m, x0, z0, r, haut=160, bas=-10):
    n = 2 * r + 1
    h = np.full((n, n), -99)
    surf = np.full((n, n), "", object)
    troncs, feuilles = set(), set()
    for i in range(n):
        for j in range(n):
            x, z = x0 - r + i, z0 - r + j
            nom = ""
            for y in range(haut, bas, -1):
                b = m.bloc(x, y, z)
                if b in AIR:
                    continue
                if b.endswith("_leaves"):
                    feuilles.add((x, y, z))
                elif b.endswith("_log") or b.endswith("_wood"):
                    troncs.add((x, y, z))
                elif b in ("water", "lava"):
                    nom = nom or b
                elif sol(b):
                    h[i, j] = y
                    surf[i, j] = nom or b
                    break
                elif not nom and "slab" in b or "planks" in b or "stairs" in b or "bricks" in b:
                    nom = nom or "bati"
    return h, surf, troncs, feuilles


def main():
    a = [v for v in sys.argv[1:] if not v.startswith("--")]
    m = Monde(a[0])
    x0, z0, r = map(int, a[1:4])
    h, surf, troncs, feuilles = releve(m, x0, z0, r)
    n = 2 * r + 1
    print("sol de Y %d à Y %d" % (h.min(), h.max()))
    seules = [(x0 - r + i, h[i, j], z0 - r + j, surf[i, j]) for i in range(1, n - 1) for j in range(1, n - 1)
              if h[i, j] - max(h[i - 1, j], h[i + 1, j], h[i, j - 1], h[i, j + 1]) >= 2]
    print("colonnes seules :", len(seules), seules[:12])
    portes = set()
    file = collections.deque((t, 0) for t in troncs)
    vus = set(troncs)
    while file:
        (x, y, z), d = file.popleft()
        if d == 7:
            continue
        for v in ((x+1, y, z), (x-1, y, z), (x, y+1, z), (x, y-1, z), (x, y, z+1), (x, y, z-1)):
            if v in feuilles and v not in vus:
                vus.add(v); portes.add(v); file.append((v, d + 1))
    print("troncs : %d, feuilles : %d, feuilles sans tronc : %d %s" % (len(troncs), len(feuilles), len(feuilles - portes), sorted(feuilles - portes)[:5]))
    if "--grille" in sys.argv:
        pas = max(1, n // 40)
        print("       " + " ".join("%4d" % (x0 - r + i) for i in range(0, n, pas)))
        for j in range(0, n, pas):
            print("%6d " % (z0 - r + j) + " ".join("%3d%s" % (h[i, j], "~" if surf[i, j] in ("water", "lava") else " ") for i in range(0, n, pas)))
    if len(a) > 4:
        gx, gz = np.gradient(h.astype(float))
        ombre = np.clip(0.75 - 0.18 * gx - 0.18 * gz, 0.25, 1.25)
        img = np.zeros((n, n, 3))
        f = {(x, z) for x, _, z in feuilles}
        for i in range(n):
            for j in range(n):
                k = (h[i, j] - h.min()) / max(1, h.max() - h.min())
                c = np.array([90 + 130 * k, 150 + 40 * k, 80 + 60 * k])
                s = surf[i, j]
                if s in ("water", "lava"):
                    c = np.array([60, 110, 220])
                elif s == "bati":
                    c = np.array([170, 120, 110])
                elif (x0 - r + i, z0 - r + j) in f:
                    c = np.array([40, 90, 40])
                img[j, i] = np.clip(c * ombre[i, j], 0, 255)
        Image.fromarray(img.astype(np.uint8)).resize((n * 4, n * 4), 0).save(a[4])


if __name__ == "__main__":
    main()
