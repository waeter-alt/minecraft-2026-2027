# [claude-build] Tests de atelier/scripts/suspendu_cloche_message.py : un message dit ce que fait la cloche quand on la regarde.
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cloche_message as cm  # noqa: E402
from suspendu_retours import CLOCHES  # noqa: E402


class TestMessage(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.d / "suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        tags = self.pack / "data/minecraft/tags/function"
        tags.mkdir(parents=True)
        (tags / "tick.json").write_text(json.dumps({"values": ["atelier:suspendu_tick"]}), encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cm.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_seulement_les_joueurs_pres_d_une_cloche(self):
        t = self.lire("suspendu_cloche_regard")
        for x, y, z, *_ in CLOCHES.values():
            self.assertIn(f"execute positioned {x} {y} {z} as @a[distance=..{cm.PRES},gamemode=!spectator] at @s run function atelier:suspendu_cloche_regard_joueur", t)

    def test_le_regard_avance_jusqu_a_5_blocs(self):
        j = self.lire("suspendu_cloche_regard_joueur")
        self.assertIn("scoreboard players set #pas suspendu 0", j)
        self.assertIn("anchored eyes positioned ^ ^ ^ run function atelier:suspendu_cloche_vise", j)
        v = self.lire("suspendu_cloche_vise")
        self.assertIn("execute if block ~ ~ ~ donjon:cloche_racine run title @s actionbar", v)
        self.assertIn(cm.MESSAGE, v)
        self.assertIn("execute if block ~ ~ ~ donjon:cloche_racine run return 1", v)
        self.assertIn(f"execute if score #pas suspendu matches ..{cm.PAS_MAX} positioned ^ ^ ^{cm.PAS} run return run function atelier:suspendu_cloche_vise", v)
        self.assertAlmostEqual(5.0, cm.PAS * cm.PAS_MAX)

    def test_branche_au_tick_une_fois(self):
        cm.main()
        tick = json.loads((self.pack / "data/minecraft/tags/function/tick.json").read_text(encoding="utf-8"))
        self.assertEqual(["atelier:suspendu_tick", "atelier:suspendu_cloche_regard"], tick["values"])


if __name__ == "__main__":
    unittest.main()
