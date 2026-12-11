# [claude-build] Tests de atelier/scripts/suspendu_monstres_musique.py : monstres doubles, melodie tiree au hasard a chaque remise a zero.
import json
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_monstres_musique as smm  # noqa: E402

ENNEMIS = ("# [claude-build] ile B\n"
           "scoreboard players set #e_B suspendu 1\n"
           "summon donjon:sentinelle_racines 112 -17 -38 {Tags:[\"suspendu_ss2e\"],PersistenceRequired:1b}\n"
           "summon donjon:archer_ecorce 127 -17 -37 {Tags:[\"suspendu_ss2e\"],PersistenceRequired:1b}\n")
S1 = ("scoreboard players set #s1 suspendu 1\n"
      "summon donjon:sentinelle_racines -9 30 -34 {Tags:[\"suspendu_s1\"],PersistenceRequired:1b}\n"
      'execute positioned 1 30 -30 run title @a[distance=..40] title {"text":"Vainquez les 3 sentinelles","color":"red"}\n')
BOSS = "summon donjon:rodeur -30 -26 -30 {Tags:[\"suspendu_ss1m\"]}\n"
RESET = "scoreboard players set #mok suspendu 0\nkill @e[tag=suspendu_ss2e]\n"
LOAD = {"values": ["atelier:suspendu_charger", "atelier:charger_suspendu"]}


class Base(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, texte in (("suspendu_ss2_ennemis_b", ENNEMIS), ("suspendu_s1_debut", S1), ("suspendu_ss1_boss_debut", BOSS),
                           ("suspendu_reset", RESET), ("suspendu_tick", "say t\n"), ("suspendu_mus_cadre", "say vieux\n")):
            (self.d / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
        tags = self.pack / "data/minecraft/tags/function"
        tags.mkdir(parents=True)
        (tags / "load.json").write_text(json.dumps(LOAD), encoding="utf-8")
        (tags / "tick.json").write_text(json.dumps({"values": ["atelier:suspendu_tick"]}), encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def lancer(self):
        sys.argv = ["x", str(self.pack)]
        smm.main()


class TestMonstres(Base):
    def test_deux_fois_plus(self):
        self.lancer()
        t = self.lire("suspendu_ss2_ennemis_b")
        self.assertEqual(2, t.count("summon donjon:sentinelle_racines 112 -17 -38"))
        self.assertEqual(2, t.count("summon donjon:archer_ecorce 127 -17 -37"))
        self.assertEqual(2, self.lire("suspendu_s1_debut").count("summon donjon:sentinelle_racines"))
        self.assertIn("Vainquez les 6 sentinelles", self.lire("suspendu_s1_debut"))
        self.assertEqual(BOSS, self.lire("suspendu_ss1_boss_debut"))          # le mini-boss reste seul

    def test_relancer_ne_double_pas_encore(self):
        self.lancer()
        avant = {f.name: f.read_text(encoding="utf-8") for f in self.pack.rglob("*") if f.is_file()}
        self.lancer()
        apres = {f.name: f.read_text(encoding="utf-8") for f in self.pack.rglob("*") if f.is_file()}
        self.assertEqual(avant, apres)


class TestMelodie(Base):
    def test_melange_a_chaque_remise_a_zero(self):
        self.lancer()
        self.assertEqual(1, self.lire("suspendu_reset").count("function atelier:suspendu_mus_melange"))
        load = json.loads((self.pack / "data/minecraft/tags/function/load.json").read_text(encoding="utf-8"))
        self.assertEqual(LOAD["values"] + ["atelier:suspendu_mus_charger"], load["values"])
        self.assertIn("unless score #m5 suspendu matches 1..", self.lire("suspendu_mus_charger"))

    def test_melange_est_une_permutation(self):
        # Rejoue le melange en Python pour chaque tirage possible : toujours les 5 blocs, chacun une fois, et toutes les permutations atteintes.
        self.lancer()
        lignes = [l for l in self.lire("suspendu_mus_melange").splitlines() if l and not l.startswith("#")]
        vues = set()
        import itertools
        for tirages in itertools.product(*[range(1, i + 1) for i in range(5, 1, -1)]):
            m, r, k = {}, None, iter(tirages)
            for l in lignes:
                if g := re.fullmatch(r"scoreboard players set #m(\d) suspendu (\d)", l):
                    m[int(g[1])] = int(g[2])
                elif g := re.fullmatch(r"execute store result score #r suspendu run random value 1\.\.(\d)", l):
                    r = next(k)
                    self.assertLessEqual(r, int(g[1]))
                elif g := re.fullmatch(r"execute if score #r suspendu matches (\d) run scoreboard players operation #m(\d) suspendu >< #m(\d) suspendu", l):
                    if r == int(g[1]):
                        m[int(g[2])], m[int(g[3])] = m[int(g[3])], m[int(g[2])]
                else:
                    self.fail(f"ligne inattendue : {l}")
            self.assertEqual([1, 2, 3, 4, 5], sorted(m.values()))
            vues.add(tuple(m[i] for i in range(1, 6)))
        self.assertEqual(120, len(vues))

    def test_lampes_suivent_le_tirage(self):
        self.lancer()
        cadre = self.lire("suspendu_mus_cadre")
        self.assertNotIn("vieux", cadre)
        for k, t in enumerate((20, 45, 70, 95, 120), start=1):
            for n in range(1, 6):
                self.assertIn(f"execute if score #mt suspendu matches {t} if score #m{k} suspendu matches {n} run function atelier:suspendu_mus_allume{n}", cadre)
                self.assertIn(f"execute if score #mt suspendu matches {t + 15} if score #m{k} suspendu matches {n} run function atelier:suspendu_mus_eteint{n}", cadre)
        self.assertIn("matches 155 run scoreboard players set #mt suspendu 0", cadre)
        self.assertIn("setblock 3 16 -37 minecraft:sea_lantern", self.lire("suspendu_mus_allume1"))
        self.assertIn("block.note_block.bell", self.lire("suspendu_mus_allume1"))
        self.assertIn("setblock 3 16 -29 minecraft:purple_concrete", self.lire("suspendu_mus_eteint5"))

    def test_juge_compare_au_tirage(self):
        self.lancer()
        self.assertEqual("scoreboard players set #mf suspendu 4\nfunction atelier:suspendu_mus_juge\n",
                         self.lire("suspendu_mus_joue4").split("\n", 1)[1])
        juge = self.lire("suspendu_mus_juge")
        for k in range(5):
            self.assertIn(f"execute if score #mq suspendu matches {k} run scoreboard players operation #mc suspendu = #m{k + 1} suspendu", juge)
        self.assertIn("execute if score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_bon", juge)
        self.assertIn("execute unless score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_faux", juge)
        # le bon coup ne doit pas etre juge une 2e fois avec le score deja avance : bon avant faux, et faux relit #mf/#mc (inchanges)
        self.assertLess(juge.index("suspendu_mus_bon"), juge.index("suspendu_mus_faux"))


class TestBlocs(Base):
    def test_bloc_d_un_autre_script_garde(self):
        self.lancer()
        reset = self.d / "suspendu_reset.mcfunction"
        reset.write_text(reset.read_text(encoding="utf-8") + "# [claude-build] autre\nsay autre\n# [claude-build] fin autre\n", encoding="utf-8")
        self.lancer()
        r = self.lire("suspendu_reset")
        self.assertIn("say autre", r)
        self.assertEqual(1, r.count("function atelier:suspendu_mus_melange"))

    def test_ancien_bloc_sans_fin_remplace(self):
        reset = self.d / "suspendu_reset.mcfunction"
        reset.write_text(RESET + "# [claude-build] melodie au hasard\nfunction atelier:suspendu_mus_melange\nfunction atelier:suspendu_ss1_vagues_reset\n",
                         encoding="utf-8")
        self.lancer()
        r = self.lire("suspendu_reset")
        self.assertNotIn("suspendu_ss1_vagues_reset", r)
        self.assertEqual(1, r.count("function atelier:suspendu_mus_melange"))


if __name__ == "__main__":
    unittest.main()
