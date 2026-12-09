# [claude-build]
"""La Tour des Souffles, version 5, aile C (la Voliere, la passerelle haute, le Paratonnerre, la penne d'orage et sa lampe) : la forme, les
vols simules sur les blocs poses (planer, s'accrocher en vol, rouvrir la voile ; le courant que leve l'anneau), les sorties de parcours, la
logique du datapack, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_aile_c
"""
import math
import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_aile_c as ac  # noqa: E402
import souffles_etage2 as e2  # noqa: E402
import souffles_explications as ex  # noqa: E402
import souffles_grappin as sg  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR  # noqa: E402
from test_souffles import BLOCS, F, INFOS, PARTS, images, lignes, nom, rien_devant  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
# la reaction du joueur : ticks entre la fin de la traction et le second appui sur ESPACE (12 ticks = 0,6 s)
REACTIONS = (0, 6, 12)
DEPARTS_VOLIERE = (-31.5, -28.5, -26.5)                     # z des departs, au bord ouest du sol d'entree
RATTRAPE_SOUS = 76.0                                        # les pieds sous cette hauteur : on est ramene au dernier perchoir


def vide(c):
    return nom(c) in VIDES


def solide(c):
    return c in BLOCS and BLOCS[c][0].split(":", 1)[1] not in sv.TRAVERSABLES


def centre(c):
    return tuple(v + 0.5 for v in c)


def dessus(boite, y, p, marge=0.3):
    """Les pieds `p` sont poses sur le sol (x0, x1, z0, z1) de bloc `y` (un joueur deborde d'un demi-corps au plus)."""
    x0, x1, z0, z1 = boite
    return abs(p[1] - (y + 1)) < 0.01 and x0 - marge <= p[0] <= x1 + 1 + marge and z0 - marge <= p[2] <= z1 + 1 + marge


def chute_libre(m, p, v, ticks, fond=60.0):
    """`ticks` de chute libre depuis `p` avec la vitesse `v` : (pieds, vitesse, pose)."""
    p, v = list(p), list(v)
    for _ in range(ticks):
        v = [v[0] * 0.91, (v[1] - 0.08) * 0.98, v[2] * 0.91]
        p, _, _, sol = sv.bouge(m, p, v)
        if sol or p[1] < fond:
            return tuple(p), tuple(v), sol
    return tuple(p), tuple(v), False


def arrivee_finale(m, fin, trace):
    """Ou l'on se retrouve : la ou l'on s'est pose, ou, jauge vide, au bout de la chute."""
    p = trace[-1][1]
    if fin == "epuise":
        p, _, _ = chute_libre(m, p, (0.0, -sv.CHUTE, 0.0), 400)
    return p


def vers(cible, avancer=1):
    return lambda t, p, monte: (sv.lacet_vers(p, cible), 0.0, avancer)


class Voliere:
    """Le monde de la salle 16 et le premier temps du vol : on marche hors du sol d'entree vers l'ouest, voile ouverte, vers l'ancrage."""

    def __init__(self):
        self.m = sv.Monde(BLOCS, [])
        self.ancre = ac.ANCRE_16
        x0, x1, z0, z1 = ac.PERCHOIR_16
        self.cible = (x1 - 6.0, (z0 + z1 + 1) / 2)

    def plane(self, z):
        depart = (ac.ENTREE_16[0] - 0.35, ac.Y0 + 1.0, z)
        return sv.vol(self.m, depart, (-0.2, -0.08, 0.0), vers((self.ancre[0] + 0.5, self.ancre[2] + 0.5)))

    def vol_complet(self, pieds, tick, reaction):
        """Tir en vol au tick `tick`, traction, `reaction` ticks de chute, voile rouverte avec ce qui reste de jauge. Rend la ou l'on finit."""
        pris = sg.accroche(self.m, pieds, centre(self.ancre), INFOS["ancres"])
        if pris is None or pris[1] != self.ancre:
            return None
        r = sg.traction(self.m, pieds, pris[0], chute=False)
        p, v, pose = chute_libre(self.m, r["pieds"], r["vitesse"], reaction)
        if pose:
            return p
        fin, trace = sv.vol(self.m, p, v, vers(self.cible), ticks=sv.ENDURANCE - (tick + 1))
        if min([p[1], *(q[1][1] for q in trace)]) < RATTRAPE_SOUS:
            return None
        return arrivee_finale(self.m, fin, trace)


class TestLaTractionEnVol(unittest.TestCase):
    def test_la_traction_sans_chute_rend_l_endroit_et_la_vitesse_du_lacher(self):
        m = sv.Monde({(0, 20, 0): ("donjon:ancrage", {})}, [])
        r = sg.traction(m, (0.5, 5.0, 6.5), (0.5, 19.95, 0.5), chute=False)
        self.assertEqual(r["fin"], "arrive")
        self.assertEqual(r["vitesse"], (0.0, 0.0, 0.0))                                     # arrive : le mod arrete le joueur
        self.assertLess(math.dist((r["pieds"][0], r["pieds"][1] + sg.MILIEU, r["pieds"][2]), (0.5, 19.95, 0.5)), sg.ARRIVEE + 0.1)

    def test_espace_en_route_garde_l_elan_et_ajoute_un_saut(self):
        m = sv.Monde({}, [])
        r = sg.traction(m, (0.5, 5.0, 12.5), (0.5, 19.95, 0.5), chute=False, espace=8)
        self.assertEqual(r["fin"], "espace")
        self.assertGreater(r["vitesse"][1], sg.SAUT_LACHER)
        self.assertLess(r["vitesse"][2], 0.0)


class TestFormeDeLAileC(unittest.TestCase):
    def test_le_perchoir_la_passerelle_et_le_depart_sont_six_blocs_au_dessus_du_perron_la_tour_six_de_plus(self):
        self.assertEqual(ac.Y0, 84)
        self.assertEqual(ac.Y16 - ac.Y0, 6)
        self.assertEqual(ac.Y17 - ac.Y16, 6)
        for boite, y in ((ac.ENTREE_16, ac.Y0), (ac.PERCHOIR_16, ac.Y16), (ac.DEPART_17, ac.Y16), (ac.TOUR, ac.Y17)):
            x0, x1, z0, z1 = boite
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    self.assertTrue(solide((x, y, z)), (x, y, z))

    def test_on_va_du_perron_au_sol_d_entree_a_pied_et_pas_plus_loin(self):
        perron = INFOS["plateformes"]["perron"]["perche"]
        vu = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=perron[:3], evenements=False)
        ex0, ex1, ez0, ez1 = ac.ENTREE_16
        self.assertTrue(any(ex0 <= x <= ex1 and ez0 <= z <= ez1 and y == ac.Y0 + 1 for x, y, z in vu), "le sol d'entree")
        for x0, x1, z0, z1 in (ac.PERCHOIR_16, *ac.PASSERELLE, ac.DEPART_17, ac.TOUR):
            self.assertFalse([c for c in vu if x0 <= c[0] <= x1 and z0 <= c[2] <= z1 and c[1] > ac.Y16 - 1], (x0, z0))

    def test_la_cage_est_fermee_hors_de_ses_deux_portes(self):
        x0, x1, z0, z1 = ac.CAGE
        porte_sud = {(x, y, z1) for x in range(ac.COULOIR[0], ac.COULOIR[1] + 1) for y in range(ac.Y0 + 1, ac.Y0 + 5)}
        porte_nord = {(x, y, z0) for x in range(ac.PASSERELLE[0][0], ac.PASSERELLE[0][1] + 1) for y in range(ac.Y16 + 1, ac.Y16 + 5)}
        trous = [(x, y, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) for y in range(ac.BAS_CAGE, ac.HAUT_CAGE)
                 if (x in (x0, x1) or z in (z0, z1)) and not solide((x, y, z)) and (x, y, z) not in porte_sud | porte_nord]
        self.assertEqual(trous, [], trous[:8])
        ciel = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if not solide((x, ac.HAUT_CAGE, z))]
        self.assertEqual(ciel, [], "un fantome qui voit le ciel brule")
        for c in porte_sud | porte_nord:
            self.assertTrue(vide(c), c)

    def test_les_barreaux_ont_les_raccords_que_le_jeu_leur_donne_et_rejoignent_leurs_montants(self):
        """Le jeu recalcule les raccords a la pose : vers un barreau ou un bloc plein oui, vers le vide ou la colonne de 12 pixels non. Ecrits
        autrement, ils comptent comme des retouches a la capture ; et un montant qui ne s'y raccorde pas laisse un jour a la grille."""
        pleins = ("minecraft:iron_bars", "donjon:garde_corps", "donjon:pierre_blonde", "minecraft:smooth_quartz", "minecraft:quartz_pillar",
                  "minecraft:mossy_cobblestone", "minecraft:stone", "minecraft:tuff")
        creux = ("minecraft:air", "minecraft:light", "donjon:colonne_blonde")
        x0, x1, z0, z1 = ac.CAGE
        faux, jours = [], []
        for (x, y, z), (n, props) in PARTS["souffles_aile_c"].items():
            if n != "minecraft:iron_bars":
                continue
            for cote, (dx, dz) in {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items():
                v = nom((x + dx, y, z + dz))
                self.assertIn(v, pleins + creux, (x, y, z, cote))
                if dict(props)[cote] != ("true" if v in pleins else "false"):
                    faux.append(((x, y, z), cote, v))
                le_long = (x in (x0, x1) and dz != 0) or (z in (z0, z1) and dx != 0)
                if le_long and v == "donjon:colonne_blonde":
                    jours.append(((x, y, z), cote))
        self.assertEqual(jours, [], (len(jours), jours[:6]))
        self.assertEqual(faux, [], (len(faux), faux[:6]))

    def test_les_deux_portes_de_la_cage_ont_un_vrai_sol(self):
        for x in range(ac.PASSERELLE[0][0], ac.PASSERELLE[0][1] + 1):
            self.assertIn(nom((x, ac.Y16, ac.CAGE[2])), ("minecraft:smooth_quartz", "donjon:pierre_blonde"), x)
        for x in range(ac.COULOIR[0], ac.COULOIR[1] + 1):
            self.assertIn(nom((x, ac.Y0, ac.CAGE[3])), ("minecraft:smooth_quartz", "donjon:pierre_blonde"), x)

    def test_l_aile_c_n_ecrase_rien_des_autres_parties_de_la_tour(self):
        autres = {}
        for cle, part in PARTS.items():
            if cle not in ("souffles_aile_c", "souffles_retouches"):
                autres.update(part)
        ecrases = [p for p, b in PARTS["souffles_aile_c"].items() if p in autres and autres[p] != AIR and autres[p] != b]
        self.assertEqual(ecrases, [], ecrases[:8])

    def test_les_points_de_reapparition_sont_un_sol_sous_deux_cases_libres(self):
        for cle in ("voliere", "perchoir_16", "depart_17", "tour_17"):
            x, y, z = (math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])
            self.assertTrue(solide((x, y - 1, z)), cle)
            self.assertTrue(vide((x, y, z)) and vide((x, y + 1, z)), (cle, nom((x, y, z)), nom((x, y + 1, z))))

    def test_les_endroits_ou_l_on_se_tient_sont_eclaires(self):
        cases = []
        for boite, y in ((ac.ENTREE_16, ac.Y0), (ac.PERCHOIR_16, ac.Y16), (ac.DEPART_17, ac.Y16), (ac.TOUR, ac.Y17), *((s, ac.Y16) for s in ac.PASSERELLE)):
            x0, x1, z0, z1 = boite
            cases += [(x, y + 1, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
        cases += [(x, ac.Y0 + 1, z) for x in range(ac.COULOIR[0], ac.COULOIR[1] + 1) for z in range(ac.COULOIR[2], ac.COULOIR[3] + 1)]
        sombres = verif.sombres(BLOCS, [c for c in cases if vide(c)])
        self.assertEqual(sombres, [], sombres[:10])


class TestLesVolsDeLaVoliere(unittest.TestCase):
    def setUp(self):
        self.v = Voliere()

    def test_depuis_le_sol_d_entree_le_grappin_ne_voit_pas_l_ancrage(self):
        ex0, ex1, ez0, ez1 = ac.ENTREE_16
        vus = []
        for ix in range((ex1 + 1 - ex0) * 4):
            for iz in range((ez1 + 1 - ez0) * 2):
                for saut in (0.0, 0.6, 1.25):
                    p = (ex0 + 0.05 + ix / 4, ac.Y0 + 1 + saut, ez0 + 0.25 + iz / 2)
                    r = sg.accroche(self.v.m, p, centre(ac.ANCRE_16), INFOS["ancres"])
                    if r and r[1] == ac.ANCRE_16:
                        vus.append(p)
        self.assertEqual(vus, [], vus[:5])

    def test_la_voile_seule_n_atteint_pas_le_perchoir(self):
        for z in DEPARTS_VOLIERE:
            depart = (ac.ENTREE_16[0] - 0.35, ac.Y0 + 1.0, z)
            for lacet in range(30, 151, 5):
                for tangage in (0.0, -30.0, -60.0):
                    fin, trace = sv.vol(self.v.m, depart, (-0.2, -0.08, 0.0), lambda t, p, monte: (float(lacet), tangage, 1))
                    self.assertFalse(dessus(ac.PERCHOIR_16, ac.Y16, arrivee_finale(self.v.m, fin, trace)), (z, lacet, tangage))

    def test_planer_s_accrocher_en_vol_puis_rouvrir_la_voile_pose_sur_le_perchoir(self):
        for z in DEPARTS_VOLIERE:
            fin, trace = self.v.plane(z)
            for reaction in REACTIONS:
                reussis = []
                for tick in range(10, 100, 3):
                    if trace[tick][1][1] < RATTRAPE_SOUS:
                        break
                    ou = self.v.vol_complet(trace[tick][1], tick, reaction)
                    if ou is not None and dessus(ac.PERCHOIR_16, ac.Y16, ou):
                        reussis.append(tick)
                self.assertGreaterEqual(len(reussis), 20, (z, reaction, reussis))        # au moins 3 s pendant lesquelles tirer reussit

    def test_sans_rouvrir_la_voile_on_ne_rejoint_pas_le_perchoir(self):
        fin, trace = self.v.plane(-28.5)
        for tick in range(10, 100, 3):
            pris = sg.accroche(self.v.m, trace[tick][1], centre(ac.ANCRE_16), INFOS["ancres"])
            if pris is None or pris[1] != ac.ANCRE_16:
                continue
            r = sg.traction(self.v.m, trace[tick][1], pris[0], chute=False)
            p, _, _ = chute_libre(self.v.m, r["pieds"], r["vitesse"], 400)
            self.assertFalse(dessus(ac.PERCHOIR_16, ac.Y16, p), (tick, p))

    def test_le_grappin_seul_sans_voile_ne_mene_pas_au_perchoir(self):
        m = self.v.m
        for z in DEPARTS_VOLIERE:
            for v0 in ((-0.22, 0.0, 0.0), (-0.36, 0.42, 0.0)):                           # marcher, sauter en courant
                p, v = (ac.ENTREE_16[0] - 0.05, ac.Y0 + 1.0, z), v0
                for tick in range(30):
                    p, v, pose = chute_libre(m, p, v, 1)
                    if pose or p[1] < RATTRAPE_SOUS:
                        break
                    pris = sg.accroche(m, p, centre(ac.ANCRE_16), INFOS["ancres"])
                    if pris is None or pris[1] != ac.ANCRE_16:
                        continue
                    for espace in (None, *range(1, 40, 3)):
                        r = sg.traction(m, p, pris[0], chute=False, espace=espace)
                        ou, _, _ = chute_libre(m, r["pieds"], r["vitesse"], 400)
                        self.assertFalse(dessus(ac.PERCHOIR_16, ac.Y16, ou), (z, v0, tick, espace, ou))


class Paratonnerre:
    def __init__(self, courant=True):
        self.m = sv.Monde(BLOCS, [ac.COURANT_17["boite"]] if courant else [])
        x0, y0, z0, x1, y1, z1 = ac.COURANT_17["boite"]
        self.colonne = ((x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2)
        tx0, tx1, tz0, tz1 = ac.TOUR
        self.tour = ((tx0 + tx1 + 1) / 2, (tz0 + tz1 + 1) / 2)

    def pilote(self, haut):
        """Vers la colonne ; dedans on lache Avancer pour monter ; passe `haut`, cap sur la tour."""
        etat = {"parti": False}

        def p_(t, p, monte):
            etat["parti"] = etat["parti"] or p[1] >= haut
            if etat["parti"]:
                return (sv.lacet_vers(p, self.tour), 0.0, 1)
            return (sv.lacet_vers(p, self.colonne), 0.0, 0 if monte else 1)
        return p_


class TestLeParatonnerre(unittest.TestCase):
    def test_l_anneau_se_vise_depuis_tout_le_depart(self):
        m = sv.Monde(BLOCS, [])
        x0, x1, z0, z1 = ac.DEPART_17
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                r = sg.accroche(m, (x + 0.5, ac.Y16 + 1.0, z + 0.5), centre(ac.ANNEAU), INFOS["ancres"])
                self.assertTrue(r and r[1] == ac.ANNEAU, (x, z, r))

    def test_avec_le_courant_on_plane_du_depart_jusqu_a_la_tour(self):
        s = Paratonnerre()
        x1 = ac.DEPART_17[1]
        for z in (-47.5, -45.5, -42.5, -40.5):
            for haut in (100.0, 102.0, 105.0):
                depart = (x1 + 1.35, ac.Y16 + 1.0, z)
                fin, trace = sv.vol(s.m, depart, (0.2, -0.08, 0.0), s.pilote(haut))
                ou = arrivee_finale(s.m, fin, trace)
                self.assertTrue(dessus(ac.TOUR, ac.Y17, ou), (z, haut, fin, trace[-1][1], ou))
                self.assertGreater(min(q[1][1] for q in trace), RATTRAPE_SOUS + 5, (z, haut))      # loin au-dessus du rattrapage

    def test_sans_le_courant_la_voile_seule_n_atteint_pas_la_tour(self):
        s = Paratonnerre(courant=False)
        x1 = ac.DEPART_17[1]
        for z in (-49.5, -45.5, -40.5):
            for lacet in range(-140, -39, 5):
                for tangage in (0.0, -45.0):
                    fin, trace = sv.vol(s.m, (x1 + 1.35, ac.Y16 + 1.0, z), (0.2, -0.08, 0.0), lambda t, p, monte: (float(lacet), tangage, 1))
                    self.assertFalse(dessus(ac.TOUR, ac.Y17, arrivee_finale(s.m, fin, trace)), (z, lacet, tangage))

    def test_sans_le_courant_l_anneau_non_plus_ne_mene_pas_a_la_tour(self):
        s = Paratonnerre(courant=False)
        x0, x1, z0, z1 = ac.DEPART_17
        for x in (x0 + 0.5, x1 + 0.5):
            for z in (z0 + 0.5, (z0 + z1) / 2, z1 + 0.5):
                pieds = (x, ac.Y16 + 1.0, z)
                pris = sg.accroche(s.m, pieds, centre(ac.ANNEAU), INFOS["ancres"])
                for espace in (None, *range(1, 45, 2)):
                    r = sg.traction(s.m, pieds, pris[0], chute=False, espace=espace)
                    p, v, pose = chute_libre(s.m, r["pieds"], r["vitesse"], 1)
                    for ouvre in range(0, 24, 4):                                           # ESPACE de nouveau : la voile
                        q, w, pose = chute_libre(s.m, p, v, ouvre)
                        if pose:
                            self.assertFalse(dessus(ac.TOUR, ac.Y17, q), (x, z, espace, ouvre, q))
                            continue
                        fin, trace = sv.vol(s.m, q, w, vers(s.tour))
                        ou = arrivee_finale(s.m, fin, trace)
                        self.assertFalse(dessus(ac.TOUR, ac.Y17, ou), (x, z, espace, ouvre, ou))


def txt(p):
    return ds.txt(p)


def zone(boite):
    """Le selecteur d'une boite (x0, y0, z0, x1, y1, z1), tel que le jeu le lit."""
    x0, y0, z0, x1, y1, z1 = boite
    c = ds.monde((x0, y0, z0))
    return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


PERCHOIRS_C = ("voliere", "perchoir_16", "depart_17", "tour_17")


def selecteur_c():
    cles = list(INFOS["plateformes"])
    rangs = [cles.index(c) + 1 for c in PERCHOIRS_C]
    return f"scores={{souffles_perche={min(rangs)}..{max(rangs)}}},gamemode=!spectator,gamemode=!creative"


# ------------------------------------------------------------------------------------------------ les sorties de parcours
def touche(p, boite):
    x0, y0, z0, x1, y1, z1 = boite
    return p[0] + 0.3 > x0 and p[0] - 0.3 < x1 + 1 and p[1] + 1.8 > y0 and p[1] < y1 + 1 and p[2] + 0.3 > z0 and p[2] - 0.3 < z1 + 1


def attrape(p):
    """Ce que le datapack fait a qui vient d'une plateforme de l'aile C (voir infos aile_c rattrapage)."""
    r = INFOS["aile_c"]["rattrapage"]
    return p[1] < r["sous"] or any(touche(p, b) for b in r["boites"])


def sur_le_parcours(p):
    for pl in INFOS["plateformes"].values():
        x0, x1, z0, z1 = pl["boite"]
        if x0 - 0.3 <= p[0] <= x1 + 1.3 and z0 - 0.3 <= p[2] <= z1 + 1.3 and pl["y"] + 0.4 <= p[1] <= pl["y"] + 3:
            return True
    for x0, x1, z0, z1 in ac.PASSERELLE:                                  # la passerelle et ses garde-corps
        if x0 - 1.3 <= p[0] <= x1 + 2.3 and z0 - 1.3 <= p[2] <= z1 + 2.3 and ac.Y16 + 0.5 < p[1] < ac.Y16 + 2.1:
            return True
    ax, ay, az = ac.ANNEAU                                            # debout sur l'anneau, contre son mat : un cul-de-sac sous la tour
    if abs(p[0] - ax - 0.5) <= 1.3 and abs(p[2] - az - 0.5) <= 1.3 and abs(p[1] - ay - 1) < 0.1:
        return True
    x0, x1, z0, z1 = ac.COULOIR
    return x0 - 1.0 <= p[0] <= x1 + 2.0 and z0 <= p[2] <= z1 + 1 and abs(p[1] - ac.Y0 - 1) < 0.1


def suivre(m, depart, v, pilote):
    """Un vol jusqu'au bout, rattrapage compris : None si l'on est rattrape, sinon la ou l'on se pose."""
    fin, trace = sv.vol(m, depart, v, pilote)
    if any(attrape(q) for _, q, _ in trace):
        return None
    p = trace[-1][1]
    if fin == "epuise":
        w = (0.0, -sv.CHUTE, 0.0)
        for _ in range(600):
            p, w, pose = chute_libre(m, p, w, 1)
            if attrape(p):
                return None
            if pose:
                break
    return p


def bords(boite, y, pas=4):
    x0, x1, z0, z1 = boite
    points = []
    for x in range(x0, x1 + 1, pas):
        points += [((x + 0.5, y + 1.0, z0 - 0.35), 180.0), ((x + 0.5, y + 1.0, z1 + 1.35), 0.0)]
    for z in range(z0, z1 + 1, pas):
        points += [((x0 - 0.35, y + 1.0, z + 0.5), 90.0), ((x1 + 1.35, y + 1.0, z + 0.5), -90.0)]
    return points


class TestOnNeSortPasDuParcours(unittest.TestCase):
    def setUp(self):
        self.m = sv.Monde(BLOCS, [ac.COURANT_17["boite"]])

    def test_le_rattrapage_de_l_aile_ne_touche_aucun_sol_du_parcours(self):
        for cle in PERCHOIRS_C:
            pl = INFOS["plateformes"][cle]
            x0, x1, z0, z1 = pl["boite"]
            for x, z in ((x0 + 0.5, z0 + 0.5), (x1 + 0.5, z1 + 0.5)):
                self.assertFalse(attrape((x, pl["y"] + 1.0, z)), cle)
                self.assertFalse(attrape((x, pl["y"] + 2.25, z)), (cle, "en sautant"))
        for x in range(ac.COULOIR[0], ac.COULOIR[1] + 1):
            for z in range(ac.COULOIR[2], ac.COULOIR[3] + 1):
                self.assertFalse(attrape((x + 0.5, ac.Y0 + 2.25, z + 0.5)), (x, z))

    def test_aucun_plane_depuis_les_plateformes_de_l_aile_ne_pose_hors_du_parcours(self):
        sorties = []
        for boite, y in ((ac.ENTREE_16, ac.Y0), (ac.PERCHOIR_16, ac.Y16), (ac.DEPART_17, ac.Y16), (ac.TOUR, ac.Y17), *((s, ac.Y16) for s in ac.PASSERELLE)):
            for pos, dehors in bords(boite, y):
                for saut in (0.0, 1.25):
                    depart = (pos[0], pos[1] + saut, pos[2])
                    if any(c in self.m.solides for c in sv.cases(sv.boite(depart))):
                        continue
                    for ecart in (-75, -35, 0, 35, 75):
                        lacet = dehors + ecart
                        a = math.radians(lacet)
                        p = suivre(self.m, depart, (-math.sin(a) * 0.2, -0.08, math.cos(a) * 0.2), lambda t, p, monte, c=lacet: (c, 0.0, 1))
                        if p is not None and not sur_le_parcours(p):
                            sorties.append((depart, lacet, tuple(round(v, 1) for v in p)))
        self.assertEqual(sorties, [], (len(sorties), sorties[:8]))

    def test_monter_dans_le_courant_puis_filer_ne_pose_pas_hors_du_parcours(self):
        s = Paratonnerre()
        sorties = []
        for z in (-49.5, -45.5, -40.5):
            for haut in (96.0, 104.0, 109.0):
                for lacet in range(-180, 180, 15):
                    etat = {"parti": False}

                    def pilote(t, p, monte, lacet=lacet, haut=haut, etat=etat):
                        etat["parti"] = etat["parti"] or p[1] >= haut
                        if etat["parti"]:
                            return (float(lacet), 0.0, 1)
                        return (sv.lacet_vers(p, s.colonne), 0.0, 0 if monte else 1)
                    p = suivre(s.m, (ac.DEPART_17[1] + 1.35, ac.Y16 + 1.0, z), (0.2, -0.08, 0.0), pilote)
                    if p is not None and not sur_le_parcours(p):
                        sorties.append((z, haut, lacet, tuple(round(v, 1) for v in p)))
        self.assertEqual(sorties, [], (len(sorties), sorties[:8]))

    def test_le_courant_du_puits_ne_mene_pas_a_la_passerelle_ni_au_paratonnerre(self):
        courant = (-7, 67, -2, -4, 90, 2)                                  # le courant de l'etage 4 (le plus haut du Puits)
        m = sv.Monde(BLOCS, [courant])
        for haut in (88.0, 90.0, 91.5):
            for lacet in range(-180, 180, 6):
                etat = {"parti": False}

                def pilote(t, p, monte, lacet=lacet, haut=haut, etat=etat):
                    etat["parti"] = etat["parti"] or p[1] >= haut
                    return (float(lacet), 0.0, 1) if etat["parti"] else (sv.lacet_vers(p, (-5.0, 0.5)), 0.0, 0)
                fin, trace = sv.vol(m, (-5.0, 68.0, 0.5), (0.0, 0.0, 0.0), pilote)
                p = arrivee_finale(m, fin, trace)
                for boite, y in ((ac.PERCHOIR_16, ac.Y16), (ac.DEPART_17, ac.Y16), (ac.TOUR, ac.Y17), *((s, ac.Y16) for s in ac.PASSERELLE)):
                    self.assertFalse(dessus(boite, y, p, 1.3), (haut, lacet, p))

    def test_rentrer_a_pied_de_l_aile_passe_par_la_boite_du_perron_qui_la_fait_oublier(self):
        """Le rattrapage suit la derniere plateforme foulee : qui rentre a pied doit toucher le perron avant d'aller ailleurs, sinon une
        descente dans le Puits le renverrait a la Voliere. On mure la boite du perron : plus aucune sortie."""
        p = INFOS["plateformes"]["perron"]
        x0, x1, z0, z1 = p["boite"]
        mure = dict(BLOCS)
        mure.update({(x, y, z): ("minecraft:barrier", {}) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                     for y in range(p["y"] + 1, p["y"] + 4)})
        depart = INFOS["plateformes"]["voliere"]["perche"][:3]
        for blocs, sort in ((BLOCS, True), (mure, False)):
            vu = verif.atteindre(blocs, INFOS, depart=depart, evenements=False, paravoile=True)
            dehors = sorted(c for c in vu if c[2] > ac.COULOIR[3])
            self.assertEqual(bool(dehors), sort, dehors[:8])

    def test_a_pied_et_au_grappin_depuis_l_arrivee_on_n_atteint_ni_le_perchoir_ni_la_suite(self):
        vu = verif.atteindre(BLOCS, INFOS, paravoile=True)
        for x0, x1, z0, z1 in (ac.PERCHOIR_16, *ac.PASSERELLE, ac.DEPART_17, ac.TOUR):
            la = [c for c in vu if x0 <= c[0] <= x1 and z0 <= c[2] <= z1 and c[1] >= ac.Y16]
            self.assertEqual(la, [], ((x0, z0), la[:6]))


# ------------------------------------------------------------------------------------------------ la logique
class TestLogiqueDeLAileC(unittest.TestCase):
    def test_trois_fantomes_a_la_premiere_entree_dans_la_voliere(self):
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_voliere_atteinte"))
        self.assertTrue(regle.startswith("execute if score #voliere souffles matches 0 if entity @a["), regle)
        self.assertIn(zone(INFOS["aile_c"]["voliere"]["zone"]), regle)
        corps = lignes("souffles_voliere_atteinte")
        fantomes = [l for l in corps if "summon minecraft:phantom" in l]
        self.assertEqual(len(fantomes), 6)                                     # doubles (Luca, 9/12)
        for l in fantomes:
            self.assertIn('Tags:["souffles_mob","souffles_fantome"]', l)             # la remise a zero retire les souffles_mob
        self.assertIn("scoreboard players set #voliere souffles 1", corps)
        self.assertIn("scoreboard players set #aile souffles 3", corps)
        self.assertIn("function atelier:souffles_expl_voliere", corps)
        self.assertTrue(any(l.startswith("spawnpoint @a ") for l in corps))

    def test_le_second_perchoir_est_un_point_de_reapparition(self):
        corps = lignes("souffles_perchoir16_atteint")
        x, y, z, lacet = INFOS["plateformes"]["perchoir_16"]["perche"]
        point = " ".join(str(int(v // 1)) for v in ds.monde((x, y, z)))
        self.assertIn(f"spawnpoint @a {point} {lacet}", corps)
        self.assertIn("function atelier:souffles_expl_perchoir16", corps)

    def test_l_anneau_tire_leve_le_courant_et_la_remise_a_zero_le_couche(self):
        anneau, d = INFOS["aile_c"]["anneau"]["pos"], INFOS["aile_c"]["courant"]
        x0, y0, z0, x1, y1, z1 = d["boite"]
        boite = f"{txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        self.assertIn(f"execute if score #anneauc souffles matches 0 if block {txt(anneau)} donjon:anneau_traction[tire=true] "
                      "run function atelier:souffles_orage_on", lignes("souffles_tick"))
        on = lignes("souffles_orage_on")
        self.assertIn(f"fill {boite} donjon:courant_air[facing=up,force=2] replace minecraft:air", on)
        self.assertIn(f"setblock {txt(d['temoin'])} donjon:manche_a_air[facing={d['temoin_face']},force=2]", on)
        self.assertIn("scoreboard players set #anneauc souffles 1", on)
        reset = lignes("souffles_reset")
        self.assertIn(f"setblock {txt(anneau)} donjon:anneau_traction[facing=south,tire=false]", reset)
        self.assertIn(f"fill {boite} minecraft:air replace donjon:courant_air", reset)
        self.assertEqual(nom(anneau), "donjon:anneau_traction")

    def test_la_tour_pose_la_penne_d_orage_avec_sa_propre_etiquette(self):
        corps = lignes("souffles_tour_atteinte")
        pose = [l for l in corps if l.startswith("summon minecraft:item_display")]
        self.assertEqual(len(pose), 1)
        self.assertIn('Tags:["souffles_penne_c"]', pose[0])
        self.assertNotIn('Tags:["souffles_penne"]', pose[0])
        self.assertIn("function atelier:souffles_expl_tour", corps)
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne_c]", lignes("souffles_reset"))

    def test_prendre_la_penne_allume_la_seule_lampe_d_orage_et_lance_la_cinematique(self):
        corps = lignes("souffles_penne_c")
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne_c]", corps)
        self.assertIn("function atelier:souffles_lampes_etape", corps)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_c", corps)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:souffles_lampe_orage_allume", corps)
        lampe = INFOS["aile_a"]["lampes"]["orage"]
        allume = lignes("souffles_lampe_orage_allume")
        self.assertIn(f"setblock {txt(lampe['verre'])} minecraft:{lampe['teinte']}", allume)
        self.assertIn(f"setblock {txt(lampe['fond'])} minecraft:sea_lantern", allume)
        for autre in ("azur", "cuivre"):
            self.assertFalse(any(txt(INFOS["aile_a"]["lampes"][autre]["verre"]) in l for l in allume), autre)
        self.assertIn(f"setblock {txt(lampe['verre'])} minecraft:gray_stained_glass", lignes("souffles_reset"))

    def test_les_trois_pennes_comptent_dans_n_importe_quel_ordre(self):
        for f in ("souffles_penne_a", "souffles_penne_b", "souffles_penne_c"):
            self.assertIn("function atelier:souffles_lampes_etape", lignes(f), f)
            corps = lignes(f)
            self.assertTrue(corps.index("scoreboard players set #penne" + f[-1] + " souffles 1") < corps.index("function atelier:souffles_lampes_etape"), f)
        self.assertEqual(lignes("souffles_lampes_etape"),
                         ["scoreboard players set #lampes souffles 0",
                          "execute if score #pennea souffles matches 1 run scoreboard players add #lampes souffles 1",
                          "execute if score #penneb souffles matches 1 run scoreboard players add #lampes souffles 1",
                          "execute if score #pennec souffles matches 1 run scoreboard players add #lampes souffles 1",
                          "execute if score #lampes souffles matches 2 run scoreboard players set #etape souffles 20",
                          "execute if score #lampes souffles matches 3 run scoreboard players set #etape souffles 21"])
        self.assertGreater(len(ex.ETAPES), 21)                                   # l'etape 21 a son objectif (la suite : version 6)
        # penne_a ecrit encore 19 (sa lampe seule), avant le compte
        a = lignes("souffles_penne_a")
        self.assertLess(a.index("execute if score #etape souffles matches 0..18 run scoreboard players set #etape souffles 19"),
                        a.index("function atelier:souffles_lampes_etape"))

    def test_l_orage_est_un_decor_aucun_eclair_n_est_appele(self):
        self.assertNotIn("lightning_bolt ", "\n".join(F.values()).replace("entity.lightning_bolt.thunder", ""))
        self.assertFalse(re.search(r"summon (minecraft:)?lightning_bolt", "\n".join(F.values())))
        for l in lignes("souffles_tonnerre"):
            self.assertRegex(l, r"^(scoreboard|playsound|particle) ")

    def test_les_cloches_de_l_aile_ramenent_au_perron(self):
        self.assertEqual(len(INFOS["aile_c"]["rappels"]), 3)
        for p in INFOS["aile_c"]["rappels"]:
            self.assertEqual(nom(p), "donjon:bouton_carillon")
            self.assertIn(f"execute if block {txt(p)} donjon:bouton_carillon[powered=true] positioned {txt(p)} "
                          "as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_perron", lignes("souffles_tick"))
        x, y, z, lacet = INFOS["plateformes"]["perron"]["perche"]
        tp = [l for l in lignes("souffles_rappel_perron") if l.startswith("tp @s ")]
        self.assertEqual(tp, [f"tp @s {' '.join(str(v) for v in ds.monde((x, y, z)))} {lacet} 0"])

    def test_qui_vient_de_l_aile_c_est_rattrape_apres_que_sa_plateforme_est_connue(self):
        tick = lignes("souffles_tick")
        r = INFOS["aile_c"]["rattrapage"]
        sel = selecteur_c()
        attendus = [f"execute as @a[{sel}] at @s if entity @s[y=-64,dy={ds.monde((0, r['sous'] - 1, 0))[1] + 64}] run function atelier:souffles_rattrape",
                    *[f"execute as @a[{sel},{zone(b)}] run function atelier:souffles_rattrape" for b in r["boites"]]]
        derniere_plateforme = max(i for i, l in enumerate(tick) if "scoreboard players set @s souffles_perche" in l)
        for l in attendus:
            self.assertIn(l, tick)
            self.assertGreater(tick.index(l), derniere_plateforme, l)         # sinon un pas sur le perron est juge avec l'ancienne plateforme

    def test_les_plateformes_de_l_aile_sont_des_points_de_rattrapage_et_de_reapparition(self):
        cles = list(INFOS["plateformes"])
        for cle in PERCHOIRS_C:
            self.assertIn(f"execute if score @s souffles_perche matches {cles.index(cle) + 1} run tp @s", F["souffles_rattrape"])
        arrivee = lignes("souffles_arrivee")
        for compteur, cle in (("voliere", "voliere"), ("perch16", "perchoir_16"), ("tour17", "tour_17")):
            x, y, z, lacet = INFOS["plateformes"][cle]["perche"]
            point = " ".join(str(int(v // 1)) for v in ds.monde((x, y, z)))
            self.assertIn(f"execute if score #aile souffles matches 3 if score #{compteur} souffles matches 1 run spawnpoint @s {point} {lacet}", arrivee)

    def test_les_compteurs_de_l_aile_sont_remis_a_zero(self):
        reset = lignes("souffles_reset")
        for c in ("voliere", "perch16", "anneauc", "tour17", "pennec", "lampes", "orage"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", reset, c)

    def test_les_objectifs_et_les_lieux_existent_et_le_chat_reste_vide(self):
        self.assertIn("Trois", ex.ETAPES[21].replace("trois", "Trois"))
        for cle, fonction in (("voliere", "souffles_voliere_atteinte"), ("perchoir16", "souffles_perchoir16_atteint"), ("courant17", "souffles_orage_on"),
                              ("tour", "souffles_tour_atteinte"), ("penne_orage", "souffles_penne_c")):
            self.assertIn(cle, ex.LIEUX)
            self.assertIn(f"function atelier:souffles_expl_{cle}", lignes(fonction))
        for fonction in ("souffles_penne_c", "souffles_voliere_atteinte", "souffles_orage_on", "souffles_tour_atteinte"):
            for l in lignes(fonction):
                self.assertNotRegex(l, r"(^|run )(give|tellraw|say|msg|tell) ", (fonction, l))

    def test_la_camera_de_la_penne_d_orage_traverse_l_air_et_voit_la_lampe(self):
        libres = ("minecraft:air", "minecraft:light", "donjon:nuage", "donjon:lierre_rideau", "donjon:cerisier_grappe", "donjon:racines_pendantes")
        vues = images("penne_c")
        self.assertGreater(len(vues), 60)
        lampe = INFOS["aile_a"]["lampes"]["orage"]["verre"]
        but = (lampe[0] + 0.5, lampe[1] + 0.5, lampe[2] + 0.5)
        for x, y, z, lacet, _ in vues:
            self.assertIn(nom((math.floor(x), math.floor(y), math.floor(z))), libres, (x, y, z))
            self.assertTrue(rien_devant((x, y, z), but, lampe), (x, y, z))
        self.assertLess(math.dist(vues[-1][:3], but), 9)
        quand = [l for l in lignes("souffles_cine_penne_c") if l.endswith("run function atelier:souffles_lampe_orage_allume")]
        self.assertEqual(len(quand), 1, quand)


# Luca (4/12) n'a pas devine l'ancrage de la Voliere (« comment on est cense passer sans courant d'air ? ») : une chaine et sa lanterne pendent
# sous lui jusque sous le pan. Des entites d'affichage, sans collision : ni le vol ni le grappin ne les rencontrent.
class TestLeRepereDeLaVoliere(unittest.TestCase):
    RETRAIT = "kill @e[type=minecraft:block_display,tag=souffles_repere]"

    def poses(self):
        """[(bloc, case du gabarit)] de ce que pose l'arrivee dans la Voliere."""
        vu = []
        for l in lignes("souffles_voliere_atteinte"):
            m = re.match(r'summon minecraft:block_display (\S+) (\S+) (\S+) \{block_state:\{Name:"([^"]+)"', l)
            if m:
                self.assertIn('Tags:["souffles_repere"]', l)
                vu.append((m.group(4), tuple(int(float(m.group(i + 1))) - ds.ORIGINE[i] for i in range(3))))
        return vu

    def lanterne(self):
        la = [p for n, p in self.poses() if n == "minecraft:lantern"]
        self.assertEqual(len(la), 1, self.poses())
        return la[0]

    def test_une_chaine_continue_descend_de_l_ancrage_jusqu_a_une_lanterne_sous_le_pan(self):
        ax, ay, az = ac.ANCRE_16
        lx, ly, lz = self.lanterne()
        self.assertEqual((lx, lz), (ax, az))
        self.assertLess(ly, ac.VOILE_BAS - 1)
        self.assertEqual(sorted(p for n, p in self.poses() if n == "minecraft:chain"), [(ax, y, az) for y in range(ly + 1, ay)])
        for y in range(ly, ay):                                                     # l'affichage ne remplace aucun bloc
            self.assertTrue(vide((ax, y, az)), (y, nom((ax, y, az))))

    def test_depuis_le_sol_d_entree_on_voit_la_lanterne_mais_pas_l_ancrage(self):
        case = self.lanterne()
        for x in (-13.0, -9.0, -5.5):
            for z in DEPARTS_VOLIERE:
                oeil = (x, ac.Y0 + 1 + 1.62, z)
                self.assertTrue(rien_devant(oeil, centre(case), case), (x, z))
                self.assertFalse(rien_devant(oeil, centre(ac.ANCRE_16), ac.ANCRE_16), (x, z))

    def test_le_repere_n_est_jamais_en_double_et_la_remise_a_zero_le_retire(self):
        corps = lignes("souffles_voliere_atteinte")
        self.assertLess(corps.index(self.RETRAIT), min(i for i, l in enumerate(corps) if l.startswith("summon minecraft:block_display")))
        self.assertIn(self.RETRAIT, lignes("souffles_reset"))


if __name__ == "__main__":
    unittest.main()
