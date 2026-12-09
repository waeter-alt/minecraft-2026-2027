# [claude-build]
"""La Tour des Souffles, version 3 (la tour de l'escalier, la Citerne Haute, la galerie, le Carillon) : la forme des salles, la regle du
bond de la cape puis du grappin (simulee), le parcours controle sur les blocs poses, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_etage2
"""
import math
import sys
import unittest
from unittest import mock
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import souffles_etage1 as e1  # noqa: E402
import souffles_etage2 as e2  # noqa: E402
import souffles_etage3 as e3  # noqa: E402
import souffles_grappin as grappin  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
import re  # noqa: E402

import donjon_souffles as ds  # noqa: E402
import souffles_explications  # noqa: E402
from test_souffles import BLOCS, F, INFOS, PARTS, lignes, nom, pres  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
MARGE_MAIN = 4.5
ANCRES = [tuple(a) for a in INFOS["ancres"]]


def vide(c):
    return nom(c) in VIDES


def eau(c):
    return nom(c) in ("minecraft:water", "donjon:courant_pertuis") or (c in BLOCS and dict(BLOCS[c][1]).get("waterlogged") == "true")


class TestPorteEtTour(unittest.TestCase):
    def test_la_porte_d_etain_est_au_sud_fermee_et_l_ancienne_n_est_plus_une_porte(self):
        x, y, z = e2.PORTE_SALLE
        self.assertEqual(dict(BLOCS[(x, y, z)][1])["half"], "lower")
        self.assertEqual((nom((x, y, z)), nom((x, y + 1, z))), ("minecraft:iron_door", "minecraft:iron_door"))
        self.assertEqual(dict(BLOCS[(x, y, z)][1])["open"], "false")
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "minecraft:iron_door" and p[0] == -24 and p[1] < 30])         # l'ancienne, a l'est
        for dx in (-1, 1):
            self.assertEqual(nom((x + dx, y, z)), "minecraft:waxed_copper_block")
        for xx in range(e2.PORTE_X[0], e2.PORTE_X[1] + 1):
            for yy in range(21, 24):
                for zz in (19, 20, 21):
                    self.assertTrue(vide((xx, yy, zz)), (xx, yy, zz))

    def test_la_tour_monte_de_32_blocs_par_64_demi_marches_de_la_porte_a_l_embarcadere(self):
        self.assertEqual(e2.HAUT_TOUR, 53)
        tour = e2.tour_de_la_vis()
        self.assertEqual(len(tour), 16)
        self.assertEqual(tour[0], (-30, 22))                                                    # au pied de la porte
        vu = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=(-30, 21, 22), evenements=False)
        self.assertIn((-37, e2.PIEDS2, 27), vu)
        self.assertIn((-32, e2.PIEDS2, 22), vu)
        self.assertEqual(max(c[1] for c in vu if -33 <= c[0] <= -27 and 21 <= c[2] <= 27), e2.PIEDS2)

    def test_la_cle_d_etain_est_ce_qui_ouvre_la_porte(self):
        sans = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, evenements=("la grille de la galerie", "la grille de l'escalier",
                                                                                   "la grille de l'anneau"))
        self.assertFalse([c for c in sans if c[0] < -33 and c[1] >= 44][:5])                      # rien de l'etage 2 sans la porte


class TestCiterne(unittest.TestCase):
    def test_un_bassin_de_8_de_fond_sous_une_voute_basse_et_un_courant_qui_repousse_vers_l_embarcadere(self):
        for x in (-67, -50, -41):
            for z in (23, 36, 48):
                for y in range(e2.EAU[0], e2.EAU[1] + 1):
                    self.assertEqual(nom((x, y, z)), "donjon:courant_pertuis", (x, y, z))
                    self.assertEqual(dict(BLOCS[(x, y, z)][1])["facing"], "east")
                    self.assertGreaterEqual(int(dict(BLOCS[(x, y, z)][1])["vitesse"]), 8)
                for y in range(e2.EAU[1] + 1, e2.VOUTE):
                    self.assertTrue(vide((x, y, z)), (x, y, z))                                  # trois blocs d'air sous la voute
                self.assertNotIn(nom((x, e2.VOUTE, z)), VIDES)
                self.assertNotIn(nom((x, e2.FOND, z)), VIDES)
        self.assertEqual(e2.EAU[1] - e2.EAU[0] + 1, 8)

    def test_la_cheminee_est_une_eau_calme_de_8_sur_8_a_ciel_ouvert_jusqu_au_toit(self):
        x0, x1, z0, z1 = e2.CHEMINEE
        self.assertEqual((x1 - x0 + 1, z1 - z0 + 1), (8, 8))
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(e2.EAU[0], e2.EAU[1] + 1):
                    self.assertEqual(nom((x, y, z)), "minecraft:water", (x, y, z))               # calme : aucun courant
                for y in range(e2.EAU[1] + 1, e2.HAUT_CHEMINEE):
                    self.assertTrue(vide((x, y, z)), (x, y, z))
        for z in range(z0, z1 + 1):                                                                # la paroi du bassin est percee sur toute la largeur
            for y in range(e2.EAU[0], e2.VOUTE):
                self.assertIn(nom((e2.MUR_CHEMINEE, y, z)), ("minecraft:water", "minecraft:air", "minecraft:light"), (y, z))

    def test_la_cheminee_est_fermee_a_l_est_au_dessus_de_la_voute(self):
        for z in range(e2.CHEMINEE[2], e2.CHEMINEE[3] + 1):
            for y in range(e2.VOUTE, e2.HAUT_CHEMINEE + 1):
                self.assertFalse(vide((e2.MUR_CHEMINEE, y, z)), (y, z))

    def test_la_corniche_est_11_blocs_au_dessus_de_l_eau_et_l_ancrage_a_3_5_de_haut_et_du_bord(self):
        surface_eau = e2.EAU[1] + 1
        self.assertEqual(e2.CORNICHE + 1 - surface_eau, 11)
        ax, ay, az = e2.ANCRE_CITERNE
        self.assertEqual(nom(e2.ANCRE_CITERNE), "donjon:ancrage")
        self.assertEqual(ay + 0.5 - (e2.CORNICHE + 1), 3.5)
        self.assertEqual(az + 0.5 - e2.ALCOVE[2], 3.5)
        for x in range(e2.ALCOVE[0], e2.ALCOVE[1] + 1):
            for z in range(e2.ALCOVE[2], e2.ALCOVE[3] + 1):
                self.assertNotIn(nom((x, e2.CORNICHE, z)), VIDES)
                self.assertTrue(vide((x, e2.CORNICHE + 1, z)) and vide((x, e2.CORNICHE + 2, z)))
        self.assertIn(e2.ANCRE_CITERNE, INFOS["ancres"])

    def test_un_bond_de_la_cape_ne_suffit_pas_pour_la_corniche(self):
        monde = grappin.monde(BLOCS)
        x0, x1, z0, z1 = e2.CHEMINEE
        for tangage in (-90, -75, -60, -45):
            for z in (z0 + 0.5, z0 + 3.5, z1 - 0.5):
                trace = grappin.bond(monde, ((x0 + x1 + 1) / 2, 52.9, z), 0, tangage)
                apex = max(p[1] for p in trace)
                self.assertGreater(apex, 52.9 + 7.5)                                                 # un bond de 8
                self.assertLess(apex, e2.CORNICHE + 1 - 1.5)                                         # mais 11 blocs, c'est trop haut

    def test_l_ancrage_est_cache_depuis_l_eau_partout_dans_la_cheminee(self):
        monde = grappin.monde(BLOCS)
        x0, x1, z0, z1 = e2.CHEMINEE
        centre = tuple(v + 0.5 for v in e2.ANCRE_CITERNE)
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for pieds in (51.6, 52.3, 52.9):
                    self.assertIsNone(grappin.accroche(monde, (x + 0.5, pieds, z + 0.5), centre, ANCRES), (x, z, pieds))

    def test_au_sommet_du_bond_le_grappin_porte_sur_la_corniche_depuis_la_cheminee(self):
        monde = grappin.monde(BLOCS)
        x0, x1, z0, z1 = e2.CHEMINEE
        reussis, total, fenetres = 0, 0, []
        for x in (x0 + 1.5, (x0 + x1 + 1) / 2, x1 - 0.5):
            for z in (z0 + 0.5, z0 + 2.5, z0 + 4.5):
                for pieds in (52.3, 52.9):
                    total += 1
                    arrivee = verif.bond_et_grappin(monde, (x, pieds, z), e2.ANCRE_CITERNE, ANCRES)
                    if arrivee:
                        reussis += 1
                        (ax, ay, az), tick = arrivee
                        self.assertAlmostEqual(ay, e2.CORNICHE + 1, delta=0.05)
                        self.assertTrue(e2.ALCOVE[0] <= ax <= e2.ALCOVE[1] + 1 and az > e2.ALCOVE[2] + 0.9, (x, z, arrivee))
                        self.assertGreater(tick, 1)
        self.assertGreaterEqual(reussis, 0.8 * total, (reussis, total))
        # la fenetre de tir d'un bond tout droit vers le haut : assez longue pour viser (a juger en jeu)
        trace = grappin.bond(monde, (-72.5, 52.5, z0 + 1.5), 0, -90)
        centre = tuple(v + 0.5 for v in e2.ANCRE_CITERNE)
        fenetre = [k for k in range(1, len(trace)) if grappin.accroche(monde, trace[k], centre, ANCRES) is not None]
        self.assertGreaterEqual(len(fenetre), 10)

    def test_trois_noyes_dans_l_eau_et_un_coffre_immerge_dans_une_niche(self):
        self.assertEqual(len(e2.NOYES), 3)
        for p in e2.NOYES:
            self.assertTrue(eau(p), p)
        self.assertEqual(nom(e2.NICHE), "minecraft:chest")
        self.assertEqual(dict(BLOCS[e2.NICHE][1])["waterlogged"], "true")
        self.assertTrue(eau((e2.NICHE[0], e2.NICHE[1], e2.NICHE[2] + 1)))                          # de l'eau devant la niche
        nx, ny, nz = e2.NICHE
        self.assertEqual(nom((nx, ny + 1, nz)), "minecraft:water")                       # sous un bloc plein, le coffre ne s'ouvre pas
        for autour in ((nx, ny + 1, nz - 1), (nx - 1, ny + 1, nz), (nx + 1, ny + 1, nz), (nx, ny + 2, nz)):
            self.assertNotIn(nom(autour), ("minecraft:air", "minecraft:water", "minecraft:light"), autour)       # l'eau ne fuit pas


class TestGalerieEtCarillon(unittest.TestCase):
    def test_la_galerie_descend_d_un_demi_bloc_par_colonne_de_64_a_51(self):
        z = e2.GALERIE_Z[0] + 1
        hauteurs = []
        for i in range(e2.GALERIE_COLONNES):
            x = e2.GALERIE_X0 + i
            y = next(y for y in range(70, 40, -1) if nom((x, y, z)) in ("minecraft:smooth_quartz_slab", "minecraft:smooth_quartz",
                                                                       "donjon:pierre_blonde", "donjon:carreaux_bassin"))
            haut = dict(BLOCS[(x, y, z)][1]).get("type")
            hauteurs.append(y + (0.5 if haut == "bottom" else 1.0))
        self.assertEqual(hauteurs[0], 64.0)
        self.assertEqual(hauteurs[-1], 51.0)
        for a, b in zip(hauteurs, hauteurs[1:]):
            self.assertEqual(a - b, 0.5)

    def test_de_la_corniche_on_marche_jusqu_au_carillon_et_sa_porte_est_ouverte(self):
        vu = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=(-72, 64, 43), evenements=False)
        self.assertIn((-45, e2.PIEDS_C, 57), vu)
        self.assertIn((-73, 64, 52), vu)                                                           # le palier a la sortie du couloir
        self.assertIn((-46, e2.PIEDS_C, 52), vu)                                                   # le bas de la galerie
        for x in range(e2.PORTE_C[0], e2.PORTE_C[1] + 1):                                          # la porte : trois blocs de haut, rien devant (garde-corps compris)
            for z in range(e2.GALERIE_Z[0], e2.CARILLON[2] + 3):
                for y in range(e2.PIEDS_C, e2.PIEDS_C + 3):
                    self.assertTrue(vide((x, y, z)), (x, y, z))
        self.assertFalse([c for c in vu if c[1] <= 50 and c[2] >= 51 and c[2] <= 54][:5])         # sans tomber de la galerie

    def test_un_mur_borde_la_galerie_au_nord_la_ou_elle_domine_le_toit_avec_des_jours_pour_voir(self):
        z = e2.CITERNE[3]
        jours = 0
        for x in range(e2.MUR_CHEMINEE, -52):
            marche = max(y for y in range(40, 70) if nom((x, y, z + 1)) == "minecraft:smooth_quartz_slab")
            # quatre blocs a partir de la marche : un saut en biais depuis une marche plus haute ne passe pas par-dessus
            for y in range(e2.VOUTE + 2, marche + 5):
                self.assertFalse(vide((x, y, z)), (x, y, z))
            jours += nom((x, marche + 2, z)) == "donjon:garde_corps"
        self.assertGreaterEqual(jours, 8)

    def test_le_carillon_fait_40_sur_27_avec_quatre_piliers_de_6_un_bouton_et_un_ancrage_chacun(self):
        x0, x1, z0, z1 = e2.CARILLON
        self.assertEqual((x1 - x0 - 1, z1 - z0 - 1), (40, 27))
        self.assertEqual(len(e2.PILIERS), 4)
        for (cx, cz), bouton in zip(e2.PILIERS, INFOS["etage2"]["carillon"]["boutons"]):
            sommet = e2.PIEDS_C + e2.HAUT_PILIER
            self.assertEqual(sommet - e2.PIEDS_C, 6)
            self.assertEqual(nom(bouton), "donjon:bouton_carillon")
            self.assertEqual(dict(BLOCS[bouton][1])["rappel"], "false")
            self.assertNotIn(nom((bouton[0], bouton[1] - 1, bouton[2])), VIDES)
            ancre = (cx, sommet + 3, cz)
            self.assertEqual(nom(ancre), "donjon:ancrage")
            self.assertEqual(ancre[1] + 0.5 - sommet, 3.5)
            self.assertIn(ancre, INFOS["ancres"])
            for dy in range(e2.HAUT_PILIER):
                self.assertNotIn(nom((cx, e2.PIEDS_C + dy, cz)), VIDES)                            # sans escalier : un pilier plein
            for dx, dz in ((3, 0), (0, 3), (-3, 0), (0, -3)):
                self.assertTrue(vide((cx + dx, e2.PIEDS_C, cz + dz)))

    def test_chaque_pilier_se_gagne_au_grappin_depuis_le_sol_a_distance_mais_pas_a_son_pied(self):
        """A son pied, la traction (tout droit) bute sur le flanc du pilier : il faut tirer de 7 blocs au moins, pour passer son bord."""
        monde = grappin.monde(BLOCS)
        for cx, cz in e2.PILIERS:
            sommet = e2.PIEDS_C + e2.HAUT_PILIER
            ancre = (cx, sommet + 3, cz)
            loin, pres_, tentes = 0, 0, 0
            for dx, dz in ((8, 0), (-8, 0), (0, 8), (0, -8), (6, 6), (-6, 6), (6, -6), (-6, -6), (9, 0), (-9, 0), (0, 9), (0, -9)):
                if not vide((cx + dx, e2.PIEDS_C, cz + dz)) or nom((cx + dx, e2.SOL_C, cz + dz)) in VIDES:
                    continue
                tentes += 1
                r = grappin.tir(monde, (cx + dx + 0.5, float(e2.PIEDS_C), cz + dz + 0.5), tuple(v + 0.5 for v in ancre), ANCRES)
                ax, ay, az = r["pieds"]
                loin += r["fin"] == "pose" and abs(ay - sommet) < 0.05 and abs(ax - cx) <= 2.5 and abs(az - cz) <= 2.5
            self.assertGreaterEqual(tentes, 4, (cx, cz))
            self.assertEqual(loin, tentes, (cx, cz))
            for dx, dz in ((4, 0), (0, 4), (-4, 0), (0, -4)):                                          # au pied : on bute
                if vide((cx + dx, e2.PIEDS_C, cz + dz)):
                    r = grappin.tir(monde, (cx + dx + 0.5, float(e2.PIEDS_C), cz + dz + 0.5), tuple(v + 0.5 for v in ancre), ANCRES)
                    pres_ += r["fin"] == "pose" and abs(r["pieds"][1] - sommet) < 0.05
            self.assertEqual(pres_, 0, (cx, cz))

    def test_cinq_fanions_au_repos_sur_des_mats_et_un_seul_coffre_vide_pour_la_cle_du_nid(self):
        self.assertEqual(len(e2.FANIONS_X), 5)
        for x in e2.FANIONS_X:
            p = (x, e2.PIEDS_C + 3, e2.FANIONS_Z)
            self.assertEqual(nom(p), "donjon:manche_a_air")
            self.assertEqual(dict(BLOCS[p][1])["force"], "0")
            self.assertNotIn(nom((x, p[1] - 1, p[2])), VIDES)
        self.assertTrue(vide(e2.COFFRE_NID))                                                       # le coffre apparait a la reussite
        self.assertEqual(nom(e2.PORTE_NID), "minecraft:iron_door")                                 # la porte du Nid : scellee
        self.assertEqual(dict(BLOCS[e2.PORTE_NID][1])["open"], "false")

    def test_l_alcove_haute_existe_avec_un_coffre_mais_reste_hors_de_portee_sans_la_paravoile(self):
        ax0, ax1, az0, az1 = e2.ALCOVE_HAUTE
        coffre = (ax0 + 1, 61, (az0 + az1) // 2)
        self.assertEqual(nom(coffre), "minecraft:chest")
        self.assertEqual(nom((ax0 + 1, 60, coffre[2])) not in VIDES, True)
        tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        self.assertFalse([c for c in tout if ax0 <= c[0] <= ax1 and az0 <= c[2] <= az1 and 61 <= c[1] <= 65][:3])         # (le toit est a 67)


class TestParcoursDeLEtage2(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.sans_cape = verif.atteindre(BLOCS, INFOS, grappin=True, cape=False)
        cls.sans_grappin = verif.atteindre(BLOCS, INFOS, grappin=False, cape=True)

    def _perche(self, cle):
        return tuple(math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])

    def test_avec_le_grappin_et_la_cape_on_va_de_la_chambre_des_rotors_au_carillon(self):
        for cle in ("chambre", "embarcadere", "corniche_citerne", "carillon"):
            self.assertIn(self._perche(cle), self.tout, cle)
        for p in INFOS["etage2"]["carillon"]["boutons"]:
            self.assertTrue(pres(self.tout, p, MARGE_MAIN), p)
        self.assertTrue(pres(self.tout, e2.NICHE, MARGE_MAIN))

    def test_on_ne_monte_jamais_sur_le_toit_de_la_citerne(self):
        def sur_le_toit(vu):
            return sorted(c for c in vu if e2.MUR_CHEMINEE <= c[0] <= e2.CITERNE[1] and e2.CITERNE[2] <= c[2] < e2.CITERNE[3]
                          and c[1] >= e2.VOUTE + 2)
        a_pied = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=(-72, 64, 43), evenements=False)
        self.assertEqual(sur_le_toit(a_pied)[:5], [])
        # tout le parcours jusqu'au Carillon : sans la porte du Nid, car de l'Aire on peut encore se laisser tomber sur ce toit
        jusqu_au_carillon = verif.atteindre(BLOCS, INFOS, evenements=["la grille de la galerie", "la grille de l'escalier", "la grille de l'anneau",
                                                                      "la porte d'etain", "le bond de la cape"])
        self.assertIn(self._perche("carillon"), jusqu_au_carillon)
        self.assertEqual(sur_le_toit(jusqu_au_carillon)[:5], [])

    def test_sans_la_cape_on_ne_passe_ni_le_courant_ni_les_roues(self):
        self.assertFalse([c for c in self.sans_cape if c[1] >= 36][:5])

    def test_sans_le_grappin_on_n_arrive_jamais_au_carillon(self):
        self.assertNotIn(self._perche("carillon"), self.sans_grappin)
        self.assertFalse([c for c in self.sans_grappin if c[1] >= 44][:5])

    def test_sans_la_cape_le_bond_n_a_pas_lieu_et_la_corniche_reste_hors_de_portee(self):
        self.assertNotIn(self._perche("corniche_citerne"), self.sans_cape)

    def test_le_courant_de_la_citerne_ne_se_remonte_pas_a_la_nage_sans_etre_leste(self):
        """Avec la cape (lest), on marche au fond contre le courant ; le BFS le sait deja. Sans fond sous les pieds, on est ramene."""
        monde = verif._Terrain(BLOCS)
        c, n = (-50, 50, 30), (-51, 50, 30)                                                        # un pas vers l'ouest, a mi-eau
        self.assertTrue(verif._contre_le_courant(monde, c, n))
        self.assertFalse(verif._contre_le_courant(monde, n, c))
        self.assertTrue(monde.plein((-50, e2.FOND, 30)))


# ------------------------------------------------------------------------------------------------ la logique de l'etage 2
def mondial(p):
    return tuple(ds.monde(p))


def texte(p):
    return " ".join(map(str, mondial(p)))


class Carillon:
    """Rejoue les fonctions du Carillon sur un monde fait des seuls scores, manches a air et boutons qu'elles touchent. Une commande
    inconnue fait echouer le test."""

    def __init__(self):
        self.score = {("#deux", "souffles"): 2}
        self.manches = {}
        self.boutons = {}
        self.scene = 0
        self.coffres = 0

    def valeur(self, nom_, objectif="souffles"):
        return self.score.get((nom_, objectif), 0)

    def condition(self, texte_):
        reste = texte_.strip()
        while reste:
            m = (re.match(r"(if|unless) score (#\w+) (\w+) matches (-?\d+)\s*", reste) or
                 re.match(r"(if|unless) block (-?\d+) (-?\d+) (-?\d+) donjon:bouton_carillon\[powered=(true|false)\]\s*", reste))
            if not m:
                raise AssertionError(f"condition inconnue : {reste}")
            if m.group(3) in ("souffles", "cine") and m.group(2).startswith("#"):
                vrai = self.valeur(m.group(2), m.group(3)) == int(m.group(4))
            else:
                vrai = self.boutons.get(tuple(int(v) for v in m.groups()[1:4]), False) == (m.group(5) == "true")
            if vrai != (m.group(1) == "if"):
                return False
            reste = reste[m.end():]
        return True

    def jouer(self, fonction):
        for ligne in lignes(fonction):
            self.cmd(ligne)

    def cmd(self, ligne):
        m = re.fullmatch(r"execute (.*?) run (.*)", ligne)
        if m:
            if self.condition(m.group(1)):
                self.cmd(m.group(2))
            return
        m = re.fullmatch(r"function atelier:(\w+)", ligne)
        if m:
            if m.group(1) == "souffles_cine_debut_carillon":
                self.scene += 1
            elif m.group(1) == "souffles_coffre_nid":
                self.coffres += 1
            elif not m.group(1).startswith(("souffles_cine_", "souffles_expl_")):
                self.jouer(m.group(1))
            return
        m = re.fullmatch(r"scoreboard players (set|add) (#\w+) souffles (-?\d+)", ligne)
        if m:
            cle = (m.group(2), "souffles")
            self.score[cle] = int(m.group(3)) if m.group(1) == "set" else self.valeur(*cle) + int(m.group(3))
            return
        m = re.fullmatch(r"scoreboard players operation (#\w+) souffles %= #deux souffles", ligne)
        if m:
            self.score[(m.group(1), "souffles")] = self.valeur(m.group(1)) % 2
            return
        m = re.fullmatch(r"setblock (-?\d+) (-?\d+) (-?\d+) donjon:manche_a_air\[facing=east,force=(\d)\]", ligne)
        if m:
            self.manches[tuple(int(v) for v in m.groups()[:3])] = int(m.group(4))
            return
        if ligne.startswith(("playsound ", "particle ", "scoreboard players operation #libre cine")):
            return
        raise AssertionError(f"commande inconnue : {ligne}")

    def appuyer(self, bouton, ticks=3):
        p = mondial(INFOS["etage2"]["carillon"]["boutons"][bouton])
        self.boutons[p] = True
        for _ in range(ticks):
            self.jouer("souffles_carillon_tick")
        self.boutons[p] = False
        self.jouer("souffles_carillon_tick")

    def au_vent(self):
        return {i for i, p in enumerate(INFOS["etage2"]["carillon"]["fanions"]) if self.manches.get(mondial(p)) == 2}


class TestLogiqueEtage2(unittest.TestCase):
    def test_la_porte_d_etain_s_ouvre_pour_qui_porte_la_cle_tout_pres_et_se_referme_a_la_remise_a_zero(self):
        bas, haut = INFOS["etage2"]["porte"]["cases"]
        tick = lignes("souffles_tick")
        ligne = next(l for l in tick if l.endswith("function atelier:souffles_porte_etain"))
        self.assertIn("execute if score #etain souffles matches 0 positioned", ligne)
        self.assertIn('nbt={Inventory:[{id:"donjon:cle_etain"}]}', ligne)
        self.assertIn("distance=..3.5", ligne)
        ouvre = lignes("souffles_porte_etain")
        reset = lignes("souffles_reset")
        for corps, ouverte in ((ouvre, "true"), (reset, "false")):
            sequence = [f"setblock {texte(haut)} minecraft:air", f"setblock {texte(bas)} minecraft:air",
                        f"setblock {texte(bas)} minecraft:iron_door[facing=north,half=lower,hinge=left,open={ouverte},powered=false]",
                        f"setblock {texte(haut)} minecraft:iron_door[facing=north,half=upper,hinge=left,open={ouverte},powered=false]"]
            debut = corps.index(sequence[0])
            self.assertEqual(corps[debut:debut + 4], sequence)          # les deux moities retirees d'abord : sinon le jeu refuse de les poser
        self.assertIn("scoreboard players set #etain souffles 1", ouvre)
        self.assertIn("scoreboard players set #etain souffles 0", reset)

    def test_la_remise_a_zero_reprend_les_cles_et_redonne_l_equipement_de_depart(self):
        reset = lignes("souffles_reset")                   # sinon les portes s'ouvrent toutes seules a la partie suivante
        for ligne in ("clear @a donjon:cle_etain", "clear @a donjon:cle_nid", "tag @a remove souffles_kit_v1"):
            self.assertIn(ligne, reset)

    def test_la_citerne_une_fois_trois_noyes_et_la_cinematique(self):
        corps = lignes("souffles_citerne_atteinte")
        self.assertEqual(len([l for l in corps if l.startswith("summon minecraft:drowned ")]), 6)
        self.assertIn("scoreboard players set #citerne souffles 1", corps)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_citerne", corps)
        self.assertTrue(any(l.startswith("execute if score #citerne souffles matches 0 if entity @a[") for l in lignes("souffles_tick")))

    def test_le_carillon_une_fois_deux_squelettes_et_une_brise(self):
        corps = lignes("souffles_carillon_atteint")
        self.assertEqual(len([l for l in corps if l.startswith("summon minecraft:skeleton ")]), 4)
        self.assertEqual(len([l for l in corps if l.startswith("summon minecraft:breeze ")]), 2)
        for l in corps:
            if "skeleton" in l:
                self.assertIn("minecraft:unbreakable", l)
                self.assertIn('HandItems:[{id:"minecraft:bow",count:1,components:{"minecraft:unbreakable":{}}},{}]', l)
        self.assertIn("scoreboard players set #carillon souffles 1", corps)

    def test_les_fanions_commencent_mous_et_chaque_appui_bascule_ses_fanions_dans_n_importe_quel_ordre(self):
        self.assertEqual(Carillon().au_vent(), set())
        for ordre in ((0, 2, 3), (3, 2, 0), (2, 0, 3)):
            jeu = Carillon()
            jeu.jouer("souffles_fanions")
            for b in ordre:
                jeu.appuyer(b)
            self.assertEqual(jeu.au_vent(), {0, 1, 2, 3, 4}, ordre)
            self.assertEqual(jeu.scene, 1, ordre)

    def test_pour_toute_suite_d_appuis_jusqu_a_six_les_fanions_suivent_le_dossier_et_la_reussite_n_arrive_qu_une_fois(self):
        import itertools
        import souffles_carillon as car
        reussies = 0
        for n in range(0, 6):
            for suite in itertools.product(range(4), repeat=n):
                jeu = Carillon()
                for b in suite:
                    jeu.appuyer(b)
                self.assertEqual(jeu.au_vent(), car.fanions(suite), suite)
                self.assertEqual(jeu.scene, 1 if car.fanions(suite) == set(range(5)) or jeu.valeur("#nid") else 0, suite)
                self.assertLessEqual(jeu.scene, 1, suite)
                reussies += jeu.scene
        self.assertGreater(reussies, 0)

    def test_un_bouton_garde_enfonce_plusieurs_ticks_ne_bascule_qu_une_fois(self):
        jeu = Carillon()
        jeu.appuyer(1, ticks=10)
        self.assertEqual(jeu.au_vent(), {0, 1, 2})
        jeu.appuyer(1, ticks=1)
        self.assertEqual(jeu.au_vent(), set())

    def test_la_reussite_apres_avoir_reussi_puis_defait_ne_relance_pas_la_scene(self):
        jeu = Carillon()
        for b in (0, 2, 3):
            jeu.appuyer(b)
        jeu.appuyer(3)
        jeu.appuyer(3)
        self.assertEqual(jeu.scene, 1)
        self.assertEqual(jeu.au_vent(), {0, 1, 2, 3, 4})

    def test_le_coffre_de_la_cle_du_nid_et_la_remise_a_zero(self):
        coffre = lignes("souffles_coffre_nid")[0]
        self.assertIn(f"setblock {texte(e2.COFFRE_NID)} minecraft:chest[facing=north]", coffre)
        self.assertIn('id:"donjon:cle_nid",count:1', coffre)
        reset = lignes("souffles_reset")
        for attendu in ("function atelier:souffles_fanions", f"setblock {texte(e2.COFFRE_NID)} minecraft:air"):
            self.assertIn(attendu, reset)
        for c in ("etain", "citerne", "carillon", "nid", "bA", "bB", "bC", "bD", "f0", "f1", "f2", "f3", "f4"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", reset)
        self.assertIn("scoreboard players set #deux souffles 2", lignes("souffles_charger"))

    def test_objectifs_de_l_etage_2_et_points_de_reapparition(self):
        textes = re.findall(r'title @a\[tag=!cine\] actionbar \{"text":"([^"]+)"', F["souffles_objectif"])
        self.assertEqual(textes[7:11], list(souffles_explications.ETAPES[7:11]))
        arrivee = lignes("souffles_arrivee")
        self.assertTrue(any(l.startswith("execute if score #etape souffles matches 8.. run spawnpoint @s") for l in arrivee))
        self.assertTrue(any(l.startswith("execute if score #etape souffles matches 9.. run spawnpoint @s") for l in arrivee))

    def test_la_cloche_de_rappel_du_carillon_ramene_aux_soufflets_et_deux_scenes_de_plus(self):
        p = texte(INFOS["etage2"]["carillon"]["rappels"][0])
        self.assertIn(f"execute if block {p} donjon:bouton_carillon[powered=true] positioned {p} as @a[distance=..4,gamemode=!spectator] "
                      "run function atelier:souffles_rappel_haut", lignes("souffles_tick"))
        for s in ("citerne", "carillon"):
            self.assertIn(f"souffles_cine_debut_{s}", F)
            self.assertIn(f"souffles_cine_{s}", F)
        self.assertIn("function atelier:souffles_coffre_nid", F["souffles_cine_carillon"])


class TestClochesDeRappel(unittest.TestCase):
    """Luca (2/12) : on ne sait pas a quoi servent les cloches de rappel. Elles restent, et disent ou elles ramenent."""

    CLOCHES = (("souffles_rappel", "Tu reviens au fond du Puits"), ("souffles_rappel_haut", "Tu reviens dans la salle des soufflets"))

    def test_chaque_cloche_sonne_a_sa_place_puis_dit_ou_elle_ramene(self):
        for fonction, message in self.CLOCHES:
            corps = lignes(fonction)
            tp = next(i for i, ligne in enumerate(corps) if ligne.startswith("tp @s "))
            son_avant = next(i for i, ligne in enumerate(corps) if ligne.startswith("playsound minecraft:block.bell.use block @a ~ ~ ~"))
            self.assertLess(son_avant, tp, fonction)                                                # on l'entend a la cloche, avant de partir
            texte_ = f'title @s actionbar {{"text":"{message}","color":"gold"}}'
            self.assertIn(texte_, corps, fonction)
            self.assertGreater(corps.index(texte_), tp, fonction)                                   # le message arrive avec le joueur
            self.assertIn("execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2", corps[tp:], fonction)

    def test_les_messages_ne_donnent_aucune_solution_ni_point_cardinal(self):
        for _, message in self.CLOCHES:
            self.assertFalse(re.search(r"\b(nord|sud|ouest|gauche|droite)\b|l'est\b", message.lower()), message)


class TestToitHorsParcours(unittest.TestCase):
    """Le toit de la Citerne et le dessus de la tour : qui s'y pose (en sautant de l'Aire, en planant) est renvoye au dernier perchoir.
    Les boites sont relues dans les commandes du tick, en coordonnees du monde."""

    @classmethod
    def setUpClass(cls):
        cls.regles = [l for l in lignes("souffles_tick") if "unless entity @s[x=" in l and l.endswith("run function atelier:souffles_rattrape")]
        motif = re.compile(r"x=(-?\d+),y=(-?\d+),z=(-?\d+),dx=(\d+),dy=(\d+),dz=(\d+)")
        boite = lambda m: tuple((int(m[i]), int(m[i]) + int(m[i + 3]) + 1) for i in range(3))  # noqa: E731
        cls.boites = [boite(motif.findall(l)[0]) for l in cls.regles]
        cls.sauf = [boite(motif.findall(l)[1]) for l in cls.regles]
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.avant_l_aire = verif.atteindre(BLOCS, INFOS, evenements=["la grille de la galerie", "la grille de l'escalier",
                                                                     "la grille de l'anneau", "la porte d'etain", "le bond de la cape"])
        tx0, tx1, tz0, tz1 = e2.TOUR
        cls.toit = {c for c in cls.tout - cls.avant_l_aire
                    if (c[1] == e2.VOUTE + 2 and e2.MUR_CHEMINEE <= c[0] <= e2.CITERNE[1] and e2.CITERNE[2] <= c[2] <= e2.CITERNE[3])
                    or (c[1] == e2.VOUTE + 1 and tx0 <= c[0] <= tx1 and tz0 <= c[2] <= tz1)}

    def pris(self, xs, ys, zs):
        """Le corps (intervalles du gabarit) declenche-t-il une des regles ? Comme le jeu : les boites qui se touchent seulement ne comptent pas."""
        corps = [(a + o, b + o) for (a, b), o in zip((xs, ys, zs), ds.ORIGINE)]
        touche = lambda boite: all(a < d and c < b for (a, b), (c, d) in zip(corps, boite))  # noqa: E731
        return any(touche(b) and not touche(s) for b, s in zip(self.boites, self.sauf))

    def test_les_joueurs_en_creatif_ou_en_spectateur_ne_sont_pas_renvoyes(self):
        self.assertTrue(self.regles)
        for ligne in self.regles:
            self.assertIn("gamemode=!spectator,gamemode=!creative", ligne)

    def test_chaque_case_du_toit_ou_l_on_tombe_est_couverte(self):
        self.assertGreater(len(self.toit), 1000)
        manquees = [(x, y, z) for x, y, z in sorted(self.toit) if not self.pris((x + 0.2, x + 0.8), (y, y + 1.8), (z + 0.2, z + 0.8))]
        self.assertEqual(manquees[:5], [])

    def test_aucun_passage_prevu_n_est_renvoye_meme_en_sautant_contre_les_murs(self):
        cases = set(self.avant_l_aire)
        for p in INFOS["plateformes"].values():
            x0, x1, z0, z1 = p["boite"]
            cases |= {(x, p["y"] + 1, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
        prises = [(x, y, z) for x, y, z in sorted(cases) if self.pris((x, x + 1), (y, y + 3.05), (z, z + 1))]
        self.assertEqual(prises[:5], [])
        apres = [(x, y, z) for x, y, z in sorted(self.tout - self.toit) if self.pris((x + 0.2, x + 0.8), (y, y + 1.8), (z + 0.2, z + 0.8))]
        self.assertEqual(apres[:5], [])

    def test_dans_la_cheminee_on_ne_declenche_rien_meme_colle_a_sa_paroi(self):
        x0, x1, z0, z1 = e2.CHEMINEE
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(e2.PIEDS2, e2.HAUT_CHEMINEE - 1):
                    # un cheveu au-dela de la paroi : c'est ce que donne l'arrondi du jeu quand on s'y colle
                    self.assertFalse(self.pris((x, x + 1 + 1e-6), (y, y + 1.8), (z - 1e-6, z + 1 + 1e-6)), (x, y, z))

    def test_aucun_vol_du_puits_ni_le_premier_envol_ne_traverse_les_boites(self):
        traces, vrai = [], sv.vol

        def espion(*a, **k):
            fin, trace = vrai(*a, **k)
            traces.append(trace)
            return fin, trace

        with mock.patch.object(sv, "vol", espion):
            verif.vols(BLOCS, INFOS)
            verif.envol(sv.Monde(BLOCS, []), INFOS, (-10.0, e3.PIEDS3 + 0.5, 0.5))
        self.assertGreater(len(traces), 5)
        for trace in traces:
            for _, p, _ in trace:
                self.assertFalse(self.pris((p[0] - 0.3, p[0] + 0.3), (p[1], p[1] + 1.8), (p[2] - 0.3, p[2] + 0.3)), p)


if __name__ == "__main__":
    unittest.main()
