# [claude-build] Tests de atelier/scripts/suspendu_salle_musicale.py : cinematique sans texte du coffre de la cle, monstres qui apparaissent avec une animation.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_salle_musicale as sm  # noqa: E402

MUS_FIN = """# [claude-build] La melodie est rejouee en entier.
scoreboard players set #mok suspendu 1
setblock 3 16 -37 minecraft:sea_lantern
execute positioned 3 14 -40 run playsound minecraft:block.note_block.chime master @a[distance=..40] ~ ~ ~ 2 1.5
setblock 12 13 -36 minecraft:air
setblock 12 13 -36 minecraft:chest[facing=south]{Items:[{Slot:13b,id:"donjon:cle_verte",count:1}]}
execute positioned 12 13 -36 run particle minecraft:happy_villager ~ ~0.5 ~ 0.4 0.4 0.4 0.1 30
execute positioned 12 13 -36 run title @a[distance=..40] title {"text":"Un coffre est apparu au fond de la salle","color":"gold"}
"""
DEBUT = """# [claude-build] Un joueur entre dans la salle de l'enigme musicale.
scoreboard players set #s3 suspendu 1
summon donjon:sentinelle_racines 20 13 -40 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
summon donjon:archer_ecorce 29 13 -30 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
# [claude-build] renforts
summon donjon:sentinelle_racines 20 13 -40 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
summon donjon:archer_ecorce 29 13 -30 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
"""
TICK = ("execute if score #t cine matches 1.. run function atelier:suspendu_cine_cadre\n"
        "execute if score #s3 suspendu matches 0 positioned 15 13 -35 if entity @a[gamemode=!spectator,distance=..14] run function atelier:suspendu_ss1_musicale_debut\n")
CADRE = ("execute if score #id cine matches 10 run function atelier:suspendu_cine_coffre\n"
         "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
         "execute if score #t cine matches 112.. run function atelier:suspendu_cine_fin\n")
RESET = "scoreboard players set #s3 suspendu 0\nkill @e[tag=suspendu_ss1b]\n"
TEXTES = ("title ", "tellraw", "actionbar", "say ")


class TestSalleMusicale(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_mus_fin", MUS_FIN), ("suspendu_ss1_musicale_debut", DEBUT), ("suspendu_tick", TICK),
                       ("suspendu_cine_cadre", CADRE), ("suspendu_reset", RESET)):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        sm.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_fin_de_l_enigme_lance_la_cinematique(self):
        fin = self.lire("suspendu_mus_fin")
        self.assertIn("setblock 3 16 -37 minecraft:sea_lantern", fin)                # les lampes s'allument toujours tout de suite
        self.assertIn("block.note_block.chime", fin)
        self.assertNotIn("12 13 -36", fin)                                          # le coffre vient pendant la cinematique
        self.assertIn("execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_musique", fin)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:suspendu_mus_coffre", fin)
        for mot in TEXTES:
            self.assertNotIn(mot, fin)

    def test_coffre_de_la_cle_sans_texte(self):
        coffre = self.lire("suspendu_mus_coffre")
        self.assertIn('setblock 12 13 -36 minecraft:chest[facing=south]{Items:[{Slot:13b,id:"donjon:cle_verte"', coffre)
        self.assertLess(coffre.index("minecraft:air"), coffre.index("minecraft:chest"))
        for mot in TEXTES:
            self.assertNotIn(mot, coffre)

    def test_cinematique_sans_texte_et_branchee(self):
        scene = self.lire("suspendu_cine_musique")
        self.assertIn(f"matches {sm.APPARITION} run function atelier:suspendu_mus_coffre", scene)
        for mot in TEXTES:
            self.assertNotIn(mot, scene)
        debut = self.lire("suspendu_cine_debut_musique")
        self.assertIn(f"scoreboard players set #id cine {sm.ID}", debut)
        self.assertIn("function atelier:suspendu_cine_joueur", debut)
        cadre = self.lire("suspendu_cine_cadre")
        self.assertIn(f"execute if score #id cine matches {sm.ID} run function atelier:suspendu_cine_musique", cadre)
        self.assertNotIn(sm.ID, (10, 21, 22, 23, 24, 40, 41, 60, 61, 62, 63, 64))

    def test_camera_regarde_le_coffre(self):
        x, y, z, yaw, pitch = sm.IMAGES[-1]
        self.assertLess(((x - 12.5) ** 2 + (y - 13.5) ** 2 + (z + 35.5) ** 2) ** 0.5, 6)
        self.assertGreater(pitch, 0)                                                # on regarde vers le bas, vers le coffre

    def test_monstres_apparaissent_avec_une_animation(self):
        debut = self.lire("suspendu_ss1_musicale_debut")
        self.assertNotIn("summon", debut)
        self.assertIn("scoreboard players set #s3 suspendu 1", debut)
        self.assertIn("scoreboard players set #s3a suspendu 1", debut)
        app = self.lire("suspendu_ss1_musicale_apparition")
        self.assertEqual(4, app.count("summon donjon:"))
        self.assertTrue(all(f"matches {sm.APPARITION_FIN} run summon" in l for l in app.splitlines() if "summon donjon:" in l))
        self.assertIn("particle", app)
        self.assertIn("execute if score #s3a suspendu matches 1.. run function atelier:suspendu_ss1_musicale_apparition", self.lire("suspendu_tick"))
        self.assertIn("scoreboard players set #s3a suspendu 0", self.lire("suspendu_reset"))

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        sm.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
