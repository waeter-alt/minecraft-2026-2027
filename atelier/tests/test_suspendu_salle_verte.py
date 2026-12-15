# [claude-build] Tests de atelier/scripts/suspendu_salle_verte.py : 4e porte (verte), salle des vagues, cle jaune au bout, Rodeur de nouveau seul.
import gzip
import json
import math
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_salle_verte as sv  # noqa: E402
from suspendu_outils import lire_structure  # noqa: E402

MUS_FIN = ('setblock 12 13 -36 minecraft:chest[facing=south]{Items:[{Slot:13b,id:"donjon:cle_jaune",count:1,'
           'components:{"minecraft:lore":[\'"Ouvre la porte jaune"\']}}]}\n')
BOSS_VAGUES = "scoreboard players set #s4 suspendu 3\nfunction atelier:suspendu_ss1_vague_suivante\n"     # laisse par la version precedente
RESET = "scoreboard players set #mok suspendu 0\n# [claude-build] melodie au hasard\nfunction atelier:suspendu_mus_melange\n" \
        "function atelier:suspendu_ss1_vagues_reset\n"


class Base(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, texte in (("suspendu_mus_fin", MUS_FIN), ("suspendu_ss1_boss_debut", BOSS_VAGUES), ("suspendu_reset", RESET),
                           ("suspendu_tick", "say t\n"), ("suspendu_ss1_vague_1", "say v\n"), ("suspendu_ss1_vagues_tick", "say v\n"),
                           ("suspendu_ss1_vagues_reset", "say v\n"), ("suspendu_ss1_vague_suivante", "say v\n"), ("suspendu_ss1_rodeur", "say v\n")):
            (self.d / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
        tags = self.pack / "data/minecraft/tags/function"
        tags.mkdir(parents=True)
        (tags / "tick.json").write_text(json.dumps({"values": ["atelier:suspendu_tick", "atelier:suspendu_ss1_vagues_tick"]}), encoding="utf-8")
        (tags / "load.json").write_text(json.dumps({"values": ["atelier:suspendu_charger"]}), encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        sv.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")


class TestCles(Base):
    def test_enigme_donne_la_verte(self):
        t = self.lire("suspendu_mus_fin")
        self.assertIn('id:"donjon:cle_verte"', t)
        self.assertIn("Ouvre la porte verte", t)
        self.assertNotIn("cle_jaune", t)

    def test_vagues_donnent_la_jaune(self):
        t = self.lire("suspendu_sv_fin")
        self.assertIn('id:"donjon:cle_jaune"', t)
        self.assertIn("scoreboard players set #sv suspendu 2", t)

    def test_porte_verte_s_ouvre_a_la_cle_verte(self):
        tick = self.lire("suspendu_sv_tick")
        ligne = next(l for l in tick.splitlines() if l.endswith("run function atelier:suspendu_ouvrir_p4"))
        self.assertIn("if score #p4 suspendu matches 0", ligne)
        self.assertIn("if items entity @s weapon.mainhand donjon:cle_verte", ligne)
        self.assertIn("clear @s donjon:cle_verte 1", self.lire("suspendu_ouvrir_p4"))
        self.assertIn("{Ouverte:1b}", self.lire("suspendu_ouvrir_p4"))


class TestRodeurSeul(Base):
    def test_anciennes_vagues_retirees(self):
        for nom in ("suspendu_ss1_vague_1", "suspendu_ss1_vagues_tick", "suspendu_ss1_vagues_reset", "suspendu_ss1_vague_suivante", "suspendu_ss1_rodeur"):
            self.assertFalse((self.d / f"{nom}.mcfunction").exists(), nom)
        tick = json.loads((self.pack / "data/minecraft/tags/function/tick.json").read_text(encoding="utf-8"))
        self.assertEqual(["atelier:suspendu_tick", "atelier:suspendu_sv_tick"], tick["values"])
        self.assertNotIn("suspendu_ss1_vagues_reset", self.lire("suspendu_reset"))
        self.assertIn("function atelier:suspendu_mus_melange", self.lire("suspendu_reset"))

    def test_rodeur_apparait_seul_comme_avant(self):
        t = self.lire("suspendu_ss1_boss_debut")
        self.assertIn("scoreboard players set #s4 suspendu 1", t)
        self.assertEqual(1, t.count('summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"]'))
        self.assertNotIn("vague", t)


class TestVagues(Base):
    def compter(self, texte, type_):
        return len(re.findall(rf"run summon donjon:{type_} ~ ~ ~ \{{Tags:\[\"suspendu_sv\"\]", texte))

    def test_trois_vagues(self):
        for n, (jeunes, sentinelles, archers) in enumerate(((4, 2, 2), (6, 3, 3), (8, 4, 4)), start=1):
            v = self.lire(f"suspendu_sv_vague_{n}")
            self.assertEqual((jeunes, sentinelles, archers), (self.compter(v, "jeune_rodeur"), self.compter(v, "sentinelle_racines"),
                                                              self.compter(v, "archer_ecorce")), n)
            self.assertTrue(v.rstrip().endswith("scoreboard players set #vpret suspendu 1"))
        s = self.lire("suspendu_sv_suivante")
        self.assertIn("execute if score #vague suspendu matches 4 run function atelier:suspendu_sv_fin", s)

    def test_vague_suivante_salle_videe_avec_un_joueur(self):
        t = self.lire("suspendu_sv_tick")
        cx, cy, cz = sv.CENTRE
        ligne = next(l for l in t.splitlines() if l.endswith("run function atelier:suspendu_sv_suivante") and "#vpret" in l)
        for morceau in ("if score #sv suspendu matches 1", "if score #vpret suspendu matches 1", "unless entity @e[tag=suspendu_sv]",
                        f"positioned {cx} {cy} {cz} if entity @a[gamemode=!spectator,distance=..{sv.RAYON + 2}]"):
            self.assertIn(morceau, ligne)
        debut = next(l for l in t.splitlines() if l.endswith("run function atelier:suspendu_sv_debut"))
        self.assertIn("if score #sv suspendu matches 0", debut)
        self.assertIn("glowing", t)
        self.assertIn(f"as @e[tag=suspendu_sv,distance={sv.RAYON + 3}..] run tp @s {cx} {cy} {cz}", t)

    def test_barre_vague_et_monstres_restants(self):
        # demande de Luca : en haut de l'ecran, le numero de la vague et le nombre de monstres restants
        cx, cy, cz = sv.CENTRE
        self.assertIn("bossbar add atelier:suspendu_sv", self.lire("suspendu_sv_debut"))
        for n, total in ((1, 8), (2, 12), (3, 16)):
            self.assertIn(f"bossbar set atelier:suspendu_sv max {total}", self.lire(f"suspendu_sv_vague_{n}"))
        t = self.lire("suspendu_sv_tick")
        self.assertIn("execute if score #sv suspendu matches 1 store result bossbar atelier:suspendu_sv value run scoreboard players get #vreste suspendu", t)
        nom = next(l for l in t.splitlines() if "bossbar set atelier:suspendu_sv name" in l and "#vpret suspendu matches 1" in l)
        self.assertIn('{"score":{"name":"#vague","objective":"suspendu"}}', nom)
        self.assertIn('{"score":{"name":"#vreste","objective":"suspendu"}}', nom)
        self.assertIn(f"positioned {cx} {cy} {cz} run bossbar set atelier:suspendu_sv players @a[distance=..{sv.RAYON + 6}]", t)
        self.assertIn("bossbar remove atelier:suspendu_sv", self.lire("suspendu_sv_fin"))
        self.assertIn("bossbar remove atelier:suspendu_sv", self.lire("suspendu_sv_reset"))

    def test_remise_a_zero(self):
        self.assertIn("function atelier:suspendu_sv_reset", self.lire("suspendu_reset"))
        r = self.lire("suspendu_sv_reset")
        for l in ("kill @e[tag=suspendu_sv]", "scoreboard players set #sv suspendu 0", "scoreboard players set #p4 suspendu 0",
                  "schedule clear atelier:suspendu_sv_vague_1", "clear @a donjon:cle_verte", "kill @e[type=donjon:porte_donjon,tag=porte4]",
                  "function atelier:suspendu_p4_barrieres"):
            self.assertIn(l, r)
        cx, cy, cz = sv.CENTRE
        self.assertIn(f"setblock {cx} {cy} {cz} minecraft:air", r)

    def test_relancer_ne_change_rien(self):
        def etat():                                           # le .nbt est compresse avec son heure d'ecriture : on compare son contenu
            return {f.name: gzip.decompress(f.read_bytes()) if f.suffix == ".nbt" else f.read_bytes() for f in self.pack.rglob("*") if f.is_file()}
        avant = etat()
        sv.main()
        apres = etat()
        self.assertEqual(avant, apres)


class TestSalle(Base):
    def setUp(self):
        super().setUp()
        self.blocs = lire_structure(self.pack / "data/atelier/structure/suspendu_salle_verte.nbt", sv.DECALAGE)

    def nom(self, x, y, z):
        b = self.blocs.get((x, y, z))
        return b[0] if b else None

    def test_assez_grande_pour_les_vagues(self):
        # demande de Luca : la premiere salle (25 blocs) etait trop petite ; #verte2 la fait reposer dans un monde qui a deja l'ancienne
        self.assertGreaterEqual(sv.RAYON, 18)
        self.assertGreaterEqual(len(sv.POINTS), 12)
        self.assertGreaterEqual(sv.Y_TOIT_SALLE - sv.SOL, 14)

    def test_points_d_apparition_libres_sur_sol_plein(self):
        for x, y, z in sv.POINTS:
            self.assertEqual("minecraft:air", self.nom(x, y, z), (x, y, z))
            self.assertEqual("minecraft:air", self.nom(x, y + 1, z), (x, y, z))
            self.assertNotIn(self.nom(x, y - 1, z), (None, "minecraft:air"), (x, y, z))

    def test_salle_fermee_et_couverte(self):
        cx, cy, cz = sv.CENTRE
        anneau = [(x, z) for x in range(cx - 20, cx + 20) for z in range(cz - 20, cz + 20) if sv.RAYON + 0.6 < sv.rayon(x, z) <= sv.RAYON + 1.9]
        self.assertGreater(len(anneau), 60)
        for x, z in anneau:
            t, s = sv.axe(x, z)
            if abs(s) <= sv.DEMI_LARGEUR and t <= sv.COULOIR_FIN:      # le couloir arrive par la
                continue
            for y in (cy, cy + 1, sv.Y_TOIT_SALLE - 1):
                self.assertNotIn(self.nom(x, y, z), (None, "minecraft:air"), (x, y, z))
        self.assertNotIn(self.nom(cx, sv.Y_TOIT_SALLE, cz), (None, "minecraft:air"))

    def test_porte_barrieres_et_ouverture(self):
        self.assertTrue(sv.BARRIERES)
        for x, y, z in sv.BARRIERES:
            t, s = sv.axe(x, z)
            self.assertLessEqual(abs(t), 1.0)
            self.assertLessEqual(abs(s), sv.DEMI_LARGEUR + 0.01)
        self.assertEqual(sv.HAUTEUR_PORTE, len({y for _, y, _ in sv.BARRIERES}))
        lignes = self.lire("suspendu_p4_barrieres").splitlines()
        self.assertEqual(len(sv.BARRIERES), sum(1 for l in lignes if l.startswith("setblock") and l.endswith("minecraft:barrier")))

    def test_pose_une_seule_fois_chunks_charges(self):
        t = self.lire("suspendu_sv_tick")
        self.assertIn("unless score #verte2 suspendu matches 1.. run function atelier:suspendu_sv_charger", t)
        pose = next(l for l in t.splitlines() if l.endswith("run function atelier:suspendu_sv_pose"))
        self.assertIn("if score #verte2 suspendu matches 1", pose)
        self.assertEqual(4, pose.count("if loaded"))
        p = self.lire("suspendu_sv_pose")
        x0, y0, z0 = sv.DECALAGE
        self.assertIn(f"place template atelier:suspendu_salle_verte {x0} {y0} {z0}", p)
        self.assertIn("scoreboard players set #verte2 suspendu 2", p)
        self.assertIn("forceload remove", p)
        self.assertIn("Couleur:3", p)
        # dans l'alignement du mur en biais (comme la porte 1, sur le mur parallele : 52,4), tournee vers la salle 1
        self.assertIn("Rotation:[-135.0f,0f]", p)


if __name__ == "__main__":
    unittest.main()
