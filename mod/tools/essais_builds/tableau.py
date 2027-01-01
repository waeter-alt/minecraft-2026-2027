"""Écrit le tableau des coups pour éliminer, d'après les relevés du GameTest ArenaBuildDamageTests.

  cd mod && bash ~/.claude/skills/oneshot/heavy.sh <étiquette> -- ./gradlew runGameTestServer -Ptests=arenabuilddamage
  python -X utf8 tools/essais_builds/tableau.py [<fichier de sortie>]

Lit run/gametest/arene-builds-degats.tsv. COMBOS vient du client (banc_client.py, partie « armes »). Rien n'est réglé ici : on mesure.
"""
import glob
import json
import math
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

MOD = Path(__file__).resolve().parents[2]
VIE = 20
# Force de chaque coup d'un enchaînement, dans l'ordre : mesurée sur le client aux deux niveaux
COMBOS = {"mage": [0.8, 1, 1.2], "claymore": [0.75, 1, 1.25], "hache": [1, 1], "dague": [0.9, 0.9, 0.9, 0.9, 1.4, 0.9]}
FAMILLE = {"arcane": "mage", "feu": "mage", "givre": "mage", "pretre": "mage", "paladin": "claymore", "guerrier": "hache", "voleur": "dague"}
COURT = {"arcane_artillerie": "ArcA", "arcane_mobile": "ArcM", "feu_meteore": "FeuM", "feu_brasier": "FeuB", "givre_controle": "GivC", "givre_ricochet": "GivR",
         "archer_precision": "ArchP", "archer_meute": "ArchM", "paladin_gardien": "PalG", "paladin_justicier": "PalJ", "pretre_soigneur": "PreS", "pretre_chatiment": "PreC",
         "guerrier_berserker": "GueB", "guerrier_gladiateur": "GueG", "voleur_assassin": "VolA", "voleur_piegeur": "VolP"}

langue = json.loads((MOD / "src/main/resources/assets/interregne/lang/fr_fr.json").read_text(encoding="utf8"))
B = list(COURT)
releves = defaultdict(list)
for ligne in (MOD / "run/gametest/arene-builds-degats.tsv").read_text(encoding="utf8").splitlines():
    genre, *reste = ligne.split("\t")
    releves[genre].append(reste)


def nom(sort):
    court = sort.split(":")[1]
    return langue.get(f"interregne.arena.build.sort.{court}.nom") or langue.get(f"interregne.arena.build.sort.{court.replace('arene/', '').removesuffix('_n2')}.nom") or court


def build(b):
    return b.split("_")[0].capitalize() + " " + langue[f"interregne.arena.build.{b}.nom"]


def coups(liste):
    """[(tick, type, brut, net)]"""
    sortie = []
    for c in liste.split():
        tete, brut, net = c.rsplit(":", 2)
        tick, genre = tete.split(":", 1)
        sortie.append((int(tick), genre, float(brut), float(net)))
    return sortie


def fr(x, n=1):
    return f"{x:.{n}f}".replace(".", ",")


def table(entete, lignes):
    return "\n".join(["| " + " | ".join(map(str, l)) + " |" for l in [entete, ["---"] * len(entete), *lignes]]) + "\n"


armes = defaultdict(dict)
fleches = defaultdict(list)
for a, na, c, nc, force, brut, net in releves["ARME"]:
    if force == "fleche":
        fleches[a, na, c, nc].append((float(brut), float(net)))
    else:
        armes[a, na, c, nc][float(force)] = float(net)
degats = {}
for a, na, quoi, dist, c, nc, net, brut, nb, mortel in releves["DEGATS"]:
    if quoi != "arme":
        degats[a, na, quoi, c, nc] = (float(net), mortel, float(dist), float(brut), float(nb))
sorts = defaultdict(list)
for a, na, quoi, dist, parti, fin, recharge, nb, brut, liste, soins, effets in releves["SORT"]:
    sorts[a, na, quoi].append(dict(dist=float(dist), parti=parti == "parti", fin=int(fin), recharge=float(recharge), nb=int(nb), brut=float(brut), coups=coups(liste),
                                   soins=soins.split(), effets=effets))


def arme(a, na, c, nc):
    if a.startswith("archer"):
        nets = [n for _, n in fleches[a, na, c, nc]]
        peu, trop = (math.ceil(VIE / n - 1e-6) for n in (max(nets), min(nets)))
        return peu if peu == trop else f"{peu} à {trop}"
    force, reste, n = armes[a, na, c, nc], VIE, 0
    combo = COMBOS[FAMILLE[a.split("_")[0]]]
    while reste > 1e-4:
        reste -= force[combo[n % len(combo)]]
        n += 1
    return n


def sorts_de(a, na):
    return [q for (b, n, q) in sorts if (b, n) == (a, na)]


def forts(a, na):
    """Le sort qui fait le plus mal en un lancer entier, et celui dont les dégâts tombent en moins d'une seconde."""
    bruts = {q: max(s["brut"] for s in sorts[a, na, q]) for q in sorts_de(a, na)}
    rapides = {}
    for q in sorts_de(a, na):
        m = max(sorts[a, na, q], key=lambda s: s["brut"])
        if m["coups"] and m["coups"][-1][0] - m["coups"][0][0] <= 20:
            rapides[q] = m["brut"]
    return max(bruts, key=bruts.get), (max(rapides, key=rapides.get) if rapides else None)


def lancers(a, na, q, c, nc):
    return math.ceil(VIE / degats[a, na, q, c, nc][0] - 1e-6) if degats.get((a, na, q, c, nc), (0,))[0] > 0 else None


def grand(na, nc):
    lignes = []
    for a in B:
        fort, rapide = forts(a, na)
        lignes.append([f"**{build(a)}**", nom(fort), nom(rapide) if rapide else "aucun"]
                      + [f"{arme(a, na, c, nc)} · {lancers(a, na, fort, c, nc)} · {lancers(a, na, rapide, c, nc) if rapide else '–'}" for c in B])
    return table(["Attaquant", "Sort le plus fort", "Sort bref le plus fort"] + [COURT[c] for c in B], lignes)


def detail(na, nc):
    lignes = []
    for a in B:
        for q in sorts_de(a, na):
            mesures = sorts[a, na, q]
            m = max(mesures, key=lambda s: s["brut"])
            if not m["nb"]:
                continue
            cases = []
            for c in B:
                net, mortel, *_ = degats[a, na, q, c, nc]
                n = lancers(a, na, q, c, nc)
                cases.append(str(n) if mortel == "-" or n > 1 else f"1 ({fr(int(mortel.split('/')[1]) / 20)} s)")
            loin = [fr(s["dist"], 1 if s["dist"] % 1 else 0) for s in mesures if s["nb"]]
            lignes.append([COURT[a], nom(q), fr(m["brut"]), m["nb"], fr((m["coups"][-1][0] - m["coups"][0][0]) / 20), ", ".join(loin), fr(m["recharge"])] + cases)
    return table(["Build", "Sort", "Dégâts avant armure", "Touches", "Étalés sur (s)", "Touche à (blocs)", "Recharge (s)"] + [COURT[c] for c in B], lignes)


def bonus_donnees(i):
    ns, p = i.split(":")
    if ns == "interregne":
        d = json.loads((MOD / f"src/main/resources/data/interregne/spell/{p}.json").read_text(encoding="utf8"))
    else:
        with zipfile.ZipFile(glob.glob(str(MOD / "run/gametest/mods/skill_tree*.jar"))[0]) as z:
            d = json.loads(z.read(f"data/{ns}/spell/{p}.json"))
    g = d["passive"]["triggers"][0]
    return g["type"], g.get("chance", 1), ((d.get("cost") or {}).get("cooldown") or {}).get("duration", 0)


QUAND = {"ROLL": "roulade", "SPELL_IMPACT_SPECIFIC": "sort qui touche", "SPELL_CAST": "sort lancé", "MELEE_IMPACT": "coup donné", "ARROW_IMPACT": "flèche qui touche",
         "DAMAGE_TAKEN": "dégâts subis", "EVASION": "esquive", "ARROW_SHOT": "flèche tirée"}


def effets(texte):
    moi, _, lui = texte.partition("|")
    net = lambda t: ", ".join(e.split(":")[1].split("/")[0] for e in t.split(",") if ":" in e)
    return "; ".join(x for x in (f"soi : {net(moi)}" if net(moi) else "", f"cible : {net(lui)}" if net(lui) else "") if x) or "aucun"


def somme_soins(soins, qui):
    return sum(float(s.split(":")[1]) for s in soins if s.startswith(qui))


def rapport():
    s = []
    p = s.append
    p("# Coups pour éliminer, build contre build\n")
    p("Mesuré le 2027-01-01 par `tools/essais_builds/tableau.py`. Aucun dégât n'a été réglé.\n")
    p(Path(MOD / "tools/essais_builds/methode.md").read_text(encoding="utf8"))
    for na, nc in (("1", "1"), ("2", "2"), ("2", "1")):
        p(f"## Niveau {na} contre niveau {nc}\n")
        p("Case : coups d'arme (flèches pour l'archer) · lancers du sort le plus fort · lancers du sort bref le plus fort. Coups d'arme des sept classes de mêlée : **produit de deux mesures**.\n")
        p(grand(na, nc))
    p("## L'arme seule\n")
    lignes = []
    for a in B:
        for na in "12":
            t = next(t for t in releves["TENUE"] if t[:2] == [a, na])
            if a.startswith("archer"):
                f = [b for b, _ in fleches[a, na, B[0], na]]
                lignes.append([build(a), na, f"{fr(sum(f) / len(f))} (de {fr(min(f))} à {fr(max(f))})", "flèche à pleine tension", fr(float(t[2])), fr(float(t[3]))])
            else:
                lignes.append([build(a), na, fr(float(next(d[7] for d in releves["DEGATS"] if d[:3] == [a, na, "arme"]))),
                               " / ".join(fr(x, 2) for x in COMBOS[FAMILLE[a.split("_")[0]]]), fr(float(t[2])), fr(float(t[3]))])
    p(table(["Build", "Niveau", "Dégâts avant armure", "Force des coups de l'enchaînement", "Armure portée", "Robustesse"], lignes))
    for na, nc in (("1", "1"), ("2", "2"), ("2", "1")):
        p(f"## Chaque sort, niveau {na} contre niveau {nc}\n")
        p("Lancers pour éliminer une cible à 20 points de vie ; entre parenthèses, quand un seul lancer suffit, le temps entre l'appui et la mort.\n")
        p(detail(na, nc))
    p("## Sorts qui agissent par les coups suivants\n")
    p("Dégâts avant armure de chaque coup (ou flèche) après le sort, l'un derrière l'autre ; un coup de base vaut le chiffre du tableau « L'arme seule ».\n")
    p(table(["Build", "Niveau", "Sort", "Coups suivants", "Effets actifs"], [[COURT[a], na, nom(q), " ".join(fr(c[2]) for c in coups(l)) or "aucun", effets(e)] for a, na, q, l, e in releves["SUITE"]]))
    p("## Soins par lancer\n")
    lignes = []
    for (a, na, q), ms in sorts.items():
        m = max(ms, key=lambda x: somme_soins(x["soins"], ""))
        if m["soins"]:
            lignes.append([COURT[a], na, nom(q), fr(somme_soins(m["soins"], "soi")), len([x for x in m["soins"] if x.startswith("soi")]), fr(m["recharge"])])
    p(table(["Build", "Niveau", "Sort", "Points de vie rendus au lanceur", "Fois", "Recharge (s)"], lignes))
    p("## Protections\n")
    p("Dix frappes de 10 dégâts avant armure, une toutes les 0,55 s, à partir d'une seconde après le lancer. « Sans » : la même frappe sans le sort.\n")
    sans = {(a, na, g): coups(l)[0][3] if l else None for a, na, q, g, l, _, _ in releves["PROTECTION"] if q == "sans"}
    lignes = []
    for a, na, q, genre, l, coeurs, e in releves["PROTECTION"]:
        if q != "sans":
            nets = [c[3] for c in coups(l)]
            if sans[a, na, genre] is None:
                lignes.append([COURT[a], na, nom(q), genre, "non mesuré", " ".join(fr(x) for x in nets) or "aucune ne passe", "non mesuré", fr(float(coeurs)), effets(e)])
                continue
            lignes.append([COURT[a], na, nom(q), genre, fr(sans[a, na, genre], 2), " ".join(fr(x) for x in nets) or "aucune ne passe",
                           f"{fr(100 * (1 - nets[0] / sans[a, na, genre]), 0)} %" if nets else "100 %", fr(float(coeurs)), effets(e)])
    p(table(["Build", "Niveau", "Sort", "Frappe", "Sans", "Avec, l'une après l'autre", "Réduction de la première", "Cœurs d'absorption", "Effets"], lignes))
    p("## Le hasard, à part\n")
    p("Écarté des tableaux. Un critique (coup ou sort) n'arrive pas dans les mesures ; l'esquive non plus.\n")
    p(table(["Build", "Niveau", "Critique d'arme", "× dégâts", "Critique de sort", "× dégâts", "Esquive"],
            [[build(t[0]), t[1], f"{fr(float(t[7]) - 100, 0)} %", fr(float(t[8]) / 100, 2), f"{fr(float(t[9]) - 100, 0)} %", fr(float(t[10]) / 100, 2), f"{fr(float(t[11]) - 100, 0)} %"] for t in releves["TENUE"]]))
    p("### Bonus des builds, déclenchés seuls\n")
    p("Chaque bonus est déclenché une fois, à part. « Coups gagnés » : dégâts ajoutés rapportés à un coup d'arme du build, ou dégâts évités et soins rapportés à une frappe de 10 avant armure.\n")
    lignes = []
    for a, na, i, direct, soins, e, suivant, subis, _ in releves["BONUS"]:
        quand, chance, recharge = bonus_donnees(i)
        d = sum(c[2] for c in coups(direct))
        ref = float(next(x[7] for x in releves["DEGATS"] if x[:3] == [a, na, "arme"]))
        apres = coups(suivant)
        plus = (sum(c[2] for c in apres) - ref) if apres else 0
        if sans[a, na, "coup"] is None:
            lignes.append([COURT[a], na, nom(i), QUAND.get(quand, quand), f"{fr(100 * chance, 0)} %", fr(float(recharge), 0) + " s" if recharge else "aucune", fr(d) if d else "–",
                           "–", effets(e), fr(plus) if abs(plus) > 0.05 else "–", "non mesuré", "non mesuré"])
            continue
        evites = [sans[a, na, "coup"] - c[3] for c in coups(subis) if c[1] == "minecraft:player_attack"]
        rates = 3 - len(evites)
        evite = sum(evites) + rates * sans[a, na, "coup"]
        soin = somme_soins(soins.split(), "soi")
        gains = []
        if d + plus > 0.05:
            gains.append(f"{fr((d + plus) / ref)} coup donné")
        if evite + soin > 0.05:
            gains.append(f"{fr((evite + soin) / sans[a, na, 'coup'])} frappe encaissée")
        lignes.append([COURT[a], na, nom(i), QUAND.get(quand, quand), f"{fr(100 * chance, 0)} %", fr(float(recharge), 0) + " s" if recharge else "aucune", fr(d) if d else "–",
                       fr(soin) if soin else "–", effets(e), fr(plus) if abs(plus) > 0.05 else "–", fr(evite) if abs(evite) > 0.05 else "–", ", ".join(gains) or "aucun, chiffré ainsi"])
    p(table(["Build", "Niveau", "Bonus", "Se déclenche sur", "Chance", "Recharge", "Dégâts directs", "Soin", "Effet", "Dégâts ajoutés au coup suivant", "Dégâts évités sur 3 frappes",
             "Coups gagnés"], lignes))
    p("## Contrôle des mesures\n")
    p("Le sort le plus fort de chaque build lancé pour de vrai sur un porteur habillé, comparé à la même salve rejouée.\n")
    p(table(["Attaquant", "Sort", "Porteur", "Rejoué", "Lancé", "Écart"], [[build(a), nom(q), build(c), fr(float(x), 2), fr(float(y), 2), f"{fr(100 * (float(y) / float(x) - 1))} %"] for a, q, c, x, y in releves["CONTROLE"]]))
    p(f"Coups perdus au rejeu : {len(releves['ECART'])}.\n")
    return "\n".join(s)


if __name__ == "__main__":
    texte = rapport()
    if len(sys.argv) > 1:
        Path(sys.argv[1]).write_text(texte, encoding="utf8", newline="\n")
    else:
        sys.stdout.reconfigure(encoding="utf8")
        print(texte)
