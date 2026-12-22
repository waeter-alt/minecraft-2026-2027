# [claude-build] Tests de atelier/scripts/suspendu_coffres_racines.py : le coffre des racines remplace le coffre de Minecraft dans le donjon.
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_coffres_racines as cr  # noqa: E402

COFFRE_CLE = ('setblock 12 13 -36 minecraft:chest[facing=south]{Items:[{Slot:13b,id:"donjon:cle_verte",count:1}]}\n'
              'execute positioned 12 13 -36 run playsound minecraft:block.chest.open master @a[distance=..40] ~ ~ ~ 2 1\n')
TICK = ('execute if block 12 13 -36 minecraft:chest unless data block 12 13 -36 Items[{id:"donjon:cle_verte"}] run scoreboard players set #prise_jaune suspendu 1\n'
        '# un commentaire sur minecraft:chest\n')


class TestCoffresRacines(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.pack / "data/minecraft/tags/function").mkdir(parents=True)
        (self.pack / "data/minecraft/tags/function/tick.json").write_text('{"values": ["atelier:suspendu_tick"]}', encoding="utf-8")
        for nom, t in (("suspendu_mus_coffre", COFFRE_CLE), ("suspendu_tick", TICK), ("suspendu_reset", "say reset\n")):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cr.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_les_coffres_poses_sont_des_coffres_des_racines(self):
        t = self.lire("suspendu_mus_coffre")
        self.assertIn('setblock 12 13 -36 donjon:coffre_racines[facing=south]{Items:[{Slot:13b,id:"donjon:cle_verte",count:1}]}', t)
        self.assertIn("block.chest.open", t)                                         # le son du coffre reste

    def test_les_tests_de_bloc_suivent(self):
        t = self.lire("suspendu_tick")
        self.assertIn("execute if block 12 13 -36 donjon:coffre_racines unless data block 12 13 -36 Items", t)

    def test_les_coffres_du_monde_sont_convertis_avec_leur_butin(self):
        tick = json.loads((self.pack / "data/minecraft/tags/function/tick.json").read_text(encoding="utf-8"))["values"]
        self.assertIn("atelier:suspendu_coffres_racines", tick)
        conv = self.lire("suspendu_coffres_racines")
        self.assertEqual(len(cr.COFFRES_DU_MONDE), conv.count("execute if block "))
        self.assertIn("execute if block 139 -24 -75 minecraft:chest run function atelier:suspendu_coffre_racines_139_m24_m75", conv)
        un = self.lire("suspendu_coffre_racines_139_m24_m75")
        lignes = un.splitlines()
        copie = next(i for i, l in enumerate(lignes) if l.startswith("data modify storage atelier:coffre_racines c set from block 139 -24 -75"))
        pose = lignes.index("setblock 139 -24 -75 donjon:coffre_racines[facing=west]")
        self.assertLess(copie, pose)                                                  # on garde le contenu avant de changer le bloc
        self.assertIn("data modify block 139 -24 -75 LootTable set from storage atelier:coffre_racines c.LootTable", un)
        self.assertIn("data modify block 139 -24 -75 Items set from storage atelier:coffre_racines c.Items", un)

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        tick = (self.pack / "data/minecraft/tags/function/tick.json").read_bytes()
        cr.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})
        self.assertEqual(tick, (self.pack / "data/minecraft/tags/function/tick.json").read_bytes())


if __name__ == "__main__":
    unittest.main()
