# [claude-build]
"""
verif_souffles.py - les controles de la Tour des Souffles sur les blocs reellement poses (sans lancer le jeu) :
- chaque vol du Puits, rejoue avec le calcul de vol du mod (souffles_vol.py), les cinq courants leves : on s'elance du perchoir de depart,
  on monte dans le courant (sans toucher Avancer, en regardant ailleurs, ou en gardant Avancer vers le tronc), puis on plane jusqu'au
  perchoir vise ; reussi si l'on s'y pose sans toucher l'eau ni une echelle, dans la jauge ;
- la Citerne : l'ancrage ne se voit de nulle part depuis l'eau, il se voit du sommet du bond.
  test-local/venv/Scripts/python.exe atelier/scripts/verif_souffles.py
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import souffles_vol as sv  # noqa: E402

MARCHE = 0.215                       # blocs par tick, en quittant un bord au pas
OEIL = 1.62
TRONC = (0.5, 0.5)                   # le milieu du tronc de l'arbre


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


# ------------------------------------------------------------------------------------------------ la Citerne
def _cache(pleins, oeil, cible, pas=0.05):
    d = [cible[i] - oeil[i] for i in range(3)]
    n = int(math.sqrt(sum(v * v for v in d)) / pas)
    arrivee = tuple(math.floor(v) for v in cible)
    for k in range(1, n):
        c = tuple(math.floor(oeil[i] + d[i] * k / n) for i in range(3))
        if c != arrivee and c in pleins:
            return True
    return False


def citerne(blocs, infos):
    """Depuis des positions de nage (yeux 0,4 au-dessus de l'eau) et depuis le sommet du bond (8 plus haut), voit-on l'ancrage ?"""
    monde = sv.Monde(blocs, [])
    (x0, x1, z0, z1), (_, haut) = infos["citerne"]["eau"]
    a = infos["citerne"]["ancrage"]
    cible = (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)
    surface = haut + 0.9
    points = [(x0 + 0.5 + i, z0 + 0.5 + j) for i in range(x1 - x0 + 1) for j in range(z1 - z0 + 1)]
    depuis_l_eau = sum(not _cache(monde.solides, (x, surface + 0.4, z), cible) for x, z in points)
    bond = [(x, z) for x, z in points if x1 + 1 - x <= 7]                     # le bond ne porte que d'une dizaine de blocs vers l'avant
    au_sommet = sum(not _cache(monde.solides, (x, surface + 8 + OEIL, z), cible) for x, z in bond)
    p = infos["plateformes"]["citerne_depart"]                                # du perchoir de depart, debout ou en sautant, jusqu'au bord
    px0, px1, pz0, pz1 = p["boite"]
    yeux = [(px0 + 0.5 + i / 2, p["y"] + 1 + saut + OEIL, pz0 + 0.5 + j) for i in range(2 * (px1 + 1 - px0) + 1)
            for j in range(pz1 - pz0 + 1) for saut in (0.0, 0.6, 1.25)]
    depuis_le_depart = sum(not _cache(monde.solides, o, cible) for o in yeux)
    return {"depuis_l_eau": depuis_l_eau, "eau_essayes": len(points), "au_sommet": au_sommet, "sommet_essayes": len(bond),
            "depuis_le_depart": depuis_le_depart, "depart_essayes": len(yeux)}


# ------------------------------------------------------------------------------------------------ la lumiere
SOURCES = {"minecraft:sea_lantern": 15, "donjon:dalle_lumineuse": 15, "donjon:coeur_bleu": 15, "minecraft:lantern": 15, "donjon:ancrage": 7}
OPAQUES = ("stone", "tuff", "andesite", "deepslate", "cobblestone", "log", "wood", "pierre_blonde", "quartz", "carreaux", "moss_block",
           "grass_block", "enduit", "plafond", "white_concrete", "margelle")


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
    print("Citerne :", citerne(blocs, infos))
    sys.exit(1 if mauvais else 0)


if __name__ == "__main__":
    main()
