# [claude-build] Tests de atelier/scripts/suspendu_combats_retour.py : quitter en plein combat puis revenir ne fait plus gagner la salle.
import re
import sys
import tempfile
import unittest
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE / "atelier/scripts"))
import suspendu_boss_relance as sbr  # noqa: E402
import suspendu_coffre_par_joueur as scj  # noqa: E402
import suspendu_combats_retour as scr  # noqa: E402

S1 = "execute if score #s1 suspendu matches 1 unless entity @e[type=donjon:sentinelle_racines,tag=suspendu_s1] run function atelier:suspendu_s1_fin"
S2 = "execute if score #s2 suspendu matches 1 unless entity @e[tag=suspendu_ss1a] run function atelier:suspendu_ss1_petite_fin"
S4 = "execute if score #s4 suspendu matches 1 unless entity @e[tag=suspendu_ss1m] run function atelier:suspendu_ss1_boss_fin"
SV = ("execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 unless entity @e[tag=suspendu_sv] positioned -30 30 3 "
      "if entity @a[gamemode=!spectator,distance=..20] run function atelier:suspendu_sv_suivante")
DEBUT = "execute if score #s1 suspendu matches 0 positioned 1 30 -30 if entity @a[gamemode=!spectator,distance=..13] run function atelier:suspendu_s1_debut"
ANNONCE = "execute if score #boss suspendu matches 0 positioned 203 -24 -37 if entity @a[gamemode=!spectator,dx=4,dy=5,dz=4] run function atelier:suspendu_ss3_annonce"
RESTE = "execute if score #sv suspendu matches 1 store result score #vreste suspendu if entity @e[tag=suspendu_sv]"
# les chunks (x, z) ou les monstres de chaque combat peuvent etre : la salle, et un chunk autour quand ils peuvent en sortir (releve dans le monde, 2026-12-24)
ZONES = {
    "suspendu_s1_fin": {(x, z) for x in (-2, -1, 0, 1, 2) for z in (-4, -3, -2, -1, 0, 1)},
    "suspendu_ss1_petite_fin": {(x, z) for x in (0, 1, 2) for z in (-3, -2, -1, 0)},
    "suspendu_ss1_boss_fin": {(x, z) for x in (-4, -3, -2, -1, 0) for z in (-4, -3, -2, -1, 0, 1)},
    "suspendu_sv_suivante": {(x, z) for x in (-3, -2, -1) for z in (-2, -1, 0, 1)}}
CHARGE = re.compile(r"if loaded (-?\d+) (-?\d+) (-?\d+) ")


def chunks_attendus_par(ligne):
    """Les chunks que la ligne attend, avant de chercher les monstres."""
    return {(int(x) >> 4, int(z) >> 4) for x, _, z in CHARGE.findall(ligne.split("unless entity")[0])}


class TestCombatsRetour(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_tick", [DEBUT, S1, S2, S4, ANNONCE]), ("suspendu_sv_tick", [SV, RESTE]),
                       ("suspendu_reset", ["scoreboard players add suspendu butin 1"]),
                       ("suspendu_ss1_boss_coffre", ['setblock -19 -5 14 donjon:coffre_racines[facing=north]{Items:[{Slot:13b,id:"donjon:grappin",count:1}]}']),
                       ("suspendu_ss3_invoque", ["execute positioned 205 -58 -20 unless entity @e[type=donjon:golem,distance=..150] run summon donjon:golem 205.5 -58 -19.5"]),
                       ("suspendu_ss3_fermer_sortie", ["fill 233 4 -29 233 7 -27 minecraft:iron_bars"])):
            (self.d / f"{nom}.mcfunction").write_text("\n".join(t) + "\n", encoding="utf-8")
        sys.argv = ["x", str(self.pack)]

    def tearDown(self):
        self.tmp.cleanup()

    def fichiers(self):
        return {f.name: f.read_bytes() for f in self.d.iterdir()}

    def lignes(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8").splitlines()

    def test_la_fin_d_un_combat_attend_que_toute_la_salle_soit_chargee(self):
        scr.main()
        toutes = self.lignes("suspendu_tick") + self.lignes("suspendu_sv_tick")
        for avant in (S1, S2, S4, SV):
            fin = avant.rsplit(":", 1)[1]
            with self.subTest(fin):
                apres = [l for l in toutes if l.endswith(f"run function atelier:{fin}")]
                self.assertEqual(1, len(apres))
                self.assertEqual(ZONES[fin], chunks_attendus_par(apres[0]))
                self.assertEqual(avant, CHARGE.sub("", apres[0]))             # rien d'autre ne change dans la ligne

    def test_les_autres_lignes_ne_bougent_pas(self):
        scr.main()
        self.assertEqual([DEBUT, ANNONCE], [self.lignes("suspendu_tick")[i] for i in (0, 4)])
        self.assertEqual(RESTE, self.lignes("suspendu_sv_tick")[1])
        self.assertEqual((5, 2), (len(self.lignes("suspendu_tick")), len(self.lignes("suspendu_sv_tick"))))

    def test_relancer_ne_change_rien(self):
        scr.main()
        avant = self.fichiers()
        scr.main()
        self.assertEqual(avant, self.fichiers())

    def test_le_resultat_ne_depend_pas_de_l_ordre_des_retouches(self):
        depart = self.fichiers()
        for script in (scj, sbr, scr):
            script.main()
        dernier = self.fichiers()
        for nom, contenu in depart.items():
            (self.d / nom).write_bytes(contenu)
        for script in (scr, scj, sbr):
            script.main()
        self.assertEqual(dernier, self.fichiers())

    def test_un_datapack_inattendu_n_est_pas_retouche_a_moitie(self):
        (self.d / "suspendu_sv_tick.mcfunction").write_text(RESTE + "\n", encoding="utf-8")
        avant = self.fichiers()
        with self.assertRaises(AssertionError):
            scr.main()
        self.assertEqual(avant, self.fichiers())


class TestVersionDuServeur(unittest.TestCase):
    """La version du donjon livree dans le mod (mod/tools/donjons_datapack.py) : la ou un monstre apparait, la fin de son combat attend le chunk."""

    def test_chaque_monstre_apparait_dans_la_zone_attendue(self):
        dossier = RACINE / "mod/src/main/resources/data/atelier/function"
        lire = lambda motif: "\n".join(f.read_text(encoding="utf-8") for f in sorted(dossier.glob(motif)))
        ticks = (lire("suspendu_tick.mcfunction") + lire("suspendu_sv_tick.mcfunction")).splitlines()
        for fin, debuts, nombre in (("suspendu_s1_fin", "suspendu_s1_debut", 6), ("suspendu_ss1_petite_fin", "suspendu_ss1_petite_debut", 4),
                                    ("suspendu_ss1_boss_fin", "suspendu_ss1_boss_debut", 1), ("suspendu_sv_suivante", "suspendu_sv_vague_?", 36)):
            with self.subTest(fin):
                texte = lire(f"{debuts}.mcfunction")
                points = re.findall(r"summon donjon:\w+ (-?[\d.]+) -?[\d.]+ (-?[\d.]+) ", texte) + re.findall(r"positioned (-?[\d.]+) -?[\d.]+ (-?[\d.]+) run summon", texte)
                self.assertEqual(nombre, len(points))
                ligne = [l for l in ticks if l.endswith(f"run function atelier:{fin}")]
                self.assertEqual(1, len(ligne))
                self.assertLessEqual({(int(float(x) // 16), int(float(z) // 16)) for x, z in points}, chunks_attendus_par(ligne[0]))


if __name__ == "__main__":
    unittest.main()
