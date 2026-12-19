# [claude-build] Le coffre de la Tour des Souffles (Luca, 16/12 : « revoie l'esthetique des coffres, via blockbench modelise des coffres
# dans la DA de chaque donjon puis implemente le ») : modele Blockbench anime, ses textures, et plus aucun coffre de Minecraft dans la Tour.
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from test_souffles import BLOCS, F  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
MODELE = RACINE / "atelier/modeles/souffles/coffre_souffles.bbmodel"
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon"
JAVA = RACINE / "atelier/donjon/arene/src/main/java/fr/atelier/grappin"
COFFRE = "donjon:coffre_souffles"


class TestCoffreDeLaTour(unittest.TestCase):
    def test_plus_un_coffre_de_minecraft_dans_la_tour(self):
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "minecraft:chest"][:8])
        self.assertFalse([n for n, t in F.items() if "minecraft:chest" in t])
        poses = [p for p, b in BLOCS.items() if b[0] == COFFRE]
        self.assertGreaterEqual(len(poses), 7)
        for p in poses:
            etat = dict(BLOCS[p][1])
            self.assertEqual(etat.get("open"), "false", p)
            self.assertIn(etat.get("facing"), ("north", "south", "east", "west"), p)
            self.assertIn(etat.get("waterlogged"), ("true", "false"), p)
        apparus = [n for n, t in F.items() if f"setblock " in t and f" {COFFRE}[" in t]
        self.assertGreaterEqual(len(apparus), 4, apparus)

    def test_le_coffre_est_modele_dans_blockbench_et_s_ouvre(self):
        m = json.loads(MODELE.read_text(encoding="utf-8"))
        self.assertEqual(m["meta"]["model_format"], "modded_entity")
        os_ = {g["name"] for g in m["groups"]} if "groups" in m else set()

        def noms(o):
            for x in o:
                if isinstance(x, dict):
                    yield x["name"]
                    yield from noms(x.get("children", []))
        os_ |= set(noms(m["outliner"]))
        for nom in ("racine", "caisse", "couvercle", "fermoir"):
            self.assertIn(nom, os_)
        self.assertEqual({a["name"] for a in m["animations"]}, {"ouvrir", "fermer"})
        self.assertGreaterEqual(len(m["elements"]), 12)                       # pas une boite : colonnettes, ailes, fermoir, couvercle bombe
        self.assertTrue(m["textures"][0]["source"].startswith("data:image/png;base64,"))

    def test_ses_textures_existent(self):
        for f in ("textures/entity/coffre_souffles.png", "textures/block/souffles/coffre_souffles_objet.png", "textures/block/souffles/coffre_souffles.png"):
            self.assertTrue((ASSETS / f).is_file(), f)

    def test_les_classes_java_sont_celles_du_bbmodel(self):
        """Retouche dans Blockbench sans relancer bbmodel_vers_java.py : le jeu dessinerait l'ancien coffre."""
        with tempfile.TemporaryDirectory() as d:
            subprocess.run([sys.executable, str(RACINE / "atelier/scripts/bbmodel_vers_java.py"), str(MODELE), d, "--nom", "CoffreSouffles"],
                           check=True, capture_output=True)
            for k in ("Geometrie", "Animations", "Squelette"):
                genere = (Path(d) / f"CoffreSouffles{k}.java").read_text(encoding="utf-8")
                self.assertEqual(genere, (JAVA / f"CoffreSouffles{k}.java").read_text(encoding="utf-8"), k)


if __name__ == "__main__":
    unittest.main()
