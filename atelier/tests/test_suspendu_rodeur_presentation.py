# [claude-build] Tests de atelier/scripts/suspendu_rodeur_presentation.py : le Rodeur des Racines est presente comme un boss de Zelda (gros plan + carte de nom).
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_rodeur_presentation as rp  # noqa: E402

DEBUT = """# [claude-build] Un joueur s'approche du mini-boss.
scoreboard players set #s4 suspendu 1
summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"],PersistenceRequired:1b,CustomName:'{"text":"Rôdeur des Racines","color":"red"}',CustomNameVisible:1b}
execute positioned -30 -26 -30 run title @a[distance=..60] times 10 50 20
execute positioned -30 -26 -30 run title @a[distance=..60] subtitle {"text":"Le coffre du grappin apparaîtra sur l'estrade","color":"gray"}
execute positioned -30 -26 -30 run title @a[distance=..60] title {"text":"Vainquez le Rôdeur des Racines","color":"red"}
execute positioned -30 -26 -30 run playsound minecraft:entity.ravager.roar master @a[distance=..60] ~ ~ ~ 2 1.4
"""
CADRE = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"


class TestPresentationRodeur(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_ss1_boss_debut", DEBUT), ("suspendu_cine_cadre", CADRE), ("suspendu_reset", "say reset\n")):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        rp.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_attend_la_fin_d_une_autre_scene(self):
        lignes = [l for l in self.lire("suspendu_ss1_boss_debut").splitlines() if not l.startswith("#")]
        self.assertEqual("execute unless score #t cine matches 0 run return 0", lignes[0])     # #s4 reste a 0 : on reessaie au tick suivant

    def test_le_rodeur_apparait_puis_la_scene(self):
        d = self.lire("suspendu_ss1_boss_debut")
        self.assertIn("scoreboard players set #s4 suspendu 1", d)
        self.assertIn('summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"]', d)
        self.assertLess(d.index("summon donjon:rodeur"), d.index("function atelier:suspendu_cine_debut_rodeur"))
        for mot in ("title ", "tellraw"):
            self.assertNotIn(mot, d)                                                        # l'ancien « Vainquez le Rodeur » et l'indice du coffre s'en vont

    def test_carte_de_nom(self):
        scene = self.lire("suspendu_cine_rodeur")
        self.assertIn(f'title @a[tag=cine] subtitle {{"text":"{rp.SURNOM}"', scene)
        self.assertIn(f'title @a[tag=cine] title {{"text":"{rp.NOM}","color":"red","bold":true}}', scene)
        self.assertIn(f"matches {rp.CARTE} run title @a[tag=cine] times", scene)
        self.assertLess(scene.index(" subtitle "), scene.index(f'title {{"text":"{rp.NOM}"'))            # le sous-titre avant le titre : le titre l'affiche
        self.assertTrue(rp.NOM.isupper())

    def test_branchee_au_cadre(self):
        self.assertIn(f"execute if score #id cine matches {rp.ID} run function atelier:suspendu_cine_rodeur", self.lire("suspendu_cine_cadre"))
        self.assertIn(f"scoreboard players set #id cine {rp.ID}", self.lire("suspendu_cine_debut_rodeur"))

    def test_gros_plan(self):
        x, y, z, yaw, pitch = rp.IMAGES[-1]
        self.assertLess(((x + 29.5) ** 2 + (z + 29.5) ** 2) ** 0.5, 6)

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        rp.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
