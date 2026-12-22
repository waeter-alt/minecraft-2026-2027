# [claude-build] Donjon Suspendu, sous-sol 2 : les cinematiques ou un pilier monte de la fosse (leviers 1 et 3, et les trois piliers de la cle du levier 5)
# montraient le pilier de trop bas : on ne voyait pas toute sa construction (demande de Luca, 2026-12-12). La camera se met maintenant au ras du plafond,
# a 15 blocs du pilier, et plonge assez pour cadrer le pilier entier, du fond de la fosse (y -61) a son ancrage (y -18) ; elle glisse de cote sans tourner
# (une rotation lente se voit par a-coups, voir suspendu_cine.travelling). Pour la cle, elle longe la rangee de piliers et arrive au centre de chacun pendant
# qu'il monte, puis remonte vers la chaine du dernier ancrage et finit sur le coffre ; plus aucun texte pendant cette scene ni a l'apparition du coffre.
# Les emplacements ont ete choisis dans le monde de Luca (camera toujours dans l'air, vue sur le pilier degagee) : ils ne valent que pour ce donjon.
# Seules les images de la camera changent ; les evenements (pilier, ancrage, sons) restent. Relancer ne change rien.
#   python atelier/scripts/suspendu_cine_piliers.py "<monde>/datapacks/atelier"
import math
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

HAUT, BAS = -18.5, -58.0                 # le haut (sous l'ancrage) et le pied du pilier, vus en entier
Y_CAMERA = -9.0                          # sous la voute
RECUL = 15.0                             # distance a l'horizontale entre la camera et le pilier
Y_VISE = -38.0                           # le regard passe au milieu du pilier
GLISSE = 3.0                             # la camera glisse de 3 blocs de chaque cote pendant la scene
LEVIERS = {1: (90.5, -27.5, 135.0), 3: (112.5, 14.5, 190.0)}       # centre du pilier (x, z) et direction de la camera depuis le pilier (degres, 0 = sud, 90 = est)

TP = re.compile(r"^execute if score #t cine matches (\d+) run tp @e\[type=minecraft:armor_stand,tag=cine_cam\] .*$")
SUMMON = re.compile(r"^summon minecraft:armor_stand .*$", re.M)
TEXTE = re.compile(r"\b(title|tellraw|say)\b")


def scene_levier(k):
    cx, cz, direction = LEVIERS[k]
    a = math.radians(direction)
    ox, oz = math.sin(a) * RECUL, math.cos(a) * RECUL          # du pilier vers la camera
    lx, lz = math.cos(a), -math.sin(a)                         # de cote
    cam, vise = [], []
    for t, s in ((1, -GLISSE), (cine.DUREE, GLISSE)):
        px, pz = cx + lx * s, cz + lz * s
        cam.append((t, (px + ox, Y_CAMERA, pz + oz)))
        vise.append((t, (px, Y_VISE, pz)))
    return cine.images(cam, vise)


PILIERS_CLE = ((1, (75.5, 93.5)), (18, (75.5, 93.5)), (46, (97.5, 91.5)), (74, (119.5, 89.5)))   # ticks ou chaque pilier est au milieu de sa montee
ECART_CLE = (-4.0, Y_CAMERA - Y_VISE, 14.5)                     # la camera regarde un peu vers l'est en plus du nord : son yaw reste loin de +-180
ANCRE_CLE = (141.5, -15.0, 86.5)                                # l'ancrage qui pend a la chaine
COFFRE_CLE = (153.5, -16.5, 100.5)
DUREE_CLE = 210


def scene_cle():
    vitesse = 22.0 / 28.0                                       # les piliers sont a 22 blocs l'un de l'autre et montent a 28 ticks d'intervalle
    cam, vise = [], []
    for t, (px, pz) in PILIERS_CLE:
        x = 75.5 + (t - 17.5) * vitesse if t == 1 else px
        cible = (x, Y_VISE, pz)
        vise.append((t, cible))
        cam.append((t, tuple(cible[i] + ECART_CLE[i] for i in range(3))))
    ax, ay, az = ANCRE_CLE
    vise += [(100, ANCRE_CLE), (118, ANCRE_CLE)]
    cam += [(100, (ax - 4.0, Y_CAMERA, az + 14.5)), (118, (ax - 2.5, Y_CAMERA, az + 16.0))]
    cx, cy, cz = COFFRE_CLE
    vise += [(150, COFFRE_CLE), (DUREE_CLE, COFFRE_CLE)]
    cam += [(150, (cx - 4.0, cy + 8.0, cz + 12.0)), (DUREE_CLE, (cx - 3.0, cy + 7.0, cz + 10.0))]
    return cine.images(cam, vise, DUREE_CLE)


def ligne_tp(t, image):
    x, y, z, yaw, pitch = image
    return f"execute if score #t cine matches {t} run tp {cine.CAMERA} {cine._f(x)} {cine._f(y)} {cine._f(z)} {cine._f(yaw)} {cine._f(pitch)}"


def recadrer(dossier, nom, images, sans_texte=False):
    f = dossier / f"suspendu_cine_{nom}.mcfunction"
    lignes = []
    for l in f.read_text(encoding="utf-8").splitlines():
        m = TP.match(l)
        if m:
            lignes.append(ligne_tp(int(m.group(1)), images[int(m.group(1)) - 1]))
        elif not (sans_texte and not l.startswith("#") and TEXTE.search(l)):
            lignes.append(l)
    f.write_text("\n".join(lignes) + "\n", encoding="utf-8")
    d = dossier / f"suspendu_cine_debut_{nom}.mcfunction"
    t = d.read_text(encoding="utf-8")
    assert SUMMON.search(t), f"pas de camera dans suspendu_cine_debut_{nom}"
    d.write_text(SUMMON.sub(lambda _: cine.invocation(cine.PORTE_ARMURE, *images[0]), t, count=1), encoding="utf-8")


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for k in LEVIERS:
        recadrer(dossier, f"levier{k}", scene_levier(k))
    recadrer(dossier, "cle", scene_cle(), sans_texte=True)
    coffre = dossier / "suspendu_ss2_cle_coffre.mcfunction"
    lignes = coffre.read_text(encoding="utf-8").splitlines(keepends=True)
    coffre.write_text("".join(l for l in lignes if l.startswith("#") or not TEXTE.search(l)), encoding="utf-8")
    print("cinematiques des piliers recadrees ; plus de texte pendant celle de la cle")


if __name__ == "__main__":
    main()
