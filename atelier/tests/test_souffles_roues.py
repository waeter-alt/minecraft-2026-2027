# [claude-build]
"""
Les roues a aubes se lancent aussi d'un clic gauche (demande de Luca, 4/12). En aventure, le jeu n'envoie rien au serveur pour un clic sur un
bloc : chaque roue porte donc une zone cliquable (minecraft:interaction), que le datapack lit.
  test-local/venv/Scripts/python.exe -m unittest test_souffles_roues    (depuis atelier/tests)
"""
import re
import sys
import unittest
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
import donjon_souffles as ds  # noqa: E402

PARTS, INFOS = ds.construire()
BLOCS = ds.tout(PARTS)
F = ds.fonctions(PARTS, INFOS)
ROUES = sorted(p for p, b in BLOCS.items() if b[0] == "donjon:roue_aubes")
CALCUL = RACINE / "donjon/arene/src/main/java/fr/atelier/grappin/RoueCalcul.java"
DUREE = int(re.search(r"DUREE = (\d+);", CALCUL.read_text(encoding="utf-8")).group(1))       # la meme duree qu'un coup de tourbillon
RETRAIT = "kill @e[type=minecraft:interaction,tag=souffles_roue_clic]"


def lignes(nom):
    return [l for l in F[nom].splitlines() if l and not l.startswith("#")]


def monde(p):
    return tuple(p[i] + ds.ORIGINE[i] for i in range(3))


def zone_de(p):
    """La ligne qui pose la zone cliquable de la roue en p (case du gabarit)."""
    x, y, z = monde(p)
    return next(l for l in lignes("souffles_pose_fin") if l.startswith(f"summon minecraft:interaction {x + 0.5} {y} {z + 0.5} "))


class TestLeClicSurLesRoues(unittest.TestCase):
    def test_chaque_roue_de_la_tour_a_une_zone_cliquable_qui_la_recouvre(self):
        self.assertEqual(len(ROUES), 5)                                    # deux aux soufflets, la Roue Maitresse, deux a la Couronne
        corps = lignes("souffles_pose_fin")
        poses = [l for l in corps if l.startswith("summon minecraft:interaction ")]
        self.assertEqual(len(poses), len(ROUES))
        retire_emprise = next(i for i, l in enumerate(corps) if l.startswith("forceload remove"))
        for p in ROUES:
            ligne = zone_de(p)
            self.assertLess(corps.index(RETRAIT), corps.index(ligne))      # une repose ne les double pas
            self.assertLess(corps.index(ligne), retire_emprise)            # posee pendant que l'emprise est chargee
            largeur, hauteur = (float(re.search(rf"{cote}:([\d.]+)f", ligne).group(1)) for cote in ("width", "height"))
            self.assertGreaterEqual(largeur, 1.7)                          # le modele deborde du bloc : 1,7 de large, 2 de haut
            self.assertGreaterEqual(hauteur, 2.0)

    def test_un_clic_lance_la_roue_cliquee_sauf_si_elle_est_verrouillee(self):
        for p in ROUES:
            x, y, z = monde(p)
            numero = re.search(r"souffles_roue_clic_(\d+)", zone_de(p)).group(1)
            nom = f"souffles_roue_clic_{numero}"
            self.assertIn(f"execute as @e[type=minecraft:interaction,tag={nom}] if data entity @s attack run function atelier:{nom}",
                          lignes("souffles_tick"))
            corps = lignes(nom)
            facing = dict(BLOCS[p][1])["facing"]
            garde = f"execute if block {x} {y} {z} donjon:roue_aubes[fixee=false] run "
            self.assertIn(f"{garde}setblock {x} {y} {z} donjon:roue_aubes[facing={facing},lancee=true,fixee=false,phase=0,elan={DUREE},"
                          "waterlogged=true]", corps)
            self.assertEqual(corps[-1], "data remove entity @s attack")    # un clic, un coup
            self.assertTrue(all(l.startswith(garde) for l in corps[:-1]), corps)     # une roue deja verrouillee ne bouge pas

    def test_la_zone_ne_vole_le_clic_d_aucun_mecanisme_voisin(self):
        for x, y, z in ROUES:
            voisins = {BLOCS.get((x + dx, y + dy, z + dz), ("minecraft:air",))[0] for dx in (-1, 0, 1) for dy in (0, 1, 2) for dz in (-1, 0, 1)}
            self.assertFalse([n for n in voisins if any(m in n for m in ("levier", "lever", "bouton", "button", "chest", "door"))], (x, y, z))


if __name__ == "__main__":
    unittest.main()
