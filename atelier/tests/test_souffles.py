# [claude-build]
"""La Tour des Souffles, etape 1 (le Puits et le Grand Souffle) : les regles « Decidees » du dossier, la geometrie des courants, les
fonctions du datapack et les vols simules, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles
"""
import math
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import capture_retouches_souffles as capture  # noqa: E402
import donjon_souffles as ds  # noqa: E402
import souffles_puits as puits  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR  # noqa: E402
from test_suspendu_cine import PARTICULES_1_21_1  # noqa: E402

PARTS, INFOS = ds.construire()
BLOCS = ds.tout(PARTS)
F = ds.fonctions(PARTS, INFOS)
RESSOURCES = Path(__file__).resolve().parent.parent / "donjon/arene/src/main/resources/assets/donjon/blockstates"


def lignes(nom):
    return [ligne for ligne in F[nom].splitlines() if ligne and not ligne.startswith("#")]


def cases(boite):
    x0, y0, z0, x1, y1, z1 = boite
    return [(x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)]


class TestCourants(unittest.TestCase):
    def test_cinq_courants_quatre_du_grand_souffle_et_le_petit(self):
        self.assertEqual(sorted(c["groupe"] for c in INFOS["courants"]), ["grand"] * 4 + ["petit"])

    def test_chaque_courant_fait_au_moins_3_par_2_en_travers_et_24_blocs_au_plus(self):
        for c in INFOS["courants"]:
            x0, y0, z0, x1, y1, z1 = c["boite"]
            petit, grand = sorted((x1 - x0 + 1, z1 - z0 + 1))
            self.assertGreaterEqual(grand, 3, c["nom"])
            self.assertGreaterEqual(petit, 2, c["nom"])
            self.assertLessEqual(y1 - y0 + 1, 24, c["nom"])

    def test_le_haut_depasse_le_perchoir_vise_de_six_blocs_sans_monter_de_plus_de_24(self):
        for c in INFOS["courants"]:
            arrivee, depart = INFOS["plateformes"][c["arrivee"]], INFOS["plateformes"][c["depart"]]
            dessus = c["boite"][4] + 1                                                  # la face haute du dernier bloc
            self.assertEqual(dessus - (arrivee["y"] + 1), puits.MARGE, c["nom"])        # pieds sur le perchoir : un bloc au-dessus de son sol
            self.assertLessEqual(dessus - (depart["y"] + 1), 24, c["nom"])

    def test_les_cases_des_courants_sont_vides_dans_les_structures(self):
        for c in INFOS["courants"]:
            pris = {p: BLOCS[p] for p in cases(c["boite"]) if BLOCS.get(p, AIR) not in (AIR,)}
            self.assertFalse(pris, f"{c['nom']} : {list(pris.items())[:5]}")

    def test_aucune_bouche_visible(self):
        self.assertFalse([b for b in BLOCS.values() if "bouche_" in b[0]])
        for nom, texte in F.items():
            self.assertNotIn("bouche_", texte, nom)

    def test_chaque_courant_a_son_temoin_visible_du_depart_et_change_avec_lui(self):
        for c in INFOS["courants"]:
            t = c["temoin"]
            self.assertEqual(BLOCS[t][0], "donjon:manche_a_air", c["nom"])
            depart = INFOS["plateformes"][c["depart"]]["saut"]
            self.assertLessEqual(math.hypot(t[0] + 0.5 - depart[0], t[2] + 0.5 - depart[1]), 24, c["nom"])
            x0, _, z0, x1, _, z1 = c["boite"]
            self.assertLessEqual(math.hypot((x0 + x1 + 1) / 2 - depart[0], (z0 + z1 + 1) / 2 - depart[1]), 24, c["nom"])
            marche = "souffles_grand_on" if c["groupe"] == "grand" else "souffles_petit_on"
            arret = "souffles_grand_off" if c["groupe"] == "grand" else None
            coin = ds.txt((x0, c["boite"][1], z0))
            self.assertTrue(any(l.startswith(f"fill {coin} ") and "donjon:courant_air[facing=up,force=2]" in l for l in lignes(marche)), c["nom"])
            self.assertIn(f"setblock {ds.txt(t)} donjon:manche_a_air[facing={c['temoin_face']},force=2]", lignes(marche))
            if arret:
                self.assertTrue(any(l.startswith(f"fill {coin} ") and l.endswith("replace donjon:courant_air") for l in lignes(arret)), c["nom"])
                self.assertIn(f"setblock {ds.txt(t)} donjon:manche_a_air[facing={c['temoin_face']},force=0]", lignes(arret))

    def test_le_grand_souffle_dort_au_depart_le_petit_souffle_non(self):
        reset = lignes("souffles_reset")
        self.assertIn("function atelier:souffles_grand_off", reset)
        self.assertIn("function atelier:souffles_petit_on", reset)
        tick = "\n".join(lignes("souffles_tick"))
        for p in INFOS["leviers_grand"]:
            self.assertIn(f"if block {ds.txt(p)} donjon:levier_girouette[powered=true]", tick)
        self.assertEqual(len(INFOS["leviers_grand"]), 2)                     # celui de la corniche (dossier) et celui du pupitre d'essai


class TestMonde(unittest.TestCase):
    def test_le_bassin_est_sous_tous_les_balcons_interieurs(self):
        for nom, p in INFOS["plateformes"].items():
            if not p.get("au_dessus_du_bassin"):
                continue
            x0, x1, z0, z1 = p["boite"]
            dedans = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                      if math.hypot(x, z) < puits.R_BASSIN - 0.5 and (x, p["y"], z) in BLOCS]
            self.assertTrue(dedans, nom)
            for x, z in dedans:
                for y in range(puits.EAU_HAUT + 1, p["y"]):
                    self.assertIn(BLOCS.get((x, y, z), AIR)[0],
                                  ("minecraft:air", "donjon:racines_pendantes", "donjon:cerisier_grappe", "donjon:lierre_rideau"), (nom, x, y, z))
                self.assertEqual(BLOCS[(x, puits.EAU_HAUT, z)][0], "minecraft:water", (nom, x, z))

    def test_chaque_point_ou_l_on_envoie_un_joueur_est_sur_un_sol_et_degage(self):
        points = [INFOS["arrivee"]] + [p["perche"] for p in INFOS["plateformes"].values()]
        for x, y, z, _ in points:
            case = (math.floor(x), math.floor(y), math.floor(z))
            self.assertNotEqual(BLOCS.get((case[0], case[1] - 1, case[2]), AIR), AIR, case)
            for dy in (0, 1):
                self.assertIn(BLOCS.get((case[0], case[1] + dy, case[2]), AIR), (AIR,), (case, dy))

    def test_les_blocs_du_mod_existent_avec_ces_etats(self):
        connus = {p.stem for p in RESSOURCES.glob("*.json")}
        for nom, props in set(BLOCS.values()):
            if nom.startswith("donjon:"):
                self.assertIn(nom.split(":")[1], connus, nom)
        for texte in F.values():
            for m in re.finditer(r"donjon:([a-z_]+)\[", texte):
                self.assertIn(m.group(1), connus)

    def test_la_vitrine_montre_chacun_des_nouveaux_blocs(self):
        poses = {b[0] for b in PARTS["souffles_vitrine"].values()}
        for n in ("pierre_blonde", "colonne_blonde", "arc_blond", "margelle_blanche", "carreaux_bassin", "enduit_ciel", "dalle_lumineuse",
                  "plafond_lames", "nuage", "coeur_bleu", "garde_corps", "parterre_mauve", "parterre_rose_bleu", "parterre_pastel",
                  "parterre_flamboyant", "cerisier_grappe", "lierre_rideau", "racines_pendantes", "manche_a_air", "levier_girouette"):
            self.assertIn(f"donjon:{n}", poses, n)

    def test_aucun_texte_en_jeu_ne_parle_de_points_cardinaux(self):
        textes = [t for p in INFOS["panneaux"] for t in p["lignes"]] + [m.group(1) for f in F.values() for m in re.finditer(r'"text":"([^"]*)"', f)]
        for t in textes:
            self.assertNotRegex(t.lower(), r"\b(nord|sud|ouest)\b|(l'|côté )est\b", t)

    def test_toutes_les_cases_tiennent_sous_la_hauteur_du_monde(self):
        ys = [p[1] + ds.ORIGINE[1] for p in BLOCS]
        self.assertGreaterEqual(min(ys), -64)
        self.assertLess(max(ys), 320)


class TestFonctions(unittest.TestCase):
    def test_toutes_les_fonctions_appelees_existent(self):
        for nom, texte in F.items():
            for m in re.finditer(r"function atelier:([a-z_0-9]+)", texte):
                self.assertIn(m.group(1), F, nom)

    def test_les_noms_de_fonction_sont_valides(self):
        for nom in F:
            self.assertRegex(nom, r"^[a-z0-9_]+$")

    def test_aucun_fill_ne_depasse_la_limite_du_jeu(self):
        for nom, texte in F.items():
            for m in re.finditer(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) ", texte):
                a = [int(v) for v in m.groups()]
                self.assertLessEqual((abs(a[3] - a[0]) + 1) * (abs(a[4] - a[1]) + 1) * (abs(a[5] - a[2]) + 1), 32768, nom)

    def test_les_particules_existent_dans_le_jeu(self):
        for nom, texte in F.items():
            for m in re.finditer(r"particle minecraft:([a-z_]+)", texte):
                self.assertIn(m.group(1), PARTICULES_1_21_1 | {"block"}, nom)

    def test_la_pose_se_refait_quand_la_version_change_et_seulement_alors(self):
        v = ds.version(PARTS, INFOS)
        self.assertIn(f"unless score #version souffles matches {v} run function atelier:souffles_preparer", F["souffles_charger"])
        self.assertIn(f"scoreboard players set #version souffles {v}", F["souffles_pose_fin"])
        autre = dict(PARTS["souffles_puits"])
        autre[next(iter(autre))] = ("minecraft:glass", ())
        self.assertNotEqual(ds.version(dict(PARTS, souffles_puits=autre), INFOS), v)

    def test_la_pose_vide_la_zone_avant_de_poser(self):
        poses = [n for n in F if re.fullmatch(r"souffles_pose_\d+", n)]
        texte = "\n".join(F[n] for n in sorted(poses, key=lambda n: int(n.rsplit("_", 1)[1])))
        self.assertLess(texte.index("minecraft:air"), texte.index("place template atelier:souffles_puits"))

    def test_en_attendant_la_pose_les_joueurs_flottent_en_spectateurs(self):
        self.assertIn("gamemode spectator @a", F["souffles_preparer"])
        self.assertIn("gamemode adventure @s", F["souffles_arrivee"])
        self.assertIn("unless score #pret souffles matches 1", F["souffles_tick"])

    def test_un_joueur_deja_la_pendant_une_nouvelle_pose_flotte_puis_revient_a_l_arrivee(self):
        """Au chargement d'un monde deja joue, le joueur rejoint apres la fonction de chargement : c'est le tick qui le met a l'abri."""
        tick = lignes("souffles_tick")
        retour = tick.index("execute unless score #pret souffles matches 1 run return 0")
        for attendue in ("execute unless score #pret souffles matches 1 run tag @a remove souffles_ici",
                         "execute unless score #pret souffles matches 1 run gamemode spectator @a[gamemode=!spectator]"):
            self.assertIn(attendue, tick)
            self.assertLess(tick.index(attendue), retour)

    def test_on_arrive_avec_le_grappin_la_cape_et_la_paravoile(self):
        kit = F["souffles_kit"]
        for objet in ("donjon:grappin", "donjon:cape_lestee", "donjon:paravoile"):
            self.assertIn(objet, kit)

    def test_tomber_des_iles_ramene_au_dernier_perchoir_sans_degats(self):
        tick = "\n".join(lignes("souffles_tick"))
        self.assertIn("run function atelier:souffles_rattrape", tick)
        r = F["souffles_rattrape"]
        self.assertIn("effect give @s minecraft:resistance", r)
        for k, p in enumerate(INFOS["plateformes"].values(), start=1):
            self.assertIn(f"scoreboard players set @s souffles_perche {k}", tick)
            self.assertIn(f"matches {k} run tp @s", r)
        self.assertIn("gamerule fallDamage false", "\n".join(F.values()))


class TestVols(unittest.TestCase):
    """Les vols simules sur la geometrie posee, avec le calcul de vol du mod (souffles_vol.py)."""

    @classmethod
    def setUpClass(cls):
        cls.resultats = verif.vols(BLOCS, INFOS)

    def test_sans_toucher_avancer_chaque_courant_mene_a_son_perchoir(self):
        for r in self.resultats:
            if r["variante"] in ("sans toucher", "sans toucher, en regardant ailleurs"):
                self.assertTrue(r["ok"], r)

    def test_en_gardant_avancer_vers_le_tronc_aussi(self):
        vus = [r for r in self.resultats if r["variante"] == "avancer tenu"]
        self.assertEqual(len(vus), 4)                                            # les quatre courants du Grand Souffle
        for r in vus:
            self.assertTrue(r["ok"], r)

    def test_en_regardant_vers_le_bas_a_la_sortie_aussi(self):
        for r in self.resultats:
            if r["variante"] == "regard 20 degres vers le bas":
                self.assertTrue(r["ok"], r)

    def test_chaque_vol_tient_dans_la_jauge(self):
        for r in self.resultats:
            self.assertLessEqual(r["secondes"], 9.0, r)


class TestCiterne(unittest.TestCase):
    def test_l_ancrage_est_cache_depuis_l_eau_et_visible_au_sommet_du_bond(self):
        vu = verif.citerne(BLOCS, INFOS)
        self.assertEqual(vu["depuis_l_eau"], 0, vu)
        self.assertGreaterEqual(vu["au_sommet"], vu["sommet_essayes"] * 0.8, vu)

    def test_l_ancrage_ne_se_vise_pas_depuis_le_perchoir_de_depart(self):
        """Sinon le grappin seul y monte, sans la cape : meme en sautant sur place, on ne le voit pas du depart."""
        vu = verif.citerne(BLOCS, INFOS)
        self.assertEqual(vu["depuis_le_depart"], 0, vu)


class TestAspect(unittest.TestCase):
    def test_le_tronc_et_les_perchoirs_sont_eclaires(self):
        """Vu en jeu le 1/12 : sous la couronne de feuilles, le tronc etait noir. Cinq de lumiere au moins partout ou l'on va."""
        cases_vues = [(x, y, z) for y in range(puits.SOL + 1, 91) for x, z in ((4, 0), (-4, 0), (0, 4), (0, -4))]
        cases_vues += [tuple(math.floor(v) for v in p["perche"][:3]) for p in INFOS["plateformes"].values()          # dans le puits ;
                       if math.hypot(p["perche"][0], p["perche"][2]) < puits.R_DEHORS]                                # dehors, le ciel suffit
        sombres = verif.sombres(BLOCS, cases_vues)
        self.assertFalse(sombres, sombres[:8])

    def test_le_dessous_des_balcons_n_est_pas_de_la_terre(self):
        for nom, p in INFOS["plateformes"].items():
            x0, x1, z0, z1 = p["boite"]
            if p["y"] <= puits.SOL:
                continue
            sols = {BLOCS[(x, p["y"], z)][0] for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if (x, p["y"], z) in BLOCS}
            self.assertNotIn("minecraft:grass_block", sols, nom)


class TestRetouches(unittest.TestCase):
    def test_un_monde_deja_joue_ne_se_repose_qu_apres_la_capture_des_retouches(self):
        with tempfile.TemporaryDirectory() as dossier:
            monde = Path(dossier)
            ds.verifier_avant_repose(monde, False)                               # jamais ouvert : rien a garder
            (monde / "region").mkdir()
            with self.assertRaises(SystemExit) as refus:
                ds.verifier_avant_repose(monde, False)
            self.assertIn("capture_retouches_souffles.py", str(refus.exception))
            ds.verifier_avant_repose(monde, True)

    def test_la_capture_ne_retient_que_les_retouches_faites_a_la_main(self):
        courant = INFOS["courants"][0]["boite"][:3]
        levier = INFOS["leviers_grand"][0]
        libre = (40, 60, 40)
        pose = {(41, 60, 40): ("minecraft:smooth_quartz", ()), (42, 60, 40): ("minecraft:smooth_quartz", ())}
        vu = {libre: ("donjon:pierre_blonde", ()),                              # un bloc ajoute a la main
              (42, 60, 40): ("minecraft:smooth_quartz", ()),                      # inchange
              courant: ("donjon:courant_air", (("facing", "up"), ("force", "2"))),      # pose par le jeu
              levier: ("donjon:levier_girouette", (("powered", "true"),))}            # bascule en jouant
        vus = capture.differences(lambda p: vu.get(p, ("minecraft:air", ())), pose, capture.cases_dynamiques(INFOS),
                                  [libre, (41, 60, 40), (42, 60, 40), courant, levier])
        self.assertEqual(vus, {libre: ("donjon:pierre_blonde", ()), (41, 60, 40): ("minecraft:air", ())})   # ajoute, et casse

    def test_l_herbe_qui_meurt_sous_un_bloc_n_est_pas_une_retouche(self):
        """Vu sur le monde d'essai : le jeu change seul l'herbe couverte en terre (et l'inverse)."""
        pose = {(1, 20, 1): ("minecraft:grass_block", (("snowy", "false"),)), (2, 20, 1): ("minecraft:dirt", ())}
        vu = {(1, 20, 1): ("minecraft:dirt", ()), (2, 20, 1): ("minecraft:grass_block", (("snowy", "false"),))}
        self.assertEqual(capture.differences(vu.get, pose, set(), list(pose)), {})


if __name__ == "__main__":
    unittest.main()
