# [claude-build]
"""La Tour des Souffles, version 4 (la galerie du Nid, l'Aire de la Bourrasque, le Sanctuaire, le premier envol) : la forme des salles, le
parcours controle sur les blocs poses (la cle du Nid ouvre la porte ; aucun raccourci vers l'Aire ni le Sanctuaire), le vol de la paravoile
simule depuis la fenetre jusqu'a la plateforme 11, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_etage3
"""
import json
import math
import re
import sys
import unittest
from collections import deque
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_etage2 as e2  # noqa: E402
import souffles_etage3 as e3  # noqa: E402
import souffles_explications  # noqa: E402
import souffles_grappin as grappin  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from test_souffles import BLOCS, F, INFOS, lignes, nom  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
ANCRES = [tuple(a) for a in INFOS["ancres"]]


def vide(c):
    return nom(c) in VIDES


class TestGalerieDuNid(unittest.TestCase):
    def test_la_galerie_monte_d_un_demi_bloc_par_colonne_de_51_a_64_puis_le_pont_jusqu_a_67(self):
        z = e3.GAL_Z[0] + 1
        hauteurs = []
        for j in range(e3.GAL_PLAT + e3.GAL_COLONNES):
            x = e3.GAL_X0 + j
            y = next(y for y in range(75, 40, -1) if nom((x, y, z)) in ("minecraft:smooth_quartz_slab",))
            hauteurs.append(y + (0.5 if dict(BLOCS[(x, y, z)][1])["type"] == "bottom" else 1.0))
        self.assertEqual(hauteurs[:2], [51.0, 51.0])
        self.assertEqual(hauteurs[-1], 64.0)
        for a, b in zip(hauteurs[2:], hauteurs[3:]):
            self.assertEqual(b - a, 0.5)
        xp = e3.PONT_X[0] + 1
        pont = [next(y for y in range(75, 40, -1) if nom((xp, y, zz)) == "minecraft:smooth_quartz_slab" or nom((xp, y, zz)) in (
            "minecraft:smooth_quartz", "donjon:pierre_blonde")) for zz in range(e3.PONT_Z0, e3.PONT_Z1 - 1, -1)]
        self.assertEqual(pont[-1] + 1, e3.PIEDS3)

    def test_aucun_garde_corps_ne_barre_l_entree_du_pont_ni_la_porte_du_nid(self):
        for x in range(e3.PONT_X[0], e3.PONT_X[1] + 1):
            for y in range(60, 70):
                self.assertNotEqual(nom((x, y, e3.GAL_Z[0] - 1)), "donjon:garde_corps", (x, y))
        px, py, pz = e2.PORTE_NID
        for dx in (1, 2):
            for dy in (0, 1, 2):
                self.assertTrue(vide((px + dx, py + dy, pz)), (dx, dy))


class TestAire(unittest.TestCase):
    def test_un_cercle_de_18_de_rayon_a_ciel_ouvert_avec_un_bassin_carre_de_12_et_5_de_fond(self):
        cx, cz = e3.AIRE_C
        for x, z in ((cx + 17, cz), (cx - 17, cz), (cx, cz + 17), (cx, cz - 17)):
            self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))
        for x, z in ((cx + 19, cz), (cx, cz - 19)):
            self.assertIn(nom((x, e3.E3, z)), VIDES, (x, z))
        for x in range(cx - 17, cx + 18, 6):
            for y in range(e3.E3 + 9, e3.E3 + 20):
                self.assertTrue(vide((x, y, cz)) or nom((x, y, cz)) == "donjon:ancrage", (x, y))                # pas de toit
        bx0, bx1, bz0, bz1 = e3.BASSIN
        self.assertEqual((bx1 - bx0 + 1, bz1 - bz0 + 1), (12, 12))
        for x in range(bx0, bx1 + 1):
            for z in range(bz0, bz1 + 1):
                for y in range(e3.BASSIN_FOND + 1, e3.E3 + 1):
                    self.assertEqual(nom((x, y, z)), "minecraft:water", (x, y, z))
                self.assertNotIn(nom((x, e3.BASSIN_FOND, z)), VIDES)
        self.assertEqual(e3.E3 - e3.BASSIN_FOND, 5)

    def test_quatre_mats_de_12_dont_l_ancrage_n_existe_que_pendant_le_combat(self):
        self.assertEqual(len(e3.MATS), 4)
        self.assertEqual(e3.HAUT_MAT, 12)                                                 # la hauteur d'ou l'on plonge sur le Seraphin
        for mx, mz in e3.MATS:
            for y in range(e3.E3 + 1, e3.E3 + 1 + e3.HAUT_MAT):
                self.assertEqual(nom((mx, y, mz)), "minecraft:stripped_oak_log")
            haut = (mx, e3.E3 + 1 + e3.HAUT_MAT, mz)
            self.assertEqual(nom(haut), "minecraft:lightning_rod")                                                # inerte au depart
            self.assertNotIn(haut, INFOS["ancres"])
        self.assertEqual(INFOS["etage3"]["aire"]["ancres_mats"], [(mx, e3.E3 + 13, mz) for mx, mz in e3.MATS])
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "donjon:ancrage" and e3.E3 + 5 <= p[1] < e3.E3 + 30 and p[0] > -30 and p[2] < 60 and p[2] > 20])      # (la Couronne est 47 plus haut)

    def test_l_entree_est_ouverte_et_la_sortie_fermee_par_une_herse_de_trois_de_large_et_4_de_haut(self):
        aire = INFOS["etage3"]["aire"]
        self.assertEqual(len(aire["entree"]), 12)
        self.assertEqual(len(aire["sortie"]), 12)
        for c in aire["entree"]:
            self.assertTrue(vide(c), c)
        for c in aire["sortie"]:
            self.assertEqual(nom(c), "minecraft:iron_bars", c)


class TestLePerchoirEtLArene(unittest.TestCase):
    AIRE = INFOS["etage3"]["aire"]

    def test_le_perchoir_est_au_centre_de_l_aire_hors_d_atteinte_du_sol(self):
        cx, cz = e3.AIRE_C
        self.assertEqual(self.AIRE["perche"], (cx + 0.5, e3.PIEDS3 + 10, cz + 0.5))
        self.assertGreater(self.AIRE["perche"][1] - (e3.PIEDS3 + 1.25 + 1.62), 3.0)         # meme en sautant

    def test_son_arene_tient_dans_la_ceinture_et_sous_la_roche_de_la_couronne(self):
        ax, az, rayon, plafond = self.AIRE["arene"]
        px, py, pz = self.AIRE["perche"]
        self.assertEqual((ax, az), (px, pz))
        self.assertLessEqual(py, plafond)
        self.assertLessEqual(plafond, self.AIRE["zone"][4])
        dedans = [(c, b[0]) for c, b in BLOCS.items()                                      # sa boite fait 3 x 3 x 3
                  if b[0] not in VIDES and e3.PIEDS3 + 3 <= c[1] < plafond + 3 and math.hypot(c[0] + 0.5 - ax, c[2] + 0.5 - az) < rayon + 1.5
                  and not ((c[0], c[2]) in e3.MATS and c[1] <= e3.E3 + 13)]
        self.assertEqual(dedans[:5], [])                                                   # rien que les mats
        self.assertTrue(math.hypot(self.AIRE["apparition"][0] - ax, self.AIRE["apparition"][2] - az) < rayon)
        self.assertLess(self.AIRE["apparition"][1], plafond)


class TestPlongeonDeLAire(unittest.TestCase):
    """Le Siege : le Seraphin se tient a sa perche au-dessus du bassin ; avec la paravoile, un joueur parti d'un mat peut le frapper (depuis
    le 5/12 on ne l'a qu'apres lui : au premier combat on l'atteint a l'arc, et a l'epee quand il est au sol)."""
    AIRE = INFOS["etage3"]["aire"]

    def a_portee(self, pieds):
        """De ses yeux a la boite du Seraphin (3 x 3 x 3 posee sur la perche) : 3 blocs, l'allonge a l'epee."""
        x, y, z = self.AIRE["perche"]
        oeil = (pieds[0], pieds[1] + 1.62, pieds[2])
        proche = [min(max(oeil[0], x - 1.5), x + 1.5), min(max(oeil[1], y), y + 3), min(max(oeil[2], z - 1.5), z + 1.5)]
        return math.dist(oeil, proche) <= 3.0

    def ticks_a_portee(self, depart):
        x, _, z = self.AIRE["perche"]
        lacet = sv.lacet_vers(depart, (x, z))
        _, trace = sv.vol(sv.Monde(BLOCS, courants=[]), depart, (0.0, 0.0, 0.0), lambda t, p, monte: (lacet, 0.0, 1))
        return sum(self.a_portee(p) for _, p, _ in trace)

    def test_en_sautant_du_haut_d_un_mat_la_paravoile_l_atteint(self):
        for (mx, mz), ancre in zip(e3.MATS, self.AIRE["ancres_mats"]):                     # debout sur l'ancrage, au sommet du saut
            self.assertGreaterEqual(self.ticks_a_portee((mx + 0.5, ancre[1] + 2.2, mz + 0.5)), 16, (mx, mz))

    def test_lache_a_cote_de_l_ancrage_apres_le_grappin_aussi(self):
        cx, cz = e3.AIRE_C
        for (mx, mz), ancre in zip(e3.MATS, self.AIRE["ancres_mats"]):                     # pendu a un bloc de l'ancrage, vers le centre
            depart = (mx + 0.5 - math.copysign(1, mx - cx), ancre[1] - 0.5, mz + 0.5 - math.copysign(1, mz - cz))
            self.assertGreaterEqual(self.ticks_a_portee(depart), 12, (mx, mz))


MINCES = ("minecraft:iron_bars", "donjon:garde_corps")                                # 2 px sur 16, et un bras vers chaque cote relie


def _boites(c, levees):
    """Les boites de collision (x0, z0, x1, z1) de la case `c`, hautes d'un bloc. `levees` : les cases d'une herse levee."""
    n, etat = BLOCS.get(c, ("minecraft:air", ()))
    if c in levees or n in VIDES + ("minecraft:white_carpet", "minecraft:cobweb"):
        return []
    x, _, z = c
    if n in MINCES:
        bras = {"north": (7, 0, 9, 7), "south": (7, 9, 9, 16), "west": (0, 7, 7, 9), "east": (9, 7, 16, 9)}
        formes = [(7, 7, 9, 9)] + [f for cote, f in bras.items() if dict(etat).get(cote) == "true"]
    elif n == "donjon:colonne_blonde":
        formes = [(2, 2, 14, 14)]
    else:
        formes = [(0, 0, 16, 16)]
    return [(x + a / 16, z + b / 16, x + d / 16, z + e / 16) for a, b, d, e in formes]


def _se_faufile(depart, arrive, bornes, pieds, levees=()):
    """Un joueur (0,6 de large, 1,8 de haut) va-t-il de `depart` (x, z) a une position ou `arrive(x, z)` est vrai ? `pieds` : ses hauteurs
    possibles (au sol, en saut). Il avance par seiziemes de bloc, sans gravite pendant un saut : on surestime, donc un refus vaut preuve."""
    x0, x1, z0, z1 = bornes

    def libre(x, z, y):
        return not any(a < x + 0.3 - 1e-6 and d > x - 0.3 + 1e-6 and b < z + 0.3 - 1e-6 and e > z - 0.3 + 1e-6
                       for i in range(math.floor(x - 0.3), math.floor(x + 0.3) + 1)
                       for j in range(math.floor(y), math.floor(y + 1.8 - 1e-6) + 1)
                       for k in range(math.floor(z - 0.3), math.floor(z + 0.3) + 1)
                       for a, b, d, e in _boites((i, j, k), levees))

    debut = (round(depart[0] * 16), round(depart[1] * 16), 0)
    assert libre(debut[0] / 16, debut[1] / 16, pieds[0]), "le depart n'est pas libre"
    vu, file_ = {debut}, deque([debut])
    while file_:
        i, k, h = file_.popleft()
        if arrive(i / 16, k / 16):
            return True
        for n in ((i + 1, k, h), (i - 1, k, h), (i, k + 1, h), (i, k - 1, h), (i, k, h + 1), (i, k, h - 1)):
            if n not in vu and 0 <= n[2] < len(pieds) and x0 <= n[0] / 16 <= x1 and z0 <= n[1] / 16 <= z1:
                vu.add(n)
                if libre(n[0] / 16, n[1] / 16, pieds[n[2]]):
                    file_.append(n)
    return False


class TestHerses(unittest.TestCase):
    AIRE = INFOS["etage3"]["aire"]

    def _passe_au_sanctuaire(self, pieds, levees=()):
        sx0, sx1 = e3.SORTIE_X
        z = max(c[2] for c in self.AIRE["sortie"])
        return _se_faufile((sx1 + 0.5, z + 2.0), lambda x, zz: sx0 < x < sx1 + 1 and zz < z - 2,
                           (sx0 - 3, sx1 + 3, z - 4, z + 3), pieds, levees)

    def test_herse_baissee_personne_ne_passe_au_sanctuaire_meme_en_sautant(self):
        sol = float(e3.PIEDS3)
        self.assertTrue(self._passe_au_sanctuaire((sol,), set(self.AIRE["sortie"])), "levee, on passe a pied")
        self.assertFalse(self._passe_au_sanctuaire((sol, sol + 1.2, sol + 2.2)), "baissee, personne ne passe")

    def test_chaque_herse_est_droite_et_va_d_un_montant_plein_a_l_autre(self):
        for nom_ in ("entree", "sortie"):
            cases = set(map(tuple, self.AIRE[nom_]))
            self.assertEqual(len({c[2] for c in cases}), 1, nom_)
            for x, y, z in cases:
                for voisin in ((x - 1, y, z), (x + 1, y, z)):
                    self.assertTrue(voisin in cases or nom(voisin) == "donjon:pierre_blonde", (nom_, voisin, nom(voisin)))

    def test_rien_ne_traine_devant_ni_derriere_les_herses_ni_dans_le_couloir(self):
        restes = []
        for nom_ in ("entree", "sortie"):
            for x, y, z in self.AIRE[nom_]:
                restes += [(c, nom(c)) for c in ((x, y, z - 1), (x, y, z + 1)) if not vide(c)]
        z_sortie = max(c[2] for c in self.AIRE["sortie"])
        restes += [((x, y, z), nom((x, y, z))) for x in range(e3.SORTIE_X[0], e3.SORTIE_X[1] + 1) for y in range(e3.PIEDS3, e3.PIEDS3 + 4)
                   for z in range(e3.COULOIR_Z[0], z_sortie) if not vide((x, y, z))]
        self.assertEqual(restes, [])


class TestReapparitionDansLaTour(unittest.TestCase):
    """On y revient apres une mort ou une chute : le point doit etre un sol libre ; a l'Aire, dans l'arene, la ou le combat continue."""

    def _pieds(self, cle):
        return tuple(math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])

    def test_les_points_de_reapparition_sont_un_sol_solide_sous_deux_cases_libres(self):
        for cle in ("galerie_nid", "aire", "sanctuaire"):
            x, y, z = self._pieds(cle)
            self.assertNotIn(nom((x, y - 1, z)), VIDES + ("minecraft:water", "minecraft:iron_bars"), cle)
            self.assertTrue(vide((x, y, z)) and vide((x, y + 1, z)), (cle, nom((x, y, z)), nom((x, y + 1, z))))

    def test_celui_de_l_aire_est_dans_l_arene_a_plus_d_une_case_de_la_herse_d_entree(self):
        aire = INFOS["etage3"]["aire"]
        x, y, z = self._pieds("aire")
        self.assertNotIn((x, y, z), aire["entree"])
        self.assertNotIn((x, y + 1, z), aire["entree"])
        cx, cz = aire["centre"]
        self.assertLess(math.hypot(x + 0.5 - cx, z + 0.5 - cz), aire["rayon"] - 3)                       # bien dedans, loin de la ceinture
        self.assertLess(z, min(c[2] for c in aire["entree"]) - 1)                                         # au nord de la herse (l'Aire), pas sur le pont
        x0, y0, z0, x1, y1, z1 = aire["zone"]
        self.assertTrue(x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1)                                # dans la zone du combat : on y reste en combat


class TestSanctuaire(unittest.TestCase):
    def test_une_immense_fenetre_dans_le_mur_et_la_paroi_du_puits_et_un_sol_continu_jusqu_au_balcon_3(self):
        x0, x1, z0, z1 = e3.SANCTUAIRE
        f0, f1 = e3.FENETRE
        self.assertGreaterEqual(f1 - f0 + 1, 13)
        for z in range(f0, f1 + 1):
            for y in range(e3.PIEDS3, e3.PIEDS3 + 10):
                for x in range(x1 - 1, -19):
                    self.assertTrue(vide((x, y, z)), (x, y, z))
            for x in range(x1 - 1, -21):
                self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))                                  # le seuil de la fenetre, sur toute sa largeur
            if -4 <= z <= 4:
                for x in range(-21, -10):
                    self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))                              # puis le Balcon 3 jusqu'au bout
        self.assertEqual((x1 - x0 + 1, z1 - e3.SANCTUAIRE[2] + 1), (31, 28))

    def test_le_nid_et_son_coffre_et_la_porte_du_couloir(self):
        self.assertEqual(nom(e3.COFFRE_NID_SALLE), "donjon:coffre_souffles")                              # (le nid : TestLeNidDuSanctuaire)
        x0, x1, z0, z1 = e3.SANCTUAIRE
        for x in range(e3.SORTIE_X[0], e3.SORTIE_X[1] + 1):
            for y in range(e3.PIEDS3, e3.PIEDS3 + 3):
                self.assertTrue(vide((x, y, z1)), (x, y))
                self.assertTrue(vide((x, y, z1 + 3)), (x, y))


class TestLeVolDeLaParavoile(unittest.TestCase):
    def test_de_la_fenetre_la_paravoile_pose_sur_la_plateforme_11_depuis_tout_le_bord_du_balcon_3(self):
        monde = sv.Monde(BLOCS, [])                                                                    # les courants du Grand Souffle dorment encore
        plateforme = INFOS["plateformes"]["etage2"]
        for z in (-3.0, -1.5, 0.5, 2.0, 3.5):
            fin, arrive, ticks, haut = verif.envol(monde, INFOS, (-10.0, e3.PIEDS3 + 0.5, z))               # en l'air, au bord du Balcon 3
            self.assertEqual(fin, "pose", (z, fin, arrive, ticks))
            self.assertAlmostEqual(arrive[1], plateforme["y"] + 1, delta=0.01)
            self.assertLessEqual(ticks, sv.ENDURANCE * 0.8, (z, ticks))                                # dans la jauge, avec de la marge
            self.assertLessEqual(haut, e3.PIEDS3 + 0.6)                                                # on ne monte pas : la voile ne fait que descendre

    def test_la_plateforme_11_est_12_blocs_plus_bas_et_eclairee(self):
        self.assertEqual(INFOS["plateformes"]["etage3"]["y"] - INFOS["plateformes"]["etage2"]["y"], 12)
        self.assertEqual(e3.PIEDS3 - (INFOS["plateformes"]["etage2"]["y"] + 1), 12)
        lanternes = [p for p, b in BLOCS.items() if b[0] == "minecraft:sea_lantern" and p[1] == puits_etage2() + 1 and 11 <= p[0] <= 21]
        self.assertGreaterEqual(len(lanternes), 4)


def puits_etage2():
    return INFOS["plateformes"]["etage2"]["y"] + 1


class TestParcoursDeLEtage3(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, paravoile=True)
        cls.sans_paravoile = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.sans_cle = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, evenements=(
            "la grille de la galerie", "la grille de l'escalier", "la grille de l'anneau", "la porte d'etain"))

    def _perche(self, cle):
        return tuple(math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])

    def test_avec_la_cle_on_monte_a_l_aire_puis_au_sanctuaire_et_la_paravoile_mene_a_la_plateforme_11(self):
        for cle in ("galerie_nid", "aire", "sanctuaire"):
            self.assertIn(self._perche(cle), self.tout, cle)
        self.assertIn((-11, e3.PIEDS3, 0), self.tout)                                                  # le bord du Balcon 3
        self.assertIn(self._perche("etage2"), self.tout)                                              # la plateforme 11

    def test_sans_la_paravoile_la_plateforme_11_reste_hors_de_portee_depuis_l_etage_3(self):
        self.assertIn(self._perche("sanctuaire"), self.sans_paravoile)
        self.assertNotIn(self._perche("etage2"), self.sans_paravoile)

    def test_aucun_raccourci_vers_l_aire_ni_le_sanctuaire_sans_la_cle_du_nid(self):
        cx, cz = e3.AIRE_C
        aire = [c for c in self.sans_cle if c[1] >= e3.PIEDS3 - 1 and (c[0] - cx) ** 2 + (c[2] - cz) ** 2 < e3.AIRE_R ** 2]
        self.assertFalse(aire[:5])
        x0, x1, z0, z1 = e3.SANCTUAIRE
        self.assertFalse([c for c in self.sans_cle if c[1] >= e3.PIEDS3 and x0 <= c[0] <= x1 and z0 <= c[2] <= z1][:5])
        self.assertFalse([c for c in self.sans_cle if c[1] >= e3.PIEDS3][:5])                          # rien du tout a l'etage 3

    def test_le_toit_du_carillon_n_est_pas_un_chemin(self):
        toit = [c for c in self.tout if c[1] == e2.TOIT_C + 1 and e2.CARILLON[0] <= c[0] <= e2.CARILLON[1] and e2.CARILLON[2] <= c[2] <= e2.CARILLON[3]]
        self.assertFalse(toit[:5])


# ------------------------------------------------------------------------------------------------ la logique de l'etage 3
def mondial(p):
    return tuple(ds.monde(p))


def texte(p):
    return " ".join(map(str, mondial(p)))


def dans_la_zone(regle, gabarit):
    """La boite du selecteur de `regle` prend-elle un joueur debout en `gabarit` ? Il suffit que sa boite (0,6 x 1,8) la touche."""
    b = {cle: int(v) for cle, v in re.findall(r"\b(d?[xyz])=(-?\d+)", regle)}
    p = mondial(gabarit)
    return all(p[i] + haut > b[axe] and p[i] + bas < b[axe] + b["d" + axe] + 1
               for i, (axe, bas, haut) in enumerate((("x", -0.3, 0.3), ("y", 0.0, 1.8), ("z", -0.3, 0.3))))


class Combat:
    """Rejoue les fonctions du combat du Seraphin : des scores, un Seraphin (vivant ou non ; comme dans le mod, un /kill declenche sa mort),
    des joueurs presents ou non. Le reste (sons, particules, blocs) est enregistre. Une commande inconnue fait echouer le test."""

    ANODINS = ("playsound ", "particle ", "fill ", "setblock ", "tellraw ", "title ", "spawnpoint ", "effect ", "give ", "tag ", "gamemode ",
               "scoreboard players operation #libre cine", "kill @e[type=donjon:plume]")

    def __init__(self):
        self.score = {}
        self.vivant = False
        self.present = True
        self.appels = []
        self.scene = 0

    def v(self, nom_, obj="souffles"):
        return self.score.get((nom_, obj), 0)

    def dans(self, valeur, intervalle):
        if ".." not in intervalle:
            return valeur == int(intervalle)
        a, b = intervalle.split("..")
        return (a == "" or valeur >= int(a)) and (b == "" or valeur <= int(b))

    def condition(self, texte_):
        reste = texte_.strip()
        while reste:
            m = re.match(r"(if|unless) score (#\w+) (\w+) matches (\S+)\s*", reste)
            if m:
                vrai = self.dans(self.v(m.group(2), m.group(3)), m.group(4))
            else:
                m = re.match(r"(if|unless) entity @a\[[^\]]*\]\s*", reste)
                if not m:
                    raise AssertionError(f"condition inconnue : {reste}")
                vrai = self.present
            if vrai != (m.group(1) == "if"):
                return False
            reste = reste[m.end():]
        return True

    def jouer(self, fonction):
        for ligne in lignes(fonction):
            if self.cmd(ligne) == "retour":
                return

    def cmd(self, ligne):
        self.appels.append(ligne)
        if ligne == "return 0":
            return "retour"
        m = re.fullmatch(r"execute (.*?) run (.*)", ligne)
        if m:
            return self.cmd(m.group(2)) if self.condition(m.group(1)) else None
        m = re.fullmatch(r"function atelier:(\w+)", ligne)
        if m:
            nom_ = m.group(1)
            if nom_ == "souffles_cine_debut_seraphin":
                self.scene += 1
            elif not nom_.startswith(("souffles_cine_", "souffles_expl_")):
                self.jouer(nom_)
            return None
        m = re.fullmatch(r"scoreboard players (set|add) (#\w+) souffles (-?\d+)", ligne)
        if m:
            cle = (m.group(2), "souffles")
            self.score[cle] = int(m.group(3)) if m.group(1) == "set" else self.v(*cle) + int(m.group(3))
            return None
        if ligne.startswith("summon donjon:seraphin "):
            self.vivant = True
            return None
        if ligne == "kill @e[type=donjon:seraphin,tag=souffles_seraphin]":
            if self.vivant:                                                              # /kill passe par die() : le tag seraphin_mort
                self.vivant = False
                self.jouer("souffles_seraphin_mort")
            return None
        if ligne.startswith(self.ANODINS):
            return None
        raise AssertionError(f"commande inconnue : {ligne}")

    def commencer(self):
        self.jouer("souffles_aire_atteinte")
        self.jouer("souffles_seraphin_vient")                                           # aucune autre scene ne joue : il vient tout de suite

    def tick(self):
        """Un tick du combat : les lignes de souffles_tick qui le font avancer."""
        for ligne in lignes("souffles_tick"):
            if ligne.endswith("run function atelier:souffles_siege_tick"):
                self.cmd(ligne)

    def abattre(self):
        """Les joueurs l'ont acheve : le mod appelle le tag de sa mort."""
        self.vivant = False
        self.jouer("souffles_seraphin_mort")


def ex_scenes():
    import souffles_explications as ex
    return list(ex.SCENE_ETAPE.values()) + list(ex.SCENE_FOSSE.values())


class TestLogiqueEtage3(unittest.TestCase):
    def test_la_porte_du_nid_s_ouvre_pour_qui_porte_la_cle_du_nid_et_se_referme_a_la_remise_a_zero(self):
        bas, haut = INFOS["etage3"]["porte_nid"]["cases"]
        ligne = next(l for l in lignes("souffles_tick") if l.endswith("function atelier:souffles_porte_nid"))
        self.assertIn("execute if score #nidporte souffles matches 0 positioned", ligne)
        self.assertIn('nbt={Inventory:[{id:"donjon:cle_nid"}]}', ligne)
        for corps, ouverte in ((lignes("souffles_porte_nid"), "true"), (lignes("souffles_reset"), "false")):
            sequence = [f"setblock {texte(bas)} minecraft:air", f"setblock {texte(haut)} minecraft:air",
                        f"setblock {texte(bas)} minecraft:iron_door[facing=west,half=lower,hinge=left,open={ouverte},powered=false]",
                        f"setblock {texte(haut)} minecraft:iron_door[facing=west,half=upper,hinge=left,open={ouverte},powered=false]"]
            debut = corps.index(sequence[0])
            self.assertEqual(corps[debut:debut + 4], sequence)

    def test_entrer_dans_l_aire_pose_les_ancrages_et_fait_venir_le_seraphin_une_seule_fois(self):
        aire = INFOS["etage3"]["aire"]
        corps = lignes("souffles_aire_atteinte")
        self.assertIn("function atelier:souffles_mats_prets", corps)
        self.assertFalse([l for l in corps if l.startswith("summon ")])                 # il vient avec sa presentation (souffles_seraphin_vient)
        vient = lignes("souffles_seraphin_vient")
        invocations = [l for l in vient if l.startswith("summon ")]
        self.assertEqual(len(invocations), 1)
        self.assertTrue(invocations[0].startswith(f"summon donjon:seraphin {texte(aire['apparition'])} "), invocations[0])
        perche = ",".join(f"{v}d" for v in mondial(aire["perche"]))
        ax, az, rayon, plafond = aire["arene"]
        wx, wy, wz = mondial((ax, plafond, az))
        for attendu in ('Tags:["souffles_seraphin","souffles_mob"]', "PersistenceRequired:1b", "NoGravity:1b", f"Perche:[{perche}]",
                        f"Arene:[{wx}d,{wz}d,{rayon}.0d,{wy}.0d]",
                        # un mini-boss (Luca, 5/12 : « interminable » ; 8/12 : plus dur que le Roc) : 120 PV et non les 300 de la config,
                        # qui reste a l'ancien donjon celeste
                        'attributes:[{id:"minecraft:generic.max_health",base:120d}],Health:120f'):
            self.assertIn(attendu, invocations[0])
        # un reste d'ancien combat part AVANT que le combat soit declare : sa mort ne compte pas comme une victoire
        self.assertLess(corps.index("kill @e[type=donjon:seraphin,tag=souffles_seraphin]"), corps.index("scoreboard players set #boss souffles 1"))
        self.assertIn("scoreboard players set #boss souffles 1", corps)
        self.assertIn("kill @e[type=donjon:plume]", corps)
        self.assertTrue(any(l.startswith("execute if score #aire souffles matches 0 if score #boss souffles matches 0 if entity @a[") for l in lignes("souffles_tick")))
        for a in aire["ancres_mats"]:
            self.assertIn(f"setblock {texte(a)} donjon:ancrage", lignes("souffles_mats_prets"))
            self.assertIn(f"setblock {texte(a)} minecraft:lightning_rod[facing=up,powered=false]", lignes("souffles_mats_repos"))

    def test_le_seraphin_est_presente_une_fois_avant_le_combat(self):
        """Luca (12/12) : « une petite animation pour présenter le mini boss comme sur la vidéo Zelda » : la caméra va sur lui, son nom en
        grand et son surnom dessous, puis le combat. Les joueurs regardent en spectateurs : il ne peut viser personne pendant la scène.
        Si une autre scène joue, il attend qu'elle finisse."""
        regle = "execute if score #boss souffles matches 1 if score #venu souffles matches 0 if score #t cine matches 0 run function atelier:souffles_seraphin_vient"
        self.assertIn(regle, lignes("souffles_tick"))
        self.assertIn("scoreboard players set #venu souffles 0", lignes("souffles_aire_atteinte"))
        self.assertIn("scoreboard players set #venu souffles 0", lignes("souffles_reset"))
        vient = lignes("souffles_seraphin_vient")
        self.assertEqual(vient[0], "scoreboard players set #venu souffles 1")             # une seule fois : jamais rejouee
        sommation = next(i for i, l in enumerate(vient) if l.startswith("summon donjon:seraphin "))
        self.assertEqual(vient[sommation + 1:], ["function atelier:souffles_cine_debut_seraphin_presente"])
        self.assertNotIn("seraphin_presente", " ".join(ex_scenes()))                     # pas une scene d'etape : on ne la rejoue pas
        # la camera finit en gros plan sous lui, le regard sur lui
        aire = INFOS["etage3"]["aire"]
        bx, by, bz = mondial(aire["apparition"])
        scene = lignes("souffles_cine_seraphin_presente")
        images = [l for l in scene if " run tp @e[type=minecraft:item_display,tag=cine_cam] " in l]
        x, y, z, yaw, pitch = map(float, images[-1].split()[-5:])
        loin = math.dist((x, y, z), (bx, by + 1.5, bz))
        self.assertTrue(5 <= loin <= 9, loin)
        self.assertLess(y, by + 1.5)                                                   # en contre-plongee
        vise = math.degrees(math.atan2(-(bx - x), bz - z))
        self.assertLess(abs((vise - yaw + 180) % 360 - 180), 3)
        # la carte : le surnom (sous-titre) avant le nom (titre), pendant la scene, environ 3 s pleines
        carte = [l for l in scene if " title @a[tag=cine] " in l]
        temps = next(l for l in carte if "title @a[tag=cine] times " in l)
        entree, tenue, sortie = map(int, temps.split()[-3:])
        self.assertTrue(50 <= tenue <= 70, tenue)
        sous = next(i for i, l in enumerate(carte) if 'subtitle {"text":"Gardien ailé de l\'Aire"' in l)
        nom_ = next(i for i, l in enumerate(carte) if 'title @a[tag=cine] title {"text":"SÉRAPHIN","color":"gold","bold":true}' in l)
        self.assertLess(sous, nom_)
        debut = int(re.search(r"#t cine matches (\d+) ", carte[0]).group(1))
        self.assertLessEqual(debut + entree + tenue, len(images))

    def test_il_ne_reste_rien_de_la_bourrasque(self):
        self.assertEqual([n for n, t in F.items() if "bourrasque" in n or "Bourrasque" in t or "breeze,tag=souffles_boss" in t
                          or "vent_aire" in t or "bassin_tourne" in t], [])

    def test_ni_herse_d_entree_ni_cinematique_a_l_arrivee(self):
        # demande de Luca (4/12) : la herse tombait devant lui sur le seuil et la cinematique revenait ; les deux sont retirees
        self.assertFalse([n for n, t in F.items() if "herse_entree" in n or "herse_entree" in t])
        self.assertNotIn("souffles_cine_aire", F)                                     # (la presentation du Seraphin, elle, ne joue qu'une fois)
        self.assertNotIn("cine_debut_aire", "".join(F.values()))
        for c in INFOS["etage3"]["aire"]["entree"]:
            self.assertFalse([t for t in F.values() if f"setblock {texte(c)} minecraft:iron_bars" in t], c)

    def test_le_combat_commence_une_fois_la_porte_franchie_pas_sur_le_seuil(self):
        aire = INFOS["etage3"]["aire"]
        regle = next(l for l in lignes("souffles_tick") if l.endswith("function atelier:souffles_aire_atteinte"))
        porte = aire["entree"][0][2]
        x = e3.ENTREE[0] + 1.5
        for z in (porte + 3.5, porte + 1.3, porte + 0.5, porte - 0.5, porte - 1.2):        # le pont, le seuil, la porte, juste derriere
            self.assertFalse(dans_la_zone(regle, (x, e3.PIEDS3, z)), z)
        self.assertTrue(dans_la_zone(regle, (x, e3.PIEDS3, porte - 3.5)))

    def test_sa_mort_ouvre_la_victoire_une_seule_fois_et_seulement_pendant_le_combat(self):
        self.assertEqual(lignes("souffles_seraphin_mort")[0], "execute unless score #boss souffles matches 1 run return 0")
        avant = Combat()
        avant.abattre()                                                                  # un Seraphin tue hors du combat ne compte pas
        self.assertEqual((avant.v("#boss"), avant.scene), (0, 0))
        c = Combat()
        c.commencer()
        self.assertTrue(c.vivant)
        c.tick()
        c.abattre()
        self.assertEqual((c.v("#boss"), c.scene), (2, 1))
        c.abattre()
        c.tick()
        self.assertEqual(c.scene, 1)

    def test_les_cinematiques_de_la_victoire_levent_la_herse_de_sortie_et_posent_les_coffres(self):
        scene = F["souffles_cine_seraphin"]
        self.assertIn("function atelier:souffles_herse_sortie_ouvre", scene)
        self.assertIn("function atelier:souffles_coffres_aire", scene)
        self.assertEqual(len([l for l in lignes("souffles_coffres_aire") if l.startswith("setblock ")]), 3)
        mort = lignes("souffles_seraphin_mort")
        for suite in ("herse_sortie_ouvre", "coffres_aire"):                               # une autre scene en cours : tout de suite
            self.assertIn(f"execute unless score #libre cine matches 0 run function atelier:souffles_{suite}", mort)

    def test_quitter_l_aire_ne_le_soigne_pas(self):
        # Luca (5/12) : « il s'est soigne a un moment ? enleve ca ». Apres 10 s sans personne il etait tue puis reinvoque, a pleine vie :
        # seules l'arrivee (une fois) et la remise a zero peuvent le retirer ou en faire venir un neuf
        tueurs = sorted(n for n in F if "kill @e[type=donjon:seraphin,tag=souffles_seraphin]" in lignes(n))
        self.assertEqual(tueurs, ["souffles_aire_atteinte", "souffles_reset"])
        self.assertEqual([n for n in F if "scoreboard players set #aire souffles 0" in lignes(n)], ["souffles_reset"])
        self.assertFalse([n for n in F if "siege_tick" in n or "siege_recommence" in n or "#absent" in F[n]])

    def test_la_remise_a_zero_retire_le_seraphin_sans_compter_une_victoire(self):
        r = lignes("souffles_reset")
        self.assertLess(r.index("scoreboard players set #boss souffles 0"), r.index("kill @e[type=donjon:seraphin,tag=souffles_seraphin]"))
        for attendu in ("kill @e[type=donjon:plume]", "function atelier:souffles_mats_repos", "tag @a remove souffles_paravoile"):
            self.assertIn(attendu, r)

    def test_plus_aucun_coffre_a_l_entree_de_l_aire(self):
        # Luca (5/12) : la paravoile s'obtient apres le mini-boss ; le coffre qui la tenait a l'entree de l'Aire disparait.
        x0, y0, z0, x1, y1, z1 = INFOS["etage3"]["aire"]["zone"]
        coffres = [q for q, b in BLOCS.items() if b[0] == "donjon:coffre_souffles" and x0 <= q[0] <= x1 and y0 <= q[1] <= y1 and z0 <= q[2] <= z1]
        self.assertEqual(coffres, [])

    def test_la_paravoile_est_dans_le_coffre_du_nid_a_la_victoire_pas_avant_avec_son_infobulle(self):
        # Un objet promis par un coffre est DANS le coffre ; et celui du Nid reste vide tant que le Seraphin vit.
        self.assertEqual(nom(INFOS["etage3"]["sanctuaire"]["coffre"]), "donjon:coffre_souffles")
        coffre = texte(INFOS["etage3"]["sanctuaire"]["coffre"])
        pose = lignes("souffles_paravoile_coffre")
        objet = next(l for l in pose if l.startswith(f"item replace block {coffre} container.13 with donjon:paravoile["))
        self.assertIn("minecraft:lore", objet)
        self.assertIn("Plane au-dessus du vide", objet)
        self.assertIn("grappin en main", objet)                     # au dos, la voile reste ouverte quand on prend le grappin (Voliere)
        self.assertIn("scoreboard players set #rempli souffles 1", pose)
        self.assertIn(f"execute if score #boss souffles matches 2 if score #rempli souffles matches 0 if block {coffre} donjon:coffre_souffles "
                      "run function atelier:souffles_paravoile_coffre", lignes("souffles_tick"))
        # seules deux regles la font apparaitre : celle-la, et le regarnissage (dont le compte exige aussi la victoire, voir plus bas)
        appels = [l for t in F.values() for l in t.splitlines() if l.endswith("function atelier:souffles_paravoile_coffre")]
        self.assertEqual(len(appels), 2, appels)
        remise = lignes("souffles_reset")
        self.assertIn(f"data remove block {coffre} Items", remise)
        for compteur in ("rempli", "vide"):
            self.assertIn(f"scoreboard players set #{compteur} souffles 0", remise)

    def test_la_prendre_compte_une_fois_par_joueur_apres_la_victoire_et_passe_a_l_objectif_suivant(self):
        prise = lignes("souffles_paravoile_prise")
        self.assertIn("tag @s add souffles_paravoile", prise)
        self.assertIn("scoreboard players set #parav souffles 1", prise)
        # un second joueur qui la prend plus tard ne ramene pas l'objectif de tous en arriere
        self.assertEqual([l for l in prise if "#etape" in l],
                         ["execute if score #etape souffles matches 0..14 run scoreboard players set #etape souffles 15"])
        # la scene qui montre la plateforme de l'autre cote du vide, vue de la grande fenetre (#libre : jamais par-dessus une autre ;
        # un second joueur qui la prend plus tard la revoit, avec qui est a moins de 25 blocs)
        self.assertEqual([l for l in prise if "cine" in l], [
            "execute if score #rejoue cine matches 1 run function atelier:souffles_cine_fin", "scoreboard players operation #libre cine = #t cine",
            "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_fenetre"])
        self.assertNotIn("souffles_cine_paravoile", F)
        self.assertIn('execute if score #boss souffles matches 2 as @a[tag=!souffles_paravoile,gamemode=!spectator,'
                      'nbt={Inventory:[{id:"donjon:paravoile"}]}] at @s run function atelier:souffles_paravoile_prise', lignes("souffles_tick"))

    def test_un_autre_joueur_sans_paravoile_trouve_le_coffre_regarni(self):
        coffre = texte(INFOS["etage3"]["sanctuaire"]["coffre"])
        plein = f'data block {coffre} Items[{{id:"donjon:paravoile"}}]'
        tick = lignes("souffles_tick")
        self.assertIn(f"execute if {plein} run scoreboard players set #vide souffles 0", tick)
        compte = next(l for l in tick if l.endswith("run scoreboard players add #vide souffles 1"))
        for morceau in ("if score #boss souffles matches 2", "if score #rempli souffles matches 1", f"unless {plein}",
                        "if score #parav souffles matches 1..",     # quelqu'un l'a bien prise : pas de seconde pendant qu'il la tient au curseur
                        "if entity @a[distance=..8,tag=!souffles_paravoile,gamemode=!spectator]"):
            self.assertIn(morceau, compte)
        regarni = "execute if score #vide souffles matches 60.. run function atelier:souffles_paravoile_coffre"
        self.assertIn(regarni, tick)
        # la prise passe avant le compte : une paravoile prise d'un maj-clic n'est pas remplacee
        self.assertLess(next(i for i, l in enumerate(tick) if l.endswith("souffles_paravoile_prise")), tick.index(compte))

    def test_l_atterrissage_sur_la_plateforme_11_leve_les_quatre_courants_l_un_apres_l_autre_puis_allume_le_levier(self):
        scene = F["souffles_cine_envol"]
        positions = [scene.index(f"function atelier:souffles_grand_on_{k}") for k in range(1, 5)]
        self.assertEqual(positions, sorted(positions))
        self.assertIn("function atelier:souffles_grand_fin", scene)
        for k, c in enumerate([c for c in INFOS["courants"] if c["groupe"] == "grand"], start=1):
            x0, y0, z0, x1, y1, z1 = c["boite"]
            self.assertIn(f"fill {texte((x0, y0, z0))} {texte((x1, y1, z1))} donjon:courant_air[facing=up,force=2] replace minecraft:air",
                          lignes(f"souffles_grand_on_{k}"))
        fin = lignes("souffles_grand_fin")
        self.assertIn("scoreboard players set #grand souffles 1", fin)
        self.assertTrue(any("levier_girouette[face=floor,facing=north,powered=true]" in l for l in fin))     # sans cela le levier eteindrait tout
        tick = next(l for l in lignes("souffles_tick") if l.endswith("function atelier:souffles_envol_atteint"))
        self.assertIn("if score #boss souffles matches 2", tick)

    def test_la_paravoile_en_main_on_saute_tout_en_bas_et_au_sol_la_camera_montre_les_courants_se_lever(self):
        """Luca (12/12) : « paravoile obtenu : dire au joueur de sauter tout en bas ; une fois le sol touché, animation (plan fixe puis camera
        qui monte) des courants d'air qui apparaissent autour de l'arbre ». Le Grand Souffle part du fond (grand_1 commence au sol du Puits)."""
        prise = lignes("souffles_paravoile_prise")
        self.assertIn('title @s subtitle {"text":"Saute tout en bas du Puits","color":"aqua","italic":true}', prise)
        self.assertLess(prise.index('title @s subtitle {"text":"Saute tout en bas du Puits","color":"aqua","italic":true}'),
                        prise.index('title @s title {"text":""}'))
        tick = [l for l in lignes("souffles_tick") if l.endswith("function atelier:souffles_envol_atteint")]
        self.assertEqual(len(tick), 1)
        bas = ds.monde((-17, 8, -17))
        self.assertIn(f"x={bas[0]},y={bas[1]},z={bas[2]},dx=34,dy=13,dz=34", tick[0])                # du fond du bassin aux pieds sur le chemin de ronde
        self.assertIn("tag=souffles_paravoile", tick[0])
        self.assertIn("if score #envol souffles matches 0", tick[0])
        images = [(int(m.group(1)), float(m.group(3))) for m in
                  (re.match(r"execute if score #t cine matches (\d+) run tp @e\[type=minecraft:item_display,tag=cine_cam\] (\S+) (\S+) ", l)
                   for l in lignes("souffles_cine_envol")) if m]
        hauteur = dict(images)
        fixe = [y for t_, y in images if t_ <= 40]
        self.assertLess(max(fixe) - min(fixe), 0.05)                                              # le plan fixe
        self.assertLess(hauteur[1] - ds.ORIGINE[1], 26)                                            # au fond, a hauteur d'homme
        self.assertGreater(hauteur[max(hauteur)] - hauteur[1], 45)                                 # puis elle monte le long du mat
        montee = [hauteur[k] for k in sorted(hauteur) if k >= 40]
        self.assertEqual(montee, sorted(montee))                                                    # sans jamais redescendre
        quand = {}
        for l in lignes("souffles_cine_envol"):
            m = re.match(r"execute if score #t cine matches (\d+) run .*function atelier:souffles_grand_on_(\d)", l)
            if m:
                quand[int(m.group(2))] = int(m.group(1))
        self.assertLess(quand[1], 40)                                                              # le premier courant se leve sous le plan fixe
        for k, c in enumerate([c for c in INFOS["courants"] if c["groupe"] == "grand"], start=1):
            y_cam = hauteur[quand[k]] - ds.ORIGINE[1]
            self.assertTrue(c["boite"][1] - 16 <= y_cam <= c["boite"][4], (k, y_cam, c["boite"]))      # la camera est a sa hauteur quand il se leve

    def test_le_levier_de_la_corniche_ne_leve_rien_tant_que_le_seraphin_vit(self):
        """La paravoile mene a ce levier ; elle ne s'obtient qu'apres le Seraphin, et la regle verifie quand meme sa defaite."""
        allume = [l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_grand_on")]
        self.assertEqual(len(allume), len(INFOS["leviers_grand"]))
        for ligne in allume:
            self.assertIn("if score #boss souffles matches 2", ligne)

    def test_les_objectifs_de_l_etage_3(self):
        for corps, etape in ((lignes("souffles_porte_nid"), 11), (lignes("souffles_aire_atteinte"), 12), (lignes("souffles_seraphin_mort"), 13),
                             (lignes("souffles_sanctuaire_atteint"), 14), (lignes("souffles_paravoile_prise"), 15),
                             (lignes("souffles_envol_atteint"), 16)):
            self.assertTrue(any(f"scoreboard players set #etape souffles {etape}" in l for l in corps), etape)


MOD = Path(__file__).resolve().parent.parent / "donjon/arene/src/main/resources"
PASSE = ("minecraft:air", "minecraft:light", "minecraft:cobweb", "minecraft:white_carpet")                  # ce qu'un joueur traverse


class TestLeBlocNidBrindilles(unittest.TestCase):
    def test_le_bloc_nid_brindilles_a_tous_ses_fichiers(self):
        etat = json.loads((MOD / "assets/donjon/blockstates/nid_brindilles.json").read_text(encoding="utf-8"))
        variantes = etat["variants"][""]
        self.assertEqual([(v["model"], v.get("y", 0)) for v in variantes],                           # deux touffes, tournees : comme les parterres
                         [("donjon:block/souffles/nid_brindilles_a", 0), ("donjon:block/souffles/nid_brindilles_b", 90),
                          ("donjon:block/souffles/nid_brindilles_a", 180), ("donjon:block/souffles/nid_brindilles_b", 270)])
        for v in "ab":
            modele = json.loads((MOD / f"assets/donjon/models/block/souffles/nid_brindilles_{v}.json").read_text(encoding="utf-8"))
            self.assertGreaterEqual(len(modele["elements"]), 7, v)                                       # le coeur et les bouts de branches
            for e in modele["elements"]:
                self.assertTrue(all(-16 <= c <= 32 for c in (*e["from"], *e["to"])), (v, e["name"]))
        objet = json.loads((MOD / "assets/donjon/models/item/nid_brindilles.json").read_text(encoding="utf-8"))
        self.assertEqual(objet["parent"], "donjon:block/souffles/nid_brindilles_a_objet")
        self.assertTrue((MOD / "assets/donjon/models/block/souffles/nid_brindilles_a_objet.json").exists())
        butin = json.loads((MOD / "data/donjon/loot_table/blocks/nid_brindilles.json").read_text(encoding="utf-8"))
        self.assertEqual(butin["pools"][0]["entries"][0]["name"], "donjon:nid_brindilles")
        for langue, nom_ in (("fr_fr", "Nid de brindilles"), ("en_us", "Twig Nest")):
            textes = json.loads((MOD / f"assets/donjon/lang/{langue}.json").read_text(encoding="utf-8"))
            self.assertEqual(textes["block.donjon.nid_brindilles"], nom_)
        for t in ("nid_brindilles", "nid_branche"):
            with Image.open(MOD / f"assets/donjon/textures/block/souffles/{t}.png") as img:
                self.assertEqual(img.size, (16, 16), t)

    def test_le_nid_est_en_paille_doree(self):
        # Luca (5/12) : « que ça fasse plus paille », piste A choisie. L'osier brun d'avant : clarte 97, 36 % de pixels dores.
        for t in ("nid_brindilles", "nid_branche"):                                       # le coeur et les brins qui depassent
            with Image.open(MOD / f"assets/donjon/textures/block/souffles/{t}.png") as img:
                pixels = [img.convert("RGB").getpixel((x, y)) for x in range(16) for y in range(16)]
            clarte = sum(sum(p) / 3 for p in pixels) / len(pixels)
            dores = sum(1 for r, g, b in pixels if r >= 150 and g >= 110 and r - b >= 60) / len(pixels)
            self.assertGreaterEqual(clarte, 125, t)
            self.assertGreaterEqual(dores, 0.75, t)

    def test_le_bloc_est_inscrit_dans_le_mod_et_la_version_est_au_moins_4_15_0(self):
        java = (MOD.parent / "java/fr/atelier/grappin/IlesBlocs.java").read_text(encoding="utf-8")
        self.assertIn('inscrire("nid_brindilles"', java)
        propres = (MOD.parent.parent.parent / "gradle.properties").read_text(encoding="utf-8")
        version = re.search(r"^mod_version=(\d+)\.(\d+)\.(\d+)$", propres, re.M)
        self.assertGreaterEqual(tuple(map(int, version.groups())), (4, 15, 0))


class TestLeNidDuSanctuaire(unittest.TestCase):
    def test_le_nid_est_de_brindilles_et_il_n_y_a_plus_de_foin(self):
        x0, x1, z0, z1 = e3.SANCTUAIRE
        cx, cz = e3.NID_CENTRE
        autour = [nom((cx + dx, y, cz + dz)) for dx in range(-6, 7) for dz in range(-6, 7) for y in (e3.E3 + 1, e3.E3 + 2)]
        self.assertGreaterEqual(autour.count(e3.NID), 25)
        foin = [p for p, b in BLOCS.items() if b[0] == "minecraft:hay_block" and x0 <= p[0] <= x1 and z0 <= p[2] <= z1 and e3.E3 <= p[1] <= e3.E3 + 6]
        self.assertEqual(foin, [])

    def test_le_nid_s_atteint_a_pied_jusqu_au_coffre(self):
        """Marche depuis le couloir, sans grappin ni voile : cases a 4 voisins, une marche de 1 bloc au plus, deux blocs de vide au-dessus
        des pieds. Le jeu donne la paravoile a 2,5 blocs du coffre : on doit y arriver (2,0 au plus)."""
        x0, x1, z0, z1 = e3.SANCTUAIRE

        def sol(x, z):
            for y in range(e3.E3 + 4, e3.E3 - 1, -1):
                if nom((x, y, z)) not in PASSE and nom((x, y + 1, z)) in PASSE and nom((x, y + 2, z)) in PASSE:
                    return y + 1
            return None

        depart = (-30, 8)
        self.assertEqual(sol(*depart), e3.PIEDS3)
        vu, file = {depart: e3.PIEDS3}, deque([depart])
        while file:
            x, z = file.popleft()
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                n = (x + dx, z + dz)
                if n in vu or not (x0 + 1 <= n[0] <= x1 - 1 and z0 + 1 <= n[1] <= z1 - 1):
                    continue
                h = sol(*n)
                if h is not None and -3 <= h - vu[(x, z)] <= 1:
                    vu[n] = h
                    file.append(n)
        cx, cz = e3.COFFRE_NID_SALLE[0] + 0.5, e3.COFFRE_NID_SALLE[2] + 0.5
        proche = min(math.hypot(x + 0.5 - cx, z + 0.5 - cz) for x, z in vu)
        self.assertLessEqual(proche, 2.0, proche)

    def test_le_bord_est_bas_du_cote_de_l_arrivee_et_monte_a_trois_blocs_derriere_le_coffre(self):
        cx, cz = e3.NID_CENTRE
        hauts, haut_arrivee, trois = [], [], []
        for x in range(cx - 7, cx + 8):
            for z in range(cz - 7, cz + 8):
                r = math.hypot(x - cx, z - cz)
                if 3.5 <= r <= 5.2:
                    hauteur = sum(nom((x, y, z)) == e3.NID for y in range(e3.E3 + 1, e3.E3 + 5))
                    angle = abs(math.degrees(math.atan2(z - cz, x - cx)))
                    (haut_arrivee if angle <= 40 else hauts).append(hauteur)
                    if hauteur == 3:
                        trois.append(angle)
        self.assertTrue(haut_arrivee)
        self.assertLessEqual(max(haut_arrivee), 1)                                                   # un saut suffit pour entrer
        self.assertEqual(max(hauts), 3)                                                              # et le fond du nid a ses hauts bords...
        self.assertTrue(all(a > 100 for a in trois), trois)                                          # ...derriere le coffre : la camera passe a l'est


class TestLAireHabillee(unittest.TestCase):
    AIRE = INFOS["etage3"]["aire"]

    def _nids(self, y0, y1):
        return [p for p, b in BLOCS.items() if b[0] == e3.NID and y0 <= p[1] <= y1]

    def test_un_nid_au_pied_de_chaque_mat_des_brindilles_au_pied_de_la_ceinture_et_des_couronnes_de_piliers(self):
        for mx, mz in e3.MATS:
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                self.assertEqual(nom((mx + dx, e3.E3 + 1, mz + dz)), e3.NID, (mx, mz, dx, dz))
            self.assertEqual(nom((mx, e3.E3 + 1, mz)), "minecraft:stripped_oak_log")
        cx, cz = e3.AIRE_C
        pied = [p for p in self._nids(e3.E3 + 1, e3.E3 + 1) if e3.AIRE_R - 3 <= math.hypot(p[0] - cx, p[2] - cz) <= e3.AIRE_R - 1]
        self.assertGreaterEqual(len(pied), 20)
        couronnes = {(p[0], p[2]) for p in self._nids(e3.E3 + 9, e3.E3 + 9)}
        self.assertGreaterEqual(len(couronnes), 5)                       # un pilier sur trois des 15 que les herses n'ont pas touches

    def test_aucun_nid_ne_barre_les_herses_ni_ne_noie_le_bassin_et_les_ancrages_sont_intacts(self):
        for herse in (self.AIRE["entree"], self.AIRE["sortie"]):
            hx = sum(c[0] for c in herse) / len(herse)
            hz = sum(c[2] for c in herse) / len(herse)
            for p in self._nids(e3.E3 + 1, e3.E3 + 4):                   # le mat nord-ouest est a 3,7 de la herse de sortie : trois cases libres devant
                self.assertGreaterEqual(max(abs(p[0] - hx), abs(p[2] - hz)), 3, p)
        bx0, bx1, bz0, bz1 = e3.BASSIN
        for p in self._nids(e3.BASSIN_FOND, e3.E3 + 2):
            self.assertFalse(bx0 <= p[0] <= bx1 and bz0 <= p[2] <= bz1, p)
        for ancre in self.AIRE["ancres_mats"]:
            self.assertEqual(nom(tuple(ancre)), "minecraft:lightning_rod", ancre)


if __name__ == "__main__":
    unittest.main()
