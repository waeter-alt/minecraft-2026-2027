# [claude-build]
"""Le generateur donne a lui seul le Donjon Suspendu d'aujourd'hui : la base ET ses retouches. Ce que le portail et les mondes neufs
recoivent vient de la ; une base restee ancienne y laissait les vieilles portes et une porte verte sans cle."""
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ATELIER = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ATELIER / "scripts"))
import donjon_suspendu as dj  # noqa: E402

PORTE = re.compile(r"items entity @s weapon\.mainhand (.+?) run function atelier:(suspendu_ouvrir_p\d)")


class TestDonjonComplet(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dossier = tempfile.TemporaryDirectory(prefix="suspendu-")
        tmp = Path(cls.dossier.name)
        shutil.copytree(ATELIER / "scripts", tmp / "atelier/scripts", ignore=shutil.ignore_patterns("__pycache__"))      # il ecrit aussi exports/ : jamais dans le depot
        (tmp / "atelier/modeles").mkdir()
        shutil.copy(ATELIER / "modeles/level_superflat.dat", tmp / "atelier/modeles")
        (tmp / "saves").mkdir()
        subprocess.run([sys.executable, str(tmp / "atelier/scripts/donjon_suspendu.py"), "--saves", str(tmp / "saves")], check=True, capture_output=True)
        pack = next((tmp / "saves").glob("*/datapacks/atelier"))
        cls.f = {p.stem: p.read_text(encoding="utf-8") for p in (pack / "data/atelier/function").glob("*.mcfunction")}
        cls.structures = {p.stem for p in (pack / "data/atelier/structure").glob("*.nbt")}

    @classmethod
    def tearDownClass(cls):
        cls.dossier.cleanup()

    def test_toutes_les_retouches_sont_appliquees(self):
        """Une retouche est un script suspendu_*.py qui modifie un datapack deja ecrit (son argument) : oubliee dans la liste, elle ne partirait chez personne."""
        scripts = {p.stem.removeprefix("suspendu_") for p in (ATELIER / "scripts").glob("suspendu_*.py") if re.search(r"^def main\(", p.read_text(encoding="utf-8"), re.M)}
        self.assertEqual(scripts, set(dj.RETOUCHES))
        self.assertEqual(len(dj.RETOUCHES), len(set(dj.RETOUCHES)))
        self.assertIn("suspendu_salle_verte", self.structures)

    def test_chaque_porte_s_ouvre_avec_une_cle_qu_un_coffre_donne(self):
        portes = {}
        for texte in self.f.values():
            for cle, ouvrir in PORTE.findall(texte):
                portes[ouvrir] = cle
        self.assertEqual({"suspendu_ouvrir_p1": "donjon:cle_bleue", "suspendu_ouvrir_p2": "donjon:cle_jaune", "suspendu_ouvrir_p3": "donjon:cle_rouge", "suspendu_ouvrir_p4": "donjon:cle_verte"}, portes)
        for ouvrir, cle in portes.items():
            donnee = [nom for nom, texte in self.f.items() if re.search(r'^setblock .*Items:\[\{Slot:13b,id:"' + re.escape(cle) + '"', texte, re.M)]
            self.assertEqual(1, len(donnee), f"{cle} : donnee par {donnee}")                                     # un seul coffre par cle
            self.assertIn(f"clear @s {cle} 1", self.f[ouvrir])                                                    # la porte prend la cle qu'elle demande

    def test_plus_rien_de_l_ancien_donjon(self):
        for nom, texte in self.f.items():
            for ancien in ("tripwire_hook", "minecraft:lever[", "_dalle]", "grappin:"):
                self.assertNotIn(ancien, texte, nom)


if __name__ == "__main__":
    unittest.main()
