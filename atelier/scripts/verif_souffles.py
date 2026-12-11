# [claude-build]
"""
verif_souffles.py - les controles de la Tour des Souffles sur les blocs reellement poses (sans lancer le jeu) :
- le parcours : ce qu'un joueur atteint depuis l'arrivee, a pied (marche, saut d'un bloc, saut par-dessus un vide), a la nage, au grappin
  (souffles_grappin.py), avec ou sans la cape lestee (le pertuis) ; la grille de la galerie s'ouvre si son bouton est atteint ;
- chaque vol du Puits, rejoue avec le calcul de vol du mod (souffles_vol.py), les courants leves : ils serviront avec la paravoile ;
- la lumiere.
Le parcours est volontairement genereux (on atteint plutot trop que trop peu) : ses refus valent preuve, ses succes se verifient en jeu.
  test-local/venv/Scripts/python.exe atelier/scripts/verif_souffles.py
"""
import math
import sys
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import souffles_grappin as grappin_  # noqa: E402
import souffles_vol as sv  # noqa: E402

MARCHE = 0.215                       # blocs par tick, en quittant un bord au pas
TRONC = (0.5, 0.5)                   # le milieu du tronc de l'arbre
COTES = ((1, 0), (-1, 0), (0, 1), (0, -1))
MAIN = 4.5                           # la portee de la main


# ------------------------------------------------------------------------------------------------ le parcours
class _Terrain:
    def __init__(self, blocs):
        self.monde = grappin_.monde(blocs)
        self.eau = {p for p, (n, props) in blocs.items() if n == "minecraft:water" or dict(props).get("waterlogged") == "true"}
        sens = {"south": (0, 1), "north": (0, -1), "east": (1, 0), "west": (-1, 0)}
        self.pertuis = {p: sens[dict(props)["facing"]] for p, (n, props) in blocs.items() if n == "donjon:courant_pertuis"}   # case -> (dx, dz)
        self.ouverts = set()                                     # les cases d'une grille ouverte
        self.dalles_basses = {p for p, (n, props) in blocs.items() if n.endswith("_slab") and dict(props).get("type") == "bottom"}

    def plein(self, c):
        return c in self.monde.solides and c not in self.ouverts and c not in self.eau

    def libre(self, c):
        """Une case ou un corps passe au sec."""
        return not self.plein(c) and c not in self.eau

    def debout(self, c):
        return self.libre(c) and not self.plein((c[0], c[1] + 1, c[2])) and self.plein((c[0], c[1] - 1, c[2]))


def _tombe(t, c, fond):
    """Ou l'on finit en tombant de la case `c` : sur un sol, dans l'eau, ou nulle part (sous `fond`, hors de l'eau)."""
    x, y, z = c
    while y >= fond:
        if (x, y, z) in t.eau:
            return (x, y, z)
        if t.plein((x, y - 1, z)):
            return (x, y, z)
        y -= 1
    return None


def _contre_le_courant(t, c, n):
    """Le pas de `c` a `n` remonte-t-il le courant d'un pertuis (celui de la case de depart ou celui de la case d'arrivee) ?"""
    for p in (c, n):
        sens = t.pertuis.get(p)
        if sens and (n[0] - c[0]) * sens[0] + (n[2] - c[2]) * sens[1] < 0:
            return True
    return False


def _voisins(t, c, cape, fond):
    x, y, z = c
    if c in t.eau:
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + dx, y + dy, z + dz)
            # contre le courant du pertuis : leste seulement, donc avec la cape, et au fond
            if _contre_le_courant(t, c, n) and not (cape and t.plein((x, y - 1, z))):
                continue
            if n in t.eau:
                yield n
        surface = (x, y + 1, z) not in t.eau
        for dx, dz in COTES:
            n = (x + dx, y, z + dz)
            if t.debout(n):                                       # un sol a hauteur de nageur
                yield n
            haut = (x + dx, y + 1, z + dz)
            if surface and t.debout(haut):                        # un rebord au ras de l'eau
                yield haut
        return
    if not t.plein((x, y - 1, z)):
        return
    for dx, dz in COTES:
        n = (x + dx, y, z + dz)
        if not t.plein(n) and not t.plein((x + dx, y + 1, z + dz)):
            fin = _tombe(t, n, fond)
            if fin:
                yield fin
        haut = (x + dx, y + 1, z + dz)
        demi_marche = (haut[0], y, haut[2]) in t.dalles_basses and (x, y - 1, z) not in t.dalles_basses     # une dalle basse : pas de saut
        if t.debout(haut) and (demi_marche or not t.plein((x, y + 2, z))):          # monter d'un bloc
            yield haut
        for portee in (2, 3, 4, 5):                                # sauter par-dessus un vide
            entre = [(x + dx * k, y + h, z + dz * k) for k in range(1, portee) for h in (0, 1)]
            if any(t.plein(e) for e in entre) or t.plein((x, y + 2, z)):
                break
            for h in (1, 0, -1, -2, -3):
                if h == 1 and portee == 5:
                    continue
                but = (x + dx * portee, y + h, z + dz * portee)
                if t.debout(but) or but in t.eau:
                    yield but


def _proche(cellule, cible, portee, hauteur=0.9):
    return math.dist((cellule[0] + 0.5, cellule[1] + hauteur, cellule[2] + 0.5), cible) <= portee


def bond_et_grappin(monde, depart, ancre, ancres, lacet=0, tangage=-90, a_partir_de=1):
    """Un bond de la cape hors de l'eau depuis `depart`, puis le grappin tire sur `ancre` des que le crochet la voit : (pieds a l'arrivee,
    tick du tir) ou None. Le crochet vole (2,4 blocs par tick) pendant que le bond continue, puis la traction commence."""
    centre = tuple(v + 0.5 for v in ancre)
    trace = grappin_.bond(monde, depart, lacet, tangage)
    for k in range(a_partir_de, len(trace)):
        p = trace[k]
        pris = grappin_.accroche(monde, p, centre, ancres)
        if pris is None:
            continue
        d = math.dist((p[0], p[1] + grappin_.YEUX, p[2]), pris[0])
        r = grappin_.traction(monde, trace[min(len(trace) - 1, k + math.ceil(d / 2.4))], pris[0])
        if r["fin"] == "pose":
            return r["pieds"], k
    return None


def envol(monde, infos, depart, vitesse=0.2):
    """Le premier envol : la paravoile ouverte au bord du Balcon 3 (`depart` : pieds), cap sur la plateforme 11 en contournant le tronc,
    puis un piqué au-dessus d'elle. Rend (fin, pieds a l'arrivee, ticks, plus haut)."""
    arrivee = infos["plateformes"]["etage2"]
    x0, x1, z0, z1 = arrivee["boite"]
    cible = ((x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2)
    sol = arrivee["y"] + 1
    # le tronc fait 3 de rayon et ses racines (contreforts du troisieme courant) barrent le cote sud : on passe a 6 du centre, au nord
    etat = {"detour": (TRONC[0] - 0.5, TRONC[1] - 6.0) if depart[0] < -3 and cible[0] > 3 else None}

    def pilote(t, p, monte):
        if etat["detour"] and math.hypot(p[0] - etat["detour"][0], p[2] - etat["detour"][1]) < 1.5:
            etat["detour"] = None
        if p[1] > sol + 0.2 and _sur(arrivee, p, -1.0):
            return sv.lacet_vers(p, cible), 45.0, -1
        return sv.lacet_vers(p, etat["detour"] or cible), 0.0, 1

    a = math.radians(sv.lacet_vers(depart, etat["detour"] or cible))
    fin, trace = sv.vol(monde, depart, (-math.sin(a) * vitesse, -0.1, math.cos(a) * vitesse), pilote)
    arrive = trace[-1][1]
    ok = fin == "pose" and abs(arrive[1] - sol) < 0.01 and _sur(arrivee, arrive, 0.3)
    return ("pose" if ok else "rate" if fin == "pose" else fin), tuple(round(v, 2) for v in arrive), len(trace), max(p[1] for _, p, _ in trace)


def _evenements(infos, grappin, cape, paravoile=False):
    """Ce qui ouvre un passage, dans l'ordre ou le jeu le permet : [(nom, condition(t, vus), cases ouvertes)]. La condition rend vrai quand
    ce que le joueur a deja atteint suffit a declencher le mecanisme."""
    liste = []
    porte = infos["porte"]
    bouton = tuple(v + 0.5 for v in porte["bouton"])
    liste.append(("la grille de la galerie", lambda t, vus: any(_proche(a, bouton, MAIN, 1.62) for a in vus), set(porte["cases"])))
    if cape:                                                       # une roue se lance a la nage, d'un tourbillon, a moins de 3,4 blocs
        roues = [tuple(v + 0.5 for v in r["pos"]) for r in infos["roues"]]
        liste.append(("la grille de l'escalier",
                      lambda t, vus: all(any(c in t.eau and _proche(c, r, 3.4) for c in vus) for r in roues), set(infos["grille"])))
    anneau = infos.get("etage1", {}).get("anneau")
    if grappin and anneau:
        centre = tuple(v + 0.5 for v in anneau["pos"])
        liste.append(("la grille de l'anneau", lambda t, vus: any(
            t.plein((c[0], c[1] - 1, c[2])) and c not in t.eau and math.dist((c[0] + 0.5, c[1], c[2] + 0.5), centre) <= grappin_.PORTEE
            and grappin_.accroche(t.monde, (c[0] + 0.5, float(c[1]), c[2] + 0.5), centre, [tuple(a) for a in infos["ancres"]]) is not None
            and grappin_.accroche(t.monde, (c[0] + 0.5, float(c[1]), c[2] + 0.5), centre, [tuple(a) for a in infos["ancres"]])[1] == tuple(anneau["pos"])
            for c in vus), set(anneau["grille"])))
    e2 = infos.get("etage2")
    if e2:                                                         # la cle d'etain ouvre la porte du sud de la salle des soufflets
        coffre = tuple(v + 0.5 for v in infos["etage1"]["rotors"]["coffre"])
        liste.append(("la porte d'etain", lambda t, vus: any(_proche(a, coffre, MAIN, 1.62) for a in vus), set(e2["porte"]["cases"])))
        if cape and grappin:                                       # du fond de la cheminee : bond hors de l'eau, puis grappin sur l'ancrage
            ch = e2["citerne"]["cheminee"]
            ancres = [tuple(a) for a in infos["ancres"]]

            def dans_la_cheminee(t, vus):
                return any(c in t.eau and ch[0] <= c[0] <= ch[1] and ch[2] <= c[2] <= ch[3] and c[1] >= 51 for c in vus)

            def arrivee(t):
                essai = bond_et_grappin(t.monde, ((ch[0] + ch[1] + 1) / 2, 52.5, ch[2] + 2.5), e2["citerne"]["ancre"], ancres)
                return [tuple(math.floor(v + (0.01 if i == 1 else 0)) for i, v in enumerate(essai[0]))] if essai else []

            liste.append(("le bond de la cape", dans_la_cheminee, set(), arrivee))
    e3 = infos.get("etage3")
    if e3:                                                         # la cle du Nid ouvre la porte du Carillon ; l'Aire se vainc ; la paravoile
        cle = tuple(v + 0.5 for v in infos["etage2"]["carillon"]["coffre"])
        liste.append(("la porte du Nid", lambda t, vus: any(_proche(a, cle, MAIN, 1.62) for a in vus), set(e3["porte_nid"]["cases"])))
        cx, cz = e3["aire"]["centre"]
        r = e3["aire"]["rayon"] - 3
        y_aire = infos["plateformes"]["aire"]["y"] + 1
        liste.append(("la herse de l'Aire", lambda t, vus: any(a[1] == y_aire and (a[0] - cx) ** 2 + (a[2] - cz) ** 2 < r * r for a in vus),
                      set(e3["aire"]["sortie"])))
        if paravoile:
            coffre_du_nid = tuple(v + 0.5 for v in e3["sanctuaire"]["coffre"])
            bord = (-10.0, y_aire + 0.5, 0.5)                      # au bord du Balcon 3, en l'air : la paravoile s'ouvre a l'envol

            def atterrissage(t):
                fin, arrive, _, _ = envol(t.monde, infos, bord)
                return [tuple(math.floor(v + (0.01 if i == 1 else 0)) for i, v in enumerate(arrive))] if fin == "pose" else []

            liste.append(("l'envol", lambda t, vus: any(_proche(a, coffre_du_nid, MAIN, 1.62) for a in vus), set(), atterrissage))
    return liste


def atteindre(blocs, infos, grappin=True, cape=True, depart=None, evenements=True, paravoile=False):
    """Les cases (pieds) atteintes depuis `depart` (l'arrivee par defaut). `evenements` : les mecanismes qu'un joueur peut declencher
    (grille de la galerie, grille de l'escalier par les deux roues, grille du couloir par l'anneau) s'ouvrent quand ils sont a portee ;
    `evenements` peut aussi etre la liste des noms de ceux que l'on veut."""
    t = _Terrain(blocs)
    fond = -26
    depart = tuple(math.floor(v) for v in (depart or infos["arrivee"][:3]))
    ancres = [tuple(a) for a in infos.get("ancres", [infos["ancre"]])]
    attente = [e for e in _evenements(infos, grappin, cape, paravoile) if evenements is True or (evenements and e[0] in evenements)]
    vu, file_ = {depart}, deque([depart])
    while file_:
        c = file_.popleft()
        suite = list(_voisins(t, c, cape, fond))
        if grappin and c not in t.eau and t.plein((c[0], c[1] - 1, c[2])):
            pieds = (c[0] + 0.5, float(c[1]), c[2] + 0.5)
            for a in ancres:
                if math.dist(pieds, a) <= grappin_.PORTEE + 1:
                    r = grappin_.tir(t.monde, pieds, tuple(v + 0.5 for v in a), ancres)
                    if r["fin"] == "pose":
                        suite.append((math.floor(r["pieds"][0]), math.floor(r["pieds"][1] + 0.01), math.floor(r["pieds"][2])))
        for n in suite:
            if n not in vu and (n[1] > infos["chute"] or n in t.eau or any(x0 <= n[0] <= x1 and z0 <= n[2] <= z1 for x0, z0, x1, z1 in infos["bassin"])):
                vu.add(n)
                file_.append(n)
        if not file_:                                            # tout est vu : un mecanisme s'ouvre-t-il ?
            for ev in list(attente):
                if ev[1](t, vu):
                    attente.remove(ev)
                    t.ouverts |= ev[2]
                    t.monde.solides -= ev[2]
                    graines = ev[3](t) if len(ev) > 3 else []
                    vu.update(graines)
                    file_.extend(vu)
    return vu


# ------------------------------------------------------------------------------------------------ les vols du Puits
def _centre(boite):
    x0, _, z0, x1, _, z1 = boite
    return (x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2


def _cible(p):
    """Le point d'atterrissage vise : entre le bord du saut et le milieu du perchoir."""
    x0, x1, z0, z1 = p["boite"]
    mx, mz = (x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2
    sx, sz = p["saut"]
    return (sx + (mx - sx) * 0.6, sz + (mz - sz) * 0.6)


def _sur(p, pos, marge=0.0):
    x0, x1, z0, z1 = p["boite"]
    return x0 - marge <= pos[0] <= x1 + 1 + marge and z0 - marge <= pos[2] <= z1 + 1 + marge


def _detour(centre, cible, rayon=9.0):
    """Si le tronc est entre le courant et le perchoir vise, le point par ou on le contourne (a mi-angle, au large) ; sinon rien."""
    a, b = (centre[0] - TRONC[0], centre[1] - TRONC[1]), (cible[0] - TRONC[0], cible[1] - TRONC[1])
    d = (b[0] - a[0], b[1] - a[1])
    k = max(0.0, min(1.0, -(a[0] * d[0] + a[1] * d[1]) / (d[0] ** 2 + d[1] ** 2)))
    if math.hypot(a[0] + k * d[0], a[1] + k * d[1]) > 5.5:
        return None
    na, nb = math.hypot(*a), math.hypot(*b)
    m = (a[0] / na + b[0] / nb, a[1] / na + b[1] / nb)
    n = math.hypot(*m)
    return (TRONC[0] + rayon * m[0] / n, TRONC[1] + rayon * m[1] / n)


def un_vol(monde, courant, depart, arrivee, variante):
    """Rejoue le vol par `courant` de la plateforme `depart` a la plateforme `arrivee` ; rend {ok, fin, secondes, ou...}."""
    centre = _centre(courant["boite"])
    dessus = courant["boite"][4] + 1
    cible = _cible(arrivee)
    sol = arrivee["y"] + 1
    petit = courant["nom"] == "petit"
    if petit:                                                       # on saute sur place dans le courant et l'on ouvre en haut du saut
        debut = (centre[0], depart["y"] + 2.2, centre[1])
        vitesse = (0.0, -0.01, 0.0)
        approche = 0.0
    else:                                                           # on quitte le bord vers le courant
        sx, sz = depart["saut"]
        approche = sv.lacet_vers((sx, 0, sz), centre)
        a = math.radians(approche)
        debut = (sx - math.sin(a) * 0.35, depart["y"] + 1 - 0.1, sz + math.cos(a) * 0.35)
        vitesse = (-math.sin(a) * MARCHE, -0.1, math.cos(a) * MARCHE)
    etat = {"phase": "approche", "plus_haut": debut[1], "detour": None if petit else _detour(centre, cible)}

    def pilote(t, p, monte):
        etat["plus_haut"] = max(etat["plus_haut"], p[1])
        pres = math.hypot(p[0] - centre[0], p[2] - centre[1])
        if etat["phase"] == "approche" and (petit or (monte and pres < 2.2) or (monte and t > 25)):
            etat["phase"] = "montee"
        if etat["phase"] == "montee" and (p[1] >= dessus - 0.4 or (not monte and p[1] > sol + 3)):
            etat["phase"] = "sortie"                                    # en haut, ou passe par-dessus une racine : on met le cap
        if etat["phase"] == "approche":
            return sv.lacet_vers(p, centre), 0.0, 1
        if etat["phase"] == "montee":
            if variante == "avancer tenu":
                return approche, 0.0, 1                              # on garde Avancer, tourne comme en arrivant : vers le tronc
            ailleurs = approche + 110 if variante == "sans toucher, en regardant ailleurs" else approche
            return ailleurs, 0.0, 0
        tangage = 20.0 if variante == "regard 20 degres vers le bas" else 0.0
        if p[1] > sol + 0.2 and _sur(arrivee, p, -1.0):              # au-dessus du perchoir : on pique
            return sv.lacet_vers(p, cible), 45.0, -1
        if etat["detour"] and math.hypot(p[0] - etat["detour"][0], p[2] - etat["detour"][1]) < 2.5:
            etat["detour"] = None
        return sv.lacet_vers(p, etat["detour"] or cible), tangage, 1

    fin, trace = sv.vol(monde, debut, vitesse, pilote, ticks=240)
    arrive = trace[-1][1]
    ok = fin == "pose" and abs(arrive[1] - sol) < 0.01 and _sur(arrivee, arrive, 0.3)
    return {"courant": courant["nom"], "variante": variante, "ok": ok, "fin": fin, "phase": etat["phase"],
            "arrive": tuple(round(v, 1) for v in arrive), "plus_haut": round(etat["plus_haut"], 1), "sol_vise": sol,
            "secondes": round(len(trace) / 20, 1)}


def vols(blocs, infos):
    monde = sv.Monde(blocs, [c["boite"] for c in infos["courants"]])
    resultats = []
    for c in infos["courants"]:
        depart, arrivee = infos["plateformes"][c["depart"]], infos["plateformes"][c["arrivee"]]
        variantes = ["sans toucher", "sans toucher, en regardant ailleurs", "regard 20 degres vers le bas"]
        if c["groupe"] == "grand":
            variantes.append("avancer tenu")
        resultats += [un_vol(monde, c, depart, arrivee, v) for v in variantes]
    return resultats


# ------------------------------------------------------------------------------------------------ la lumiere
SOURCES = {"minecraft:sea_lantern": 15, "donjon:dalle_lumineuse": 15, "donjon:coeur_bleu": 15, "minecraft:lantern": 15, "donjon:ancrage": 7}
OPAQUES = ("stone", "tuff", "andesite", "deepslate", "cobblestone", "log", "wood", "pierre_blonde", "quartz", "carreaux", "moss_block",
           "grass_block", "enduit", "plafond", "white_concrete", "margelle", "planks", "copper")


def sombres(blocs, cases_a_voir, minimum=5):
    """Les cases de `cases_a_voir` ou la lumiere des blocs lumineux (sans compter le ciel) reste sous `minimum`."""
    niveaux = {}
    for p, (n, props) in blocs.items():
        force = int(dict(props).get("level", 15)) if n == "minecraft:light" else SOURCES.get(n, 0)
        if force:
            niveaux[p] = force
    file = sorted(niveaux, key=niveaux.get, reverse=True)
    while file:
        suite = []
        for p in file:
            fort = niveaux[p] - 1
            if fort < 1:
                continue
            for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                n = blocs.get(q, ("minecraft:air",))[0]
                if niveaux.get(q, 0) < fort and not (any(m in n for m in OPAQUES) and "slab" not in n and "stairs" not in n):
                    niveaux[q] = fort
                    suite.append(q)
        file = suite
    return [(c, niveaux.get(c, 0)) for c in cases_a_voir if niveaux.get(c, 0) < minimum]


def main():
    import donjon_souffles as ds
    parts, infos = ds.construire()
    blocs = ds.tout(parts)
    mauvais = 0
    for r in vols(blocs, infos):
        mauvais += not r["ok"]
        print("OK   " if r["ok"] else "ECHEC", r["courant"], "|", r["variante"], "| pose en", r["arrive"], "| au plus haut", r["plus_haut"],
              "| sol vise", r["sol_vise"], "|", r["secondes"], "s |", r["fin"], r["phase"])
    for quoi, options in (("tout", {}), ("sans grappin", {"grappin": False}), ("sans cape", {"cape": False})):
        vu = atteindre(blocs, infos, **options)
        print(f"Parcours ({quoi}) : {len(vu)} cases ; z de {min(c[2] for c in vu)} a {max(c[2] for c in vu)}, y jusqu'a {max(c[1] for c in vu)}")
    sys.exit(1 if mauvais else 0)


if __name__ == "__main__":
    main()
