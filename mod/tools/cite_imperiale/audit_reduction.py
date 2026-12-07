"""Audit des littéraux de l'enceinte 100 % restés dans le Java de la cité (chantier cite-reduction, conception §2.5).

Cherche, dans le code (commentaires exclus) de mod/src/main/java/.../cite/** et mod/src/test/java/.../cite/**, les
valeurs calées sur l'ancienne enceinte : demi-largeur 245, boîtes du décor (252, 302, 330, 380, 230), canal (238, 230),
jardins (280, 205, 212, 102), coins et portes ((±150, 107), (±250, -55), (±245, -55), (±125, 112), (±172, 80)), vues de
MurailleVueTest (232, 236, 258, 266), et les bornes 520 / 560 hors de CiteBounds.

Une ligne est acceptée si elle porte le marqueur « // reduction: inchangé, <raison> » : à réserver aux constantes qui ne
dépendent pas de l'enceinte (un angle de 245°, le sud de la campagne qui ne bouge pas…).

Usage :
    python mod/tools/cite_imperiale/audit_reduction.py              # tout le Java de la cité
    python mod/tools/cite_imperiale/audit_reduction.py A.java B.java  # seulement ces fichiers
Code de sortie : 0 si rien ne reste sans justification, 1 sinon.
"""
import os
import re
import sys

RACINE = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
DOSSIERS = [
    os.path.join(RACINE, "src", "main", "java", "fr", "kodistan", "interregne", "cite"),
    os.path.join(RACINE, "src", "test", "java", "fr", "kodistan", "interregne", "cite"),
]

SEULS = [245, 252, 302, 238, 330, 380, 230, 280, 205, 212, 102, 232, 236, 258, 266]
BORNES = [520, 560]
FICHIERS_BORNES = {"CiteBounds.java", "CiteBoundsTest.java"}
PAIRES = [(150, 107), (250, -55), (245, -55), (125, 112), (172, 80)]

MARQUEUR = re.compile(r"//\s*reduction:\s*inchang[ée]\s*,\s*\S")
NOMBRE = r"(?:\.0+)?[dDfFlL]?"


def motif_seul(n):
    return re.compile(r"(?<![\w.])-?%d%s(?![\w.])" % (n, NOMBRE))


def motif_paire(x, z):
    return re.compile(r"(?<![\w.])-?%d%s\s*,\s*%s%s(?![\w.])" % (abs(x), NOMBRE, re.escape(str(z)), NOMBRE))


MOTIFS_SEULS = [(str(n), motif_seul(n)) for n in SEULS]
MOTIFS_BORNES = [(str(n), motif_seul(n)) for n in BORNES]
MOTIFS_PAIRES = [("(±%d, %d)" % (x, z), motif_paire(x, z)) for x, z in PAIRES]


def code_seul(lignes):
    """Chaque ligne sans ses commentaires (// et /* */), chaînes gardées."""
    dans_bloc = False
    for ligne in lignes:
        out = []
        i = 0
        chaine = None
        while i < len(ligne):
            c = ligne[i]
            if dans_bloc:
                if ligne.startswith("*/", i):
                    dans_bloc = False
                    i += 2
                    continue
                i += 1
                continue
            if chaine:
                out.append(c)
                if c == "\\" and i + 1 < len(ligne):
                    out.append(ligne[i + 1])
                    i += 2
                    continue
                if c == chaine:
                    chaine = None
                i += 1
                continue
            if c in "\"'":
                chaine = c
                out.append(c)
                i += 1
                continue
            if ligne.startswith("//", i):
                break
            if ligne.startswith("/*", i):
                dans_bloc = True
                i += 2
                continue
            out.append(c)
            i += 1
        yield "".join(out)


def auditer(chemin):
    nom = os.path.basename(chemin)
    with open(chemin, encoding="utf-8") as f:
        lignes = f.read().splitlines()
    trouves = []
    for no, (brute, code) in enumerate(zip(lignes, code_seul(lignes)), 1):
        if MARQUEUR.search(brute):
            continue
        motifs = MOTIFS_PAIRES + MOTIFS_SEULS + ([] if nom in FICHIERS_BORNES else MOTIFS_BORNES)
        for etiquette, motif in motifs:
            if motif.search(code):
                trouves.append((chemin, no, etiquette, brute.strip()))
                break
    return trouves


def fichiers(args):
    if args:
        return [os.path.abspath(a) for a in args]
    out = []
    for d in DOSSIERS:
        for base, _, noms in os.walk(d):
            out.extend(os.path.join(base, n) for n in noms if n.endswith(".java"))
    return sorted(out)


def main(args):
    liste = fichiers(args)
    trouves = []
    for chemin in liste:
        trouves.extend(auditer(chemin))
    for chemin, no, etiquette, ligne in trouves:
        print("%s:%d: %s : %s" % (os.path.relpath(chemin, RACINE), no, etiquette, ligne))
    print("%d fichier(s) audité(s), %d littéral(aux) de l'enceinte 100 %% sans « // reduction: inchangé, <raison> »" % (len(liste), len(trouves)))
    return 1 if trouves else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
