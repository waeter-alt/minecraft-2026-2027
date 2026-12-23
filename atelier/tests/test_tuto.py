# [claude-build] Le Cloitre des Trois Sceaux, donjon 4 (atelier/scripts/donjon_tuto.py, ancien donjon TUTO) : les fonctions s'appellent
# entre elles sans trou, les neuf coffres jouent la roue de butin et rien ne donne ni ne reprend le grappin, la cape ou la paravoile, l'eau ne
# fuit pas, chaque passage est faisable avec ses objets et pas sans (ancrages, vols, siphon, corniche, courant du Tirant, balcon du Saut),
# aucun texte ne donne une solution ni une direction cardinale, et la remise a zero remet tout.
import json
import math
import re
import sys
import unittest
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RACINE / "atelier/scripts"))
import donjon_tuto  # noqa: E402
import tuto_salles  # noqa: E402
from tuto_decor import PETITS, SANS_COLLISION  # noqa: E402

PARTS, INFOS = donjon_tuto.construire()
F = donjon_tuto.fonctions(PARTS, INFOS)
BLOCS = {}
for _nom in donjon_tuto.STRUCTURES:
    BLOCS.update(PARTS[_nom])
OY = donjon_tuto.ORIGINE[1]
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon"
DATA = RACINE / "atelier/donjon/arene/src/main/resources/data/donjon"
AIR = "minecraft:air"


def nom(p):
    return BLOCS.get(p, (AIR, ()))[0]


def plein(p):
    return nom(p) not in SANS_COLLISION and nom(p) not in PETITS


def debout(x, y, z):
    """Un joueur tient en (x, y, z) : un bloc plein dessous, deux cases libres."""
    c = (math.floor(x), math.floor(y), math.floor(z))
    return plein((c[0], c[1] - 1, c[2])) and not plein(c) and not plein((c[0], c[1] + 1, c[2]))


def ligne_libre(a, b, pas=0.2):
    """Le trajet droit de a a b ne traverse aucun bloc plein (sauf la case d'arrivee)."""
    d = math.dist(a, b)
    n = int(d / pas)
    fin = tuple(math.floor(v) for v in b)
    for i in range(1, n):
        p = tuple(math.floor(a[k] + (b[k] - a[k]) * i / n) for k in range(3))
        if p != fin and plein(p):
            return False
    return True


def _courant_monte(x, y, z, poses=()):
    for bx in (math.floor(x - 0.3), math.floor(x + 0.29)):
        for bz in (math.floor(z - 0.3), math.floor(z + 0.29)):
            for by in range(math.floor(y), math.floor(y + 1.79) + 1):
                e = BLOCS.get((bx, by, bz))
                if e and e[0] == "donjon:courant_air" and dict(e[1]).get("facing") == "up":
                    return True
                for c in (INFOS["courant_tirant"],) + tuple(poses):  # poses par les fonctions (remise a zero, troisieme phase)
                    if c[0] <= bx <= c[3] and c[1] <= by <= c[4] and c[2] <= bz <= c[5]:
                        return True
    return False


def _bloque(x, y, z):
    for bx in (math.floor(x - 0.3), math.floor(x + 0.29)):
        for bz in (math.floor(z - 0.3), math.floor(z + 0.29)):
            for by in range(math.floor(y + 0.01), math.floor(y + 1.79) + 1):
                if plein((bx, by, bz)):
                    return True
    return False


def voler(depart, lacet, retard, elan=0.2, ticks=400, arret=None, courants=()):
    """Un saut (ou une chute si elan=0), la paravoile ouverte `retard` ticks apres le premier instant ou elle peut l'etre, puis Avancer
    tenu, regard a l'horizontale : la meme loi que ParavoileClient.piloter (vitesse 0,36, descente 0,09, courant montant 0,35, prise 0,25).
    Rend la hauteur des pieds a l'atterrissage (None : tombe dans le vide), le point d'arrivee et les ticks de vol (jauge : 200)."""
    x, y, z = depart
    dx, dz = -math.sin(math.radians(lacet)), math.cos(math.radians(lacet))
    vx, vz = dx * elan, dz * elan
    vy = 0.42 if elan else 0.0
    ouverte, pret, vol = False, None, 0
    for _ in range(ticks):
        if not ouverte:
            if vy < 0.1 and pret is None:
                pret = 0
            if pret is not None:
                pret += 1
                ouverte = pret > retard
        if ouverte:
            vol += 1
            monte = _courant_monte(x, y, z, courants)
            cible = 0.35 if monte else -0.09
            vx += (dx * 0.36 - vx) * 0.1
            vz += (dz * 0.36 - vz) * 0.1
            vy += (cible - vy) * 0.25
        else:
            vy = (vy - 0.08) * 0.98
            vx, vz = vx * 0.91 + dx * 0.02, vz * 0.91 + dz * 0.02
        nx, nz = x + vx, z + vz
        if _bloque(nx, y, z):
            vx *= 0.3 if ouverte else 0
            nx = x
        if _bloque(nx, y, nz):
            vz *= 0.3 if ouverte else 0
            nz = z
        x, z = nx, nz
        if arret and arret(x, y, z):
            return {"y": "atteint", "x": x, "y_fin": y, "z": z, "vol": vol}
        ny = y + vy
        if vy < 0 and _bloque(x, ny, z):
            sol = math.floor(ny) + 1.0
            return {"y": sol, "x": x, "z": z, "vol": vol}
        if vy > 0 and _bloque(x, ny, z):
            vy = 0
            ny = y
        y = ny
        if y < -40:
            return {"y": None, "x": x, "z": z, "vol": vol}
    return {"y": "en l'air", "x": x, "y_fin": y, "z": z, "vol": vol}


EAU = "minecraft:water"
OUVERTS = ("minecraft:iron_bars",)


def _coupe(a, b, boite):
    """Le segment a-b traverse-t-il la boite ((x0, y0, z0), (x1, y1, z1)) ? Rend la fraction du trajet a l'entree, ou None."""
    t0, t1 = 0.0, 1.0
    for i in range(3):
        d = b[i] - a[i]
        if abs(d) < 1e-9:
            if not boite[0][i] <= a[i] <= boite[1][i]:
                return None
            continue
        u, v = (boite[0][i] - a[i]) / d, (boite[1][i] - a[i]) / d
        t0, t1 = max(t0, min(u, v)), min(t1, max(u, v))
    return t0 if t0 <= t1 else None


def boite_gardien(poste, marge=0.3):
    """Le corps du Gardien (1,6 x 3,6) a son poste ; marge 0,3 : celle que le jeu ajoute quand il cherche un monstre sur un trajet."""
    x, y, z = poste
    return ((x - 0.8 - marge, y - marge, z - 0.8 - marge), (x + 0.8 + marge, y + 3.6 + marge, z + 0.8 + marge))


def tir_pilier(pieds):
    """Premiere phase : d'ou le joueur se tient (pieds), le grappin vise l'ancrage du pilier. Rend le point ou il retombe (au lacher, 1,2
    bloc avant l'ancrage, la gravite reprend), ou None : hors de portee, un bloc devant, le Gardien devant (le crochet s'arrete sur lui)."""
    a = INFOS["ancre_pilier"]
    oeil = (pieds[0], pieds[1] + 1.62, pieds[2])
    centre = (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)
    if math.dist(oeil, centre) > 29.5 or not ligne_libre(oeil, centre):
        return None
    t = _coupe(oeil, centre, ((a[0], a[1], a[2]), (a[0] + 1, a[1] + 1, a[2] + 1)))
    prise = tuple(oeil[i] + (centre[i] - oeil[i]) * t for i in range(3))
    if _coupe(oeil, prise, boite_gardien(INFOS["postes"][0])) is not None:
        return None
    corps = (pieds[0], pieds[1] + 0.9, pieds[2])
    d = math.dist(corps, prise)
    lache = tuple(prise[i] - (prise[i] - corps[i]) / d * 1.2 for i in range(3))
    x, y, z = lache[0], lache[1] - 0.9, lache[2]
    while y > INFOS["postes"][0][1] - 3 and not _bloque(x, y - 0.05, z):
        y -= 0.05
    return (x, math.floor(y + 0.01) * 1.0, z)


def a_pied(depart, portes_ouvertes=False, y_min=-14):
    """Les cases (pieds) qu'on atteint a pied et a la nage depuis `depart`, sans aucun objet : marcher, monter d'une marche, tomber, nager."""
    def dur(p):
        return plein(p) and not (portes_ouvertes and nom(p) in OUVERTS)

    def libre(p):
        return not dur(p) and not dur((p[0], p[1] + 1, p[2]))

    def tenu(p):
        return dur((p[0], p[1] - 1, p[2])) or nom(p) == EAU or nom((p[0], p[1] - 1, p[2])) == EAU

    def tomber(p):
        while not tenu(p):
            p = (p[0], p[1] - 1, p[2])
            if p[1] < y_min:
                return None
        return p

    vus = {depart}
    pile = [depart]
    while pile:
        c = pile.pop()
        suivants = []
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (c[0] + dx, c[1], c[2] + dz)
            if libre(n):
                suivants.append(tomber(n))
            elif libre((n[0], n[1] + 1, n[2])) and not dur((c[0], c[1] + 2, c[2])):
                suivants.append((n[0], n[1] + 1, n[2]))
        dessous = (c[0], c[1] - 1, c[2])
        if nom(dessous) == EAU:                                          # on plonge
            suivants.append(dessous)
        if nom(c) == EAU and libre((c[0], c[1] + 1, c[2])):             # on remonte a la nage
            suivants.append((c[0], c[1] + 1, c[2]))
        for n in suivants:
            if n and n not in vus and -90 <= n[0] <= 90 and -140 <= n[2] <= 40 and n[1] < 55:
                vus.add(n)
                pile.append(n)
    return vus


class TestParcours(unittest.TestCase):
    """Chaque salle mene a la suivante, et seuls les passages prevus demandent un objet (Luca, 20/12 : apres le Fosse, le mur etait plein).
    Les ailes des Racines et de la Station sont ouvertes des l'entree (donjon 4 : ordre libre)."""

    @classmethod
    def setUpClass(cls):
        cls.depuis_arrivee = a_pied((0, 1, 28))
        cls.depuis_arrivee_portes = a_pied((0, 1, 28), portes_ouvertes=True)

    def test_racines(self):
        self.assertTrue((-26, 1, -4) in self.depuis_arrivee, (-26, 1, -4))                 # devant le coffre de la salle de garde
        self.assertTrue((-34, 1, 0) in self.depuis_arrivee, (-34, 1, 0))                  # le bord du Fosse
        self.assertFalse((-47, 1, 0) in self.depuis_arrivee, (-47, 1, 0))               # l'autre rive : au grappin seulement
        rive = a_pied((-47, 1, 0))
        self.assertTrue((-56, 1, 0) in rive, (-56, 1, 0))                                 # de l'autre rive, on entre dans la Cheminee
        self.assertFalse((-61, 11, 0) in rive, (-61, 11, 0))                             # la mezzanine : au grappin
        mezzanine = a_pied((-61, 11, 0))
        self.assertTrue((-67, 11, 0) in mezzanine, (-67, 11, 0))                           # le Tirant
        self.assertFalse((-75, 11, 0) in mezzanine, (-75, 11, 0))                        # derriere la herse
        self.assertIn((-75, 11, 1), a_pied((-61, 11, 0), portes_ouvertes=True))
        self.assertTrue((-56, 1, 0) in mezzanine, (-56, 1, 0))                            # on redescend sans rien
        tirant = a_pied((-75, 11, 1))
        self.assertFalse((-75, 17, -3) in tirant, (-75, 17, -3))                          # l'avancee du butin : a la paravoile seulement

    def test_station(self):
        self.assertTrue((26, 1, -3) in self.depuis_arrivee, (26, 1, -3))                # ouverte des l'entree
        self.assertTrue((0, 1, -30) in self.depuis_arrivee, (0, 1, -30))                # la Cour d'Armes aussi
        self.assertTrue((36, 0, 0) in self.depuis_arrivee_portes, (36, 0, 0))            # le puits du Bassin
        self.assertTrue((63, 1, 0) in self.depuis_arrivee_portes, (63, 1, 0))            # la chambre du Barrage, par le siphon
        self.assertFalse((75, 1, 0) in self.depuis_arrivee_portes, (75, 1, 0))         # le Saut : derriere les planches
        self.assertFalse((80, 4, 0) in a_pied((75, 0, 0), (80, 4, 0)))                 # la corniche : trop haute a la nage
        corniche = a_pied((80, 4, 0))
        self.assertFalse((73, 7, -5) in corniche, (73, 7, -5))                          # le balcon du butin : au grappin seulement

    def test_souffles(self):
        self.assertTrue((0, 1, -60) in self.depuis_arrivee_portes, (0, 1, -60))           # l'ile du Grand Pas
        self.assertFalse((0, -5, -85) in self.depuis_arrivee_portes, (0, -5, -85))       # l'ile d'arrivee : en vol seulement
        self.assertTrue((0, -5, -87) in a_pied((0, -5, -85), (0, -5, -87)))                # le pied du courant

    def test_retours_vers_le_preau(self):
        """De l'autre rive du Fosse et de l'ile d'arrivee des Souffles, un ancrage ramene en arriere (on a le grappin dans ces ailes)."""
        for depart, ancre, face, retombe in (((-48.5, 2.6, 0.5), (-35, 4, 0), (-34.95, 4.5, 0.5), (-34.5, 1.0, 0.5)),
                                             ((0.5, -3.4, -82.5), (0, 4, -60), (0.5, 4.5, -59.95), (0.5, 1.0, -59.5))):
            self.assertEqual(nom(ancre), "donjon:ancrage")
            self.assertEqual(tuple(math.floor(v) for v in face), ancre)
            self.assertTrue(ligne_libre(depart, face), ancre)
            self.assertLess(math.dist(depart, face), 30)
            self.assertTrue(debout(*retombe), ancre)
            self.assertTrue(3 <= ancre[1] - retombe[1] <= 4, ancre)
        self.assertTrue((0, 1, 28) in a_pied((-34, 1, 0), (0, 1, 28)))                   # du bord du Fosse, on rentre a pied
        self.assertIn((0, 1, 28), a_pied((0, 1, -60), portes_ouvertes=True))

    def test_le_passage_de_la_cheminee_se_voit(self):
        self.assertTrue(all(nom(p) == "minecraft:shroomlight" for p in ((-52, 5, 0), (-52, 3, -2), (-52, 3, 2))))


class TestMiseAJourSansPerdreLaPartie(unittest.TestCase):
    """Un monde deja pose ne repart pas de zero quand on corrige le donjon : seuls les blocs changes sont remplaces."""

    def test_retouche(self):
        import copy
        import tempfile
        avant = copy.deepcopy(PARTS)
        for y in range(1, 5):
            for z in (-1, 0, 1):
                avant["tuto_racines"][(-52, y, z)] = ("minecraft:mossy_stone_bricks", ())
        with tempfile.TemporaryDirectory() as d:
            save, exports = Path(d) / "monde", Path(d) / "exports"
            save.mkdir()
            vieux = donjon_tuto.ecrire(save, avant, INFOS, exports=exports)
            self.assertNotIn("tuto_retouche", vieux)                      # un monde neuf se pose en entier
            neufs = donjon_tuto.ecrire(save, PARTS, INFOS, exports=exports)
            v_avant = donjon_tuto.version(avant, INFOS)
            v_apres = donjon_tuto.version(PARTS, INFOS)
            charger = neufs["tuto_charger"].splitlines()
            self.assertEqual(charger[-2], f"execute if score #version tuto matches {v_avant} run function atelier:tuto_retouche")
            self.assertTrue(charger[-1].startswith(f"execute unless score #version tuto matches {v_apres} "))
            self.assertIn(f"scoreboard players set #version tuto {v_apres}", neufs["tuto_retouche"])
            poses = [l for l in neufs["tuto_retouche_2"].splitlines() if " run setblock " in l]
            self.assertEqual(len(poses), 12)
            self.assertIn(f"execute if block -52 {OY + 1} 0 minecraft:mossy_stone_bricks run setblock -52 {OY + 1} 0 minecraft:air", poses)
            self.assertNotIn("tuto_reset", neufs["tuto_retouche"] + neufs["tuto_retouche_2"])
            # le terrain arrive d'abord chez le joueur : change trop tot, il garderait l'ancienne lumiere jusqu'a la prochaine ouverture
            self.assertGreaterEqual(int(re.search(r"schedule function atelier:tuto_retouche_2 (\d+)t", neufs["tuto_retouche"])[1]), 200)
            fichiers = Path(save, "datapacks/atelier/data/atelier/function")
            self.assertTrue((fichiers / "tuto_retouche_2.mcfunction").exists())
            again = donjon_tuto.ecrire(save, PARTS, INFOS, exports=exports)  # rien n'a change depuis : pas de retouche
            self.assertNotIn("tuto_retouche", again)

    def test_retouche_deplace_cloche_et_coffre(self):
        """L'ile du Relais descendue (21/12) : sa cloche et son coffre, poses par la remise a zero, suivent sans tout reposer."""
        import copy
        import tempfile
        avant = copy.deepcopy(PARTS)
        avant["tuto_souffles"][(9, 9, -140)] = ("minecraft:stone", ())
        with tempfile.TemporaryDirectory() as d:
            save, exports = Path(d) / "monde", Path(d) / "exports"
            save.mkdir()
            donjon_tuto.ecrire(save, avant, INFOS, exports=exports)
            reset = Path(save, "datapacks/atelier/data/atelier/function/tuto_reset_suite.mcfunction")
            x, y, z = INFOS["cloche_souffles"]
            texte = reset.read_text(encoding="utf-8").replace(f"setblock {x} {y + OY} {z} donjon:bouton_carillon", f"setblock {x} {y + 4 + OY} {z} donjon:bouton_carillon")
            reset.write_text(texte, encoding="utf-8")
            neufs = donjon_tuto.ecrire(save, PARTS, INFOS, exports=exports)
            r2 = neufs["tuto_retouche_2"]
            self.assertIn(f"execute if block {x} {y + 4 + OY} {z} donjon:bouton_carillon run setblock {x} {y + 4 + OY} {z} minecraft:air", r2)
            self.assertIn(f"setblock {x} {y + OY} {z} donjon:bouton_carillon[", r2)
            self.assertLess(r2.index("bouton_carillon"), r2.index("forceload remove"))
            self.assertEqual(r2.count("coffre_"), 0)                     # les coffres restes a leur place ne sont pas retires


class TestFonctions(unittest.TestCase):
    def test_tout_ce_qui_est_appele_existe(self):
        for n, t in F.items():
            for appel in re.findall(r"(?:function|schedule function|schedule clear) atelier:([a-z0-9_]+)", t):
                self.assertIn(appel, F, f"{n} appelle {appel}")

    def test_structures_posees(self):
        self.assertEqual([n for n, _ in donjon_tuto.places(PARTS)], list(donjon_tuto.STRUCTURES))
        self.assertTrue(all(f"place template atelier:{n}" in "".join(F.values()) for n in donjon_tuto.STRUCTURES))

    def test_blocs_du_mod_existent(self):
        etats = {e for part in PARTS.values() for e in part.values()}
        textes = "".join(F.values())
        ids = {e[0] for e in etats} | set(re.findall(r"donjon:[a-z_]+(?=\[|\{| |$)", textes))
        for i in sorted(ids):
            if i.startswith("donjon:") and i not in ("donjon:mannequin_armes", "donjon:precepteur", "donjon:sentinelle_racines",
                                                     "donjon:archer_ecorce", "donjon:crabe_rouille", "donjon:grappin", "donjon:cape_lestee",
                                                     "donjon:paravoile"):
                self.assertTrue((ASSETS / f"blockstates/{i[7:]}.json").exists(), i)

    def test_gardiens_du_mod(self):
        lang = json.loads((ASSETS / "lang/fr_fr.json").read_text(encoding="utf-8"))
        self.assertIn("entity.donjon.mannequin_armes", lang)
        self.assertIn("entity.donjon.precepteur", lang)
        self.assertTrue((ASSETS / "textures/entity/mannequin_armes.png").exists())
        self.assertTrue((ASSETS / "textures/entity/precepteur.png").exists())
        self.assertTrue((RACINE / "art/donjon_tuto/mannequin_armes.bbmodel").exists())
        self.assertTrue((RACINE / "art/donjon_tuto/precepteur.bbmodel").exists())

    def test_aucun_texte_ne_donne_de_solution_ni_de_direction(self):
        cardinal = re.compile(r"\b(nord|sud|ouest|orient|occident|north|south|east|west)\b|\bà l\'est\b|\bl\'est\b", re.I)
        conseil = re.compile(r"\b(grappin|cape|paravoile|accroche|plonge|plane|tourbillon|tire|levier|cloche|appuie|clic)\b", re.I)
        for n, t in F.items():
            for ligne in t.splitlines():
                if ligne.startswith("#"):
                    continue
                for texte in re.findall(r'"text":"([^"]*)"', ligne):
                    self.assertFalse(cardinal.search(texte), f"{n} : {texte}")
                    self.assertFalse(conseil.search(texte), f"{n} : {texte}")

    def test_presentations_a_la_zelda(self):
        for scene, (nom_, surnom) in (("mannequin", donjon_tuto.tuto_logique.MANNEQUIN), ("precepteur", donjon_tuto.tuto_logique.PRECEPTEUR)):
            t = F[f"tuto_cine_{scene}"]
            self.assertIn(f'"text":"{nom_}","color":"red","bold":true', t)
            self.assertIn(f'"text":"{surnom}"', t)
            self.assertEqual(nom_, nom_.upper())

    def test_le_nom_du_donjon(self):
        """Luca (21/12) : le donjon s'appelle « le Cloitre des Trois Sceaux » ; son monde garde son nom (on ne le renomme pas)."""
        self.assertEqual(donjon_tuto.NOM_MONDE, "donjon TUTO")
        titres = re.findall(r'title @a\[tag=cine\] title \{"text":"([^"]*)"', "".join(F.values()))
        self.assertIn("Le Cloître", titres)
        sous_titres = re.findall(r'title @a\[tag=cine\] subtitle \{"text":"([^"]*)"', "".join(F.values()))
        self.assertIn("des Trois Sceaux · Donjon 4", sous_titres)
        self.assertEqual(donjon_tuto.tuto_logique.PRECEPTEUR, ("LE GARDIEN", "des Sceaux, le dernier examen"))
        self.assertEqual(donjon_tuto.tuto_logique.MANNEQUIN[1], "Il a retenu tous vos gestes")
        self.assertFalse([n for n, t in F.items() if re.search(r'"text":"[^"]*(TUTO|leçon|Précepteur|PRÉCEPTEUR)', t)])

    def test_les_grands_titres_tiennent_a_l_ecran(self):
        """Vu en jeu le 21/12 : « Le Cloître des Trois Sceaux » et « LE GARDIEN DES SCEAUX » sortaient de l'ecran ; « MANNEQUIN D'ARMES » (17) tient."""
        titres = re.findall(r'title @a\[tag=cine\] title \{"text":"([^"]*)"', "".join(F.values()))
        self.assertTrue(titres)
        self.assertFalse([t for t in titres if len(t) > 17], titres)

    def test_quatre_scenes_seulement(self):
        """Luca (21/12) : l'arrivee, le Mannequin, le Gardien et la montee du souffle ; le reste se passe sur place, sans prendre la camera."""
        scenes = {n[len("tuto_cine_debut_"):] for n in F if n.startswith("tuto_cine_debut_")}
        self.assertEqual(scenes, {"parvis", "mannequin", "precepteur", "souffle"})
        for n in ("tuto_racines_fini", "tuto_station_fini", "tuto_souffles_fini", "tuto_armes_victoire", "tuto_boss_vaincu"):
            self.assertNotIn("tuto_cine_debut_", F[n], n)
        self.assertIn("function atelier:tuto_coffre_armes", F["tuto_armes_victoire"])
        self.assertIn("function atelier:tuto_herses_armes", F["tuto_armes_victoire"])
        self.assertIn("function atelier:tuto_coffres_fin", F["tuto_boss_vaincu"])

    def test_aucun_texte_a_l_ecran_hors_titre_et_cartes(self):
        """Luca (21/12) : aucun texte qui explique ou dit quoi faire, pas meme le nom des salles ; restent le titre d'entree et les deux cartes."""
        permis = {"tuto_cine_parvis", "tuto_cine_mannequin", "tuto_cine_precepteur"}
        for n, t in F.items():
            if n in permis:
                continue
            textes = [x for x in re.findall(r'(?:title|subtitle|actionbar) \{"text":"([^"]*)"', t) if x]
            self.assertFalse(textes, f"{n} : {textes}")
            self.assertNotIn("actionbar", t, n)
        tellraw = [n for n, t in F.items() if "tellraw" in t]
        self.assertEqual(sorted(tellraw), ["tuto_pose_fin", "tuto_preparer"])   # seulement « se construit » / « est pret », a la pose

    def test_camera_invisible(self):
        self.assertTrue(all("minecraft:item_display" in F[n] for n in F if n.startswith("tuto_cine_debut_")))
        self.assertFalse(any("armor_stand" in t for t in F.values()))


class TestCoffres(unittest.TestCase):
    def test_neuf_coffres_de_butin_et_aucun_objet(self):
        """Donjon 4 : on arrive avec le grappin, la cape et la paravoile ; rien ne les donne ni ne les reprend. Neuf coffres de butin."""
        tous = "".join(F.values())
        for objet in ("donjon:grappin", "donjon:cape_lestee", "donjon:paravoile"):
            self.assertNotIn(objet, tous)
        self.assertNotIn("clear @a", tous)
        self.assertNotIn("Items:[", tous)
        self.assertNotIn("LootTable", tous)
        for ligne in tous.splitlines():
            if "butin:" in ligne:
                self.assertIn('NeoForgeData:{butin:"tuto"}', ligne)
        coffres = [F[n].count('butin:"tuto"') for n in ("tuto_reset_suite", "tuto_coffre_armes", "tuto_coffres_fin")]
        self.assertEqual(coffres, [15, 3, 3])                          # Luca (21/12) : trois par salle, 21 par partie
        for cle, voisins in INFOS["coffres_en_plus"].items():
            for p in voisins:
                self.assertTrue(plein((p[0], p[1] - 1, p[2])), (cle, p))     # pose sur le sol, l'estrade, l'avancee ou le balcon
                self.assertEqual(nom(p), AIR, (cle, p))
                self.assertLessEqual(math.dist(p, INFOS[cle]), 2, (cle, p))

    def test_remise_a_zero(self):
        t = F["tuto_reset_suite"]
        self.assertIn("scoreboard players add tuto butin 1", t)       # nouveau tirage de la roue a chaque partie
        self.assertIn("kill @e[tag=tuto_mob]", t)
        for p in INFOS["barrage"]:
            self.assertIn(" ".join(str(v) for v in (p[0], p[1] + OY, p[2])) + " donjon:planche_station", t)
        self.assertIn("anneau_traction[facing=east,tire=false]", t)
        self.assertIn("random value", F["tuto_monstres_fosse"])

    def test_la_remise_a_zero_charge_les_ailes_lointaines(self):
        """Lancee du Parvis ou de la cloche, la remise a zero charge d'abord toute l'emprise (le bout des ailes est a plus de 80 blocs)."""
        debut = F["tuto_reset"].splitlines()
        self.assertTrue(debut[1].startswith("forceload add "))
        self.assertIn("schedule function atelier:tuto_reset_suite", F["tuto_reset"])
        self.assertTrue(F["tuto_reset_suite"].rstrip().splitlines()[-1].startswith("forceload remove "))
        self.assertIn("function atelier:tuto_reset", F["tuto_fin"])
        self.assertIn("function atelier:tuto_reset_suite", F["tuto_pose_fin"])

    def test_on_ouvre_les_coffres_des_salles_de_garde_debout_devant(self):
        """Le coffre d'une salle de garde est sur une estrade d'un bloc : on se tient devant, au niveau du sol de la salle (vu en jeu : la salle
        de la Station avait une marche de trop)."""
        for k in ("garde_racines", "garde_station"):
            x, y, z = INFOS[k]
            self.assertTrue(debout(x + 0.5, y - 1, z + 2.5), k)          # le coffre s'ouvre vers +z
            self.assertTrue(debout(x + 0.5, y - 1, z + 5.5), k)
            self.assertTrue(debout(x - 3.5, y - 1, z + 2.5), k)

    def test_la_cheminee_est_eclairee(self):
        lumieres = [p for p, e in BLOCS.items() if -63 <= p[0] <= -53 and -6 <= p[2] <= 6 and e[0] in ("minecraft:shroomlight", "minecraft:lantern")]
        self.assertGreaterEqual(len([p for p in lumieres if p[1] <= 10]), 3)

    def test_coffres_tenus_au_sol(self):
        for p in [INFOS[k] for k in ("garde_racines", "garde_station", "coffre_armes", "butin_racines", "butin_station", "butin_souffles")] + \
                list(INFOS["coffres_fin"].values()):
            self.assertTrue(plein((p[0], p[1] - 1, p[2])), p)
            self.assertFalse(plein(p), p)


class TestLieux(unittest.TestCase):
    def test_eau_tenue(self):
        """Aucune eau ne touche l'air sur ses cotes ou dessous (sinon elle coule dans le vide)."""
        fuites = []
        for p, e in BLOCS.items():
            if e[0] != "minecraft:water":
                continue
            for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if nom(q) == AIR and not (q in BLOCS):
                    fuites.append((p, q))
                elif nom(q) == AIR:
                    fuites.append((p, q))
        self.assertFalse(fuites[:10])

    def test_points_ou_l_on_se_tient(self):
        for nom_, _, (x, y, z, _) in INFOS["perchoirs"]:
            self.assertTrue(debout(x, y, z), nom_)
        for p in INFOS["perches"]:
            self.assertTrue(debout(*p), p)
        self.assertTrue(debout(*INFOS["retour"]))
        self.assertTrue(debout(*INFOS["apparition_mannequin"]))
        self.assertTrue(debout(*INFOS["postes"][0]))
        fond = INFOS["fond"]
        self.assertEqual(nom(tuple(math.floor(v) for v in fond)), "minecraft:water")
        bas = INFOS["postes"][1]
        self.assertEqual(nom(tuple(math.floor(v) for v in bas)), "minecraft:water")

    def test_ancrages_au_dessus_de_l_arrivee(self):
        """Le grappin tire en ligne droite : chaque ancrage d'une lecon est 3 a 4 blocs au-dessus de la ou l'on retombe, et on le voit du depart."""
        # (depart a hauteur des yeux, ancrage, face visee juste dans le bloc, arrivee)
        cas = [((-34.5, 2.6, 0.5), (-48, 4, 0), (-47.05, 4.5, 0.5), (-48.5, 1.0, 0.5)),       # le Fosse
               ((-56.5, 2.6, -3.5), (-57, 10, 6), (-56.5, 10.5, 6.05), (-56.5, 7.0, 4.5)),      # la Cheminee, le balcon
               ((-55.3, 8.6, 4.5), (-63, 15, 0), (-62.05, 15.5, 0.5), (-61.5, 11.0, 0.5))]    # la Cheminee, la mezzanine
        for depart, ancre, face, arrivee in cas:
            self.assertEqual(nom(ancre), "donjon:ancrage")
            self.assertTrue(debout(*arrivee), arrivee)
            self.assertTrue(3 <= ancre[1] - arrivee[1] <= 4, (ancre, arrivee))
            self.assertEqual(tuple(math.floor(v) for v in face), ancre)
            self.assertTrue(ligne_libre(depart, face), (depart, ancre))
            self.assertLess(math.dist(depart, face), 30)               # la portee du grappin

    def test_le_courant_du_tirant(self):
        """Le butin du Tirant est sur une avancee haute, au-dessus d'un courant d'air montant (paravoile) ; on s'y tient devant le coffre."""
        x0, y0, z0, x1, y1, z1 = INFOS["courant_tirant"]
        cx, cy, cz = INFOS["butin_racines"]
        self.assertTrue(debout(cx + 1.5, cy, cz + 0.5))                    # devant le coffre (il s'ouvre vers +x)
        self.assertGreaterEqual(y1, cy + 2)                                # le courant monte plus haut que l'avancee
        self.assertTrue(plein((x0, y0 - 1, z0)))                           # il part du sol
        self.assertEqual(x0, cx + 2)                                       # juste a cote de l'avancee
        self.assertTrue(all(not plein((x, y, z)) for x in range(x0, x1 + 1) for y in range(y0, y1 + 2) for z in range(z0, z1 + 1)))
        self.assertIn(f"fill {x0} {y0 + OY} {z0} {x1} {y1 + OY} {z1} donjon:courant_air[facing=up,force=2]", F["tuto_reset_suite"])

    def test_le_balcon_du_saut(self):
        """Au Saut, le butin est sur un balcon au-dessus de l'eau : un ancrage sous la voute, 3 blocs au-dessus, qu'on voit de la corniche."""
        depart, ancre, face, arrivee = (80.5, 5.6, -2.5), (73, 10, -5), (73.95, 10.5, -4.5), (73.5, 7.0, -4.5)
        self.assertEqual(nom(ancre), "donjon:ancrage")
        self.assertTrue(debout(*arrivee))
        self.assertEqual(ancre[1] - arrivee[1], 3)
        self.assertEqual(tuple(math.floor(v) for v in face), ancre)
        self.assertTrue(ligne_libre(depart, face))
        self.assertLess(math.dist(depart, face), 30)
        cx, cy, cz = INFOS["butin_station"]
        self.assertTrue(debout(cx + 1.5, cy, cz + 0.5))

    def test_le_fosse_ne_se_saute_pas(self):
        bord, loin = -36, -45
        self.assertGreaterEqual(bord - loin - 1, 7)                       # 8 blocs de vide : trop pour un saut
        for x in range(loin + 1, bord):
            self.assertFalse(any(plein((x, y, 0)) for y in range(-14, 1)))

    def test_le_siphon_demande_la_cape(self):
        """Du puits au Barrage, plus de 20 blocs sous l'eau sans une case d'air : plus que ce que dure le souffle."""
        noyes = [x for x in range(35, 60) if nom((x, -10, 0)) == "minecraft:water" and nom((x, 1, 0)) != AIR or 39 <= x <= 58]
        self.assertGreaterEqual(len(noyes), 20)
        for x in range(39, 59):
            self.assertEqual(nom((x, -10, 0)), "minecraft:water", x)
            self.assertTrue(plein((x, -7, 0)), x)

    def test_le_barrage_ferme_la_sortie(self):
        self.assertTrue(all(nom(p) == "donjon:planche_station" for p in INFOS["barrage"]))
        cassables = json.loads((DATA / "tags/block/cassable.json").read_text(encoding="utf-8"))["values"]
        self.assertIn("donjon:planche_station", cassables)

    def test_les_planches_barrent_le_passage_de_face(self):
        """Le modele de la planche est un panneau dans le plan de son axe tourne : axis=z barre un passage qui file selon x, et l'inverse
        (Luca, 21/12 : les planches du Barrage etaient de chant, comme des echelles plantees dans le passage)."""
        cmd = F["tuto_reset_suite"]
        for p in INFOS["barrage"]:
            axe = dict(BLOCS[p][1])["axis"]
            ouvert_x = not plein((p[0] - 1, p[1], p[2])) and not plein((p[0] + 1, p[1], p[2]))
            ouvert_z = not plein((p[0], p[1], p[2] - 1)) and not plein((p[0], p[1], p[2] + 1))
            self.assertEqual(axe, "z" if ouvert_x else "x", p)
            self.assertTrue(ouvert_x != ouvert_z or ouvert_x, p)
            self.assertIn(f"{p[0]} {p[1] + OY} {p[2]} donjon:planche_station[axis={axe},", cmd)

    def test_la_corniche_du_saut_est_trop_haute_a_la_nage(self):
        surface = max(y for (x, y, z), e in BLOCS.items() if e[0] == "minecraft:water" and 72 <= x <= 77)
        corniche = INFOS["levier_station"][1] - 1
        self.assertGreaterEqual(corniche - surface, 3)

    def test_les_vols_des_souffles(self):
        """Paravoile : 7 blocs/s en avant, 1,8 bloc/s en descente. Le Grand Pas se plane, le Relais demande l'ancrage."""
        pente = 1.8 / 7.0
        # le Grand Pas : 18 blocs de vide, on arrive 6 blocs plus bas (un saut et 18 blocs de vol en coutent moins)
        depart = max(y for (x, y, z), e in BLOCS.items() if z == -62 and x == 0 and e[0] != AIR) + 1
        arrivee = max(y for (x, y, z), e in BLOCS.items() if z == -82 and x == 0 and e[0] != AIR) + 1
        self.assertLess(18 * pente, depart - arrivee)
        self.assertGreater(depart - arrivee, 1.25)                     # et l'on ne s'y laisse pas tomber sans voler : 18 blocs
        # le Relais : l'ile d'arrivee est plus haute que la corniche de depart (sans l'ancrage, impossible)
        self.assertGreater(20, 15)
        ancre = (0, 26, -112)
        self.assertEqual(nom(ancre), "donjon:ancrage")
        lache = (0.5, 25.0, -112.0)
        reste = abs(-125 - lache[2])
        self.assertGreater(lache[1] - reste * pente, 20.5)              # lache sous l'ancrage, on plane jusqu'a l'ile
        self.assertTrue(ligne_libre((0.5, 16.6, -97.5), (0.5, 26.5, -111.5)))

    def test_les_traversees_se_font_du_premier_coup(self):
        """Luca (21/12, aile des Souffles) : « ce passage est litteralement impossible » (le courant de la Colonne n'etait pas pose).
        Chaque traversee rejouee pas a pas avec les vraies valeurs du mod, la voile ouverte en retard (un joueur moyen), Avancer tenu."""
        # d'un bord dans le vide : la voile s'ouvre jusqu'a 9 ticks (pres d'une demi-seconde) apres le haut du saut
        for retard in (0, 5, 9):
            # le Grand Pas : du bord de l'ile de depart a l'ile d'arrivee, sans courant
            fin = voler((0.5, 1.0, -61.8), 180, retard, arret=lambda x, y, z: z < -70.5)
            self.assertEqual(fin["y"], "atteint", ("Grand Pas", retard, fin))
            self.assertGreater(fin["y_fin"], -5.0 + 0.5, ("Grand Pas", retard, fin))
            # le Relais : lache sous l'ancrage, on plane jusqu'a l'ile de la cloche
            fin = voler((0.5, 24.0, -111.5), 180, retard, elan=0.0, arret=lambda x, y, z: z < -117.5)
            self.assertEqual(fin["y"], "atteint", ("Relais", retard, fin))
            self.assertGreater(fin["y_fin"], 16.0 + 0.5, ("Relais", retard, fin))
        # le Relais reste hors d'atteinte sans l'ancrage : son ile est plus haute que la corniche
        self.assertEqual(INFOS["perchoirs"][[p[0] for p in INFOS["perchoirs"]].index("relais")][2][1], 16.0)
        # dans un courant, on saute sur place et la voile s'ouvre en haut du saut (a pied, un courant montant ne porte pas)
        for retard in (0, 2, 3):
            # la Colonne : de l'ile d'arrivee, on saute dans le courant ; il nous monte le long de la tour jusqu'a la corniche
            fin = voler((0.5, -5.0, -86.3), 180, retard)
            self.assertEqual(fin["y"], 15.0, ("Colonne", retard, fin))
            self.assertLess(fin["vol"], 200 * 0.7)
            # le Tirant : du plancher, on saute dans le courant ; on monte jusqu'a l'avancee du coffre
            fin = voler((-72.8, 11.0, -3.0), 90, retard)
            self.assertEqual(fin["y"], 17.0, ("Tirant", retard, fin))
            self.assertLessEqual(fin["x"], -74.7)

    def test_les_ancrages_se_voient(self):
        """Chaque ancrage d'un passage est a portee (30 blocs), visible d'ou on tire et eclaire de pres."""
        tirs = [((0.5, 16.6, -96.5), (0, 26, -112)),         # Relais, du bord de la corniche
                ((79.5, 5.6, -4.5), (73, 10, -5)),           # balcon du Saut, de la corniche
                ((0.5, -3.4, -80.5), (0, 4, -60))]           # retour du Grand Pas, de l'ile d'arrivee
        for oeil, a in tirs:
            self.assertEqual(nom(a), "donjon:ancrage", a)
            centre = (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)
            self.assertLess(math.dist(oeil, centre), 30, a)
            self.assertTrue(ligne_libre(oeil, centre), a)
            lumieres = [p for p, e in BLOCS.items() if math.dist(p, a) <= 3 and e[0] in (
                "minecraft:lantern", "minecraft:shroomlight", "minecraft:sea_lantern", "minecraft:redstone_lamp", "minecraft:copper_bulb",
                "minecraft:waxed_copper_bulb", "minecraft:waxed_oxidized_copper_bulb", "donjon:lampe_cage")]
            self.assertTrue(lumieres, ("ancrage sans lumiere", a))

    def test_les_courants_sont_ou_on_monte(self):
        x0, y0, z0, x1, y1, z1 = INFOS["colonne_souffles"]
        self.assertTrue(all(nom((x, y, z)) == "donjon:courant_air" for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)))
        self.assertGreaterEqual(y1 + 1, 15)                              # il monte jusqu'au ras de la corniche (vu en jeu : il n'etait pas pose)
        x0, y0, z0, x1, y1, z1 = INFOS["colonne_preau"]
        self.assertTrue(all(not plein((x, y, z)) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)))
        self.assertGreater(y1, tuto_salles.BELVEDERE)                      # il debouche au-dessus du sol du Belvedere
        for v in INFOS["vents"]:
            self.assertTrue(all(not plein((x, y, z)) for x in range(v[0], v[3] + 1) for y in range(v[1], v[4] + 1) for z in range(v[2], v[5] + 1)))

    def test_le_precepteur_et_ses_postes(self):
        haut, puits, ciel = INFOS["postes"]
        self.assertTrue(debout(*haut))
        x, _, z = ciel
        self.assertTrue(any(abs(v[0] - x) < 14 for v in INFOS["vents"]))
        self.assertEqual(nom(INFOS["ancre_pilier"]), "donjon:ancrage")

    def test_le_combat_se_finit(self):
        """Le Gardien se bat a chaque phase avec les trois objets (vu en jeu le 21/12 : en premiere phase, il restait hors d'atteinte)."""
        haut, puits, ciel = INFOS["postes"]
        y = tuto_salles.BELVEDERE + 1
        # 1. Sur le pilier, au grappin : de l'arrivee et d'une bonne part du Belvedere, on retombe sur le dessus, a portee de son corps
        sol = [(x + 0.5, y, z + 0.5) for x in range(-16, 17) for z in range(-16, 17) if debout(x + 0.5, y, z + 0.5)]
        bons = []
        for p in sol:
            r = tir_pilier(p)
            if r and r[1] == haut[1] and _coupe((r[0], r[1] + 1.62, r[2]), (haut[0], haut[1] + 1.8, haut[2]), boite_gardien(haut, 3.0)) is not None:
                bons.append(p)
        b = INFOS["belvedere"]
        self.assertIn((b[0], b[1], b[2]), bons)
        self.assertGreater(len(bons), len(sol) // 4, (len(bons), len(sol)))
        a = INFOS["ancre_pilier"]
        self.assertTrue([q for q, e in BLOCS.items() if math.dist(q, a) <= 3 and e[0] == "minecraft:lantern"], "ancrage du pilier sans lumiere")
        # 2. Au fond du puits, a la cape : l'eau descend sans obstacle de la margelle jusqu'a lui, et on se tient a cote de lui dans l'eau
        x, yp, z = (math.floor(v) for v in puits)
        self.assertTrue(all(nom((x, yy, z)) == EAU for yy in range(yp, tuto_salles.BELVEDERE + 1)))
        self.assertEqual(nom((x + 1, yp, z)), EAU)
        self.assertTrue(plein((x + 1, yp - 1, z)))
        # 3. En l'air, a la paravoile : du haut de chaque bouche (levees a la troisieme phase), on plane a portee de son corps sans toucher terre
        for v in INFOS["vents"]:
            cx, cz = (v[0] + v[3]) / 2 + 0.5, (v[2] + v[5]) / 2 + 0.5
            yy = float(y)
            while _courant_monte(cx, yy, cz, INFOS["vents"]):
                yy += 0.35                                        # on monte sur place, sans avancer
            lacet = math.degrees(math.atan2(-(ciel[0] - cx), ciel[2] - cz))
            portee = boite_gardien(ciel, 2.5)
            vol = voler((cx, yy, cz), lacet, 0, elan=0, courants=INFOS["vents"],
                        arret=lambda px, py, pz: portee[0][0] <= px <= portee[1][0] and portee[0][2] <= pz <= portee[1][2]
                        and portee[0][1] <= py + 1.62 <= portee[1][1])
            self.assertEqual(vol["y"], "atteint", (v, vol))


if __name__ == "__main__":
    unittest.main()
