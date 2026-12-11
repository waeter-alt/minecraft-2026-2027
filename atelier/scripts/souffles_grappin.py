# [claude-build]
"""
souffles_grappin.py - un tir de grappin rejoue sur les blocs poses, d'apres le mod : le crochet (Crochet.java : tout droit, 2,5 blocs par
tick freines de 1 %, il tient sur un ancrage touche ou frole a moins d'un bloc, 30 blocs au plus du lanceur), la traction
(GrappinClient.Traction : en ligne droite vers le crochet, arret et vitesse nulle a 1,2 bloc, lacher apres 10 ticks sans progres), puis la
chute, avec les collisions de souffles_vol.py. Pieds en blocs ; le joueur est debout et ne touche a rien pendant le tir.
"""
import math

import souffles_vol as sv

PORTEE, VITESSE_CROCHET, FREIN, AIMANT = 30.0, 2.5, 0.99, 1.0
TRACTION, ACCELERATION, ARRIVEE = 0.75, 0.15, 1.2
YEUX, MILIEU = 1.62, 0.9                      # les yeux et le milieu du corps, au-dessus des pieds
CONSERVATION, SAUT_LACHER = 1.0, 0.42         # ESPACE en route : part de la vitesse gardee, saut ajoute (vitesseAuLacher, sautAuLacher)


def monde(blocs):
    return sv.Monde(blocs, [])


def _plus(a, b, k=1.0):
    return tuple(a[i] + b[i] * k for i in range(3))


def _case(p):
    return tuple(math.floor(v) for v in p)


def _degage(m, a, b, sauf):
    n = max(2, int(math.dist(a, b) / 0.1))
    return all(_case(_plus(a, _plus(b, a, -1), i / n)) in (sauf,) or _case(_plus(a, _plus(b, a, -1), i / n)) not in m.solides
               for i in range(1, n))


def accroche(m, pieds, vise, ancres):
    """Le crochet lance de `pieds` en regardant le point `vise` : (point ou il tient, ancrage) ou None."""
    oeil = _plus(pieds, (0, YEUX, 0))
    longueur = math.dist(oeil, vise)
    u = tuple((vise[i] - oeil[i]) / longueur for i in range(3))
    p = _plus(oeil, (0, -0.1, 0))
    v = _plus((0, 0, 0), u, VITESSE_CROCHET)
    ancres = [tuple(a) for a in ancres]
    for _ in range(30):
        q = _plus(p, v)
        n = int(math.dist(p, q) / 0.05) + 1
        for i in range(1, n + 1):                                            # un bloc sur le trajet l'arrete : ancrage ou rien
            point = _plus(p, v, i / n)
            c = _case(point)
            if c in m.solides:
                return (point, c) if c in ancres else None
        meilleur, ecart = None, AIMANT
        d = _plus(q, p, -1)
        for a in ancres:                                                     # l'aimant
            centre = _plus(a, (0.5, 0.5, 0.5))
            s = max(0.0, min(1.0, sum((centre[i] - p[i]) * d[i] for i in range(3)) / sum(x * x for x in d)))
            proche = _plus(p, d, s)
            if math.dist(centre, proche) - 0.5 < ecart and _degage(m, proche, centre, a):
                meilleur, ecart = a, math.dist(centre, proche) - 0.5
        if meilleur is not None:
            centre = _plus(meilleur, (0.5, 0.5, 0.5))
            vers = _plus(q, centre, -1)
            taille = math.sqrt(sum(x * x for x in vers))
            return _plus(centre, vers, 0.55 / taille), meilleur
        if math.dist(pieds, q) > PORTEE:
            return None
        p, v = q, tuple(x * FREIN for x in v)
    return None


HAUTEUR_BOND, PORTEE_BOND = 1.2, 1.0                  # tourbillonProjection, tourbillonProjectionPortee (Reglages) : blocs par tick


def regard(lacet, tangage):
    """Le vecteur du regard : lacet 0 = vers le sud (z croissant), 90 = vers l'ouest ; tangage positif = vers le bas."""
    a, b = math.radians(lacet), math.radians(tangage)
    return (-math.sin(a) * math.cos(b), -math.sin(b), math.cos(a) * math.cos(b))


def projection(r):
    """Vitesse du bond hors de l'eau (CapeCalcul.projection) : toujours la meme vitesse verticale, et vers l'avant du regard la portee,
    entiere tant qu'on vise a moins de 45 degres environ au-dessus de l'horizontale."""
    horizontal = math.hypot(r[0], r[2])
    n = math.hypot(horizontal, r[1])
    if horizontal < 1e-9 or n < 1e-9:
        return (0.0, HAUTEUR_BOND, 0.0)
    v = PORTEE_BOND * min(1.0, horizontal / n / 0.7) / horizontal
    return (r[0] * v, HAUTEUR_BOND, r[2] * v)


def bond(m, depart, lacet, tangage, ticks=60):
    """Les positions (pieds) tick apres tick d'un bond qui part de `depart` en visant (lacet, tangage), avec les collisions : s'arrete
    quand on touche un sol ou qu'on retombe sous `depart`."""
    p, v = list(depart), list(projection(regard(lacet, tangage)))
    trace = [tuple(p)]
    for _ in range(ticks):
        p, _, _, sol = sv.bouge(m, p, v)
        trace.append(tuple(p))
        if sol or p[1] < depart[1] - 0.5:
            break
        v = [v[0] * 0.91, (v[1] - 0.08) * 0.98, v[2] * 0.91]
    return trace


def bond_puis_voile(m, depart, lacet, tangage, pilote, ouvre="sommet", ticks=60, rabat_actif=None):
    """Un bond de la cape hors de l'eau, puis (ou non) la paravoile : ESPACE des que la vitesse verticale passe sous 0,1 (la regle du mod),
    l'elan du bond passant tel quel a la voile. `ouvre` : None = jamais (le bond seul), "sommet" = au premier tick ou c'est permis, un entier =
    au premier tick permis apres celui-la. Rend (fin, trace) : fin = « pose » (sur un sol), « referme » (eau), « epuise », « retombe » (le bond
    seul a fini sous son depart sans toucher de sol)."""
    p, v = list(depart), list(projection(regard(lacet, tangage)))
    trace = [tuple(p)]
    for t in range(ticks):
        p, _, _, sol = sv.bouge(m, p, v)
        trace.append(tuple(p))
        if sol:
            return "pose", trace
        v = [v[0] * 0.91, (v[1] - 0.08) * 0.98, v[2] * 0.91]
        if ouvre is not None and v[1] < 0.1 and t >= (0 if ouvre == "sommet" else ouvre):
            fin, suite = sv.vol(m, p, tuple(v), pilote, rabat_actif=rabat_actif)
            return fin, trace + [q[1] for q in suite]
        if p[1] < depart[1] - 0.5:
            return "retombe", trace
    return "epuise", trace


def _chute(m, p, v, fond):
    """La chute libre depuis `p` avec la vitesse `v` : ("pose", pieds) sur un sol, ("vide", pieds) sous `fond`."""
    p, v = list(p), list(v)
    for _ in range(400):
        p, _, _, sol = sv.bouge(m, p, v)
        if sol:
            return "pose", tuple(p)
        if p[1] < fond:
            return "vide", tuple(p)
        v = [v[0] * 0.91, (v[1] - 0.08) * 0.98, v[2] * 0.91]
    return "vide", tuple(p)


def tir(m, pieds, vise, ancres, fond=0.0):
    """Un tir complet : {fin: "manque" | "pose" | "vide", pieds: ou l'on finit, lache: la traction s'est arretee sans arriver}."""
    pris = accroche(m, pieds, vise, ancres)
    if pris is None:
        return {"fin": "manque", "pieds": tuple(pieds), "lache": False}
    return traction(m, pieds, pris[0], fond)


def traction(m, pieds, crochet, fond=0.0, chute=True, espace=None):
    """La traction vers un crochet deja accroche en `crochet`, depuis `pieds` (a terre ou en l'air) : meme rendu que `tir`. `espace` : le tick de
    traction ou l'on appuie sur ESPACE (on lache avec son elan, plus un saut). `chute=False` : rend l'instant du lacher au lieu de la fin de
    la chute, {fin: "arrive" | "lache" | "espace", pieds, vitesse} : c'est de la qu'on rouvre la paravoile."""
    p, vitesse, proche, sans, v = list(pieds), 0.0, None, 0, (0.0, 0.0, 0.0)

    def lacher(etat, v_, lache):
        if not chute:
            return {"fin": etat, "pieds": tuple(p), "vitesse": v_}
        fin, ou = _chute(m, p, v_, fond)
        return {"fin": fin, "pieds": ou, "lache": lache}

    for t in range(400):
        vers = _plus(crochet, _plus(p, (0, MILIEU, 0)), -1)
        d = math.sqrt(sum(x * x for x in vers))
        proche = d if proche is None else proche
        if espace is not None and t == espace:
            return lacher("espace", (v[0] * CONSERVATION, v[1] * CONSERVATION + SAUT_LACHER, v[2] * CONSERVATION), True)
        if d <= ARRIVEE + 0.05:
            return lacher("arrive", (0.0, 0.0, 0.0), False)
        if d < proche - 0.02:
            proche, sans = d, 0
        else:
            sans += 1
            if sans > 10:
                return lacher("lache", v, True)
        vitesse = min(TRACTION, vitesse + ACCELERATION)
        pas = min(vitesse, max(0.12, (d - ARRIVEE) * 0.4))
        v = tuple(x * pas / d for x in vers)
        p, _, _, _ = sv.bouge(m, p, v)
    return lacher("lache", v, True)
