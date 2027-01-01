# [claude-build]
"""tuto_salles.py - la geometrie du Cloitre des Trois Sceaux (le donjon 4, ancien donjon TUTO ; les fichiers gardent le prefixe tuto_) :
un cloitre suspendu dans le ciel, mini-donjon final qu'on refait pour son butin. On y arrive avec le grappin, la cape lestee et la paravoile
des trois premiers donjons. Le Preau central melange leurs trois directions artistiques ; chaque aile garde celle de l'un d'eux :
  - aile des Racines (x negatifs, Donjon Suspendu) : la salle de garde, le Fosse, la Cheminee (grappin), le Tirant (paravoile) ;
  - aile de la Station (x positifs, Donjon de la Station) : la salle de garde, le Bassin, le Barrage (cape), le Saut (cape, puis grappin) ;
  - la Cour d'Armes (z negatifs) : le Mannequin d'armes (mini-boss), qui garde l'aile des Souffles ;
  - l'aile des Souffles (au-dela, en plein ciel, la Tour des Souffles) : paravoile et grappin ; le Grand Pas, la Colonne, le Relais ;
  - le Belvedere, au-dessus du Preau : le Gardien des Sceaux (boss, entite donjon:precepteur), ou servent les trois objets.
Aucun panneau, aucun texte d'aide : le lieu montre ce qu'il faut faire.
construire() rend ({structure: {(x, y, z): etat}}, infos) en coordonnees du gabarit (y 0 = sol du Preau) ; infos : les points,
zones et blocs dont la logique a besoin (tuto_logique.py)."""
import math

from suspendu_outils import AIR, S, h01

EAU = S("water")
PIERRE = S("donjon:pierre_blonde")
ENDUIT = S("donjon:enduit_ciel")
COLONNE = S("donjon:colonne_blonde", axis="y")
MOUSSE_BRIQUE = S("mossy_stone_bricks")
MOUSSE_PAVE = S("mossy_cobblestone")
MOUSSE = S("moss_block")
TAPIS_MOUSSE = S("moss_carpet")
CHENE_NOIR = S("dark_oak_log", axis="y")
PLANCHE_NOIRE = S("dark_oak_planks")
RACINES_PALE = S("mangrove_roots")
RACINES_PENDANTES = S("donjon:racines_pendantes")
LIERRE = S("donjon:lierre_rideau")
CHAINE = S("chain", axis="y")
LANTERNE = S("lantern", hanging="true")
LANTERNE_SOL = S("lantern", hanging="false")
CHAMPILUMIERE = S("shroomlight")
ANCRAGE = S("donjon:ancrage")
BRIQUE = S("bricks")
CUIVRE = S("waxed_cut_copper")
CUIVRE_VERT = S("waxed_oxidized_cut_copper")
GRILLE_CUIVRE = S("waxed_copper_grate")
CARREAUX = S("donjon:carreaux_bassin")
BETON_BLANC = S("white_concrete")
LANTERNE_MER = S("sea_lantern")
CALCITE = S("calcite")
QUARTZ = S("smooth_quartz")
NUAGE = S("donjon:nuage")
MARGELLE = S("donjon:margelle_blanche", type="bottom")
VITRE_AZUR = S("light_blue_stained_glass")
VERRE = S("glass")
PAILLE = S("hay_block", axis="y")
CIBLE = S("target")
SCEAU_ETEINT = S("polished_deepslate")
SCEAUX = {"racines": S("verdant_froglight", axis="y"), "station": S("ochre_froglight", axis="y"), "souffles": S("pearlescent_froglight", axis="y")}
SCEAUX_POS = {"racines": (-1, 3, 0), "station": (1, 3, 0), "souffles": (0, 3, -1)}


def barreaux(axe):
    """Des barreaux de fer qui se joignent le long de l'axe ('x' : est-ouest, 'z' : nord-sud)."""
    return S("iron_bars", east=axe == "x", west=axe == "x", north=axe == "z", south=axe == "z")


def lampe(face):
    return S("donjon:lampe_cage", facing=face, allumee="true")


class Gabarit(dict):
    def boite(self, x0, y0, z0, x1, y1, z1, etat):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self[(x, y, z)] = etat

    def coquille(self, x0, y0, z0, x1, y1, z1, mur, sol=None, plafond=None):
        """Une salle fermee : sol en y0, murs de y0+1 a y1-1, plafond en y1 ; l'interieur est vide."""
        self.boite(x0, y0, z0, x1, y1, z1, mur)
        self.boite(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, AIR)
        if sol:
            self.boite(x0 + 1, y0, z0 + 1, x1 - 1, y0, z1 - 1, sol)
        if plafond:
            self.boite(x0 + 1, y1, z0 + 1, x1 - 1, y1, z1 - 1, plafond)

    def melange(self, x0, y0, z0, x1, y1, z1, etats, graine, seulement=None):
        """Remplace (ou pose) des blocs tires d'une liste [(etat, poids)], au hasard fixe de la case."""
        total = sum(p for _, p in etats)
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if seulement is not None and self.get((x, y, z)) not in seulement:
                        continue
                    r = h01(x, y, z, graine) * total
                    for e, p in etats:
                        r -= p
                        if r <= 0:
                            self[(x, y, z)] = e
                            break


def ouvrir(g, x0, y0, z0, x1, y1, z1):
    g.boite(x0, y0, z0, x1, y1, z1, AIR)


# ============================================================================== le Parvis et le Preau
def parvis(g):
    for x in range(-8, 9):
        for z in range(17, 34):
            d = math.hypot(x / 8.5, (z - 25.5) / 8.5)
            if d > 1.0 + 0.12 * (h01(x, 0, z, 3) - 0.5):
                continue
            g[(x, 0, z)] = S("grass_block") if d < 0.75 else MOUSSE
            g[(x, -1, z)] = S("dirt")
            g[(x, -2, z)] = PIERRE
            if d < 0.6:
                g[(x, -3, z)] = PIERRE
            g[(x, -3 if d >= 0.6 else -4, z)] = NUAGE
            if 0.45 < d < 0.92 and h01(x, 1, z, 5) > 0.82:
                g[(x, 1, z)] = S(["short_grass", "cornflower", "allium", "azure_bluet", "fern"][int(h01(x, 2, z, 6) * 5)])
    g.boite(-1, 0, 16, 1, 0, 18, PIERRE)            # le pont vers le Preau
    g.boite(-2, -1, 16, 2, -1, 18, PIERRE)
    for z in (16, 17, 18):
        g[(-2, 1, z)] = MARGELLE
        g[(2, 1, z)] = MARGELLE
    # trois bornes a l'entree, une par donjon
    for x, haut in ((-4, MOUSSE_BRIQUE), (0, PIERRE), (4, CUIVRE)):
        g.boite(x, 1, 20, x, 2, 20, haut)
        g[(x, 3, 20)] = LANTERNE_SOL
    return {"arrivee": (0.5, 1.0, 28.5, 180.0)}


def preau(g):
    # la masse du cloitre et son sol en trois secteurs : racines (vers -x), station (vers +x), souffles (vers -z), pierre blonde ailleurs
    g.boite(-15, -2, -15, 15, -1, 15, PIERRE)
    for x in range(-15, 16):
        for z in range(-15, 16):
            a = math.degrees(math.atan2(z, x)) % 360
            r = math.hypot(x, z)
            if r < 4:
                e = QUARTZ
            elif 135 < a < 225:
                e = MOUSSE_BRIQUE if h01(x, 0, z, 11) < 0.7 else MOUSSE
            elif a < 45 or a > 315:
                e = CUIVRE if (x + z) % 2 else CUIVRE_VERT
            elif 225 <= a <= 315:
                e = CALCITE if (x + z) % 3 else ENDUIT
            else:
                e = PIERRE
            g[(x, 0, z)] = e
    # la galerie couverte et le mur exterieur
    for x in range(-15, 16):
        for z in range(-15, 16):
            m = max(abs(x), abs(z))
            if m == 15:
                g.boite(x, 1, z, x, 6, z, PIERRE)
                g[(x, 1, z)] = MOUSSE_BRIQUE
                g[(x, 7, z)] = CUIVRE
            elif m >= 12:
                g[(x, 6, z)] = PIERRE
            elif m == 11:
                if (x + z) % 3 == 0:
                    g.boite(x, 1, z, x, 5, z, COLONNE)
                g[(x, 6, z)] = CUIVRE
    for x in range(-14, 15):
        for z in range(-14, 15):
            if max(abs(x), abs(z)) in (12, 14) and (x + z) % 6 == 0:
                g[(x, 5, z)] = LANTERNE
    # les quatre arches : le Parvis (+z), les Racines (-x), la Station (+x), la Cour d'Armes (-z)
    ouvrir(g, -1, 1, 15, 1, 4, 15)
    ouvrir(g, -15, 1, -1, -15, 4, 1)
    ouvrir(g, 15, 1, -1, 15, 4, 1)
    ouvrir(g, -1, 1, -15, 1, 4, -15)
    for x in range(-11, 12):                         # les colonnes ne barrent pas les axes
        for z in range(-11, 12):
            if max(abs(x), abs(z)) == 11 and (abs(x) <= 1 or abs(z) <= 1):
                ouvrir(g, x, 1, z, x, 5, z)
    # la fontaine et la stele des trois sceaux
    for x in range(-4, 5):
        for z in range(-4, 5):
            r = math.hypot(x, z)
            if r < 3.2:
                g[(x, 0, z)] = EAU
                g[(x, -1, z)] = CARREAUX
            elif r < 4.3:
                g[(x, 1, z)] = MARGELLE
    g.boite(0, -1, 0, 0, 4, 0, PIERRE)
    g[(0, 5, 0)] = MARGELLE
    for nom, p in SCEAUX_POS.items():
        g[p] = SCEAU_ETEINT
    g[(0, 3, 1)] = PIERRE
    # la grille du souffle montant (sous la colonne qui mene au Belvedere)
    g.boite(-1, 0, -9, 1, 0, -7, GRILLE_CUIVRE)
    return {"preau": (0.5, 1.0, 6.5, 180.0), "colonne_preau": (-1, 1, -9, 1, 35, -7),
            "temoin_preau": (2, 1, -8), "sceaux": SCEAUX_POS}


# ============================================================================== l'aile des Racines : le grappin
def aile_racines(g):
    murs = [(MOUSSE_BRIQUE, 6), (MOUSSE_PAVE, 2), (S("stone_bricks"), 2)]
    # le couloir
    g.coquille(-21, 0, -3, -15, 6, 3, MOUSSE_BRIQUE, sol=MOUSSE_PAVE, plafond=PLANCHE_NOIRE)
    ouvrir(g, -21, 1, -1, -15, 4, 1)
    # R1 : la salle de garde (un coffre de butin sur l'estrade)
    g.coquille(-31, -1, -7, -21, 8, 7, MOUSSE_BRIQUE)
    g.boite(-30, -1, -6, -22, 0, 6, MOUSSE_PAVE)
    g.melange(-30, 0, -6, -22, 0, 6, [(MOUSSE_PAVE, 3), (MOUSSE, 2), (S("rooted_dirt"), 1)], 21)
    g.melange(-31, 1, -7, -21, 7, 7, murs, 22, seulement={MOUSSE_BRIQUE})
    ouvrir(g, -21, 1, -1, -21, 4, 1)
    ouvrir(g, -31, 1, -1, -31, 4, 1)
    for x in (-29, -23):
        for z in (-6, 6):
            g.boite(x, 1, z, x, 7, z, CHENE_NOIR)
    g.boite(-27, 1, -6, -25, 1, -6, PLANCHE_NOIRE)       # l'estrade du coffre
    garde_racines = (-26, 2, -6)
    for x, z in ((-28, -3), (-24, 3), (-27, 4), (-23, -4)):
        g[(x, 7, z)] = RACINES_PENDANTES
        g[(x, 6, z)] = RACINES_PENDANTES
    g[(-26, 7, 0)] = CHAINE
    g[(-26, 6, 0)] = LANTERNE
    # R2 : le Fosse (un ancrage au-dessus de l'arrivee : 3 a 4 blocs plus haut, a 3,5 blocs du bord)
    g.coquille(-52, -1, -6, -32, 11, 6, MOUSSE_BRIQUE)
    g.melange(-52, 1, -6, -32, 10, 6, murs, 23, seulement={MOUSSE_BRIQUE})
    ouvrir(g, -32, 1, -1, -32, 4, 1)
    g.boite(-36, -1, -5, -33, 0, 5, MOUSSE_PAVE)
    g.boite(-51, -1, -5, -45, 0, 5, MOUSSE_PAVE)
    ouvrir(g, -44, -1, -5, -37, 0, 5)                     # le vide
    for x in range(-44, -36):                            # le fosse ouvert sur le ciel en dessous : les murs pendent
        for z in (-6, 6):
            g.boite(x, -4, z, x, -2, z, MOUSSE_BRIQUE)
            g[(x, -5, z)] = RACINES_PALE
    g.boite(-48, 5, 0, -48, 10, 0, CHAINE)
    g[(-48, 4, 0)] = ANCRAGE
    for x in range(-44, -36, 2):
        g[(x, 10, -3)] = RACINES_PENDANTES
        g[(x, 9, -3)] = RACINES_PENDANTES
        g[(x + 1, 10, 3)] = LIERRE
    g[(-34, 10, 0)] = CHAINE
    g[(-34, 9, 0)] = LANTERNE
    g[(-50, 10, 0)] = CHAINE
    g[(-50, 9, 0)] = LANTERNE
    # la suite : le passage vers la Cheminee, encadre de lumiere pour qu'on le voie du bord de depart (Luca, 20/12 : le mur etait plein,
    # on traversait pour rien)
    ouvrir(g, -52, 1, -1, -52, 4, 1)
    for p in ((-52, 5, 0), (-52, 3, -2), (-52, 3, 2)):
        g[p] = S("shroomlight")
    # le retour : un ancrage au-dessus du bord de depart, qu'on vise de l'autre rive pour revenir vers le Preau
    g.boite(-35, 5, 0, -35, 10, 0, CHAINE)
    g[(-35, 4, 0)] = ANCRAGE
    # R3 : la Cheminee (deux ancrages scelles dans les murs, au-dessus de ce qu'ils servent)
    g.coquille(-63, -1, -6, -53, 18, 6, MOUSSE_BRIQUE)
    g.melange(-63, 1, -6, -53, 17, 6, murs, 24, seulement={MOUSSE_BRIQUE})
    g.boite(-62, -1, -5, -54, 0, 5, MOUSSE_PAVE)
    ouvrir(g, -53, 1, -1, -53, 4, 1)
    g.boite(-58, 6, 3, -55, 6, 5, PLANCHE_NOIRE)          # le balcon (assez haut pour viser par-dessus la mezzanine)
    g[(-57, 10, 6)] = ANCRAGE
    g.boite(-62, 1, -5, -59, 10, 5, MOUSSE_PAVE)          # la mezzanine (pleine dessous)
    g.boite(-62, 10, -5, -59, 10, 5, PLANCHE_NOIRE)
    g[(-63, 15, 0)] = ANCRAGE
    ouvrir(g, -63, 11, -1, -63, 13, 1)
    for p in ((-55, 17, -3), (-58, 17, 2), (-56, 17, 0)):
        g.boite(p[0], 13, p[2], p[0], 17, p[2], RACINES_PENDANTES)
    g[(-54, 17, -4)] = CHAINE
    g[(-54, 16, -4)] = LANTERNE
    g[(-60, 17, 3)] = CHAINE
    g[(-60, 16, 3)] = LANTERNE
    # des champilampes dans les murs : on doit voir les deux ancrages d'en bas (vu en jeu : la cheminee etait trop sombre)
    for p in ((-56, 4, -6), (-53, 8, -3), (-55, 9, 6), (-63, 14, -3), (-63, 14, 3), (-58, 15, -6), (-58, 15, 6)):
        g[p] = S("shroomlight")
    # R4 : le Tirant (l'anneau de traction leve la herse) et le bout de l'aile
    g.boite(-77, 0, -5, -64, 9, 5, MOUSSE_PAVE)
    g.coquille(-77, 10, -5, -64, 22, 5, MOUSSE_BRIQUE, sol=PLANCHE_NOIRE)
    g.melange(-77, 11, -5, -64, 21, 5, murs, 25, seulement={MOUSSE_BRIQUE})
    ouvrir(g, -64, 11, -1, -64, 13, 1)
    g.boite(-71, 11, -4, -71, 21, 4, MOUSSE_BRIQUE)       # le mur de la herse
    herse = [(-71, y, z) for y in range(11, 14) for z in range(-1, 2)]
    for p in herse:
        g[p] = barreaux("z")
    anneau = (-70, 17, 0)
    g[anneau] = S("donjon:anneau_traction", facing="east", tire="false")
    cloche = (-75, 11, 0)
    # derriere la herse, le butin est sur une avancee haute, au-dessus d'un courant d'air montant : on y monte a la paravoile
    # un contrefort plein sous l'avancee : en volant vers lui, on bute contre et le courant nous monte jusqu'au coffre (sans lui on passait
    # dessous en tenant Avancer)
    g.boite(-76, 11, -4, -75, 15, -2, MOUSSE_BRIQUE)
    g.boite(-76, 16, -4, -75, 16, -2, PLANCHE_NOIRE)
    for z in (-4, -2):
        g[(-76, 15, z)] = CHENE_NOIR
    g[(-76, 19, -1)] = CHAMPILUMIERE
    courant_tirant = (-74, 11, -4, -73, 19, -2)
    coffre_butin = (-76, 17, -3)
    for p in ((-67, 20, -3), (-67, 20, 3), (-74, 20, 0)):
        g[p] = CHAINE
        g[(p[0], 19, p[2])] = LANTERNE
    g[(-76, 15, 0)] = CHAMPILUMIERE
    return {"garde_racines": garde_racines, "herse_racines": herse, "anneau": anneau, "cloche_racines": cloche,
            "butin_racines": coffre_butin, "courant_tirant": courant_tirant,
            "sentinelles": [(-49.5, 1, 3.5), (-49.5, 1, -3.5)], "archer": (-68.5, 11, 3.5)}


# ============================================================================== l'aile de la Station : la cape lestee
def aile_station(g):
    # le couloir
    g.coquille(15, 0, -3, 21, 6, 3, BRIQUE, sol=CARREAUX, plafond=CUIVRE)
    ouvrir(g, 15, 1, -1, 21, 4, 1)
    grille = [(15, y, z) for y in range(1, 5) for z in range(-1, 2)]    # ouverte des le depart (la remise a zero l'ouvre aussi dans un monde ancien)
    # S1 : la salle de garde (un coffre de butin sur l'estrade)
    g.coquille(21, -1, -7, 31, 8, 7, BRIQUE, sol=CARREAUX, plafond=CUIVRE)
    g.boite(22, 0, -6, 30, 0, 6, CARREAUX)                # le sol au niveau du couloir (vu en jeu : il y avait une marche)
    g.boite(21, 7, -7, 31, 7, 7, CUIVRE)
    ouvrir(g, 21, 1, -1, 21, 4, 1)
    ouvrir(g, 31, 1, -1, 31, 4, 1)
    for x in (22, 30):
        for z in (-6, 6):
            g.boite(x, 1, z, x, 6, z, CUIVRE_VERT)
    g.boite(25, 1, -6, 27, 1, -6, BETON_BLANC)
    garde_station = (26, 2, -6)
    for x in (23, 26, 29):
        g[(x, 4, 7)] = BRIQUE
        g[(x, 4, 6)] = lampe("north")
        g[(x, 4, -7)] = BRIQUE
        g[(x, 4, -6)] = lampe("south") if x != 26 else AIR
    # S2 : le Bassin (un puits qui descend a un long siphon noye : sans la cape, l'air manque)
    g.coquille(31, -12, -6, 40, 9, 6, BRIQUE)
    g.boite(32, -12, -5, 39, 0, 5, CARREAUX)              # la masse sous la salle
    ouvrir(g, 32, 1, -5, 39, 8, 5)
    g.boite(32, 0, -5, 39, 0, 5, CARREAUX)
    ouvrir(g, 31, 1, -1, 31, 4, 1)
    g.boite(35, -10, -2, 38, 0, 2, EAU)                   # le puits
    g.boite(32, 9, -6, 40, 9, 6, CUIVRE)
    for z in (-5, 5):
        g[(36, 6, z)] = lampe("south" if z < 0 else "north")
    # le siphon : 20 blocs sous l'eau, eclaire
    g.boite(39, -12, -3, 59, -7, 3, CARREAUX)
    g.boite(39, -10, -1, 58, -9, 1, EAU)
    for x in range(41, 58, 4):
        g[(x, -8, 0)] = LANTERNE_MER
    # S3 : le Barrage (une chambre noyee, de l'air en haut ; la sortie est barree de planches au fond)
    g.coquille(59, -12, -6, 67, 9, 6, BRIQUE, plafond=CUIVRE)
    g.boite(60, -11, -5, 66, 0, 5, EAU)
    g.boite(60, -12, -5, 66, -12, 5, CARREAUX)
    g.boite(59, -10, -1, 59, -9, 1, EAU)
    g[(63, 5, -5)] = lampe("south")
    g[(63, 5, 5)] = lampe("north")
    g[(63, -11, 0)] = LANTERNE_MER
    barrage = [(67, y, z) for y in range(-11, -8) for z in range(-1, 2)]
    for p in barrage:
        g[p] = S("donjon:planche_station", axis="z", waterlogged="true")      # en travers du passage (vu en jeu : axis=x les mettait de chant)
    g.boite(68, -12, -3, 71, -7, 3, CARREAUX)
    g.boite(68, -11, -1, 71, -9, 1, EAU)
    # S4 : le Saut (de l'eau a une corniche trop haute pour s'y hisser : la projection du tourbillon)
    g.coquille(71, -12, -7, 83, 11, 7, BRIQUE, plafond=CUIVRE)
    g.boite(72, -11, -6, 77, 0, 6, EAU)
    g.boite(72, -12, -6, 77, -12, 6, CARREAUX)
    g.boite(71, -11, -1, 71, -9, 1, EAU)
    g.boite(78, -11, -6, 82, 3, 6, CARREAUX)
    g.boite(78, 3, -6, 82, 3, 6, CUIVRE)
    g[(75, -11, 0)] = LANTERNE_MER
    for z in (-5, 5):
        g[(80, 8, 7 if z > 0 else -7)] = BRIQUE
        g[(80, 8, 6 if z > 0 else -6)] = lampe("north" if z > 0 else "south")
    levier = (82, 4, 0)
    g[(83, 4, 0)] = CUIVRE
    # au-dessus de l'eau, un balcon que seul le grappin atteint (son ancrage sous la voute, 3 blocs au-dessus) : le butin y est
    g.boite(72, 6, -6, 74, 6, -4, CUIVRE)
    g[(73, 10, -5)] = ANCRAGE
    g[(71, 9, -5)] = BRIQUE
    g[(72, 9, -5)] = lampe("east")
    coffre_butin = (72, 7, -4)
    return {"grille_station": grille, "garde_station": garde_station, "barrage": barrage, "levier_station": levier,
            "butin_station": coffre_butin, "crabe": (25.5, 1, 3.5)}


# ============================================================================== la Cour d'Armes : le Mannequin d'armes
COUR = (0, -36)
PERCHOIRS = ((8, -28), (-8, -28), (8, -44), (-8, -44))


def cour_armes(g):
    cx, cz = COUR
    g.coquille(-3, 0, -22, 3, 6, -15, PIERRE, sol=CALCITE, plafond=CUIVRE)
    ouvrir(g, -1, 1, -22, 1, 4, -15)
    grille = [(x, y, -15) for y in range(1, 5) for x in range(-1, 2)]    # ouverte des le depart
    for x in range(-16, 17):
        for z in range(cz - 16, cz + 17):
            r = math.hypot(x - cx, z - cz)
            if r <= 15.5:
                g[(x, -1, z)] = PIERRE
                g[(x, 0, z)] = S("sand") if r < 13 and h01(x, 0, z, 31) < 0.15 else (S("smooth_sandstone") if r < 13 else PIERRE)
            if 14 <= r <= 15.5:
                g.boite(x, 1, z, x, 13, z, PIERRE)
                g[(x, 1, z)] = MOUSSE_BRIQUE
                g[(x, 14, z)] = CUIVRE
                if (x + z) % 7 == 0:
                    g[(x, 6, z)] = CIBLE
    ouvrir(g, -1, 1, -23, 1, 4, -21)
    herse_entree = [(x, y, -22) for y in range(1, 5) for x in range(-1, 2)]
    ouvrir(g, -1, 1, -51, 1, 4, -49)
    herse_sortie = [(x, y, -50) for y in range(1, 5) for x in range(-1, 2)]
    for p in herse_sortie:
        g[p] = barreaux("x")
    # le bassin du centre (le refuge du fond)
    for x in range(cx - 5, cx + 6):
        for z in range(cz - 5, cz + 6):
            r = math.hypot(x - cx, z - cz)
            if r <= 4.2:
                g.boite(x, -8, z, x, 0, z, EAU)
                g[(x, -9, z)] = CARREAUX
            elif r <= 5.3:
                g.boite(x, -9, z, x, -1, z, CARREAUX)
                g[(x, 0, z)] = MARGELLE
    g[(cx, -9, cz)] = LANTERNE_MER
    # les quatre perchoirs et leurs potences (ancrage au centre, a 3 blocs au-dessus du dessus)
    postes = []
    for px, pz in PERCHOIRS:
        sx, sz = (1 if px > 0 else -1), (1 if pz > cz else -1)
        g.boite(px - 2, 1, pz - 2, px + 2, 8, pz + 2, MOUSSE_BRIQUE)
        g.melange(px - 2, 1, pz - 2, px + 2, 7, pz + 2, [(MOUSSE_BRIQUE, 3), (PIERRE, 2), (MOUSSE_PAVE, 1)], 32)
        g.boite(px - 2, 8, pz - 2, px + 2, 8, pz + 2, PLANCHE_NOIRE)
        coin = (px + 2 * sx, pz + 2 * sz)
        g.boite(coin[0], 9, coin[1], coin[0], 13, coin[1], CHENE_NOIR)
        g.boite(min(coin[0], px), 13, coin[1], max(coin[0], px), 13, coin[1], PLANCHE_NOIRE)
        g.boite(px, 13, min(coin[1], pz), px, 13, max(coin[1], pz), PLANCHE_NOIRE)
        g[(px, 12, pz)] = ANCRAGE
        postes.append((px - sx + 0.5, 9.0, pz - sz + 0.5))
    for x, z in ((-12, -36), (12, -36), (-5, -26), (5, -46)):
        g[(x, 1, z)] = PAILLE
        g[(x, 2, z)] = PAILLE if (x + z) % 2 else CIBLE
    coffre_armes = (0, 1, -47)                            # le butin du Mannequin, qui apparait a sa defaite
    return {"grille_armes": grille, "herse_entree": herse_entree, "herse_sortie": herse_sortie, "perches": postes,
            "fond": (cx + 0.5, -8.0, cz + 0.5), "retour": (cx + 0.5, 1.0, cz + 9.5), "apparition_mannequin": (cx + 0.5, 1.0, cz - 8.5),
            "coffre_armes": coffre_armes, "zone_armes": (-13, 0, -49, 13, 12, -23), "centre_armes": (cx, 1, cz)}


# ============================================================================== l'aile des Souffles : la paravoile
def ile(g, x0, z0, x1, z1, y, epaisseur=3, sol=PIERRE, graine=0):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            g[(x, y, z)] = sol
            bord = min(x - x0, x1 - x, z - z0, z1 - z)
            prof = epaisseur + (1 if bord > 1 else 0) + int(h01(x, y, z, graine) * 2 * (bord > 0))
            for k in range(1, prof):
                g[(x, y - k, z)] = PIERRE if k < prof - 1 else NUAGE
            if bord == 0:
                g[(x, y + 1, z)] = MARGELLE


def aile_souffles(g):
    # le couloir de la Cour d'Armes au ciel
    g.coquille(-3, 0, -56, 3, 6, -50, PIERRE, sol=CALCITE, plafond=ENDUIT)
    ouvrir(g, -1, 1, -56, 1, 4, -50)
    # V1 : le Grand Pas (planer au-dessus du vide jusqu'a une ile plus basse)
    ile(g, -5, -62, 5, -57, 0, graine=41)
    ouvrir(g, -1, 1, -62, 1, 1, -62)
    ouvrir(g, -1, 1, -57, 1, 1, -57)
    # 6 blocs plus bas, a 8 blocs de vol (qui en coutent 2) : de la marge pour qui ouvre sa voile en retard (vu en jeu le 21/12)
    ile(g, -6, -90, 6, -70, -6, graine=42)
    ouvrir(g, -6, -5, -70, 6, -5, -70)
    # le retour : une potence sur l'ile du depart, son ancrage vise de l'ile d'arrivee (au grappin, on remonte vers le Preau)
    g.boite(3, 1, -60, 3, 5, -60, CHENE_NOIR)
    g.boite(0, 5, -60, 2, 5, -60, PLANCHE_NOIRE)
    g[(0, 4, -60)] = ANCRAGE
    g[(1, 4, -60)] = LANTERNE                             # on le voit de l'ile d'arrivee
    # V2 : la Colonne (un courant d'air montant le long de la tour, jusqu'a la corniche)
    g.boite(-5, -9, -98, 5, 14, -91, PIERRE)
    g.melange(-5, -9, -91, 5, 13, -91, [(PIERRE, 4), (ENDUIT, 2), (CALCITE, 1)], 43)
    g.boite(-5, 14, -98, 5, 14, -91, CALCITE)
    for x in range(-5, 6):
        g[(x, 15, -98)] = MARGELLE
    for z in range(-98, -90):
        g[(-5, 15, z)] = MARGELLE
        g[(5, 15, z)] = MARGELLE
    # le courant colle a la tour : on y entre en volant vers elle, le mur nous arrete et le courant nous monte jusqu'a la corniche
    # (vu en jeu le 21/12 : il n'etait pas pose, la corniche etait hors d'atteinte)
    colonne = (-2, -5, -90, 2, 14, -86)
    g.boite(*colonne, S("donjon:courant_air", facing="up", force="2"))
    temoin = (3, -5, -86)
    g[temoin] = S("donjon:manche_a_air", facing="north", force="2")
    # V3 : le Relais (planer, s'accrocher sous une ile flottante, replaner jusqu'a une ile plus haute)
    for x in range(-3, 4):
        for z in range(-115, -108):
            for y in range(27, 31):
                if math.hypot(x, (z + 112) * 1.0, (y - 28.5) * 1.6) <= 3.6 + h01(x, y, z, 44) * 0.6:
                    g[(x, y, z)] = PIERRE if y > 27 else NUAGE
    g[(0, 26, -112)] = ANCRAGE
    for x in (-1, 1):
        g[(x, 26, -112)] = LANTERNE                       # sous l'ile, de part et d'autre : on voit l'ancrage depuis la corniche
        g[(x, 27, -112)] = PIERRE                         # une lanterne ne tient pas a un nuage : elles etaient tombees des la pose (vu le 23/12)
    g[(0, 31, -112)] = MARGELLE
    # 5 blocs de vol sous l'ancrage, et l'ile 9 blocs plus bas que lui : on y arrive meme en ouvrant sa voile tard ; elle reste plus haute
    # que la corniche (d'un bloc) : sans l'ancrage, on n'y monte pas
    yi = 15
    ile(g, -6, -134, 6, -118, yi, epaisseur=4, graine=45)
    ouvrir(g, -6, yi + 1, -118, 6, yi + 1, -118)         # on y arrive en vol : pas de margelle de ce cote
    for x in (-5, 5):
        g.boite(x, yi + 1, -133, x, yi + 4, -133, COLONNE)
        g[(x, yi + 5, -133)] = LANTERNE_SOL
    cloche = (0, yi + 1, -131)
    coffre_butin = (3, yi + 1, -131)
    return {"colonne_souffles": colonne, "temoin_souffles": temoin, "cloche_souffles": cloche, "butin_souffles": coffre_butin}


# ============================================================================== le Belvedere : le Precepteur
BELVEDERE = 32
PILIER = (9, 9)


def belvedere(g):
    y = BELVEDERE
    for x in range(-17, 18):
        for z in range(-17, 18):
            r = math.hypot(x, z)
            if r > 16.5:
                continue
            g[(x, y, z)] = (QUARTZ if r < 6 else (CALCITE if int(r) % 4 else CUIVRE)) if r < 15.5 else PIERRE
            g[(x, y - 1, z)] = PIERRE
            if r > 13:
                g[(x, y - 2, z)] = NUAGE
            if 15.5 <= r:
                g[(x, y + 1, z)] = MARGELLE
            sect = math.degrees(math.atan2(z, x)) % 360
            if 6 <= r < 15.5 and int(r) % 4 == 0:
                g[(x, y, z)] = MOUSSE_BRIQUE if 135 < sect < 225 else (CUIVRE_VERT if sect < 45 or sect > 315 else ENDUIT)
    # le trou ou debouche le souffle du Preau
    ouvrir(g, -1, y - 2, -9, 1, y, -7)
    # le puits du centre (11 blocs d'eau) dans sa cuve de cuivre et de verre, pendue au-dessus du Preau
    for x in range(-5, 6):
        for z in range(-5, 6):
            r = math.hypot(x, z)
            if r <= 3.2:
                g.boite(x, y - 11, z, x, y, z, EAU)
                g[(x, y - 12, z)] = CARREAUX
            elif r <= 4.6:
                for yy in range(y - 12, y + 1):
                    g[(x, yy, z)] = VERRE if (yy % 3 and (x + z) % 2) else CUIVRE
                g[(x, y + 1, z)] = MARGELLE
    g[(0, y - 12, 0)] = LANTERNE_MER
    # le pilier (lecon 1) et sa potence : l'ancrage pend au-dessus d'un coin du dessus
    px, pz = PILIER
    g.boite(px - 3, y + 1, pz - 3, px + 3, y + 12, pz + 3, PIERRE)
    g.melange(px - 3, y + 1, pz - 3, px + 3, y + 11, pz + 3, [(PIERRE, 3), (MOUSSE_BRIQUE, 2), (S("mangrove_roots"), 1)], 51)
    g.boite(px - 3, y + 12, pz - 3, px + 3, y + 12, pz + 3, CALCITE)
    # L'ancrage pend au coin tourne vers l'arene, devant le Gardien : au coin du fond, le crochet touchait le Gardien depuis presque tout
    # le Belvedere (vu en jeu le 21/12 : impossible de monter a lui). La potence se tient au bord, hors des tirs, sa lanterne en haut.
    g.boite(px - 3, y + 13, pz, px - 3, y + 17, pz, CUIVRE)
    g.boite(px - 3, y + 17, pz - 2, px - 3, y + 17, pz - 1, CUIVRE)
    g[(px - 2, y + 17, pz - 2)] = CUIVRE
    g[(px - 2, y + 16, pz - 2)] = ANCRAGE
    g[(px - 3, y + 18, pz)] = LANTERNE_SOL
    # les quatre bouches de la lecon 3 (courants d'air leves a la troisieme phase)
    vents = [(-12, y + 1, -1, -10, y + 15, 1), (10, y + 1, -1, 12, y + 15, 1), (-1, y + 1, 10, 1, y + 15, 12), (-1, y + 1, -12, 1, y + 15, -10)]
    for x0, _, z0, x1, _, z1 in vents:
        g.boite(x0, y, z0, x1, y, z1, GRILLE_CUIVRE)
    for a in range(0, 360, 45):
        x, z = round(14 * math.cos(math.radians(a + 22.5))), round(14 * math.sin(math.radians(a + 22.5)))
        g.boite(x, y + 1, z, x, y + 4, z, COLONNE)
        g[(x, y + 5, z)] = LANTERNE_SOL
    postes = [(px + 0.5, y + 13.0, pz + 0.5), (0.5, y - 11.0, 0.5), (0.5, y + 12.0, 0.5)]
    coffres = {"coffre_racines": (-4, y + 1, 4), "coffre_station": (4, y + 1, -4), "coffre_souffles": (-4, y + 1, -4)}
    return {"postes": postes, "vents": vents, "coffres_fin": coffres, "cloche_fin": (0, y + 1, 13), "ancre_pilier": (px - 2, y + 16, pz - 2),
            "belvedere": (0.5, y + 1.0, -4.5, 0.0), "zone_belvedere": (-16, y + 1, -16, 16, y + 20, 16)}


# ============================================================================== le tout
def construire(decor=True):
    """`decor=False` : la geometrie nue, que les tests comparent au donjon decore."""
    parts = {}
    infos = {}
    for nom, f in (("tuto_parvis", lambda g: {**parvis(g), **preau(g)}), ("tuto_racines", aile_racines), ("tuto_station", aile_station),
                   ("tuto_armes", cour_armes), ("tuto_souffles", aile_souffles), ("tuto_belvedere", belvedere)):
        g = Gabarit()
        infos.update(f(g))
        parts[nom] = dict(g)
    # les perchoirs (points de retour d'une chute) : (nom, boite x0 y0 z0 x1 y1 z1 des pieds, point (x, y, z, lacet))
    infos["perchoirs"] = [
        ("parvis", (-8, 1, 16, 8, 4, 34), infos["arrivee"]),
        ("preau", (-14, 1, -14, 14, 4, 14), infos["preau"]),
        ("fosse", (-36, 1, -5, -33, 4, 5), (-34.5, 1.0, 0.5, 90.0)),
        ("fosse_loin", (-51, 1, -5, -45, 4, 5), (-47.5, 1.0, 0.5, 90.0)),
        ("cheminee", (-62, 1, -5, -54, 4, 5), (-56.5, 1.0, 0.5, 90.0)),
        ("armes", (-13, 1, -49, 13, 4, -23), infos["retour"] + (180.0,)),
        ("grand_pas", (-5, 1, -62, 5, 4, -57), (0.5, 1.0, -59.5, 180.0)),
        ("colonne", (-6, -5, -90, 6, -2, -81), (0.5, -5.0, -83.5, 180.0)),
        ("corniche", (-5, 15, -98, 5, 18, -91), (0.5, 15.0, -94.5, 180.0)),
        ("relais", (-6, 16, -134, 6, 20, -118), (0.5, 16.0, -127.5, 180.0)),
        ("belvedere", (-16, BELVEDERE + 1, -16, 16, BELVEDERE + 6, 16), infos["belvedere"]),
    ]
    # Luca (21/12) : « 3 coffres par salle, 1 seul c'est trop peu » : a cote de chaque coffre de butin seul, deux autres, sur la meme estrade,
    # avancee, balcon ou ile (le Belvedere en a deja trois)
    voisins = {"garde_racines": ((-1, 0, 0), (1, 0, 0)), "garde_station": ((-1, 0, 0), (1, 0, 0)),
               "butin_racines": ((0, 0, -1), (0, 0, 1)), "butin_station": ((0, 0, -1), (0, 0, -2)),
               "coffre_armes": ((-1, 0, 0), (1, 0, 0)), "butin_souffles": ((1, 0, 0), (2, 0, 0))}
    infos["coffres_en_plus"] = {k: [tuple(a + b for a, b in zip(infos[k], d)) for d in ds] for k, ds in voisins.items()}
    infos["salles"] = [  # (nom affiche, boite des pieds) : son titre quand on y entre
        ("Le Préau des Trois Sceaux", (-11, 1, -11, 11, 5, 11)),
        ("L'Aile des Racines", (-31, 1, -7, -21, 6, 7)),
        ("Le Fossé", (-36, 1, -5, -33, 5, 5)),
        ("La Cheminée", (-62, 1, -5, -54, 5, 5)),
        ("Le Tirant", (-70, 11, -4, -65, 15, 4)),
        ("L'Aile de la Station", (22, 1, -6, 30, 6, 6)),
        ("Le Bassin", (32, 1, -5, 34, 5, 5)),
        ("Le Barrage", (60, -11, -5, 66, 8, 5)),
        ("Le Saut", (72, -11, -6, 77, 10, 6)),
        ("La Cour d'Armes", (-13, 1, -46, 13, 6, -26)),
        ("L'Aile des Souffles", (-5, 1, -62, 5, 4, -57)),
        ("La Colonne", (-6, -5, -90, 6, -1, -81)),
        ("Le Relais", (-5, 15, -98, 5, 18, -91)),
        ("Le Belvédère", (-16, BELVEDERE + 1, -16, 16, BELVEDERE + 8, 16)),
    ]
    if decor:
        import tuto_decor
        tuto_decor.decorer(parts, infos)
    return parts, infos
