# [claude-build] Tests de atelier/scripts/suspendu_cine_coffre_sans_texte.py : la cinematique du coffre apres le Rodeur n'affiche plus aucun texte.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cine_coffre_sans_texte as cst  # noqa: E402

CAM = "execute if score #t cine matches 1 run tp @e[type=minecraft:armor_stand,tag=cine_cam] -14.500 4.500 -1.500 14.036 28.622\n"
BOSS = (CAM
        + 'execute if score #t cine matches 2 run title @a[tag=cine] actionbar {"text":"…","color":"gray"}\n'
        + "execute if score #t cine matches 25 run function atelier:suspendu_ss1_boss_coffre\n"
        + "execute if score #t cine matches 25 run execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.activate master @s ~ ~ ~ 1 1.2\n"
        + 'execute if score #t cine matches 62 run title @a[tag=cine] actionbar {"text":"Le coffre du grappin est apparu sur l\'estrade","color":"gold"}\n')
COFFRE = ("setblock -19 -5 14 minecraft:air\n"
          'setblock -19 -5 14 minecraft:chest[facing=north]{Items:[{Slot:13b,id:"donjon:grappin",count:1}]}\n'
          "execute positioned -19 -5 14 run playsound minecraft:block.chest.open master @a[distance=..60] ~ ~ ~ 2 1\n"
          'execute positioned -19 -5 14 run title @a[distance=..60] title {"text":"Un coffre est apparu sur l\'estrade","color":"gold"}\n')
PORTE = 'execute if score #t cine matches 2 run title @a[tag=cine] actionbar {"text":"…","color":"gray"}\n'


class TestCoffreSansTexte(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.d / "suspendu_cine_boss.mcfunction").write_text(BOSS, encoding="utf-8")
        (self.d / "suspendu_ss1_boss_coffre.mcfunction").write_text(COFFRE, encoding="utf-8")
        (self.d / "suspendu_cine_portem1.mcfunction").write_text(PORTE, encoding="utf-8")
        (self.d / "suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cst.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_aucun_texte_dans_la_cinematique_ni_au_coffre(self):
        for nom in ("suspendu_cine_boss", "suspendu_ss1_boss_coffre"):
            t = self.lire(nom)
            for mot in ("title ", "tellraw", "actionbar", "say "):
                self.assertNotIn(mot, t, nom)

    def test_camera_coffre_et_sons_restent(self):
        boss = self.lire("suspendu_cine_boss")
        self.assertIn(CAM, boss)
        self.assertIn("matches 25 run function atelier:suspendu_ss1_boss_coffre", boss)
        self.assertIn("block.beacon.activate", boss)
        coffre = self.lire("suspendu_ss1_boss_coffre")
        self.assertIn('id:"donjon:grappin"', coffre)
        self.assertIn("block.chest.open", coffre)

    def test_autres_cinematiques_intactes(self):
        self.assertEqual(PORTE, self.lire("suspendu_cine_portem1"))

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        cst.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
