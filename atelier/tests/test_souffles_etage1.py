# [claude-build]
"""La Tour des Souffles, version 2 (la Galerie, les Deux Souffles, les Rotors) : la forme des salles, les regles du grappin (breches,
ancrages), le parcours controle sur les blocs poses, la grille des rotors relue dans la structure, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_etage1
"""
import itertools
import json
import math
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_etage1 as e1  # noqa: E402
import souffles_explications  # noqa: E402
import souffles_grappin as grappin  # noqa: E402
import souffles_logique_e1 as e1l  # noqa: E402
import souffles_rotors as rot  # noqa: E402
import verif_souffles as verif  # noqa: E402
from test_souffles import BLOCS, F, INFOS, PARTS, lignes, nom, pres  # noqa: E402

PIEDS = e1.PIEDS
VIDES = ("minecraft:air", "minecraft:light")
MARGE_MAIN = 4.5


def vide(c):
    return nom(c) in VIDES


class TestGalerie(unittest.TestCase):
    def test_quatre_plateformes_de_21_sur_7_ou_9_et_trois_breches_de_7_8_et_7(self):
        gx0, gx1 = e1.GALERIE_X
        plateformes = e1.PLATEFORMES_G
        self.assertEqual(len(plateformes), 4)
        for zn, zs in plateformes:
            for x in range(gx0, gx1 + 1):
                for z in range(zn, zs + 1):
                    self.assertFalse(vide((x, e1.E1, z)), (x, z))
        breches = [plateformes[k][0] - plateformes[k + 1][1] - 1 for k in range(3)]
        self.assertEqual(breches, [7, 8, 7])
        for k in range(3):
            for z in range(plateformes[k + 1][1] + 1, plateformes[k][0]):
                for x in range(gx0, gx1 + 1):
                    for y in range(e1.E1, e1.E1 + 8):
                        self.assertTrue(vide((x, y, z)), (x, y, z))

    def test_un_ancrage_par_plateforme_a_3_5_blocs_au_dessus_des_pieds_et_des_bords(self):
        for k, ((zn, zs), zc) in enumerate(zip(e1.PLATEFORMES_G, e1.ZC)):
            a = (e1.XS[k], PIEDS + 3, zc)
            self.assertEqual(nom(a), "donjon:ancrage", k)
            self.assertIn(a, INFOS["ancres"])
            self.assertEqual(zc + 0.5 - zn, 3.5, k)                           # du bord du nord
            if k:
                self.assertEqual(zs + 1 - (zc + 0.5), 3.5, k)                 # et du bord du sud : il sert dans les deux sens
        self.assertEqual(len([a for a in INFOS["ancres"] if nom(a) == "donjon:ancrage" and a[1] <= 45]), 1 + 4 + 2)       # sans ceux de l'etage 2

    def test_chaque_breche_se_franchit_au_grappin_dans_les_deux_sens_depuis_tout_le_bord(self):
        monde = grappin.monde(BLOCS)
        gx0, gx1 = e1.GALERIE_X
        for k in range(3):
            (nz, sz), (nz2, sz2) = e1.PLATEFORMES_G[k], e1.PLATEFORMES_G[k + 1]
            for sens, depart_z, ancre, xa, arrivee in (("vers le nord", nz, e1.ZC[k + 1], e1.XS[k + 1], (nz2, sz2)),
                                                       ("vers le sud", sz2, e1.ZC[k], e1.XS[k], (nz, sz))):
                for x in range(gx0 + 1, gx1):
                    pieds = (x + 0.5, float(PIEDS), depart_z + 0.5)
                    r = grappin.tir(monde, pieds, (xa + 0.5, PIEDS + 3.5, ancre + 0.5), INFOS["ancres"])
                    self.assertEqual(r["fin"], "pose", (sens, k, x, r))
                    ax, ay, az = r["pieds"]
                    self.assertAlmostEqual(ay, PIEDS, delta=0.05, msg=(sens, k, x, r))
                    self.assertTrue(arrivee[0] <= math.floor(az) <= arrivee[1] and gx0 + 1 <= ax <= gx1 - 0.5, (sens, k, x, r))

    def test_chaque_breche_est_infranchissable_a_pied(self):
        for k in range(3):
            self.assertGreater(e1.PLATEFORMES_G[k][0] - e1.PLATEFORMES_G[k + 1][1] - 1, 5)         # au-dela du plus long saut (5)

    def test_deux_leviers_deux_courants_de_travers_et_leurs_manches(self):
        self.assertEqual(len(e1.LEVIERS_G), 2)
        for p in e1.LEVIERS_G:
            self.assertEqual(nom(p), "donjon:levier_girouette", p)
            self.assertNotIn(nom((p[0], p[1] - 1, p[2])), VIDES)
        self.assertEqual([c["nom"] for c in e1.COURANTS_G], ["travers_1", "travers_2"])
        for c in e1.COURANTS_G:
            self.assertNotEqual(c["sens"], c["autre"])
            self.assertIn(c["sens"], ("east", "west"))                                              # de travers : jamais dans l'axe de la Galerie
            self.assertEqual(nom(c["temoin"]), "donjon:manche_a_air")
            x0, y0, z0, x1, y1, z1 = c["boite"]
            self.assertGreaterEqual(z1 - z0 + 1, 7)
            self.assertGreaterEqual(x1 - x0 + 1, 21)

    def test_le_levier_compte_le_courant_du_depart_pousse_vers_le_bord_proche_et_l_autre_vers_le_large(self):
        """Sinon les leviers ne seraient que du decor : sous l'ancrage de la deuxieme et de la troisieme plateformes, le bord de côte
        pousse est a 5,5 blocs avec le courant du depart (le vide : 0,08 bloc par tick, soit trois secondes et demie pour qui s'attarde) et a
        15,5 avec l'autre."""
        gx0, gx1 = e1.GALERIE_X
        for k, c in zip((1, 2), e1.COURANTS_G):
            centre = e1.XS[k] + 0.5
            a_l_ouest, a_l_est = centre - gx0, gx1 + 1 - centre
            bord_proche = {"west": a_l_ouest, "east": a_l_est}
            self.assertEqual((bord_proche[c["sens"]], bord_proche[c["autre"]]), (5.5, 15.5), c["nom"])
            self.assertEqual(c["sens"], "east" if k == 1 else "west")                              # alternes, comme le dit le dossier
        self.assertEqual((e1.XS[0], e1.XS[3]), (e1.X_CENTRE, e1.X_CENTRE))

    def test_les_courants_de_la_galerie_sont_pose_par_le_datapack_pas_par_la_structure(self):
        for part in PARTS.values():
            self.assertFalse([p for p, b in part.items() if b[0] == "donjon:courant_air" and p[1] >= e1.E1])

    def test_deux_squelettes_sur_des_plateformes_de_la_galerie(self):
        self.assertEqual(len(e1.SQUELETTES), 2)
        for x, y, z in e1.SQUELETTES:
            self.assertTrue(any(zn <= z <= zs for zn, zs in e1.PLATEFORMES_G[1:]))
            self.assertNotIn(nom((x, y - 1, z)), VIDES)


class TestSortieDeLEscalier(unittest.TestCase):
    def test_l_escalier_sort_au_nord_sur_la_premiere_plateforme_par_une_passerelle(self):
        (x0, x1), (y0, y1) = e1.SORTIE
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in (-18, -19, -20):
                    self.assertTrue(vide((x, y, z)), (x, y, z))
        for x in range(x0, x1 + 1):
            self.assertNotIn(nom((x, e1.E1, -19)), VIDES)                                              # un sol sous l'arche
        # on marche du dernier degre jusqu'a l'arche sans quitter le niveau des pieds
        depart = (-29, PIEDS, -13)
        vu = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=depart, evenements=False)
        self.assertIn((-30, PIEDS, -20), vu)
        self.assertIn((-30, PIEDS, -22), vu)

    def test_la_grille_du_haut_de_la_cage_reste_fermee_il_n_y_a_pas_de_saut_dans_la_salle(self):
        for x in (-31, -30, -29):
            for y in (SOL_ + 17, SOL_ + 18, SOL_ + 19):
                self.assertEqual(nom((x, y, -12)), "minecraft:iron_bars", (x, y))


SOL_ = 20


class TestSalleDesDeuxSouffles(unittest.TestCase):
    def test_la_salle_fait_34_sur_24_et_ses_portes_sont_degagees(self):
        x0, x1, z0, z1 = e1.SALLE5
        self.assertEqual((x1 - x0 + 1, z1 - z0 + 1), (34, 24))
        for z in range(-68, -65):
            for y in range(PIEDS, PIEDS + 4):
                self.assertTrue(vide((x0, y, z)), (x0, y, z))                                          # l'ouest : le pont
        for zc in (e1.ZC_GAUCHE, e1.ZC_DROITE):
            for z in range(zc - 1, zc + 2):
                for y in range(PIEDS, PIEDS + 4):
                    if (x1 + 1, y, z) in e1.GRILLE_ANNEAU:
                        continue
                    self.assertTrue(vide((x1, y, z)), (x1, y, z))

    def test_le_pont_relie_la_galerie_a_la_salle(self):
        (bx0, bx1), (bz0, bz1) = e1.PONT_OUEST
        for x in range(bx0, bx1 + 1):
            for z in range(bz0, bz1 + 1):
                self.assertFalse(vide((x, e1.E1, z)))
        self.assertGreaterEqual(bz0, e1.PLATEFORMES_G[3][0])
        self.assertLessEqual(bz1, e1.PLATEFORMES_G[3][1])
        self.assertEqual(bx0, e1.GALERIE_X[1] + 1)
        self.assertEqual(bx1 + 1, e1.SALLE5[0])

    def test_l_anneau_pend_au_mur_du_nord_face_au_sud_et_c_est_un_ancrage(self):
        self.assertEqual(nom(e1.ANNEAU), "donjon:anneau_traction")
        self.assertEqual(dict(BLOCS[e1.ANNEAU][1]), {"facing": "south", "tire": "false"})
        self.assertIn(e1.ANNEAU, INFOS["ancres"])
        self.assertFalse(vide((e1.ANNEAU[0], e1.ANNEAU[1], e1.ANNEAU[2] - 1)))                       # le mur derriere lui

    def test_la_grille_du_couloir_de_gauche_est_baissee_sur_trois_blocs_de_large(self):
        self.assertEqual(len(e1.GRILLE_ANNEAU), 9)
        for c in e1.GRILLE_ANNEAU:
            self.assertEqual(nom(c), "minecraft:iron_bars", c)


class TestLesDeuxCouloirs(unittest.TestCase):
    def test_couloir_de_gauche_breche_de_10_et_ancrages_a_3_5_des_deux_bords(self):
        a, b = e1.BRECHE_GAUCHE
        self.assertEqual(b - a + 1, 10)
        for x in range(a, b + 1):
            for z in range(e1.ZC_GAUCHE - 1, e1.ZC_GAUCHE + 2):
                self.assertTrue(vide((x, e1.E1, z)), (x, z))
        avant, apres = e1.ANCRES_GAUCHE
        self.assertEqual(a - (avant[0] + 0.5), 3.5)
        self.assertEqual(apres[0] + 0.5 - (b + 1), 3.5)
        for p in e1.ANCRES_GAUCHE:
            self.assertEqual(p[1], PIEDS + 3)
            self.assertEqual(nom(p), "donjon:ancrage")

    def test_la_breche_de_10_se_franchit_au_grappin_dans_les_deux_sens(self):
        monde = grappin.monde(BLOCS)
        a, b = e1.BRECHE_GAUCHE
        for z in range(e1.ZC_GAUCHE - 1, e1.ZC_GAUCHE + 2):
            for depart, but, arrivee in ((a - 1, e1.ANCRES_GAUCHE[1], (b + 1, 35)), (b + 1, e1.ANCRES_GAUCHE[0], (10, a - 1))):
                pieds = (depart + 0.5, float(PIEDS), z + 0.5)
                r = grappin.tir(monde, pieds, tuple(v + 0.5 for v in but), INFOS["ancres"])
                self.assertEqual(r["fin"], "pose", (depart, z, r))
                self.assertTrue(arrivee[0] <= math.floor(r["pieds"][0]) <= arrivee[1], (depart, z, r))
                self.assertAlmostEqual(r["pieds"][1], PIEDS, delta=0.05)

    def test_couloir_de_droite_22_blocs_de_vide_sans_aucun_ancrage_et_une_rive_3_blocs_plus_haut(self):
        a, b = e1.BRECHE_DROITE
        self.assertEqual(b - a + 1, 22)
        zc = e1.ZC_DROITE
        for x in range(a, b + 1):
            for z in range(zc - 1, zc + 2):
                self.assertTrue(vide((x, e1.E1, z)), (x, z))
        self.assertFalse([p for p in INFOS["ancres"] if p[2] in range(zc - 2, zc + 3) and a - 5 <= p[0] <= e1.RIVE[1]])
        for x in range(e1.RIVE[0], e1.RIVE[1] + 1):
            self.assertFalse(vide((x, e1.E1 + 3, zc)))
            self.assertTrue(vide((x, e1.E1 + 4, zc)) and vide((x, e1.E1 + 5, zc)), x)
        self.assertEqual(nom((e1.RIVE[1] + 1, e1.E1 + 4, zc)), "minecraft:iron_door")                 # la porte scellee

    def test_le_courant_du_couloir_de_droite_dort_dans_cette_version(self):
        self.assertEqual(dict(BLOCS[e1.COURANT_DROITE["temoin"]][1])["force"], "0")
        x0, y0, z0, x1, y1, z1 = e1.COURANT_DROITE["boite"]
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "donjon:courant_air" and x0 <= p[0] <= x1 and z0 <= p[2] <= z1 and y0 <= p[1] <= y1])


class TestLumiere(unittest.TestCase):
    def test_les_salles_et_les_couloirs_couverts_sont_eclaires_cinq_au_moins(self):
        """Sous un toit le ciel n'eclaire pas : la salle 5, les deux couloirs, la chambre, la cage de l'escalier et la passerelle."""
        x0, x1, z0, z1 = e1.SALLE5
        cases_vues = [(x, y, z) for x in range(x0 + 1, x1) for z in range(z0 + 1, z1) for y in (PIEDS, PIEDS + 3) if e1.dans_la_salle5(x, z)]
        for zc, a, b in ((e1.ZC_GAUCHE, 10, e1.CHAMBRE[0] - 1), (e1.ZC_DROITE, 10, e1.RIVE[1])):
            cases_vues += [(x, y, z) for x in range(a, b + 1) for z in range(zc - 1, zc + 2) for y in (PIEDS, PIEDS + 2)]
        cx0, cx1, cz0, cz1 = e1.CHAMBRE
        cases_vues += [(x, y, z) for x in range(cx0 + 1, cx1) for z in range(cz0 + 1, cz1) for y in (PIEDS, PIEDS + 2)]
        cases_vues += [(x, e1.E1 + 1, z) for x in range(-32, -28) for z in range(-17, -12)]                      # la passerelle
        cases_vues = [c for c in cases_vues if nom(c) in ("minecraft:air", "minecraft:light")]
        sombres = verif.sombres(BLOCS, cases_vues)
        self.assertFalse(sombres, sombres[:8])


class TestChambreDesRotors(unittest.TestCase):
    def test_la_grille_posee_est_celle_du_dossier(self):
        nc, nr = rot.TAILLE
        murs = [(c, r) for c in range(nc) for r in range(nr) if nom(e1.case(c, r)) == "donjon:pierre_blonde"]
        self.assertEqual(sorted(murs), sorted(rot.MURS))
        deflecteurs = [(c, r) for c in range(nc) for r in range(nr) if nom(e1.case(c, r)) == "donjon:deflecteur"]
        self.assertEqual(deflecteurs, [(c, r) for c, r in sorted(rot.DEFLECTEURS, key=lambda cr: (cr[0], cr[1]))])
        for (c, r), depart in zip(rot.DEFLECTEURS, rot.DEPART):
            self.assertEqual(dict(BLOCS[e1.case(c, r)][1])["facing"], rot.FACINGS[depart])
        rotors = [(c, r) for c in range(nc) for r in range(nr) if nom(e1.case(c, r)) == "donjon:rotor_vent"]
        self.assertEqual(sorted(rotors), sorted(rot.ROTORS))
        for c, r in rot.ROTORS:
            self.assertEqual(dict(BLOCS[e1.case(c, r)][1]), {"facing": "north", "tourne": "false", "phase": "0"})

    def test_les_murs_font_trois_de_haut_et_la_grille_est_sous_le_plafond(self):
        for c, r in rot.MURS:
            x, y, z = e1.case(c, r)
            for dx in (0, 1):
                for dz in (0, 1):
                    for h in range(3):
                        self.assertEqual(nom((x + dx, y + h, z + dz)), "donjon:pierre_blonde")
                    self.assertTrue(vide((x + dx, y + 3, z + dz)))
        nc, nr = rot.TAILLE
        self.assertLess(e1.GX0 + 2 * nc - 1, e1.CHAMBRE[1])
        self.assertLess(e1.GZ0 + 2 * nr - 1, e1.CHAMBRE[3])
        self.assertGreater(e1.GX0, e1.CHAMBRE[0])
        self.assertGreater(e1.GZ0, e1.CHAMBRE[2])

    def test_l_entree_donne_dans_l_antichambre_avec_le_coffre_le_levier_de_remise_et_la_cloche(self):
        for z in range(e1.ZC_GAUCHE - 1, e1.ZC_GAUCHE + 2):
            for y in range(PIEDS, PIEDS + 4):
                self.assertTrue(vide((e1.CHAMBRE[0], y, z)))
        self.assertEqual(nom(e1.LEVIER_REMISE), "donjon:levier_girouette")
        self.assertEqual(nom(e1.RAPPEL_6), "donjon:bouton_carillon")
        self.assertTrue(vide(e1.COFFRE_CLE))                                                           # le coffre n'est pas la : il apparait
        self.assertLess(e1.COFFRE_CLE[0], e1.GX0)
        self.assertLess(e1.LEVIER_REMISE[0], e1.GX0)

    def test_aucun_monstre_prevu_dans_la_chambre(self):
        self.assertNotIn("rotors", [k for k in INFOS["etage1"] if k.startswith("monstre")])


class TestParcoursDeLEtage1(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.sans_cape = verif.atteindre(BLOCS, INFOS, grappin=True, cape=False)
        cls.sans_grappin = verif.atteindre(BLOCS, INFOS, grappin=False, cape=True)

    def _perche(self, cle):
        return tuple(math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])

    def test_avec_le_grappin_et_la_cape_on_va_des_soufflets_a_la_chambre_des_rotors(self):
        for cle in ("galerie1", "galerie2", "galerie3", "galerie4", "salle5", "couloir_haut", "couloir_haut2", "chambre"):
            self.assertIn(self._perche(cle), self.tout, cle)
        self.assertTrue(pres(self.tout, e1.ANNEAU, 30))
        for p in (e1.LEVIERS_G[0], e1.LEVIERS_G[1], e1.LEVIER_REMISE, e1.RAPPEL_G, e1.RAPPEL_5, e1.RAPPEL_6):
            self.assertTrue(pres(self.tout, p, MARGE_MAIN), p)
        for d in INFOS["etage1"]["rotors"]["deflecteurs"]:
            self.assertTrue(pres(self.tout, d, MARGE_MAIN), d)

    def test_sans_la_cape_les_roues_ne_tournent_pas_et_l_escalier_reste_ferme(self):
        self.assertFalse([c for c in self.sans_cape if c[1] >= e1.PIEDS][:8])

    def test_sans_le_grappin_on_n_arrive_pas_plus_loin_que_la_poterne(self):
        self.assertFalse([c for c in self.sans_grappin if c[2] < 26][:8])

    def test_le_couloir_de_droite_et_sa_rive_restent_hors_d_atteinte_sans_paravoile(self):
        zc = e1.ZC_DROITE
        pres_de_la_rive = [c for c in self.tout if e1.RIVE[0] <= c[0] <= e1.RIVE[1] + 1 and c[1] >= e1.E1 + 4]
        self.assertFalse(pres_de_la_rive[:8])
        self.assertTrue([c for c in self.tout if c[1] == PIEDS and e1.BRECHE_DROITE[0] - 8 <= c[0] < e1.BRECHE_DROITE[0] and abs(c[2] - zc) <= 1])

    def test_sans_tirer_l_anneau_ni_le_couloir_du_haut_ni_la_chambre_ne_sont_atteints(self):
        """C'est la grille qui ferme le couloir : on fait tous les mecanismes sauf elle."""
        sans = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, evenements=("la grille de la galerie", "la grille de l'escalier"))
        self.assertIn(self._perche("salle5"), sans)
        self.assertFalse([c for c in sans if c[0] >= 10 and -67 <= c[2] <= -58][:8])
        self.assertIn(self._perche("chambre"), self.tout)

    def test_l_anneau_n_est_atteignable_qu_au_grappin(self):
        self.assertFalse(pres(self.sans_grappin, e1.ANNEAU, MARGE_MAIN))


# ------------------------------------------------------------------------------------------------ la logique de l'etage 1
def monde_de(p):
    return tuple(ds.monde(p))


def texte(p):
    return " ".join(map(str, monde_de(p)))


class Jeu:
    """Rejoue les fonctions du souffle des rotors sur un monde fait des seuls blocs que ces fonctions touchent. Il ne comprend que ce
    qu'elles ecrivent (fill de courant, setblock de rotor, appels de fonction) : une commande inconnue fait echouer le test."""

    def __init__(self, reglage):
        self.h = reglage
        self.courants = {}                                                # (x, y, z) -> sens
        r = INFOS["etage1"]["rotors"]
        self.rotors = {monde_de(p): False for p in r["rotors"]}
        self.reussite = 0
        self.pleins = {monde_de(p) for p in r["deflecteurs"] + r["rotors"]}
        for c, rr in r["murs"]:
            x, y, z = e1.case(c, rr)
            self.pleins |= {monde_de((x + dx, y + h, z + dz)) for dx in (0, 1) for dz in (0, 1) for h in range(3)}

    def jouer(self, fonction):
        for ligne in lignes(fonction):
            if ligne.startswith("scoreboard players operation #hv souffles"):
                continue
            m = re.fullmatch(r"(?:execute if score #h souffles matches (\d+) run )?function atelier:(\w+)", ligne)
            if m:
                if m.group(1) is None or int(m.group(1)) == self.h:
                    self.jouer(m.group(2))
                continue
            m = re.fullmatch(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) minecraft:air replace donjon:courant_air", ligne)
            if m:
                a = [int(v) for v in m.groups()]
                for c in list(self.courants):
                    if all(a[i] <= c[i] <= a[i + 3] for i in range(3)):
                        del self.courants[c]
                continue
            m = re.fullmatch(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) donjon:courant_air\[facing=(\w+),force=1\] replace minecraft:air", ligne)
            if m:
                a = [int(v) for v in m.groups()[:6]]
                for c in itertools.product(*(range(a[i], a[i + 3] + 1) for i in range(3))):
                    if c not in self.pleins and c not in self.courants:
                        self.courants[c] = m.group(7)
                continue
            m = re.fullmatch(r"setblock (-?\d+) (-?\d+) (-?\d+) donjon:rotor_vent\[facing=north,tourne=(true|false),phase=0\]", ligne)
            if m:
                self.rotors[tuple(int(v) for v in m.groups()[:3])] = m.group(4) == "true"
                continue
            if ligne == "execute if score #rotors souffles matches 0 run function atelier:souffles_rotors_reussi":
                self.reussite += 1
                continue
            raise AssertionError(f"commande inconnue : {ligne}")


def reglage_lu(orient):
    """Le nombre que `souffles_rotors_tick` calcule quand les cinq deflecteurs ont les sens `orient`."""
    r = INFOS["etage1"]["rotors"]
    sens = {monde_de(p): rot.FACINGS[o] for p, o in zip(r["deflecteurs"], orient)}
    somme = 0
    for ligne in lignes("souffles_rotors_tick"):
        m = re.fullmatch(r"execute if block (-?\d+) (-?\d+) (-?\d+) donjon:deflecteur\[facing=(\w+)\] run scoreboard players add #h souffles (\d+)", ligne)
        if m and sens[tuple(int(v) for v in m.groups()[:3])] == m.group(4):
            somme += int(m.group(5))
    return somme


class TestSouffleDesRotors(unittest.TestCase):
    def test_pour_les_1024_reglages_les_fonctions_posent_exactement_le_souffle_du_dossier(self):
        r = INFOS["etage1"]["rotors"]
        for orient in itertools.product("hdbg", repeat=5):
            jeu = Jeu(reglage_lu(orient))
            jeu.rotors = {p: True for p in jeu.rotors}                     # l'etat d'avant : on verifie que tout est efface puis repose
            jeu.courants = {(0, 0, 0): "north"}
            jeu.courants.update({monde_de((e1.GX0 + k, e1.PIEDS, e1.GZ0)): "east" for k in range(4)})
            jeu.jouer("souffles_vent")
            attendus, traverses = {}, set()
            for (c, rr), d in rot.souffle_dirige(orient):
                x, y, z = e1.case(c, rr)
                for dx, dz, h in itertools.product((0, 1), (0, 1), range(3)):
                    p = monde_de((x + dx, y + h, z + dz))
                    if p not in jeu.pleins:
                        attendus.setdefault(p, rot.FACINGS[d])
                if (c, rr) in rot.ROTORS:
                    traverses.add(monde_de(r["rotors"][rot.ROTORS.index((c, rr))]))
            attendus[(0, 0, 0)] = "north"                                    # hors de la grille : le jeu n'y touche pas
            self.assertEqual({p: v for p, v in jeu.courants.items() if p == (0, 0, 0) or p[0] >= 0 or True}, attendus, orient)
            self.assertEqual({p for p, v in jeu.rotors.items() if v}, traverses, orient)
            self.assertEqual(jeu.reussite, 1 if rot.tous_tournent(orient) else 0, orient)

    def test_le_reglage_lu_est_un_nombre_distinct_de_0_a_1023(self):
        lus = {reglage_lu(o) for o in itertools.product("hdbg", repeat=5)}
        self.assertEqual(lus, set(range(1024)))
        self.assertEqual(reglage_lu(("h",) * 5), 0)
        self.assertEqual(reglage_lu(tuple(rot.DEPART)), e1l.reglage(rot.DEPART))

    def test_seize_trajets_et_chaque_reglage_a_exactement_une_ligne_d_aiguillage(self):
        self.assertEqual(len(e1l.trajets()), 16)
        aiguillage = [ligne for ligne in lignes("souffles_vent") if ligne.startswith("execute if score #h souffles matches")]
        nombres = [int(re.search(r"matches (\d+)", ligne).group(1)) for ligne in aiguillage]
        self.assertEqual(sorted(nombres), list(range(1024)))

    def test_seuls_quatre_reglages_font_reussir_et_le_depart_non(self):
        def reussit(orient):
            jeu = Jeu(reglage_lu(orient))
            jeu.jouer("souffles_vent")
            return jeu.reussite

        gagnants = [o for o in itertools.product("hdbg", repeat=5) if reussit(o)]
        self.assertEqual(len(gagnants), 4)
        self.assertEqual({o[:4] for o in gagnants}, {("h", "d", "b", "g")})
        jeu = Jeu(reglage_lu(rot.DEPART))
        jeu.jouer("souffles_vent")
        self.assertEqual(jeu.reussite, 0)
        self.assertLessEqual(sum(jeu.rotors.values()), 2)

    def test_le_reglage_n_est_relu_que_si_quelqu_un_est_la_et_le_souffle_n_est_repose_que_s_il_a_change(self):
        zone = next(ligne for ligne in lignes("souffles_tick") if ligne.endswith("function atelier:souffles_rotors_tick"))
        self.assertIn("execute if entity @a[", zone)
        self.assertIn("gamemode=!spectator", zone)
        self.assertIn("execute unless score #h souffles = #hv souffles run function atelier:souffles_vent", lignes("souffles_rotors_tick"))
        self.assertIn("scoreboard players operation #hv souffles = #h souffles", lignes("souffles_vent"))

    def test_la_reussite_n_arrive_qu_une_fois_puis_le_coffre_apparait_avec_la_cle_d_etain(self):
        reussite = lignes("souffles_rotors_reussi")
        self.assertIn("scoreboard players set #rotors souffles 1", reussite)
        coffre = lignes("souffles_coffre")[0]
        self.assertIn(f"setblock {texte(e1.COFFRE_CLE)} minecraft:chest[facing=east]", coffre)
        self.assertIn('id:"donjon:cle_etain",count:1', coffre)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:souffles_coffre", reussite)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_rotors", reussite)
        for k in range(1, 17):
            for ligne in lignes(f"souffles_vent_{k}"):
                if "souffles_rotors_reussi" in ligne:
                    self.assertTrue(ligne.startswith("execute if score #rotors souffles matches 0 run "), ligne)

    def test_le_levier_de_remise_rend_les_cinq_deflecteurs_a_leur_reglage_de_depart(self):
        remise = lignes("souffles_rotors_remise")
        r = INFOS["etage1"]["rotors"]
        for p, sens in zip(r["deflecteurs"], r["depart"]):
            self.assertIn(f"setblock {texte(p)} donjon:deflecteur[facing={sens}]", remise)
        self.assertTrue(any("levier_girouette[face=floor,facing=north,powered=false]" in ligne for ligne in remise))

    def test_les_rotors_alternent_leurs_deux_images_tant_qu_ils_tournent(self):
        tick = lignes("souffles_rotors_tick")
        self.assertEqual(len([ligne for ligne in tick if "tourne=true,phase=0] run setblock" in ligne]), 3)
        self.assertEqual(len([ligne for ligne in tick if "tourne=true,phase=1] run setblock" in ligne]), 3)
        self.assertIn("execute if score #rt souffles matches 8.. run scoreboard players set #rt souffles 0", tick)


class TestGalerieEtSalles(unittest.TestCase):
    def test_chaque_levier_retourne_son_courant_de_travers_et_la_manche_avec_lui(self):
        tick = lignes("souffles_tick")
        for k, c in enumerate(e1.COURANTS_G, start=1):
            x0, y0, z0, x1, y1, z1 = c["boite"]
            boite = f"{texte((x0, y0, z0))} {texte((x1, y1, z1))}"
            for suffixe, sens in (("sens", c["sens"]), ("autre", c["autre"])):
                corps = lignes(f"souffles_trav{k}_{suffixe}")
                self.assertIn(f"fill {boite} minecraft:air replace donjon:courant_air", corps)
                self.assertIn(f"fill {boite} donjon:courant_air[facing={sens},force=2] replace minecraft:air", corps)
                self.assertIn(f"setblock {texte(c['temoin'])} donjon:manche_a_air[facing={sens},force=2]", corps)
            self.assertIn(f"scoreboard players set #trav{k} souffles 0", lignes(f"souffles_trav{k}_sens"))
            self.assertIn(f"scoreboard players set #trav{k} souffles 1", lignes(f"souffles_trav{k}_autre"))
            levier = texte(e1.LEVIERS_G[k - 1])
            self.assertIn(f"execute if score #trav{k} souffles matches 0 if block {levier} donjon:levier_girouette[powered=true] "
                          f"run function atelier:souffles_trav{k}_autre", tick)
            self.assertIn(f"execute if score #trav{k} souffles matches 1 if block {levier} donjon:levier_girouette[powered=false] "
                          f"run function atelier:souffles_trav{k}_sens", tick)

    def test_les_courants_de_travers_sont_ceux_du_depart_apres_la_remise_a_zero(self):
        reset = lignes("souffles_reset")
        for k in (1, 2):
            self.assertIn(f"function atelier:souffles_trav{k}_sens", reset)
        for p in (*e1.LEVIERS_G, e1.LEVIER_REMISE):
            self.assertIn(f"setblock {texte(p)} donjon:levier_girouette[face=floor,facing=north,powered=false]", reset)

    def test_deux_squelettes_au_casque_incassable_une_seule_fois_en_entrant_dans_la_galerie(self):
        invoques = [ligne for ligne in lignes("souffles_squelettes") if ligne.startswith("summon minecraft:skeleton ")]
        self.assertEqual(len(invoques), 4)                                     # doubles (Luca, 9/12)
        for ligne in invoques:
            self.assertIn("minecraft:unbreakable", ligne)
            self.assertIn('HandItems:[{id:"minecraft:bow",count:1,components:{"minecraft:unbreakable":{}}},{}]', ligne)        # /summon ne leur donne pas d'arc : ils tapaient a la main
            self.assertIn("HandDropChances:[0.0f,0.0f]", ligne)
            self.assertIn("PersistenceRequired:1b", ligne)
        self.assertIn("scoreboard players set #galerie souffles 1", lignes("souffles_galerie_atteinte"))
        self.assertTrue(any(ligne.startswith("execute if score #galerie souffles matches 0 if entity @a[") for ligne in lignes("souffles_tick")))

    def test_la_brise_vient_une_fois_et_ne_laisse_rien_a_ramasser(self):
        self.assertEqual(sum(ligne.startswith("summon minecraft:breeze ") for ligne in lignes("souffles_salle5_atteinte")), 2)
        self.assertIn("scoreboard players set #salle5 souffles 1", lignes("souffles_salle5_atteinte"))
        with tempfile.TemporaryDirectory() as dossier:
            save, exports = Path(dossier) / "monde", Path(dossier) / "exports"
            exports.mkdir()
            ds.ecrire(save, PARTS, INFOS, exports=exports)
            perte = json.loads((save / "datapacks/atelier/data/minecraft/loot_table/entities/breeze.json").read_text(encoding="utf-8"))
        self.assertEqual(perte, {"type": "minecraft:entity", "pools": []})

    def test_l_anneau_tire_leve_la_grille_une_fois_et_la_remise_a_zero_la_rebaisse(self):
        tick = lignes("souffles_tick")
        self.assertIn(f"execute if score #anneau souffles matches 0 if block {texte(e1.ANNEAU)} donjon:anneau_traction[tire=true] "
                      "run function atelier:souffles_anneau", tick)
        ouvre = lignes("souffles_anneau")
        reset = lignes("souffles_reset")
        for c in e1.GRILLE_ANNEAU:
            self.assertIn(f"setblock {texte(c)} minecraft:air", ouvre)
            self.assertIn(f"setblock {texte(c)} {e1l.BARREAUX}", reset)
        self.assertIn(f"setblock {texte(e1.ANNEAU)} donjon:anneau_traction[facing=south,tire=false]", reset)
        self.assertEqual(dict(BLOCS[e1.GRILLE_ANNEAU[0]][1]), {"east": "false", "north": "true", "south": "true", "waterlogged": "false", "west": "false"})

    def test_les_trois_cloches_de_rappel_ramenent_a_la_salle_des_soufflets(self):
        tick = lignes("souffles_tick")
        for p in (e1.RAPPEL_G, e1.RAPPEL_5, e1.RAPPEL_6):
            xyz = texte(p)
            self.assertIn(f"execute if block {xyz} donjon:bouton_carillon[powered=true] positioned {xyz} as @a[distance=..4,gamemode=!spectator] "
                          "run function atelier:souffles_rappel_haut", tick)
            self.assertEqual(dict(BLOCS[p][1])["rappel"], "true")
        perche = INFOS["plateformes"]["soufflets"]["perche"]
        self.assertTrue(any(ligne.startswith(f"tp @s {texte(perche[:3])} ") for ligne in lignes("souffles_rappel_haut")))

    def test_la_remise_a_zero_efface_tout_ce_qu_on_a_fait_a_l_etage_1(self):
        reset = lignes("souffles_reset")
        for attendu in ("kill @e[tag=souffles_mob]", "function atelier:souffles_vent_efface", "function atelier:souffles_rotors_remise",
                        "scoreboard players set #hv souffles -1", f"setblock {texte(e1.COFFRE_CLE)} minecraft:air"):
            self.assertIn(attendu, reset)
        for c in ("galerie", "trav1", "trav2", "anneau", "salle5", "rotors", "rt"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", reset)
        self.assertLess(reset.index("scoreboard players set #rotors souffles 0"), reset.index("scoreboard players set #hv souffles -1"))

    def test_objectifs_de_l_etage_1_sans_orientation_ni_solution(self):
        textes = re.findall(r'title @a\[tag=!cine\] actionbar \{"text":"([^"]+)"', F["souffles_objectif"])
        self.assertGreaterEqual(len(textes), 7)
        self.assertEqual(textes[3:7], list(souffles_explications.ETAPES[3:7]))
        for t in textes:
            self.assertFalse(re.search(r"\b(nord|sud|ouest|gauche|droite)\b|l'est\b", t.lower()), t)       # « est » seul est le verbe

    def test_en_revenant_apres_une_pose_on_reapparait_a_la_galerie_une_fois_qu_on_y_est_alle(self):
        self.assertIn(f"execute if score #etape souffles matches 3.. run spawnpoint @s {' '.join(str(int(v // 1)) for v in monde_de(INFOS['plateformes']['galerie1']['perche'][:3]))} 180",
                      lignes("souffles_arrivee"))

    def test_deux_scenes_de_plus_la_galerie_et_les_rotors(self):
        for s in ("galerie", "rotors"):
            self.assertIn(f"souffles_cine_debut_{s}", F)
            self.assertIn(f"souffles_cine_{s}", F)
        self.assertIn("function atelier:souffles_coffre", F["souffles_cine_rotors"])
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_galerie", lignes("souffles_galerie_atteinte"))


if __name__ == "__main__":
    unittest.main()
