import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_butin as sb  # noqa: E402


class SuspenduButinTest(unittest.TestCase):
    def setUp(self):
        self.dossier = Path(tempfile.mkdtemp())
        self.pack = self.dossier / "atelier"
        (self.pack / "data/atelier/function").mkdir(parents=True)
        (self.pack / "data/minecraft/tags/function").mkdir(parents=True)
        (self.pack / "data/atelier/function/suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        for tag in ("tick", "load"):
            (self.pack / f"data/minecraft/tags/function/{tag}.json").write_text('{"values": []}', encoding="utf-8")

    def tearDown(self):
        shutil.rmtree(self.dossier)

    def lancer(self):
        sys.argv = ["x", str(self.pack)]
        sb.main()

    def test_aucun_coffre_de_quete(self):
        self.assertEqual(16, len(sb.COFFRES_VIDES))
        for p in sb.COFFRES_VIDES:
            self.assertNotIn(p, sb.QUETE)
        tick = sb.fonctions()["suspendu_butin"]
        for x, y, z in sb.QUETE:
            self.assertNotIn(f"block {x} {y} {z} ", tick)

    def test_idempotent(self):
        self.lancer()
        self.lancer()
        reset = (self.pack / "data/atelier/function/suspendu_reset.mcfunction").read_text(encoding="utf-8")
        self.assertEqual(1, reset.count(sb.NOUVEAU_TOUR))
        tick = json.loads((self.pack / "data/minecraft/tags/function/tick.json").read_text(encoding="utf-8"))
        self.assertEqual(["atelier:suspendu_butin"], tick["values"])
        load = json.loads((self.pack / "data/minecraft/tags/function/load.json").read_text(encoding="utf-8"))
        self.assertEqual(["atelier:suspendu_butin_charger"], load["values"])

    def test_pas_de_graine(self):
        for texte in sb.fonctions().values():
            self.assertNotIn("LootTableSeed", texte)


if __name__ == "__main__":
    unittest.main()
