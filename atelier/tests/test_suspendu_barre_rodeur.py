# [claude-build] Tests de atelier/scripts/suspendu_barre_rodeur.py : barre de vie du Rodeur des Racines (mini-boss du sous-sol 1).
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_barre_rodeur as br  # noqa: E402


class TestBarre(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.d / "suspendu_reset.mcfunction").write_text("kill @e[tag=suspendu_ss1m]\n", encoding="utf-8")
        tags = self.pack / "data/minecraft/tags/function"
        tags.mkdir(parents=True)
        (tags / "tick.json").write_text(json.dumps({"values": ["atelier:suspendu_tick"]}), encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        br.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_barre_suit_la_vie_du_rodeur(self):
        t = self.lire("suspendu_rodeur_barre")
        r = br.RODEUR
        self.assertIn(f"execute unless score #rbarre suspendu matches 1 if entity {r} run function atelier:suspendu_rodeur_barre_debut", t)
        self.assertIn(f"execute if score #rbarre suspendu matches 1 store result bossbar {br.BARRE} value run data get entity {r} Health", t)
        self.assertIn(f"execute if score #rbarre suspendu matches 1 unless entity {r} run function atelier:suspendu_rodeur_barre_fin", t)
        self.assertIn(f"positioned -30 -26 -30 run bossbar set {br.BARRE} players @a[distance=..{br.PORTEE}]", t)
        d = self.lire("suspendu_rodeur_barre_debut")
        self.assertIn(f"execute store result bossbar {br.BARRE} max run attribute {r} minecraft:generic.max_health get", d)
        self.assertIn("Rôdeur des Racines", d)
        self.assertIn(f"bossbar remove {br.BARRE}", self.lire("suspendu_rodeur_barre_fin"))

    def test_branche_au_tick_et_au_reset(self):
        tick = json.loads((self.pack / "data/minecraft/tags/function/tick.json").read_text(encoding="utf-8"))
        self.assertEqual(["atelier:suspendu_tick", "atelier:suspendu_rodeur_barre"], tick["values"])
        self.assertIn("function atelier:suspendu_rodeur_barre_fin", self.lire("suspendu_reset"))

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.pack.rglob("*") if f.is_file()}
        br.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.pack.rglob("*") if f.is_file()})


if __name__ == "__main__":
    unittest.main()
