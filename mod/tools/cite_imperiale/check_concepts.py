"""Contrôle des fiches concept des boutiques et services (chantier A, critère 4).

Vérifie, pour chaque boutique ou service :
- l'id est un slug réel d'un élément du plan (plan.json et ses annexes plan-*.json) ;
- sa page existe dans mod/docs/cite-imperiale-concepts.md, avec les 10 rubriques ;
- la rubrique 1 reprend mot pour mot le rôle donné par cite-imperiale-batiments.md (pas de lore inventé) ;
- son croquis mod/docs/img/concepts/<id>.png existe et la page le montre ;
- aucune tuile rouge n'est proposée : ni dans les rubriques 2 à 7 de la page, ni sur une
  primitive « toit » de concepts.json ;
- concepts.json : au plus 12 primitives, au moins une enseigne, une porte ;
- banque : aucune couleur de particules (question réservée à Duncan).

La liste des ids vient de plan-circulation.json (batiments de catégorie boutique ou service)
s'il existe, sinon de la liste des 15 ids de la conception (§5.5 ; le tableau des groupes est retiré le 2026-12-03).

Usage : python check_concepts.py   (sort 0 si tout passe, 1 sinon)
"""
import json
import os
import re
import sys
import unicodedata

ICI = os.path.dirname(os.path.abspath(__file__))
MOD = os.path.normpath(os.path.join(ICI, "..", ".."))
PLANS = os.path.join(MOD, "src", "main", "resources", "interregne", "cite_imperiale")
DOC = os.path.join(MOD, "docs", "cite-imperiale-concepts.md")
BATIMENTS = os.path.join(MOD, "docs", "cite-imperiale-batiments.md")
IMG = os.path.join(MOD, "docs", "img", "concepts")

IDS_CONCEPTION = [
    "banque_imperiale", "hotel_des_ventes", "casino", "taverne_auberge", "forge", "ecuries",
    "atelier_d_armes", "tour_du_mage", "enchanteur", "apothicaire", "bazar", "bijouterie",
    "stand_de_tir_a_l_arc", "etals_du_marche", "eglise_et_clocher_portails",
]

RUBRIQUES = [
    (1, "rôle"), (2, "reconnaître de loin"), (3, "silhouette"), (4, "couleurs et matériaux"),
    (5, "enseigne"), (6, "entrée"), (7, "effet"), (8, "croquis"), (9, "ce qui existe déjà"),
    (10, "ce qu'il faut en b"),
]

TUILE_ROUGE = re.compile(r"tuiles?[ _]rouges?|tuile_rouge|TUILE_ROUGE|TUILE_SOMBRE|toit rouge", re.I)
COULEURS = re.compile(r"\b(rouge|bleu|vert|jaune|or|doré|dorée|blanc|blanche|violet|violette|orange|cyan|rose|"
                      r"pourpre|argent|argenté|turquoise|noir|noire)\b", re.I)


def slug(nom):
    plain = unicodedata.normalize("NFD", nom)
    plain = "".join(c for c in plain if unicodedata.category(c) != "Mn").lower()
    return re.sub(r"[^a-z0-9]+", "_", plain).strip("_")


def elements_du_plan():
    """id -> ref (numéro de cite-imperiale-batiments.md, ou None)."""
    out = {}
    for f in sorted(os.listdir(PLANS)):
        if not (f.startswith("plan") and f.endswith(".json")) or f == "plan-circulation.json":
            continue
        with open(os.path.join(PLANS, f), encoding="utf-8") as fh:
            data = json.load(fh)
        for e in data.get("elements", []):
            nom = e.get("name")
            if not nom and not e.get("id"):
                continue
            out[e.get("id") or slug(nom)] = e.get("ref")
    return out


def ids_attendus():
    circ = os.path.join(PLANS, "plan-circulation.json")
    if os.path.exists(circ):
        with open(circ, encoding="utf-8") as fh:
            bat = json.load(fh).get("batiments", {})
        ids = [i for i, b in bat.items() if b.get("categorie") in ("boutique", "service")]
        return ids, "plan-circulation.json"
    return list(IDS_CONCEPTION), "liste du §5.5 de la conception (plan-circulation.json absent)"


def roles_batiments():
    """numéro -> rôle, depuis les tableaux de cite-imperiale-batiments.md."""
    out = {}
    with open(BATIMENTS, encoding="utf-8") as fh:
        for ligne in fh:
            cases = [c.strip() for c in ligne.strip().strip("|").split("|")]
            if len(cases) >= 3 and cases[0].isdigit():
                out[int(cases[0])] = cases[2]
    return out


def normal(t):
    t = t.replace("**", "").replace("`", "")
    return re.sub(r"\s+", " ", t).strip()


def pages(texte):
    """id -> {numéro de rubrique: texte}, plus le texte brut de la page."""
    out = {}
    blocs = re.split(r"^## ", texte, flags=re.M)
    for b in blocs[1:]:
        titre, _, corps = b.partition("\n")
        m = re.search(r"`([a-z0-9_]+)`\s*$", titre.strip())
        if not m:
            continue
        rub = {}
        for r in re.split(r"^### ", corps, flags=re.M)[1:]:
            t, _, c = r.partition("\n")
            n = re.match(r"(\d+)\.\s*(.*)", t.strip())
            if n:
                rub[int(n.group(1))] = (n.group(2).strip().lower(), c)
        out[m.group(1)] = (rub, corps)
    return out


def sombre_rouge(h):
    h = h.lstrip("#")
    r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4))
    return r > g + 40 and r > b + 40


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    erreurs = []
    ids, source = ids_attendus()
    print(f"ids attendus : {len(ids)} ({source})")
    plan = elements_du_plan()
    roles = roles_batiments()
    with open(DOC, encoding="utf-8") as fh:
        doc = fh.read()
    pg = pages(doc)
    with open(os.path.join(ICI, "concepts.json"), encoding="utf-8") as fh:
        concepts = {c["id"]: c for c in json.load(fh)["concepts"]}

    for i in ids:
        e = []
        if i not in plan:
            e.append("id absent du plan (pas un slug réel)")
        if i not in pg:
            e.append("pas de page")
        else:
            rub, corps = pg[i]
            for n, mot in RUBRIQUES:
                if n not in rub:
                    e.append(f"rubrique {n} manquante")
                elif mot not in rub[n][0]:
                    e.append(f"rubrique {n} mal titrée ({rub[n][0]!r}, attendu {mot!r})")
                elif not rub[n][1].strip():
                    e.append(f"rubrique {n} vide")
            ref = plan.get(i)
            if ref in roles and 1 in rub and normal(roles[ref]) not in normal(rub[1][1]):
                e.append(f"rôle différent de cite-imperiale-batiments.md n° {ref}")
            elif ref not in roles:
                e.append(f"pas de rôle n° {ref} dans cite-imperiale-batiments.md")
            for n in range(2, 8):
                if n in rub and TUILE_ROUGE.search(rub[n][1]):
                    e.append(f"tuile rouge proposée en rubrique {n}")
            if f"img/concepts/{i}.png" not in corps:
                e.append("la page ne montre pas son croquis")
            if i == "banque_imperiale" and 7 in rub:
                txt = rub[7][1]
                if "question" not in txt.lower() or COULEURS.search(txt):
                    e.append("rubrique 7 : la couleur des particules doit rester une question, sans couleur")
        if not os.path.isfile(os.path.join(IMG, i + ".png")):
            e.append("croquis PNG absent")
        c = concepts.get(i)
        if not c:
            e.append("absent de concepts.json")
        else:
            prims = c["primitives"]
            if len(prims) > 12:
                e.append(f"{len(prims)} primitives (12 au plus)")
            if not any(p.get("role") == "enseigne" for p in prims):
                e.append("aucune primitive « enseigne »")
            if "porte" not in c:
                e.append("pas de porte")
            for p in prims:
                if p.get("role") == "toit" and sombre_rouge(p["c"]):
                    e.append(f"toit de couleur tuile rouge ({p['c']})")
            if i == "banque_imperiale" and c.get("particules"):
                e.append("particules de banque colorées (question réservée)")
        print(("OK    " if not e else "ÉCHEC ") + i + ("" if not e else " : " + " ; ".join(e)))
        erreurs += e

    en_trop = sorted(set(pg) - set(ids))
    if en_trop:
        print("avertissement : pages sans boutique ni service attendu :", ", ".join(en_trop))
    print(f"{len(ids)} ids, {len(erreurs)} erreur(s)")
    return 1 if erreurs else 0


if __name__ == "__main__":
    sys.exit(main())
