# [claude-build]
"""
Le modele du Roc des Souffles (atelier/modeles/roc/roc.bbmodel) et sa texture : ses os, ses animations, sa taille et l'allure A
(« trois pennes ») choisie par Luca le 5/12.
  test-local/venv/Scripts/python.exe -m unittest test_roc_modele    (depuis atelier/tests)
"""
import base64
import io
import json
import sys
import unittest
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE / "atelier/scripts"))
import apercu_bbmodel as apercu  # noqa: E402

MODELE = RACINE / "atelier/modeles/roc/roc.bbmodel"
TEXTURE = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/roc.png"

OS = ["corps", "cou", "tete", "bec", "crete", "aile_g_bras", "aile_g_avant", "aile_g_main",
      "aile_d_bras", "aile_d_avant", "aile_d_main", "queue", "patte_g", "patte_d"]
YEUX = ["lueur_oeil_g", "lueur_oeil_d"]          # des cubes : bbmodel_vers_java.py range dans LUEURS les cubes nommes lueur_*
# nom -> (mode de lecture attendu, duree attendue ou None)
ANIMATIONS = {"vol": ("loop", 1.2), "plane": ("loop", None), "pique": ("hold", None),
              "rafale": (None, 1.3), "perche": ("loop", None), "battement": (None, 0.6)}
ALLURE_A = {"ardoise": "#5b6b80", "azur": "#5ab4ea", "cuivre": "#d9813e", "orage": "#8f5bc9", "or": "#e8b93a", "cyan": "#7ff3ff"}


def groupes(modele):
    resultat = {}

    def visiter(g):
        resultat[g["name"]] = g
        for c in g["children"]:
            if isinstance(c, dict):
                visiter(c)
    for g in modele["outliner"]:
        visiter(g)
    return resultat


class TestRocModele(unittest.TestCase):
    def charger(self):
        self.assertTrue(MODELE.exists(), f"{MODELE} introuvable : lancer atelier/scripts/roc_vers_bbmodel.py")
        return json.loads(MODELE.read_text(encoding="utf-8"))

    def test_les_os_et_les_animations(self):
        modele = self.charger()
        g = groupes(modele)
        for nom in OS:
            self.assertIn(nom, g, f"os {nom}")
            self.assertEqual([0, 0, 0], [round(v, 9) for v in g[nom].get("rotation", [0, 0, 0])],
                             f"os {nom} : pas de rotation de repos (bbmodel_vers_java.py ne la gere pas)")
        elements = {e["uuid"]: e for e in modele["elements"]}

        def cubes(os):
            return [elements[c]["name"] for c in g[os]["children"] if not isinstance(c, dict)]
        for oeil in YEUX:
            self.assertIn(oeil, cubes("tete"), f"oeil {oeil} : un cube de la tete")
        for main in ("aile_g_main", "aile_d_main"):
            self.assertEqual(6, cubes(main).count("remige"), f"six grandes plumes au bout de {main}")
        self.assertEqual(3, len(cubes("crete")), "trois plumes de crete")
        anims = {a["name"]: a for a in modele["animations"]}
        for nom, (mode, duree) in ANIMATIONS.items():
            self.assertIn(nom, anims, f"animation {nom}")
            if mode:
                self.assertEqual(mode, anims[nom]["loop"], f"animation {nom}")
            if duree:
                self.assertAlmostEqual(duree, anims[nom]["length"], places=6, msg=f"animation {nom}")

    def test_envergure_et_longueur(self):
        modele = self.charger()
        trans = apercu.transformations(modele, "plane", 0.0)
        xs, zs = [], []
        for e in modele["elements"]:
            de, a, o = e["from"], e["to"], e.get("origin", [0, 0, 0])
            rc = apercu.rot_mat(*e.get("rotation", [0, 0, 0]))
            for i in (0, 1):
                for j in (0, 1):
                    for k in (0, 1):
                        p = [(de, a)[i][0], (de, a)[j][1], (de, a)[k][2]]
                        p = apercu.app(rc, [p[n] - o[n] for n in range(3)])
                        p = trans[e["uuid"]]([p[n] + o[n] for n in range(3)])
                        xs.append(p[0])
                        zs.append(p[2])
        self.assertAlmostEqual(144, max(xs) - min(xs), delta=4, msg="envergure (1 unite = 1/8 de bloc : 18 blocs)")
        self.assertAlmostEqual(80, max(zs) - min(zs), delta=4, msg="longueur du bec a la queue (10 blocs)")

    def test_les_couleurs_de_l_allure_A(self):
        self.charger()
        self.assertTrue(TEXTURE.exists(), f"{TEXTURE} introuvable")
        img = Image.open(TEXTURE).convert("RGBA")
        self.assertEqual((256, 256), img.size)
        pixels = [p for p in img.get_flattened_data() if p[3] > 0]
        for nom, hexa in ALLURE_A.items():
            c = tuple(int(hexa[i:i + 2], 16) for i in (1, 3, 5))
            n = sum(1 for p in pixels if all(abs(p[i] - c[i]) <= 24 for i in range(3)))
            self.assertGreaterEqual(n, 40, f"{nom} {hexa} : {n} pixels")


if __name__ == "__main__":
    unittest.main()
