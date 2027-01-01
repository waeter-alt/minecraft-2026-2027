# [claude-build] La decoration du Cloitre des Trois Sceaux (atelier/scripts/tuto_decor*.py) ne change ni le plan ni la difficulte : le donjon
# decore est compare a sa geometrie nue. On marche, on tire, on vole et on nage exactement comme avant ; rien ne touche a ce que les fonctions
# posent (coffres, herses, courants, cloches) ; aucun appui nouveau, aucune fuite, aucun bloc qui grimpe, clignote ou coute cher.
import math
import re
import sys
import unittest
from contextlib import contextmanager
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE))
sys.path.insert(0, str(RACINE / "atelier/scripts"))
import atelier.tests.test_tuto as T  # noqa: E402
import donjon_tuto  # noqa: E402
import tuto_decor  # noqa: E402

AIR = "minecraft:air"
DECORE = T.BLOCS
NU = {}
PARTS_NUES, INFOS_NUES = donjon_tuto.construire(decor=False)
for _nom in donjon_tuto.STRUCTURES:
    NU.update(PARTS_NUES[_nom])
VIDES = tuto_decor.SANS_COLLISION
PETITS = tuto_decor.PETITS
CHANGES = {p: e for p, e in DECORE.items() if NU.get(p) != e}
OY = donjon_tuto.ORIGINE[1]
ANCRES = [p for p, e in NU.items() if e[0] in tuto_decor.ANCRAGES]


@contextmanager
def dans(blocs):
    """Les outils de test_tuto (marcher, tirer, voler) lisent BLOCS : on leur montre le donjon nu, ou le decore."""
    avant, T.BLOCS = T.BLOCS, blocs
    try:
        yield
    finally:
        T.BLOCS = avant


def nom(p, blocs=DECORE):
    return blocs.get(p, (AIR, ()))[0]


def dur(p):
    """Dans le donjon decore, ce qui arrete un joueur ou le crochet ; une lanterne ou une chaine ajoutee par le decor compte."""
    n = nom(p)
    return n not in VIDES and not (n in PETITS and nom(p, NU) == n)


def voisins(p):
    return [(p[0] + a, p[1] + b, p[2] + c) for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))]


def glisser(c, k, dep, pleins):
    """Ce que le corps `c` (x0, y0, z0, x1, y1, z1) parcourt vraiment de `dep` le long de l'axe `k` avant de toucher un bloc."""
    if not dep:
        return 0.0
    e = 1e-7
    i, j = (a for a in range(3) if a != k)
    cotes = [(u, v) for u in range(math.floor(c[i] + e), math.floor(c[i + 3] - e) + 1) for v in range(math.floor(c[j] + e), math.floor(c[j + 3] - e) + 1)]
    face = c[k + 3] if dep > 0 else c[k]
    rangs = range(math.floor(face - e) + 1, math.floor(face + dep - e) + 1) if dep > 0 else range(math.floor(face + e) - 1, math.floor(face + dep + e) - 1, -1)
    for n in rangs:
        for u, v in cotes:
            q = [0, 0, 0]
            q[k], q[i], q[j] = n, u, v
            if tuple(q) in pleins:
                return max(0.0, n - face) if dep > 0 else min(0.0, n + 1 - face)
    return dep


def traction(pieds, ancre, pleins):
    """Le grappin tire le joueur (0,6 x 1,8 bloc) vers l'ancrage, comme GrappinClient : 0,75 bloc par tick au plus, on ralentit en arrivant,
    on s'arrete a 1,2 bloc, et plus de dix ticks sans se rapprocher font lacher. (arrive ?, ticks)."""
    x, y, z = pieds
    oeil, centre = (x, y + 1.62, z), tuple(v + 0.5 for v in ancre)
    t = T._coupe(oeil, centre, (ancre, tuple(v + 1 for v in ancre)))
    croc = [oeil[i] + (centre[i] - oeil[i]) * t for i in range(3)]
    c = [x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3]
    vitesse, proche, bloque = 0.0, 1e9, 0
    for n in range(200):
        vers = [croc[i] - (c[i] + c[i + 3]) / 2 for i in range(3)]
        d = math.hypot(*vers)
        if d <= 1.25:
            return True, n
        if d < proche - 0.02:
            proche, bloque = d, 0
        else:
            bloque += 1
            if bloque > 10:
                return False, n
        vitesse = min(0.75, vitesse + 0.15)
        dep = [v * min(vitesse, max(0.12, (d - 1.2) * 0.4)) / d for v in vers]
        for k in (1, 2, 0) if abs(dep[0]) < abs(dep[2]) else (1, 0, 2):
            s = glisser(c, k, dep[k], pleins)
            c[k] += s
            c[k + 3] += s
    return False, 200


def jouable(p):
    """Dans une salle, une ile, un vol, l'eau ou le Belvedere ; pas les toits, ou l'on peut tomber du Belvedere sans que ca serve."""
    return nom(p, NU) == "minecraft:water" or (p[1] >= 33 and math.hypot(p[0], p[2]) < tuto_decor.RAYON_BELVEDERE) or any(
        all(b[i] <= p[i] <= b[i + 3] for i in range(3)) for b in (*tuto_decor.SALLES.values(), *tuto_decor.VOLS))


def boite(b):
    return ((x, y, z) for x in range(b[0], b[3] + 1) for y in range(b[1], b[4] + 1) for z in range(b[2], b[5] + 1))


class TestMemeDonjon(unittest.TestCase):
    def test_les_infos_ne_changent_pas(self):
        self.assertEqual(T.INFOS, INFOS_NUES)

    def test_on_marche_et_on_nage_comme_avant(self):
        """De chaque point de retour, les memes cases s'atteignent a pied et a la nage, portes fermees comme ouvertes."""
        for nom_, _, (x, y, z, _) in INFOS_NUES["perchoirs"]:
            depart = tuple(math.floor(v) for v in (x, y, z))
            for ouvertes in (False, True):
                with dans(NU):
                    avant = T.a_pied(depart, portes_ouvertes=ouvertes)
                apres = T.a_pied(depart, portes_ouvertes=ouvertes)
                if nom_ == "belvedere":                                  # de la-haut on peut sauter sur tous les toits
                    avant, apres = ({p for p in s if jouable(p)} for s in (avant, apres))
                self.assertEqual(sorted(avant - apres)[:8], [], (nom_, "ne s'atteint plus"))
                self.assertEqual(sorted(apres - avant)[:8], [], (nom_, "nouveau"))

    def test_aucun_tir_perdu(self):
        """D'ou l'on se tient, chaque ancrage qu'on pouvait viser se vise encore."""
        for a in ANCRES:
            centre = (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)
            essais = perdus = 0
            for p, e in NU.items():
                if math.dist(p, a) > 31 or e[0] in VIDES or e[0] in PETITS:
                    continue
                with dans(NU):
                    if not jouable((p[0], p[1] + 1, p[2])) or not T.debout(p[0] + 0.5, p[1] + 1, p[2] + 0.5):
                        continue
                    for dx, dz in ((0.5, 0.5), (0.25, 0.75), (0.75, 0.25)):
                        oeil = (p[0] + dx, p[1] + 2.62, p[2] + dz)
                        if math.dist(oeil, centre) > 30 or not T.ligne_libre(oeil, centre):
                            continue
                        essais += 1
                        n = int(math.dist(oeil, centre) / 0.2)
                        trajet = {tuple(math.floor(oeil[k] + (centre[k] - oeil[k]) * i / n) for k in range(3)) for i in range(1, n)}
                        perdus += any(dur(q) for q in trajet if q != a)
            self.assertGreater(essais, 0, a)
            self.assertEqual(perdus, 0, (a, essais))

    def test_le_grappin_tire_le_corps_jusqu_au_bout(self):
        """La visee libre ne suffit pas : le corps du joueur suit, un peu plus bas, et un bloc qui le retient le fait lacher."""
        nus = {p for p, e in NU.items() if e[0] not in VIDES and e[0] not in PETITS}
        decores = {p for p in DECORE if dur(p)}
        for a in ANCRES:
            centre, essais = tuple(v + 0.5 for v in a), 0
            with dans(NU):
                departs = [(p[0] + 0.5, p[1] + 1.0, p[2] + 0.5) for p in nus if math.dist(p, a) <= 31 and jouable((p[0], p[1] + 1, p[2]))
                           and T.debout(p[0] + 0.5, p[1] + 1, p[2] + 0.5)]
                departs = [p for p in departs if math.dist((p[0], p[1] + 1.62, p[2]), centre) <= 30 and T.ligne_libre((p[0], p[1] + 1.62, p[2]), centre)]
            for p in departs:
                arrive, ticks = traction(p, a, nus)
                if arrive:
                    essais += 1
                    encore, ticks_decor = traction(p, a, decores)
                    self.assertTrue(encore, (a, p, "reste coince"))
                    self.assertLessEqual(ticks_decor, ticks + 6, (a, p, "ralenti"))
            self.assertGreater(essais, 20, a)

    def test_presque_aucune_lanterne_sur_un_tir(self):
        """Une lanterne ou une chaine arrete le crochet : moins d'un tir sur cent en rencontre une avant l'ancrage vise."""
        for a in ANCRES:
            centre = (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)
            petits = [p for p, e in DECORE.items() if e[0] in PETITS and e[0] != "minecraft:moss_carpet" and math.dist(p, a) < 30]
            tirs = arretes = 0
            for p, e in NU.items():
                oeil = (p[0] + 0.5, p[1] + 2.62, p[2] + 0.5)
                d = math.dist(oeil, centre)
                if not 3 < d <= 30 or e[0] in VIDES or e[0] in PETITS or not jouable((p[0], p[1] + 1, p[2])):
                    continue
                if not T.debout(p[0] + 0.5, p[1] + 1, p[2] + 0.5) or not T.ligne_libre(oeil, centre):
                    continue
                tirs += 1
                u = [(centre[i] - oeil[i]) / d for i in range(3)]
                for q in petits:                                         # 0,3 : la demi-largeur d'une lanterne et un peu de marge
                    v = [q[i] + 0.5 - oeil[i] for i in range(3)]
                    s = sum(v[i] * u[i] for i in range(3))
                    if 0 < s < d - 0.7 and math.dist(v, [s * k for k in u]) < 0.3:
                        arretes += 1
                        break
            self.assertLess(arretes, max(3, tirs / 100), (a, tirs))

    def test_les_vols_sont_les_memes(self):
        """Chaque traversee, de biais et la voile ouverte plus ou moins tard, donne au pouce pres le meme vol dans le donjon nu et le decore."""
        vents, colonne = tuple(INFOS_NUES["vents"]), (INFOS_NUES["colonne_preau"],)
        def sorti(x, y, z):                                              # au-dela du Belvedere ou de la derniere ile, le vol n'est plus dans le donjon
            return (y > 25 and math.hypot(x, z) > 20 and z > -40) or z < -134
        cas = [((x, 1.0, -61.8), 180 + a, r, 0.2, ()) for x in (-0.7, 0.5, 1.7) for a in (-12, 0, 12) for r in (0, 9)]
        cas += [((0.5 + x, 24.0, -111.5), 180 + a, r, 0.0, ()) for x in (-1, 0, 1) for a in (-15, 0, 15) for r in (0, 9)]
        cas += [((x, -5.0, -86.3), 180 + a, r, 0.2, ()) for x in (-1.2, 0.5, 2.2) for a in (-10, 0, 10) for r in (0, 3)]
        cas += [((x, 15.0, -97.5), 180 + a, 0, 0.2, ()) for x in (-3, 0.5, 4) for a in (-8, 0, 8)]
        cas += [((-72.8, 11.0, z), 90 + a, r, 0.2, ()) for z in (-3.0, -2.2) for a in (-10, 0, 10) for r in (0, 3)]
        cas += [((x, 1.0, -7.5), a, 0, 0.0, colonne) for x in (-0.3, 0.5, 1.3) for a in (0, 90, 180, 270)]
        cas += [((v[0] + 1.5, 47.0, v[2] + 1.5), a, 0, 0.0, vents) for v in vents for a in range(0, 360, 45)]
        for depart, lacet, retard, elan, courants in cas:
            with dans(NU):
                avant = T.voler(depart, lacet, retard, elan=elan, courants=courants, arret=sorti)
            self.assertEqual(T.voler(depart, lacet, retard, elan=elan, courants=courants, arret=sorti), avant, (depart, lacet, retard))

    def test_ce_que_posent_les_fonctions_reste_libre(self):
        """Coffres, herses, courants, cloches, sceaux, apparitions : le decor ne touche ni leur case ni celle du dessus."""
        cases = set()
        for n, t in T.F.items():
            if n.startswith(("tuto_pose", "tuto_preparer")):
                continue
            for x, y, z in re.findall(r"setblock (-?\d+) (-?\d+) (-?\d+) ", t):
                cases.add((int(x), int(y) - OY, int(z)))
            for b in re.findall(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) ", t):
                b = [int(v) for v in b]
                cases.update((x, y - OY, z) for x, y, z in boite(b))
            for x, y, z in re.findall(r"(?:summon donjon:\S+|tp @s) (-?[\d.]+) (-?[\d.]+) (-?[\d.]+)", t):
                p = tuple(math.floor(float(v)) for v in (x, y, z))
                cases.update((p[0], p[1] - OY + k, p[2]) for k in range(2))
        self.assertGreater(len(cases), 900)
        for p in sorted(cases):
            for q in (p, (p[0], p[1] + 1, p[2])):
                if nom(q, NU) in VIDES or q == p:
                    self.assertEqual(DECORE.get(q), NU.get(q), (p, q))

    def test_les_coffres_s_ouvrent_comme_avant(self):
        """Devant et au-dessus de chaque coffre, rien n'a bouge."""
        coffres = [INFOS_NUES[k] for k in INFOS_NUES["coffres_en_plus"]] + [p for ps in INFOS_NUES["coffres_en_plus"].values() for p in ps] + \
            list(INFOS_NUES["coffres_fin"].values())
        self.assertEqual(len(coffres), 21)
        for x, y, z in coffres:
            for q in ((x, y, z), (x, y + 1, z), (x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)):
                if nom(q, NU) in VIDES:
                    self.assertNotIn(True, [dur(q)], ((x, y, z), q))

    def test_aucun_appui_nouveau_dans_les_salles_ni_sous_les_vols(self):
        """Ou l'on grimpe, tire ou vole, aucun bloc du decor ne donne ou poser le pied : ni raccourci, ni palier au-dessus du vide."""
        interieurs = {"r_garde": (-30, 1, -6, -22, 7, 6), "r_fosse": (-51, 1, -5, -33, 10, 5),
                      "r_vide": (-47, -14, -5, -34, 0, 5), "r_cheminee": (-62, 1, -5, -54, 17, 5),
                      "r_tirant": (-76, 11, -4, -65, 21, 4), "s_garde": (22, 1, -6, 30, 6, 6), "s_bassin": (32, 1, -5, 39, 8, 5),
                      "s_barrage": (60, 1, -5, 66, 8, 5), "s_saut": (72, 1, -6, 82, 10, 6), "a_cour": (-13, 1, -49, 13, 13, -23),
                      "belvedere": (-14, 33, -14, 14, 60, 14)}
        for lieu, b in [*interieurs.items(), *(("vol", v) for v in tuto_decor.VOLS)]:
            for p in boite(b):
                if lieu == "a_cour" and math.hypot(p[0], p[2] + 36) >= 14:                                # le dehors du cylindre
                    continue
                if dur((p[0], p[1] - 1, p[2])) and not dur(p) and not dur((p[0], p[1] + 1, p[2])):
                    with dans(NU):
                        self.assertTrue(T.debout(p[0] + 0.5, p[1], p[2] + 0.5), (lieu, p, nom((p[0], p[1] - 1, p[2]))))

    def test_les_salles_restent_fermees(self):
        """Une niche a toujours un fond ; un jour vers le ciel ne fait qu'une case, un plein dessus et dessous : personne n'y passe."""
        ouvertes = [p for p, e in NU.items() if e[0] not in VIDES and e[0] not in PETITS and not dur(p)]
        for p in ouvertes:
            if p[2] <= -91:                                              # la tour des Souffles est pleine : ses arcades donnent dehors
                self.assertTrue(dur((p[0] - (p[0] > 0) + (p[0] < 0), p[1], p[2] + (abs(p[0]) != 5))), p)
                continue
            dehors = [q for q in voisins(p) if q not in NU and not dur(q)]
            if dehors:
                self.assertTrue(dur((p[0], p[1] + 1, p[2])) and dur((p[0], p[1] - 1, p[2])), (p, dehors))
                self.assertFalse([q for q in voisins(p) if q in ouvertes], p)

    def test_l_eau_ne_bouge_pas(self):
        for p, e in NU.items():
            if e[0] == "minecraft:water":
                self.assertEqual(DECORE[p], e, p)
                for q in voisins(p):
                    if q[1] <= p[1] and nom(q) != "minecraft:water" and nom(q, NU) != nom(q):
                        self.assertTrue(dur(q) and nom(q) not in PETITS, (p, q, nom(q)))


class TestBlocsDuDecor(unittest.TestCase):
    def test_rien_qui_grimpe_clignote_ou_coute_cher(self):
        interdits = re.compile(r"(vine|ladder|scaffolding|echelle|spore_blossom|campfire|sign$|torch|banner|create:|casier|coffre|rotor_vent|pompe|"
                               r"manche_a_air|valve|levier|cloche|bouton|tnt|cobweb|pointed_dripstone|magma|fire$|lava|sweet_berry|wither)")
        for p, e in CHANGES.items():
            self.assertIsNone(interdits.search(e[0]), (p, e[0]))
            if e[0].endswith("_leaves"):
                self.assertEqual(dict(e[1]).get("persistent"), "true", p)
            if "copper" in e[0]:
                self.assertIn("waxed", e[0], p)                          # il ne s'oxydera pas tout seul
            if e[0] in ("minecraft:sand", "minecraft:gravel", "minecraft:red_sand"):
                self.assertTrue(dur((p[0], p[1] - 1, p[2])), (p, "tomberait"))

    def test_ce_qui_s_accroche_a_un_support(self):
        for p, e in DECORE.items():
            if e[0] not in tuto_decor.ATTACHES:
                continue
            etat = dict(e[1])
            if etat.get("hanging") == "true" or e[0] == "minecraft:hanging_roots":
                haut = nom((p[0], p[1] + 1, p[2]))
                self.assertTrue(haut == "minecraft:chain" or haut not in VIDES, (p, e[0], haut))
            else:
                bas = nom((p[0], p[1] - 1, p[2]))
                self.assertNotIn(bas, VIDES, (p, e[0]))
                if e[0] not in ("minecraft:lantern", "minecraft:moss_carpet"):
                    self.assertIn(bas.split(":")[1], ("grass_block", "dirt", "rooted_dirt", "moss_block", "coarse_dirt", "podzol", "mud"), (p, e[0], bas))

    def test_la_pose_entiere_ne_fait_rien_tomber(self):
        """Dans un monde neuf, les structures se posent l'une apres l'autre : une plante et son sol dans la meme, ou le sol avant."""
        rang = {}
        for i, n in enumerate(donjon_tuto.STRUCTURES):
            rang.update(dict.fromkeys(T.PARTS[n], i))
        for p, e in DECORE.items():
            if e[0] in tuto_decor.ATTACHES and e[0] != "minecraft:lever":
                dessus = dict(e[1]).get("hanging") == "true" or e[0] == "minecraft:hanging_roots"
                self.assertLessEqual(rang[(p[0], p[1] + (1 if dessus else -1), p[2])], rang[p], (p, e[0]))

    def test_le_monde_se_charge_en_une_fois(self):
        """`forceload add` refuse plus de 256 troncons."""
        (x0, _, z0), (x1, _, z1) = donjon_tuto.bornes(T.PARTS)
        self.assertLessEqual((x1 // 16 - x0 // 16 + 1) * (z1 // 16 - z0 // 16 + 1), 256)

    def test_les_ancrages_ne_se_confondent_avec_rien(self):
        """Pas de motif rond (hublot, cadran, cible) la ou il y a un ancrage a viser."""
        for p, e in CHANGES.items():
            if e[0] in ("donjon:hublot", "donjon:cadran", "donjon:chrono_mural", "donjon:bouee", "donjon:rotor_turbine", "minecraft:target"):
                self.assertFalse([a for a in ANCRES if math.dist(p, a) < 20], (p, e[0]))

    def test_les_ancrages_sont_tels_quels(self):
        for a in ANCRES:
            self.assertEqual(DECORE[a], NU[a])
            self.assertEqual([q for q in voisins(a) if nom(q, NU) in VIDES and nom(q) != nom(q, NU)], [], a)


class TestMiseAJourDuMonde(unittest.TestCase):
    """Le monde de Luca recoit le decor par retouches : par tranches, dans l'ordre, et le resultat est exactement le donjon decore."""

    @classmethod
    def setUpClass(cls):
        cls.textes, cls.ligne, cls.nombre = donjon_tuto.retouches((1652028958, NU, {}), T.PARTS, T.INFOS, 7)

    def test_par_tranches(self):
        n = 2
        while f"tuto_retouche_{n}" in self.textes:
            t = self.textes[f"tuto_retouche_{n}"]
            self.assertLessEqual(t.count(" run setblock "), donjon_tuto.TRANCHE)
            derniere = f"tuto_retouche_{n + 1}" not in self.textes
            self.assertEqual("forceload remove" in t, derniere)
            self.assertEqual(f"schedule function atelier:tuto_retouche_{n + 1} " in t, not derniere)
            n += 1
        self.assertGreater(n, 3)
        self.assertEqual(sum(t.count(" run setblock ") for t in self.textes.values()), self.nombre)

    def test_l_herbe_devenue_terre_se_remplace_aussi(self):
        """Sous une borne du Parvis, l'herbe de la pose d'avant est devenue de la terre (vu sur le serveur d'essai, 23/12)."""
        herbes = [p for p, e in CHANGES.items() if nom(p, NU) in ("minecraft:grass_block", "minecraft:dirt")]
        self.assertGreater(len(herbes), 20)
        for p in herbes:
            case = f"execute if block {p[0]} {p[1] + OY} {p[2]} #minecraft:dirt run setblock "
            self.assertTrue(any(case in t for t in self.textes.values()), p)

    def test_le_resultat_est_le_donjon_decore(self):
        monde = {p: e for p, e in NU.items() if not tuto_decor.tombe(NU, p)}                      # ce que le jeu en avait vraiment garde
        for n in range(2, 100):
            for l in self.textes.get(f"tuto_retouche_{n}", "").splitlines():
                m = re.match(r"execute if block (-?\d+) (-?\d+) (-?\d+) (\S+) run setblock -?\d+ -?\d+ -?\d+ (\S+)$", l)
                if not m:
                    continue
                p = (int(m[1]), int(m[2]) - OY, int(m[3]))
                self.assertEqual(donjon_tuto.garde(monde.get(p, (AIR, ()))), m[4], p)
                neuf = re.match(r"([a-z_:]+)(?:\[(.*)\])?$", m[5])
                monde[p] = (neuf[1], tuple(tuple(k.split("=")) for k in neuf[2].split(",")) if neuf[2] else ())
                if neuf[1] in tuto_decor.ATTACHES:                       # son support est deja la
                    dessus = dict(monde[p][1]).get("hanging") == "true" or neuf[1] == "minecraft:hanging_roots"
                    self.assertNotIn(monde.get((p[0], p[1] + (1 if dessus else -1), p[2]), (AIR, ()))[0], VIDES, p)
        self.assertEqual({p: e for p, e in monde.items() if e[0] != AIR}, {p: e for p, e in DECORE.items() if e[0] != AIR})


if __name__ == "__main__":
    unittest.main()
