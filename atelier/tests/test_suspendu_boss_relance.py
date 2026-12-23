# [claude-build] Tests de atelier/scripts/suspendu_boss_relance.py : la remise a zero de la salle du boss marche meme lancee de loin.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_boss_relance as sbr  # noqa: E402

AVANT = "execute if score #e_I suspendu matches 0 positioned 143 -17 98 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_i\n"
ANNONCE = "execute if score #boss suspendu matches 0 positioned 203 -24 -37 if entity @a[gamemode=!spectator,dx=4,dy=5,dz=4] run function atelier:suspendu_ss3_annonce\n"
APRES = "execute positioned 177 -62 -69 as @a[dx=56,dy=12,dz=77] run function atelier:suspendu_ss3_chute\n"
INVOQUE = ("execute positioned 205 -58 -20 unless entity @e[type=donjon:golem,distance=..150] run summon donjon:golem 205.5 -58 -19.5 {Rotation:[180f,0f]}\n"
           "execute positioned 205 -58 -20 if entity @e[type=donjon:golem,distance=..150] run scoreboard players set #boss suspendu 2\n")
FERMER = "fill 233 4 -29 233 7 -27 minecraft:iron_bars[waterlogged=false]\n"


class TestBossRelance(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_tick", AVANT + ANNONCE + APRES), ("suspendu_reset", "say reset\n"), ("suspendu_ss3_invoque", INVOQUE), ("suspendu_ss3_fermer_sortie", FERMER)):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        sbr.main()
        self.lignes = (self.d / "suspendu_tick.mcfunction").read_text(encoding="utf-8").splitlines()

    def tearDown(self):
        self.tmp.cleanup()

    def ligne(self, fin):
        trouvees = [i for i, l in enumerate(self.lignes) if l.endswith(fin)]
        self.assertEqual(1, len(trouvees), fin)
        return trouvees[0]

    def test_le_gardien_d_une_partie_precedente_est_enleve_avant_le_combat(self):
        """Jamais pendant un combat (#boss a 0 seulement), au meme endroit et avec le meme compte que suspendu_ss3_invoque ; et sans attendre que la salle
        soit eveillee : de loin, on verrait encore l'ancien Gardien et sa barre."""
        i = self.ligne("run kill @e[type=donjon:golem,distance=..150]")
        self.assertEqual("execute if score #boss suspendu matches 0 positioned 205 -58 -20 run kill @e[type=donjon:golem,distance=..150]", self.lignes[i])
        self.assertLess(i, self.ligne("run function atelier:suspendu_ss3_annonce"))

    def test_le_combat_attend_que_la_salle_soit_chargee(self):
        annonce = self.lignes[self.ligne("run function atelier:suspendu_ss3_annonce")]
        self.assertEqual(ANNONCE.strip().replace("matches 0 ", "matches 0 if loaded 205 -58 -20 ", 1), annonce)

    def test_la_grille_se_referme_tant_que_le_boss_n_est_pas_vaincu(self):
        grille = self.lignes[self.ligne("run function atelier:suspendu_ss3_fermer_sortie")]
        self.assertIn("unless score #boss suspendu matches 3 ", grille)
        self.assertIn("if loaded 233 4 -29 if block 233 4 -29 minecraft:air ", grille)     # seulement chargee et ouverte : pas un fill par tick

    def test_les_autres_lignes_ne_bougent_pas(self):
        self.assertEqual(AVANT.strip(), self.lignes[0])
        self.assertEqual(APRES.strip(), self.lignes[-1])
        self.assertEqual(INVOQUE, (self.d / "suspendu_ss3_invoque.mcfunction").read_text(encoding="utf-8"))

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        sbr.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
