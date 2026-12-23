# Vue de dessus d'un coin du monde, pour choisir où poser un joueur dans un déroulé de la partie finale sans l'enterrer
# dans un mur (un /tp à l'aveugle dans la cité l'a fait suffoquer). Lecture seule.
#   python -I -X utf8 tools/partie_finale_carte.py <monde> <x> <y> <z> [rayon=8] [bloc=minecraft:...]
# Pour chaque colonne : « . » = pieds et tête libres avec un sol dessous (on peut s'y tenir), « # » = plein à hauteur
# des pieds, « ^ » = libre mais sans sol, « o » = la position demandée, « B » = le bloc cherché à cette hauteur.
import os, sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".claude", "oneshot", "pretest-complet", "outils"))
import anvil_io as A

LIBRES = ("air", "cave_air", "short_grass", "tall_grass", "fern", "torch", "wall_torch", "lantern", "snow", "carpet", "pressure_plate",
          "button", "sign", "banner", "flower", "dandelion", "poppy", "rail", "redstone_wire", "light", "portail")


def libre(nom):
    return any(k in nom for k in LIBRES)


class Monde:
    def __init__(self, world):
        self.world = world
        self.regions = {}
        self.chunks = {}

    def bloc(self, x, y, z):
        cx, cz = x >> 4, z >> 4
        if (cx, cz) not in self.chunks:
            rx, rz = cx >> 5, cz >> 5
            if (rx, rz) not in self.regions:
                p = os.path.join(self.world, "region", "r.%d.%d.mca" % (rx, rz))
                self.regions[(rx, rz)] = A.Region(p if os.path.exists(p) else None)
            ch = self.regions[(rx, rz)].get(cx, cz)
            secs = {}
            if ch is not None:
                for s in ch.get("sections", []):
                    b = A.section_blocks(s)
                    if b is not None:
                        secs[int(s["Y"])] = b
            self.chunks[(cx, cz)] = secs
        sec = self.chunks[(cx, cz)].get(y >> 4)
        if sec is None:
            return "minecraft:air"
        pal, idx = sec
        return A.block_name(pal[int(idx[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)])])


def main():
    world, x, y, z = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4])
    r = int(sys.argv[5]) if len(sys.argv) > 5 else 8
    cherche = sys.argv[6] if len(sys.argv) > 6 else None
    m = Monde(world)
    print("x %d..%d (gauche->droite), z %d..%d (haut->bas), pieds en y %d" % (x - r, x + r, z - r, z + r, y))
    for zz in range(z - r, z + r + 1):
        row = ""
        for xx in range(x - r, x + r + 1):
            pieds, tete, sol = m.bloc(xx, y, zz), m.bloc(xx, y + 1, zz), m.bloc(xx, y - 1, zz)
            if (xx, zz) == (x, z):
                c = "o"
            elif cherche and cherche in pieds:
                c = "B"
            elif libre(pieds) and libre(tete):
                c = "." if not libre(sol) else "^"
            else:
                c = "#"
            row += c
        print("%5d %s" % (zz, row))
    print("au point demandé : pieds %s, tête %s, sol %s" % (m.bloc(x, y, z), m.bloc(x, y + 1, z), m.bloc(x, y - 1, z)))


if __name__ == "__main__":
    main()
