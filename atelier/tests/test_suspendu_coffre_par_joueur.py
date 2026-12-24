# [claude-build] Tests de atelier/scripts/suspendu_coffre_par_joueur.py : le coffre du grappin donne un grappin a chaque joueur, une fois par partie.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_coffre_par_joueur as scj  # noqa: E402

COFFRE = ("# [claude-build] Le coffre du grappin apparait sur l'estrade.\n"
          "setblock -19 -5 14 minecraft:air\n"
          'setblock -19 -5 14 donjon:coffre_racines[facing=north]{Items:[{Slot:13b,id:"donjon:grappin",count:1}]}\n'
          "execute positioned -19 -5 14 run playsound minecraft:block.chest.open master @a[distance=..60] ~ ~ ~ 2 1\n")
CLE = 'setblock 12 13 -36 donjon:coffre_racines[facing=west]{Items:[{Slot:13b,id:"donjon:cle_verte",count:1}]}\n'
FIN = "execute if score #s4 suspendu matches 1 unless entity @e[tag=suspendu_ss1m] run function atelier:suspendu_ss1_boss_fin\n"
TICK = "execute if score #t cine matches 1.. run function atelier:suspendu_cine_cadre\n" + FIN + "scoreboard players set #prise_jaune suspendu 0\n"
RESET = "setblock -19 -5 14 minecraft:air\nscoreboard objectives add butin dummy\nscoreboard players add suspendu butin 1\n"


class TestCoffreParJoueur(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_ss1_boss_coffre", COFFRE), ("suspendu_mus_coffre", CLE), ("suspendu_tick", TICK), ("suspendu_reset", RESET)):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_le_coffre_du_grappin_porte_la_marque(self):
        scj.main()
        self.assertIn('setblock -19 -5 14 donjon:coffre_racines[facing=north]{NeoForgeData:{par_joueur:"suspendu"},Items:[{Slot:13b,id:"donjon:grappin",count:1}]}\n',
                      self.lire("suspendu_ss1_boss_coffre"))
        self.assertEqual(COFFRE.count("\n"), self.lire("suspendu_ss1_boss_coffre").count("\n"))

    def test_les_cles_restent_communes(self):
        scj.main()
        self.assertEqual(CLE, self.lire("suspendu_mus_coffre"))

    def test_un_coffre_laisse_par_la_partie_precedente_s_en_va(self):
        """La remise a zero lancee de loin ne l'atteint pas : il resterait plein, et donnerait le grappin sans vaincre le Rodeur."""
        scj.main()
        lignes = [l for l in self.lire("suspendu_tick").splitlines() if l.endswith("run setblock -19 -5 14 minecraft:air")]
        self.assertEqual(["execute unless score #s4 suspendu matches 2 if loaded -19 -5 14 if block -19 -5 14 donjon:coffre_racines run setblock -19 -5 14 minecraft:air"], lignes)
        self.assertEqual(TICK.splitlines(), [l for l in self.lire("suspendu_tick").splitlines() if l in TICK.splitlines()])      # le reste du tick ne bouge pas

    def test_un_coffre_deja_pose_recoit_la_marque(self):
        """Dans un monde deja joue, le coffre a pu apparaitre avant la retouche : sans la marque, il ne donnerait qu'un seul grappin."""
        scj.main()
        lignes = [l for l in self.lire("suspendu_tick").splitlines() if "data merge block" in l]
        self.assertEqual(['execute if score #s4 suspendu matches 2 if loaded -19 -5 14 if block -19 -5 14 donjon:coffre_racines '
                          'if data block -19 -5 14 Items[{id:"donjon:grappin"}] unless data block -19 -5 14 NeoForgeData.par_joueur '
                          'run data merge block -19 -5 14 {NeoForgeData:{par_joueur:"suspendu"}}'], lignes)

    def test_sans_les_tours_du_butin_le_script_refuse(self):
        """Le tour compte par la remise a zero rend le coffre a tous : sans lui, un joueur servi ne le serait plus jamais."""
        (self.d / "suspendu_reset.mcfunction").write_text("setblock -19 -5 14 minecraft:air\n", encoding="utf-8")
        with self.assertRaises(AssertionError):
            scj.main()
        self.assertEqual(COFFRE, self.lire("suspendu_ss1_boss_coffre"))

    def test_relancer_ne_change_rien(self):
        scj.main()
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        scj.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
