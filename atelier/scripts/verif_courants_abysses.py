# [claude-build]
"""Verifie, dans le .nbt des Abysses du mod, que chaque anneau de lecture est couvert par un courant (arenes-retours-1, 7).

Lit mod/src/main/resources/data/interregne/structure/arene/abysses.nbt et le JSON d'arene du mod (courants, rayon), rien
d'autre : aucun etat local suppose.
  - releve tous les cadres 5 x 5 (lanternes de mer aux 4 coins, briques de prismarine au bord, eau dedans), dans les
    trois orientations ;
  - chaque cadre doit avoir son centre dans le tube d'un courant declare (distance a l'axe <= rayon, entre ses deux
    bouts) ;
  - chaque tube doit etre de l'eau libre de bout en bout (3 x 3 cases autour de l'axe) ;
  - les conduites Create (ventilateurs voisins) sont relevees pour information seulement : elles n'ont pas de courant
    Java, hors perimetre tant que Duncan n'a pas repondu (question 3 de la conception).

Sortie : « N anneaux, M couverts », code 0 si tout est couvert et tous les tubes sont libres, 1 sinon.
"""
import math
import sys

from arene_pvp_commun import ARENES_JSON, STRUCTURES, Structure, lire_json

LANTERNE = "minecraft:sea_lantern"
BORD = "minecraft:prismarine_bricks"
EAU = "minecraft:water"
EAUX = {EAU, "minecraft:kelp", "minecraft:kelp_plant", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:sea_pickle",
        "minecraft:bubble_column", "minecraft:light"}
VENTILATEUR = "create:encased_fan"
RAYON_DEFAUT = 2.5   # Config abysses.currentRadius
# Plans d'un cadre : les deux axes du plan (0 = x, 1 = y, 2 = z)
PLANS = ((1, 2), (0, 1), (0, 2))


def cadres(s):
    """Les cadres 5 x 5 : (coin min local, plan)."""
    trouves = []
    for p, b in s.blocs.items():
        if b.nom != LANTERNE:
            continue
        for u, v in PLANS:
            def case(du, dv):
                q = list(p)
                q[u] += du
                q[v] += dv
                return tuple(q)
            if any(s.nom(case(du, dv)) != LANTERNE for du, dv in ((4, 0), (0, 4), (4, 4))):
                continue
            bord = all(s.nom(case(du, dv)) == BORD for du in range(5) for dv in range(5)
                       if (du in (0, 4)) != (dv in (0, 4)))
            dedans = all(s.nom(case(du, dv)) in EAUX for du in range(1, 4) for dv in range(1, 4))
            if bord and dedans:
                trouves.append((p, (u, v)))
    return trouves


def centre(p, plan, origine):
    c = [p[i] + origine[i] + 0.5 for i in range(3)]
    for axe in plan:
        c[axe] += 2
    return c


def distance_axe(point, c):
    """Distance du point a l'axe du courant, ou None s'il n'est pas entre ses deux bouts."""
    de = [v + 0.5 for v in c["de"]]
    a = [v + 0.5 for v in c["a"]]
    axe = [a[i] - de[i] for i in range(3)]
    longueur = math.sqrt(sum(v * v for v in axe))
    unite = [v / longueur for v in axe]
    le_long = sum((point[i] - de[i]) * unite[i] for i in range(3))
    if le_long < 0 or le_long > longueur:
        return None
    pied = [de[i] + unite[i] * le_long for i in range(3)]
    return math.dist(point, pied)


def tube(c):
    """Les cases monde du tube : l'axe et une case de chaque cote (3 x 3)."""
    de, a = c["de"], c["a"]
    axe = 0 if de[0] != a[0] else 2
    pas = 1 if a[axe] >= de[axe] else -1
    autre = 2 if axe == 0 else 0
    for t in range(de[axe], a[axe] + pas, pas):
        for du in (-1, 0, 1):
            for dv in (-1, 0, 1):
                p = list(de)
                p[axe] = t
                p[1] += du
                p[autre] += dv
                yield tuple(p)


def conduites(s):
    """Groupes d'au moins 3 ventilateurs Create voisins."""
    restants = {p for p, b in s.blocs.items() if b.nom == VENTILATEUR}
    groupes = []
    while restants:
        pile = [restants.pop()]
        groupe = []
        while pile:
            p = pile.pop()
            groupe.append(p)
            for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                if q in restants:
                    restants.remove(q)
                    pile.append(q)
        groupes.append(groupe)
    return [g for g in groupes if len(g) >= 3]


def main():
    data = lire_json(ARENES_JSON / "abysses.json")
    couche = data["couches"][0]
    o = couche["origine"]
    s = Structure.charger(STRUCTURES / (couche["structure"].split("/")[-1] + ".nbt"))
    courants = data["gimmick"]["courants"]
    ok = True

    trouves = cadres(s)
    couverts = 0
    for p, plan in trouves:
        c = centre(p, plan, o)
        portees = [distance_axe(c, cour) for cour in courants]
        if any(d is not None and d <= cour.get("rayon", RAYON_DEFAUT) for d, cour in zip(portees, courants)):
            couverts += 1
        else:
            ok = False
            print(f"PROBLEME anneau de centre {[round(v, 1) for v in c]} : sur aucun courant")
    print(f"{len(trouves)} anneaux, {couverts} couverts")

    for k, cour in enumerate(courants):
        bouche = [p for p in tube(cour) if s.nom((p[0] - o[0], p[1] - o[1], p[2] - o[2])) != EAU]
        longueur = math.dist(cour["de"], cour["a"])
        if bouche:
            ok = False
            print(f"PROBLEME courant {k} : {len(bouche)} cases non libres, par exemple {bouche[:3]}")
        else:
            print(f"courant {k} : {longueur:.0f} blocs d'eau libre, rayon {cour.get('rayon', RAYON_DEFAUT)}, vitesse {cour.get('vitesse')}")

    groupes = conduites(s)
    if groupes:
        print(f"info : {len(groupes)} conduites Create sans courant (hors perimetre, question 3) : "
              + ", ".join(f"{len(g)} ventilateurs vers {[min(p[i] for p in g) + o[i] for i in range(3)]}" for g in groupes))
    ok = ok and bool(trouves)
    print("RESULTAT :", "courants conformes" if ok else "PROBLEME")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
