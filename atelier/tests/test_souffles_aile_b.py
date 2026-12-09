# [claude-build]
"""La Tour des Souffles, version 5, aile B (la Fosse aux Rabattants, la Roue Maitresse, la penne de cuivre et sa lampe) : la forme des salles,
les vols simules sur les blocs poses (avec et sans les courants qui rabattent, avec et sans le bond de la cape), la logique du datapack rejouee
sur un petit modele (les freins, la roue), sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_aile_b
"""
import math
import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_aile_b as ab  # noqa: E402
import souffles_explications as ex  # noqa: E402
import souffles_grappin as sg  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR  # noqa: E402
from test_souffles import BLOCS, F, INFOS, PARTS, images, lignes, nom, rien_devant  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
B = INFOS["aile_b"]
RABATS = [c["boite"] for c in B["rabats"]]
CYCLE = sum(ab.CYCLE)


def txt(p):
    return ds.txt(p)


def vide(c):
    return nom(c) in VIDES


def solide(c):
    return c in BLOCS and BLOCS[c][0].split(":", 1)[1] not in sv.TRAVERSABLES


def eau(c):
    return nom(c) == "minecraft:water"


def sur(boite, p, y):
    x0, x1, z0, z1 = boite
    return abs(p[1] - y) < 0.01 and x0 - 0.01 <= p[0] <= x1 + 1.01 and z0 - 0.01 <= p[2] <= z1 + 1.01


def zone(boite):
    x0, y0, z0, x1, y1, z1 = boite
    c = ds.monde((x0, y0, z0))
    return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


class TestFormeDeLAileB(unittest.TestCase):
    def test_la_levre_le_perchoir_et_la_corniche_sont_pleins_et_degages(self):
        for boite, y in ((ab.LEVRE, ab.Y_LEVRE), (ab.PERCHOIR, ab.Y_PERCHOIR), (ab.CORNICHE, ab.Y_CORNICHE)):
            x0, x1, z0, z1 = boite
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    if boite == ab.CORNICHE and ab.PUITS_ENTREE[0] <= x <= ab.PUITS_ENTREE[1] and ab.PUITS_ENTREE[2] <= z <= ab.PUITS_ENTREE[3]:
                        continue
                    self.assertTrue(solide((x, y, z)), (x, y, z))
                    self.assertTrue(vide((x, y + 1, z)) or nom((x, y + 1, z)).startswith("donjon:"), (x, y + 1, z))
                    self.assertTrue(vide((x, y + 2, z)) or nom((x, y + 2, z)).startswith("donjon:"), (x, y + 2, z))

    def test_la_levre_prolonge_la_corniche_haute_des_soufflets_par_une_arche_dans_le_mur_ouest(self):
        ax, y0, y1, z0, z1 = ab.ARCHE
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                self.assertTrue(vide((ax, y, z)), (ax, y, z))
        self.assertEqual(ab.Y_LEVRE, 32)
        for z in range(z0, z1 + 1):
            self.assertTrue(solide((ax + 1, ab.Y_LEVRE, z)), z)                      # la corniche haute des soufflets : meme sol
            self.assertTrue(solide((ab.LEVRE[1], ab.Y_LEVRE, z)), z)

    def test_vu_de_la_fosse_le_mur_des_soufflets_est_de_pierre_blonde_perce_de_l_arche(self):
        ax, y0, y1, z0, z1 = ab.ARCHE
        permis = ("donjon:pierre_blonde", "donjon:colonne_blonde", "donjon:enduit_ciel", "donjon:margelle_blanche")
        for y in range(23, 41):
            for z in range(ab.HALL[2], ab.HALL[3] + 1):
                if y0 <= y <= y1 and z0 <= z <= z1:
                    continue
                self.assertTrue(nom((ax, y, z)) in permis or solide((ax, y, z)), (ax, y, z, nom((ax, y, z))))

    def test_le_premier_vide_fait_24_blocs_et_rien_ne_gene_le_vol(self):
        a, b = ab.VIDE_VOL
        self.assertEqual(b - a + 1, 24)
        self.assertEqual(ab.LEVRE[0] - 1, b)
        self.assertEqual(ab.PERCHOIR[1] + 1, a)
        for x in range(a, b + 1):
            for z in range(ab.HALL[2], ab.HALL[3] + 1):
                for y in range(ab.Y_PERCHOIR + 1, ab.HAUT):
                    self.assertFalse(solide((x, y, z)), (x, y, z))

    def test_trois_courants_qui_rabattent_barrent_le_vide_sur_toute_la_largeur_de_la_salle(self):
        self.assertEqual(len(RABATS), 3)
        a, b = ab.VIDE_VOL
        for x0, y0, z0, x1, y1, z1 in RABATS:
            self.assertTrue(a < x0 and x1 < b, (x0, x1))
            self.assertEqual((z0, z1), (ab.HALL[2], ab.HALL[3]))                        # on ne les contourne pas
            self.assertLessEqual(y0, ab.Y_PERCHOIR - 1)
            self.assertGreaterEqual(y1, ab.Y_LEVRE + 10)
            self.assertEqual(x1 - x0 + 1, 3)

    def test_le_bassin_est_plein_d_eau_borde_de_roche_et_a_son_fond_eclaire(self):
        x0, x1, z0, z1 = ab.BASSIN_EAU
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(ab.FOND + 1, ab.Y_EAU + 1):
                    self.assertTrue(eau((x, y, z)), (x, y, z))
                self.assertTrue(vide((x, ab.Y_EAU + 1, z)), (x, z))
        for z in range(ab.RIVE_NORD[0], ab.RIVE_SUD[1] + 1):
            if z in range(z0, z1 + 1):
                continue
            for x in range(ab.RIVE_X[0], x1 + 1):
                self.assertTrue(solide((x, ab.Y_RIVE, z)), (x, z))
        for z in range(z0, z1 + 1):
            for x in ab.RIVE_X:
                self.assertTrue(solide((x, ab.Y_RIVE, z)), (x, z))
        self.assertEqual(ab.Y_RIVE, ab.Y_EAU + 1)

    def test_le_gouffre_fait_ce_qu_on_dit_et_aucune_de_ses_colonnes_n_est_dans_une_eau_epargnee_par_le_rattrapage(self):
        premier, dernier = ab.CORNICHE[1] + 1, ab.RIVE_X[0] - 1
        self.assertEqual(dernier - premier + 1, ab.GOUFFRE)
        for x in range(premier, dernier + 1):
            for z in range(ab.HALL[2], ab.HALL[3] + 1):
                for y in range(ab.FOND + 1, ab.HAUT):
                    self.assertFalse(solide((x, y, z)), (x, y, z))
                self.assertTrue(solide((x, ab.FOND, z)), (x, z))
                for bx0, bz0, bx1, bz1 in INFOS["bassin"]:
                    self.assertFalse(bx0 <= x <= bx1 and bz0 <= z <= bz1, ("une chute dans le gouffre ne doit pas finir dans l'eau", x, z))

    def test_la_salle_noyee_est_sous_la_corniche_jamais_sous_un_vide_et_son_toit_est_epais(self):
        sx0, sx1, sz0, sz1 = ab.SALLE_15
        qx0, qx1, qz0, qz1 = ab.PUITS_ENTREE
        for x in range(sx0, sx1 + 1):
            for z in range(sz0, sz1 + 1):
                for y in range(ab.FOND + 1, ab.Y_CORNICHE - 1):
                    occupe = (x, y, z) == ab.ROUE or (x, y, z) in [p for p, _ in ab.FREINS] or (x == ab.MURET_X and y == ab.FOND + 1)
                    self.assertTrue(eau((x, y, z)) or occupe, (x, y, z))
                puits = qx0 <= x <= qx1 and qz0 <= z <= qz1
                self.assertEqual(solide((x, ab.Y_CORNICHE, z)), not puits, (x, z))
                self.assertEqual(solide((x, ab.Y_CORNICHE - 1, z)), not puits, (x, z))             # le toit : deux blocs, sauf dans le puits (de l'eau)
                self.assertTrue(solide((x, ab.FOND, z)), (x, z))
        self.assertGreaterEqual(ab.SALLE_15[0] - ab.CORNICHE[0], 1)                              # des murs, sur la corniche
        for z in range(sz0, sz1 + 1):
            for x in (sx0 - 1, sx1 + 1):
                for y in range(ab.FOND + 1, ab.Y_CORNICHE):
                    self.assertTrue(solide((x, y, z)), (x, y, z))

    def test_dans_la_salle_noyee_le_muret_separe_la_poche_calme_du_courant_et_la_roue_est_dans_la_poche(self):
        for z in range(ab.SALLE_15[2], ab.SALLE_15[3] + 1):
            self.assertEqual(nom((ab.MURET_X, ab.FOND + 1, z)), "donjon:pierre_blonde", z)
        self.assertLess(ab.ROUE[0], ab.MURET_X)
        self.assertEqual(nom(ab.ROUE), "donjon:roue_aubes")
        self.assertEqual(dict(BLOCS[ab.ROUE][1]).get("lancee"), "false")
        self.assertEqual(len(ab.FREINS), 3)
        for p, axe in ab.FREINS:
            self.assertEqual(nom(p), "donjon:planche_station", p)
            self.assertLessEqual(math.dist(p, ab.ROUE), 1.0 + 1e-9)                              # tout contre la roue
            self.assertLess(p[0], ab.MURET_X)
        for p in B["salle"]["noyes"]:
            self.assertGreater(p[0], ab.MURET_X)                                                  # les noyes nagent dans le courant, pas dans la poche
        self.assertEqual(B["courant"]["boite"][0], ab.MURET_X + 1)

    def test_le_piedestal_de_la_penne_est_sur_la_corniche_loin_du_puits_d_entree(self):
        px, py, pz = ab.PIEDESTAL
        self.assertEqual(nom((px, py, pz)), "donjon:colonne_blonde")
        self.assertEqual(py, ab.Y_CORNICHE + 1)
        self.assertTrue(ab.CORNICHE[0] < px < ab.CORNICHE[1] and ab.CORNICHE[2] < pz < ab.CORNICHE[3])
        qx0, qx1, qz0, qz1 = ab.PUITS_ENTREE
        self.assertGreater(math.hypot(min(abs(px - qx0), abs(px - qx1)), min(abs(pz - qz0), abs(pz - qz1))), 4)

    def test_aucune_salle_n_a_de_ciel_ouvert(self):
        for x in range(ab.HALL[0], ab.HALL[1] + 1):
            for z in range(ab.HALL[2], ab.HALL[3] + 1):
                self.assertTrue(any(solide((x, y, z)) for y in range(ab.HAUT - 2, ab.HAUT + 4)), (x, z))

    def test_l_aile_b_n_ecrase_rien_des_autres_parties_de_la_tour(self):
        autres = {}
        for cle, part in PARTS.items():
            if cle not in ("souffles_aile_b", "souffles_retouches"):
                autres.update(part)
        ecrases = [p for p, b in PARTS["souffles_aile_b"].items() if p in autres and autres[p] != AIR and autres[p] != b]
        self.assertEqual(ecrases, [])

    def test_les_cloches_de_rappel_sont_a_leur_place_et_pas_sur_le_trajet_du_vol(self):
        for p in B["rappels"]:
            self.assertEqual(nom(p), "donjon:bouton_carillon")
            self.assertTrue(solide((p[0], p[1] - 1, p[2])), p)


class TestLumiereDeLAileB(unittest.TestCase):
    def test_les_endroits_ou_l_on_se_tient_sont_eclaires_cinq_au_moins(self):
        cases = []
        for boite, y in ((ab.LEVRE, ab.Y_LEVRE), (ab.PERCHOIR, ab.Y_PERCHOIR), (ab.CORNICHE, ab.Y_CORNICHE)):
            x0, x1, z0, z1 = boite
            cases += [(x, y + 1, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
        for zs in ((ab.RIVE_NORD), (ab.RIVE_SUD)):
            cases += [(x, ab.Y_RIVE + 1, z) for x in range(ab.RIVE_X[0], ab.BASSIN_EAU[1] + 1) for z in range(zs[0], zs[1] + 1)]
        cases = [c for c in cases if nom(c) in VIDES]
        sombres = verif.sombres(BLOCS, cases)
        self.assertEqual(sombres, [], sombres[:10])

    def test_la_salle_noyee_est_eclairee_la_ou_l_on_nage(self):
        sx0, sx1, sz0, sz1 = ab.SALLE_15
        cases = [(x, y, z) for x in range(sx0, sx1 + 1) for z in range(sz0, sz1 + 1) for y in (ab.FOND + 1, ab.FOND + 3)]
        cases = [c for c in cases if not solide(c)]                                                # le muret et la roue n'ont pas besoin de lumiere
        sombres = verif.sombres(BLOCS, cases)
        self.assertEqual(sombres, [], sombres[:10])


def pilote_plongeon(xdive, tangage=60):
    """Un joueur qui plane a plat, puis pique vers le perchoir une fois passe `xdive`."""
    return lambda t, p, monte: (90.0, 0.0 if p[0] > xdive else float(tangage), 1)


def vole_la_fosse(monde, z, phase, xdive, v0=0.2):
    fin, trace = sv.vol(monde, (ab.LEVRE[0] - 0.3, ab.Y_LEVRE + 1.0, z), (-v0, -0.1, 0.0), pilote_plongeon(xdive),
                        rabat_actif=lambda t: (t + phase) % CYCLE < ab.CYCLE[0])
    return fin, trace[-1][1], len(trace)


class TestLesVolsDeLAileB(unittest.TestCase):
    def setUp(self):
        self.avec = sv.Monde(BLOCS, [], [], RABATS)
        self.sans = sv.Monde(BLOCS, [], [], [])

    def test_le_cycle_donne_une_fenetre_de_vol_d_au_moins_deux_secondes_depuis_toute_la_levre(self):
        for phase in range(50, 81, 5):                                    # on part 10 a 20 ticks avant la fin du souffle, ou jusqu'a 20 ticks apres
            for xdive in (-74, -76, -78):
                for z in (3.3, 6.5, 9.7):
                    for v0 in (0.0, 0.2):
                        fin, arrive, _ = vole_la_fosse(self.avec, z, phase, xdive, v0)
                        self.assertEqual(fin, "pose", (phase, xdive, z, v0, arrive))
                        self.assertTrue(sur(ab.PERCHOIR, arrive, ab.Y_PERCHOIR + 1), (phase, xdive, z, v0, arrive))

    def test_la_fenetre_dure_plus_de_deux_secondes(self):
        bons = [p for p in range(CYCLE) if all(sur(ab.PERCHOIR, vole_la_fosse(self.avec, z, p, -76, v0)[1], ab.Y_PERCHOIR + 1)
                                               for z in (3.3, 6.5, 9.7) for v0 in (0.0, 0.2))]
        self.assertGreaterEqual(len(bons), 40, bons)

    def test_partir_pendant_que_ca_souffle_jette_au_fond_de_la_fosse(self):
        for phase in (0, 10, 20, 30):
            for z in (3.3, 6.5, 9.7):
                fin, arrive, _ = vole_la_fosse(self.avec, z, phase, -76)
                self.assertFalse(sur(ab.PERCHOIR, arrive, ab.Y_PERCHOIR + 1), (phase, z, arrive))
                self.assertLess(arrive[1], ab.Y_PERCHOIR, (phase, z, arrive))                  # il tombe : le rattrapage le ramene au dernier perchoir

    def test_sans_aucun_courant_qui_rabat_on_ne_se_pose_pas_sur_le_perchoir_en_planant_a_plat(self):
        fin, trace = sv.vol(self.sans, (ab.LEVRE[0] - 0.3, ab.Y_LEVRE + 1.0, 6.5), (-0.2, -0.1, 0.0), lambda t, p, monte: (90.0, 0.0, 1))
        self.assertFalse(fin == "pose" and sur(ab.PERCHOIR, trace[-1][1], ab.Y_PERCHOIR + 1), trace[-1])

    def test_le_bond_de_la_cape_seul_ne_traverse_jamais_le_gouffre(self):
        m = sv.Monde(BLOCS, [], [], [])
        pilote = lambda t, p, monte: (90.0, 0.0, 1)                                              # noqa: E731
        x0, x1, z0, z1 = ab.BASSIN_EAU
        for x in [x0 + 0.3 + k for k in range(0, x1 - x0, 2)]:
            for z in (0.5, 3.0, 6.5, 10.0, 11.5):
                for tangage in (-20, -30, -45):
                    fin, trace = sg.bond_puis_voile(m, (x, ab.Y_EAU + 0.9, z), 90, tangage, pilote, ouvre=None)
                    self.assertFalse(fin == "pose" and sur(ab.CORNICHE, trace[-1], ab.Y_CORNICHE + 1), (x, z, tangage, trace[-1]))

    def test_le_bond_puis_la_voile_ouverte_au_sommet_pose_sur_la_corniche_depuis_le_fond_du_bassin_ouest(self):
        m = sv.Monde(BLOCS, [], [], [])
        pilote = lambda t, p, monte: (90.0, 0.0, 1)                                              # noqa: E731
        x0 = ab.BASSIN_EAU[0]
        for x in (x0 + 0.5, x0 + 2.5, x0 + 5.5, x0 + 10.5):
            for z in (0.5, 3.0, 6.5, 10.0, 11.5):
                for tangage in (-20, -30):
                    fin, trace = sg.bond_puis_voile(m, (x, ab.Y_EAU + 0.9, z), 90, tangage, pilote, ouvre="sommet")
                    self.assertEqual(fin, "pose", (x, z, tangage, trace[-1]))
                    self.assertTrue(sur(ab.CORNICHE, trace[-1], ab.Y_CORNICHE + 1), (x, z, tangage, trace[-1]))

    def test_sans_la_cape_la_paravoile_seule_ne_traverse_pas_le_gouffre_depuis_le_rebord(self):
        for z in (1.5, 6.5, 10.5):
            fin, trace = sv.vol(self.sans, (ab.RIVE_X[0] + 0.5, ab.Y_RIVE + 1.0, z), (-0.2, -0.1, 0.0), lambda t, p, monte: (90.0, 0.0, 1))
            self.assertFalse(fin == "pose" and sur(ab.CORNICHE, trace[-1][1], ab.Y_CORNICHE + 1), (z, trace[-1]))

    def test_les_perchoirs_sont_des_points_de_rattrapage_et_de_reapparition(self):
        cles = list(INFOS["plateformes"])
        for cle in ("fosse_levre", "fosse_perchoir", "fosse_corniche"):
            self.assertIn(cle, cles)
            self.assertIn(f"execute if score @s souffles_perche matches {cles.index(cle) + 1} run tp @s", F["souffles_rattrape"])
        for cle, y in (("fosse_perchoir", ab.Y_PERCHOIR), ("fosse_corniche", ab.Y_CORNICHE), ("fosse_levre", ab.Y_LEVRE)):
            x, py, z, _ = INFOS["plateformes"][cle]["perche"]
            self.assertTrue(solide((math.floor(x), y, math.floor(z))), cle)
            self.assertAlmostEqual(py, y + 1, places=2)

    def test_le_bassin_et_la_salle_noyee_epargnent_le_rattrapage_et_les_autres_endroits_non(self):
        rects = INFOS["bassin"]
        for r in ((ab.BASSIN_EAU[0], ab.BASSIN_EAU[2], ab.BASSIN_EAU[1], ab.BASSIN_EAU[3]), (ab.SALLE_15[0], ab.SALLE_15[2], ab.SALLE_15[1], ab.SALLE_15[3])):
            self.assertIn(r, rects)


# ---------------------------------------------------------------------------------------------------------------- un petit modele du datapack
class Modele:
    """Rejoue les commandes de l'aile B sur un monde minuscule : des scores, quelques cases, et les effets qu'on veut voir."""

    def __init__(self):
        self.score = {}
        self.cases = {}
        self.evenements = []

    def s(self, nom_):
        return self.score.get(nom_, 0)

    def cond(self, texte):
        """Vrai si toutes les conditions de `texte` (de `execute` jusqu'a `run`) tiennent ; rend le reste de la commande."""
        reste = texte
        while True:
            m = re.match(r"(if|unless) score #(\w+) souffles matches (-?\d+)(\.\.(-?\d*))?\s*(.*)", reste)
            if m:
                valeur = self.s(m.group(2))
                bas = int(m.group(3))
                haut = (int(m.group(5)) if m.group(5) else 10 ** 9) if m.group(4) else bas
                ok = bas <= valeur <= haut
                if (m.group(1) == "if") != ok:
                    return None
                reste = m.group(6)
                continue
            m = re.match(r"(if|unless) block (-?\d+ -?\d+ -?\d+) (\S+?)(\[[^\]]*\])?\s+(.*)", reste)
            if m:
                case = self.cases.get(m.group(2), "minecraft:air")
                ok = case.startswith(m.group(3)) and all(p in case for p in (m.group(4)[1:-1].split(",") if m.group(4) else []))
                if (m.group(1) == "if") != ok:
                    return None
                reste = m.group(5)
                continue
            m = re.match(r"(if|unless) entity @a\[[^\]]*\]\s*(.*)", reste)
            if m:
                if m.group(1) == "unless":
                    return None
                reste = m.group(2)                                                                  # un joueur est toujours la
                continue
            if reste.strip() == "run":
                return reste
            raise AssertionError(f"condition que le modele ne sait pas lire : {reste}")

    def lance(self, ligne):
        ligne = ligne.strip()
        if not ligne or ligne.startswith("#"):
            return
        if ligne.startswith("execute "):
            m = re.match(r"execute (.*?) run (.*)$", ligne)
            if m and self.cond(m.group(1) + " run ") is not None:
                self.lance(m.group(2))
            return
        m = re.match(r"scoreboard players set #(\w+) souffles (-?\d+)$", ligne)
        if m:
            self.score[m.group(1)] = int(m.group(2))
            return
        m = re.match(r"setblock (-?\d+ -?\d+ -?\d+) (\S+)$", ligne)
        if m:
            self.cases[m.group(1)] = m.group(2)
            return
        m = re.match(r"fill (\S+ \S+ \S+) (\S+ \S+ \S+) (\S+) replace (\S+)$", ligne)
        if m:
            self.evenements.append(("fill", m.group(3), m.group(4)))
            return
        m = re.match(r"function atelier:(\w+)$", ligne)
        if m:
            for l in F[m.group(1)].splitlines():
                self.lance(l)
            return
        if ligne.startswith("summon "):
            self.evenements.append(("summon", ligne))

    def tick(self):
        """Un tick, pour les seules regles des freins et de la roue (dans l'ordre ou le jeu les lit)."""
        for l in F["souffles_tick"].splitlines():
            if "#freins souffles" in l:
                self.lance(l)


def depart():
    m = Modele()
    roue = txt(B["roue"]["pos"])
    m.cases[roue] = "donjon:roue_aubes[facing=east,lancee=false,fixee=false]"
    for fr in B["freins"]:
        m.cases[txt(fr["pos"])] = "donjon:planche_station[axis=x]"
    m.score["salleb"] = 1
    return m


def coup_de_tourbillon(m, freins_brises):
    """Un tourbillon : il brise les freins a portee ET lance la roue, dans le meme instant (comme dans le mod)."""
    for fr in freins_brises:
        m.cases[txt(fr["pos"])] = "minecraft:water"
    m.cases[txt(B["roue"]["pos"])] = "donjon:roue_aubes[facing=east,lancee=true,fixee=false]"


def clic_droit(m):
    """Un clic droit (comme dans le mod, RoueAubes.cliquer) : des freins encore la, il les brise sans lancer ; sinon il lance la roue."""
    tiennent = [fr for fr in B["freins"] if "planche_station" in m.cases[txt(fr["pos"])]]
    if tiennent:
        for fr in tiennent:
            m.cases[txt(fr["pos"])] = "minecraft:water"
    else:
        m.cases[txt(B["roue"]["pos"])] = "donjon:roue_aubes[facing=east,lancee=true,fixee=false]"


class TestLesFreinsEtLaRoue(unittest.TestCase):
    def test_deux_clics_droits_suffisent_sans_la_cape(self):
        m = depart()
        clic_droit(m)
        m.tick()
        self.assertEqual((m.s("freins"), m.s("roueb")), (1, 0))
        clic_droit(m)
        m.tick()
        self.assertEqual(m.s("roueb"), 1)
        self.assertIn(("fill", "minecraft:water", "donjon:courant_pertuis"), m.evenements)

    def test_un_premier_tourbillon_qui_brise_les_trois_freins_ne_lance_pas_la_roue(self):
        m = depart()
        coup_de_tourbillon(m, B["freins"])
        m.tick()
        self.assertEqual(m.s("freins"), 1)
        self.assertEqual(m.s("roueb"), 0)
        self.assertIn("lancee=false", m.cases[txt(B["roue"]["pos"])])
        self.assertEqual([e for e in m.evenements if e[0] == "fill"], [])                          # le courant tient toujours

    def test_un_second_tourbillon_la_lance_pour_de_bon_et_le_courant_retombe(self):
        m = depart()
        coup_de_tourbillon(m, B["freins"])
        m.tick()
        coup_de_tourbillon(m, [])
        m.tick()
        self.assertEqual(m.s("roueb"), 1)
        self.assertIn("lancee=true", m.cases[txt(B["roue"]["pos"])])
        self.assertIn("fixee=true", m.cases[txt(B["roue"]["pos"])])
        self.assertIn(("fill", "minecraft:water", "donjon:courant_pertuis"), m.evenements)
        self.assertEqual(len([e for e in m.evenements if e[0] == "summon"]), 1)                    # la penne : une seule

    def test_tant_qu_un_frein_tient_la_roue_lancee_est_remise_a_l_arret(self):
        m = depart()
        coup_de_tourbillon(m, B["freins"][:2])
        m.tick()
        self.assertEqual(m.s("freins"), 0)
        self.assertEqual(m.s("roueb"), 0)
        self.assertIn("lancee=false", m.cases[txt(B["roue"]["pos"])])
        coup_de_tourbillon(m, B["freins"][2:])
        m.tick()
        self.assertEqual(m.s("freins"), 1)                                                         # le dernier frein est parti : enfin note
        self.assertEqual(m.s("roueb"), 0)                                                          # mais ce coup-la n'a pas lance la roue
        self.assertIn("lancee=false", m.cases[txt(B["roue"]["pos"])])
        coup_de_tourbillon(m, [])
        m.tick()
        self.assertEqual(m.s("roueb"), 1)

    def test_les_freins_ne_comptent_que_si_quelqu_un_est_dans_la_salle(self):
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_freins_brises"))
        self.assertIn("if score #salleb souffles matches 1", regle)
        self.assertIn(zone(B["salle"]["zone"]), regle)                                             # un morceau de monde decharge ne dirait que « rien n'est la »
        self.assertEqual(regle.count("unless block"), 3)
        for fr in B["freins"]:
            self.assertIn(f"unless block {txt(fr['pos'])} donjon:planche_station", regle)

    def test_la_roue_lancee_ne_tourne_que_si_les_freins_ont_ete_notes_brises(self):
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_roue_lancee"))
        self.assertIn("if score #freins souffles matches 1", regle)
        self.assertIn("if score #roueb souffles matches 0", regle)
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_roue_retenue"))
        self.assertIn("if score #freins souffles matches 0", regle)

    def test_la_remise_a_zero_repose_les_freins_arrete_la_roue_et_remet_le_courant(self):
        reset = lignes("souffles_reset")
        for fr in B["freins"]:
            self.assertIn(f"setblock {txt(fr['pos'])} donjon:planche_station[axis={fr['axe']},waterlogged=true]", reset)
        self.assertIn(f"setblock {txt(B['roue']['pos'])} donjon:roue_aubes[facing=east,lancee=false,fixee=false,phase=0,elan=0,waterlogged=true]", reset)
        x0, y0, z0, x1, y1, z1 = B["courant"]["boite"]
        self.assertIn(f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} donjon:courant_pertuis[facing=east,vitesse=8,waterlogged=true] replace minecraft:water", reset)
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne_b]", reset)

    def test_le_courant_de_la_salle_est_bien_pose_sur_toute_l_eau_entre_le_muret_et_le_puits(self):
        x0, y0, z0, x1, y1, z1 = B["courant"]["boite"]
        self.assertEqual((x0, z0, z1), (ab.MURET_X + 1, ab.SALLE_15[2], ab.SALLE_15[3]))
        self.assertLess(x1, ab.PUITS_ENTREE[0])                                                    # le puits d'entree est en eau calme
        self.assertEqual(y0, ab.FOND + 1)


class TestLogiqueDeLAileB(unittest.TestCase):
    def test_les_courants_de_la_fosse_soufflent_3_s_se_taisent_4_s_et_ne_tournent_que_si_quelqu_un_y_est(self):
        pas = lignes("souffles_rabat_pas")
        self.assertIn("scoreboard players add #rabat souffles 1", pas)
        self.assertIn("execute if score #rabat souffles matches 140.. run scoreboard players set #rabat souffles 0", pas)
        self.assertIn("execute if score #rabat souffles matches 0 run function atelier:souffles_rabat_on", pas)
        self.assertIn("execute if score #rabat souffles matches 60 run function atelier:souffles_rabat_off", pas)
        self.assertEqual((ab.CYCLE[0], sum(ab.CYCLE)), (60, 140))
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_rabat_pas"))
        self.assertIn(zone(B["hall"]), regle)
        self.assertIn("gamemode=!spectator", regle)
        on, off = lignes("souffles_rabat_on"), lignes("souffles_rabat_off")
        for c in B["rabats"]:
            x0, y0, z0, x1, y1, z1 = c["boite"]
            boite = f"{txt((x0, y0, z0))} {txt((x1, y1, z1))}"
            self.assertIn(f"fill {boite} donjon:courant_air[facing=down,force=2] replace minecraft:air", on)
            self.assertIn(f"fill {boite} minecraft:air replace donjon:courant_air", off)                  # les lumieres invisibles restent
        for t in B["temoins"]:
            self.assertIn(f"setblock {txt(t['pos'])} donjon:manche_a_air[facing={t['face']},force=2]", on)
            self.assertIn(f"setblock {txt(t['pos'])} donjon:manche_a_air[facing={t['face']},force=0]", off)

    def test_un_monde_neuf_arrive_en_plein_silence_et_la_remise_a_zero_couche_les_courants(self):
        reset = lignes("souffles_reset")
        self.assertIn("scoreboard players set #rabat souffles 60", reset)
        for c in B["rabats"]:
            x0, y0, z0, x1, y1, z1 = c["boite"]
            self.assertIn(f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} minecraft:air replace donjon:courant_air", reset)
        self.assertLess(reset.index("scoreboard players set #rabat souffles 60"), len(reset))
        zeros = [i for i, l in enumerate(reset) if l == "scoreboard players set #rabat souffles 0"]
        self.assertTrue(zeros and zeros[0] < reset.index("scoreboard players set #rabat souffles 60"), "le zero general vient avant le silence de depart")

    def test_chaque_lieu_est_detecte_une_seule_fois_dans_sa_zone_et_annonce(self):
        cas = (("souffles_fosse_atteinte", "#progb souffles matches 0", B["hall"], "fosse"),
               ("souffles_perchoir_fosse_atteint", "#perchb souffles matches 0", B["perchoir"]["zone"], "perchoir_fosse"),
               ("souffles_corniche_roue_atteinte", "#cornib souffles matches 0", B["corniche"]["zone"], "corniche_roue"),
               ("souffles_salle15_atteinte", "#salleb souffles matches 0", B["salle"]["zone"], "roue_maitresse"))
        for fonction, garde, boite, lieu in cas:
            regle = next(l for l in lignes("souffles_tick") if l.endswith(f"run function atelier:{fonction}"))
            self.assertIn(f"if score {garde}", regle, fonction)
            self.assertIn(zone(boite), regle, fonction)
            self.assertIn("gamemode=!spectator", regle, fonction)
            self.assertIn(f"function atelier:souffles_expl_{lieu}", lignes(fonction), fonction)

    def test_les_deux_perchoirs_posent_un_point_de_reapparition_et_il_est_redonne_a_qui_arrive(self):
        for fonction, cle in (("souffles_perchoir_fosse_atteint", "fosse_perchoir"), ("souffles_corniche_roue_atteinte", "fosse_corniche")):
            x, y, z, lacet = INFOS["plateformes"][cle]["perche"]
            point = " ".join(str(int(v // 1)) for v in ds.monde((x, y, z)))
            self.assertIn(f"spawnpoint @a {point} {lacet}", lignes(fonction))
            self.assertIn("scoreboard players set #aile souffles 2", lignes(fonction))
        arrivee = lignes("souffles_arrivee")
        for flag, cle in (("perchb", "fosse_perchoir"), ("cornib", "fosse_corniche")):
            x, y, z, lacet = INFOS["plateformes"][cle]["perche"]
            point = " ".join(str(int(v // 1)) for v in ds.monde((x, y, z)))
            self.assertIn(f"execute if score #aile souffles matches 2 if score #{flag} souffles matches 1 run spawnpoint @s {point} {lacet}", arrivee)

    def test_deux_noyes_la_premiere_fois_dans_la_salle_noyee(self):
        corps = lignes("souffles_salle15_atteinte")
        noyes = [l for l in corps if l.startswith("summon minecraft:drowned")]
        self.assertEqual(len(noyes), 4)                                        # doubles (Luca, 9/12)
        for l in noyes:
            self.assertIn('Tags:["souffles_noye"]', l)
            self.assertIn("PersistenceRequired:1b", l)
        self.assertIn("kill @e[type=minecraft:drowned,tag=souffles_noye]", lignes("souffles_reset"))

    def test_la_penne_de_cuivre_n_apparait_qu_a_la_roue_lancee_et_s_attrape_a_2_5_blocs(self):
        px, py, pz = B["corniche"]["piedestal"]
        pose = [l for l in lignes("souffles_roue_lancee") if "summon minecraft:item_display" in l]
        self.assertEqual(len(pose), 1)
        self.assertIn('Tags:["souffles_penne_b"]', pose[0])
        self.assertNotIn('Tags:["souffles_penne"]', pose[0])                                     # l'autre penne ne l'efface pas
        self.assertTrue(pose[0].startswith("summon minecraft:item_display " + " ".join(str(v) for v in ds.monde((px + 0.5, py + 1.6, pz + 0.5)))), pose[0])
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_penne_b"))
        self.assertTrue(regle.startswith("execute if score #penneb souffles matches 0 if score #roueb souffles matches 1 if score #t cine matches 0 positioned "), regle)
        self.assertIn("distance=..2.5", regle)
        self.assertIn("gamemode=!spectator", regle)

    def test_prendre_la_penne_de_cuivre_allume_la_seule_lampe_de_cuivre_et_lance_la_cinematique(self):
        corps = lignes("souffles_penne_b")
        self.assertIn("scoreboard players set #penneb souffles 1", corps)
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne_b]", corps)
        self.assertIn("function atelier:souffles_expl_penne_cuivre", corps)
        self.assertIn("scoreboard players operation #libre cine = #t cine", corps)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_b", corps)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:souffles_lampe_cuivre_allume", corps)
        lampes = INFOS["aile_a"]["lampes"]
        allume = lignes("souffles_lampe_cuivre_allume")
        self.assertIn(f"setblock {txt(lampes['cuivre']['verre'])} minecraft:orange_stained_glass", allume)
        self.assertIn(f"setblock {txt(lampes['cuivre']['fond'])} minecraft:sea_lantern", allume)
        for autre in ("azur", "orage"):
            for cle in ("verre", "fond"):
                self.assertFalse([l for l in allume if txt(lampes[autre][cle]) in l], (autre, cle))
        reset = lignes("souffles_reset")
        self.assertIn(f"setblock {txt(lampes['cuivre']['verre'])} minecraft:gray_stained_glass", reset)
        self.assertIn(f"setblock {txt(lampes['cuivre']['fond'])} minecraft:black_concrete", reset)

    def test_la_cinematique_de_la_penne_de_cuivre_allume_la_lampe_en_son_milieu_et_la_montre_sans_rien_devant(self):
        quand = [l for l in lignes("souffles_cine_penne_b") if l.endswith("run function atelier:souffles_lampe_cuivre_allume")]
        self.assertEqual(len(quand), 1, quand)
        t = int(re.search(r"#t cine matches (\d+) run", quand[0]).group(1))
        self.assertTrue(40 <= t <= 120, t)
        self.assertIn("summon minecraft:item_display", F["souffles_cine_debut_penne_b"])
        libres = ("minecraft:air", "minecraft:light", "donjon:nuage", "donjon:lierre_rideau", "donjon:cerisier_grappe", "donjon:racines_pendantes")
        vues = images("penne_b")
        self.assertGreater(len(vues), 60)
        lampe = INFOS["aile_a"]["lampes"]["cuivre"]["verre"]
        but = (lampe[0] + 0.5, lampe[1] + 0.5, lampe[2] + 0.5)
        for x, y, z, lacet, _ in vues:
            self.assertIn(nom((math.floor(x), math.floor(y), math.floor(z))), libres, (x, y, z))
            self.assertTrue(rien_devant((x, y, z), but, lampe), (x, y, z))
        self.assertLess(math.dist(vues[-1][:3], but), 9)
        self.assertGreater(math.dist(vues[0][:3], but), 12)

    def test_les_deux_lampes_font_passer_l_objectif_commun_a_l_etape_20_quelque_soit_l_ordre(self):
        for f in ("souffles_penne_a", "souffles_penne_b"):                       # le compte commun des lampes (voir aile C)
            self.assertIn("function atelier:souffles_lampes_etape", lignes(f), f)
        self.assertIn("execute if score #lampes souffles matches 2 run scoreboard players set #etape souffles 20", lignes("souffles_lampes_etape"))
        # l'aile B n'ecrit jamais dans #etape elle-meme
        for nom_f, corps in F.items():
            if nom_f.startswith(("souffles_rabat", "souffles_fosse", "souffles_perchoir_fosse", "souffles_corniche_roue", "souffles_salle15",
                                 "souffles_roue_", "souffles_freins", "souffles_lampe_cuivre")):
                self.assertNotIn("#etape souffles", corps, nom_f)

    def test_les_cloches_de_rappel_de_l_aile_sont_sur_le_modele_des_autres_etages(self):
        for p in B["rappels"]:
            self.assertIn(f"execute if block {txt(p)} donjon:bouton_carillon[powered=true] positioned {txt(p)} "
                          "as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut", lignes("souffles_tick"))

    def test_aucun_texte_de_l_aile_b_dans_le_chat_et_aucun_objet_donne(self):
        for nom_f in ("souffles_rabat_on", "souffles_rabat_off", "souffles_rabat_pas", "souffles_fosse_atteinte", "souffles_perchoir_fosse_atteint",
                      "souffles_corniche_roue_atteinte", "souffles_salle15_atteinte", "souffles_roue_retenue", "souffles_freins_brises",
                      "souffles_roue_lancee", "souffles_lampe_cuivre_allume", "souffles_penne_b"):
            for l in lignes(nom_f):
                self.assertNotRegex(l, r"(^|run )(give|tellraw|say|msg|tell) ", (nom_f, l))

    def test_l_objectif_de_la_fosse_n_est_montre_qu_a_qui_y_est_et_remplace_celui_du_moment(self):
        objectif = lignes("souffles_objectif")
        debut_b = [i for i, l in enumerate(objectif) if "#progb" in l]
        self.assertEqual(len(debut_b), len(ex.ETAPES_B))
        dernier_commun = max(i for i, l in enumerate(objectif) if "title @a[tag=!cine] actionbar" in l)
        self.assertGreater(min(debut_b), dernier_commun, "la ligne de la Fosse vient apres : c'est elle qui reste affichee")
        for k, i in enumerate(debut_b, start=1):
            self.assertIn(f"matches {k} run", objectif[i])
            self.assertIn(zone(B["hall"]), objectif[i])
            self.assertIn("tag=!cine", objectif[i])
            self.assertIn(ex.ETAPES_B[k - 1], objectif[i])

    def test_les_textes_de_la_fosse_disent_le_but_et_la_raison_sans_solution(self):
        cardinaux = r"\b(nord|sud|ouest|gauche|droite)\b|l'est\b"
        solutions = r"\b(tourbillon|lest[ée]?|d[ée]flecteur|bouton [abcd]|[abcd], [abcd])\b"
        self.assertEqual(len(ex.ETAPES_B), 7)
        for texte in ex.ETAPES_B:
            self.assertIn(" : ", texte)
            self.assertTrue(30 <= len(texte) <= 95, texte)
            self.assertFalse(re.search(cardinaux, texte.lower()), texte)
            self.assertFalse(re.search(solutions, texte.lower()), texte)
        for cle in ("fosse", "perchoir_fosse", "corniche_roue", "roue_maitresse", "freins", "roue_lancee", "penne_cuivre"):
            self.assertIn(cle, ex.LIEUX)
            self.assertIn(f"souffles_expl_{cle}", F)
        for fonction, cle in (("souffles_fosse_atteinte", "fosse"), ("souffles_perchoir_fosse_atteint", "perchoir_fosse"),
                              ("souffles_corniche_roue_atteinte", "corniche_roue"), ("souffles_salle15_atteinte", "roue_maitresse"),
                              ("souffles_freins_brises", "freins"), ("souffles_roue_lancee", "roue_lancee"), ("souffles_penne_b", "penne_cuivre")):
            self.assertIn(f"function atelier:souffles_expl_{cle}", lignes(fonction), fonction)

    def test_l_avancement_de_la_fosse_ne_fait_que_monter(self):
        cas = {"souffles_fosse_atteinte": 1, "souffles_perchoir_fosse_atteint": 2, "souffles_corniche_roue_atteinte": 3, "souffles_salle15_atteinte": 4,
               "souffles_freins_brises": 5, "souffles_roue_lancee": 6, "souffles_penne_b": 7}
        for fonction, valeur in cas.items():
            ecrit = [l for l in lignes(fonction) if "#progb" in l]
            self.assertTrue(ecrit, fonction)
            for l in ecrit:
                m = re.search(r"matches (\d+)\.\.(\d+) run scoreboard players set #progb souffles (\d+)", l)
                if m:
                    self.assertEqual(int(m.group(3)), valeur, l)
                    self.assertEqual(int(m.group(2)), valeur - 1, l)                              # jamais en arriere : on n'ecrase que ce qui est plus bas

    def test_les_compteurs_de_l_aile_sont_remis_a_zero_avec_le_reste(self):
        reset = lignes("souffles_reset")
        for c in ("aile", "progb", "perchb", "cornib", "salleb", "freins", "roueb", "penneb"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", reset, c)


if __name__ == "__main__":
    unittest.main()
