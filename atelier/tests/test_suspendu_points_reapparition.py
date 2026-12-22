# [claude-build] Tests de atelier/scripts/suspendu_points_reapparition.py : en entrant dans une salle, le joueur y reapparaitra s'il meurt.
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_points_reapparition as pr  # noqa: E402


class TestPointsReapparition(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.d / "suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        tags = self.pack / "data/minecraft/tags/function"
        tags.mkdir(parents=True)
        (tags / "tick.json").write_text('{"values": ["atelier:suspendu_tick"]}\n', encoding="utf-8")
        (tags / "load.json").write_text('{"values": ["atelier:suspendu_charger"]}\n', encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        pr.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def tag(self, nom):
        return json.loads((self.pack / f"data/minecraft/tags/function/{nom}.json").read_text(encoding="utf-8"))["values"]

    def test_branche_au_tick_et_au_chargement(self):
        self.assertIn("atelier:suspendu_cp", self.tag("tick"))
        self.assertIn("atelier:suspendu_cp_charger", self.tag("load"))
        self.assertIn("scoreboard objectives add suspendu_cp dummy", self.lire("suspendu_cp_charger"))

    def test_une_ligne_par_salle_au_sol_hors_lave(self):
        j = self.lire("suspendu_cp_joueur")
        for n, salle in enumerate(pr.SALLES, start=1):
            ligne = next(l for l in j.splitlines() if f"run function atelier:suspendu_cp_{n}" in l)
            self.assertIn(f"unless score @s suspendu_cp matches {n}", ligne)          # seulement en entrant (pas a chaque pas dans la salle)
            self.assertIn("OnGround:1b", ligne)
            self.assertIn("unless block ~ ~-1 ~ minecraft:lava", ligne)
            self.assertIn(salle["zone"], ligne)

    def test_point_pose_sans_texte(self):
        for n, salle in enumerate(pr.SALLES, start=1):
            f = self.lire(f"suspendu_cp_{n}")
            self.assertIn(f"scoreboard players set @s suspendu_cp {n}", f)
            self.assertIn("spawnpoint @s", f)
            for mot in ("title ", "tellraw", "say "):
                self.assertNotIn(mot, f)
        self.assertIn("spawnpoint @s 0 30 -36 180", self.lire("suspendu_cp_1"))     # devant les trois portes, comme a l'arrivee
        self.assertIn("spawnpoint @s ~ ~ ~ ~", self.lire("suspendu_cp_2"))           # ailleurs : la ou le joueur a pose le pied en entrant

    def test_seulement_les_joueurs_du_donjon_hors_cinematique(self):
        self.assertIn("@a[gamemode=!spectator,tag=suspendu_ici]", self.lire("suspendu_cp"))

    def test_relancer_ne_change_rien(self):
        avant = {f: f.read_bytes() for f in self.pack.rglob("*") if f.is_file()}
        pr.main()
        self.assertEqual(avant, {f: f.read_bytes() for f in self.pack.rglob("*") if f.is_file()})


if __name__ == "__main__":
    unittest.main()
