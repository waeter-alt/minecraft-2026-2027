# [claude-build]
"""
Les roues a aubes se lancent d'un clic droit, que le mod lit lui-meme (donjon 4.16.2) : le datapack n'a plus de zone cliquable.
  test-local/venv/Scripts/python.exe -m unittest test_souffles_roues    (depuis atelier/tests)
"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import donjon_souffles as ds  # noqa: E402

PARTS, INFOS = ds.construire()
F = ds.fonctions(PARTS, INFOS)


class TestPlusDeZoneCliquable(unittest.TestCase):
    def test_le_datapack_ne_pose_ni_ne_lit_aucune_zone_cliquable(self):
        self.assertEqual([n for n in F if n.startswith("souffles_roue_clic")], [])
        self.assertEqual([n for n, t in F.items() if "summon minecraft:interaction" in t or "data remove entity @s attack" in t], [])

    def test_les_anciennes_zones_sont_retirees_a_la_repose(self):
        self.assertIn("kill @e[type=minecraft:interaction,tag=souffles_roue_clic]", F["souffles_pose_fin"].splitlines())


if __name__ == "__main__":
    unittest.main()
