"""Génère « Donjon de la Station - refonte - dossier de conception.pdf » (HTML -> PDF par Edge ou Chrome sans fenêtre).

Depuis la racine du dépôt, avec le Python qui a nbtlib et Pillow :
    python atelier/docs/donjon_station/refonte/build_dossier.py [chemin.pdf]
Les vues (vues/), les modèles (modeles/) et les aperçus (apercus/) ne sont refaits que s'ils manquent : une retouche faite dans
Blockbench n'est jamais écrasée (pour tout refaire, supprimer ces dossiers). Mise en page reprise du dossier de la Tour des Souffles.
"""
import os
import shutil
import subprocess
import sys
from pathlib import Path

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
sys.path.insert(0, str(ICI))
import blocs  # noqa: E402
import monstres  # noqa: E402
import rendu  # noqa: E402
import scenes  # noqa: E402
import vues  # noqa: E402

PDF = Path(sys.argv[1]) if len(sys.argv) > 1 else ICI / "Donjon de la Station - refonte - dossier de conception.pdf"
HTML = ICI / "_dossier.html"


def chrome():
    candidats = [os.environ.get("CHROME_PATH")] + [shutil.which(n) for n in ("msedge", "chrome", "chromium", "google-chrome")]
    for base in (os.environ.get("ProgramFiles"), os.environ.get("ProgramFiles(x86)"), os.environ.get("LOCALAPPDATA")):
        if base:
            candidats += [str(Path(base) / "Microsoft/Edge/Application/msedge.exe"), str(Path(base) / "Google/Chrome/Application/chrome.exe")]
    for c in candidats:
        if c and Path(c).is_file():
            return c
    sys.exit("Edge ou Chrome introuvable : définir CHROME_PATH vers l'exécutable.")


def preparer():
    if not any((ICI / "vues").glob("actuel_*.png")):
        vues.main()
    if not blocs.MODELES.exists() or not any(blocs.MODELES.glob("*.bbmodel")):
        blocs.ecrire()
    if not (ICI / "apercus").exists() or len(list((ICI / "apercus").glob("*.png"))) < len(blocs.CATALOGUE):
        rendu.apercus()
    if not monstres.MODELES.exists() or not any(monstres.MODELES.glob("*.bbmodel")):
        monstres.ecrire()
    dossier = ICI / "apercus" / "monstres"
    dossier.mkdir(parents=True, exist_ok=True)
    for m in monstres.MONSTRES:
        if not (dossier / f"{m['id']}.png").exists():
            rendu.apercu_entite(monstres.MODELES / f"{m['id']}.bbmodel").convert("RGB").save(dossier / f"{m['id']}.png")


D = '<span class="tag d">Décidé</span>'
P = '<span class="tag p">Proposé</span>'
O = '<span class="tag o">À choisir</span>'

CSS = """
@page { size: A4; margin: 14mm 13mm 15mm; }
* { box-sizing: border-box; }
body { font-family: 'Segoe UI', 'Noto Sans', Arial, sans-serif; font-size: 9.6pt; line-height: 1.42; color: #1d2330; margin: 0;
  -webkit-print-color-adjust: exact; print-color-adjust: exact; }
h1 { font-size: 22pt; margin: 0 0 3pt; color: #12405e; }
h2 { font-size: 13.5pt; margin: 16pt 0 6pt; color: #12405e; border-bottom: 2.2pt solid #1f78a8; padding-bottom: 2pt; break-after: avoid; }
h3 { font-size: 10.8pt; margin: 10pt 0 3pt; color: #1d5a80; break-after: avoid; }
p { margin: 0 0 5pt; }
.sub { font-size: 8.6pt; color: #5b6273; margin-bottom: 9pt; }
.call { background: #e7f2f8; border-left: 3pt solid #1f78a8; padding: 5pt 9pt; margin: 5pt 0; border-radius: 0 3pt 3pt 0; break-inside: avoid; }
ul { margin: 2pt 0 6pt; padding-left: 14pt; } li { margin-bottom: 2.4pt; }
table { border-collapse: collapse; width: 100%; margin: 5pt 0 9pt; font-size: 8.6pt; }
th { background: #e2eef5; text-align: left; padding: 3.2pt 5pt; border: .6pt solid #c0d2de; }
td { padding: 3pt 5pt; border: .6pt solid #d0dde6; vertical-align: top; }
tr { break-inside: avoid; } thead { display: table-header-group; }
.tag { display: inline-block; font-size: 6.8pt; font-weight: 700; padding: 0 4pt; border-radius: 6pt; vertical-align: 1pt; margin-right: 2pt; }
.tag.d { background: #d6f0dc; color: #14602b; } .tag.p { background: #dbe6fb; color: #1d4a9a; } .tag.o { background: #f6d6dc; color: #8a1a2e; }
.pb { break-before: page; }
.zone { break-inside: avoid; }
.vues { display: flex; flex-wrap: wrap; gap: 6pt; margin: 4pt 0 6pt; }
.vues figure { margin: 0; flex: 1 1 30%; max-width: 48%; }
.vues img { width: 100%; max-height: 190pt; object-fit: contain; background: #101014; border: .6pt solid #1d2330; border-radius: 2pt; image-rendering: pixelated; }
figcaption { font-size: 7.8pt; color: #4b5263; margin-top: 2pt; }
.vignettes { display: flex; flex-wrap: wrap; gap: 4pt; }
.vignettes span { font-size: 7.6pt; text-align: center; }
.vignettes img { height: 58pt; width: auto; border-radius: 2pt; display: block; }
.bloc { display: grid; grid-template-columns: 48% 1fr; gap: 8pt; border: .6pt solid #d0dde6; border-radius: 4pt; padding: 5pt; margin: 0 0 5pt; break-inside: avoid; }
.bloc img { max-width: 100%; max-height: 92pt; display: block; margin: auto; }
.bloc h3 { margin: 0 0 2pt; } .bloc p { font-size: 8.6pt; line-height: 1.33; margin: 0 0 2.4pt; }
"""


def table(entetes, lignes, largeurs=None):
    tete = "<thead><tr>" + "".join((f'<th style="width:{largeurs[i]}">' if largeurs and largeurs[i] else "<th>") + t + "</th>"
                                   for i, t in enumerate(entetes)) + "</tr></thead>"
    corps = "".join("<tr>" + "".join(f"<td>{c}</td>" for c in l) + "</tr>" for l in lignes)
    return f"<table>{tete}<tbody>{corps}</tbody></table>"


def ul(*items):
    return "<ul>" + "".join(f"<li>{i}</li>" for i in items) + "</ul>"


# --------------------------------------------------------------------------------------------- le décor, zone par zone
DECOR = {
    "hall": {
        "aujourdhui": "Carrelage blanc à frise bleue, bassin de 50 m et grand bain vides, tour des plongeoirs en blocs, transats et parasols "
                      "faits de dalles et de clôtures. Au Vestiaire : casiers, douches, lavabos, bancs et une rangée de cabines de change à porte de bouleau, "
                      "dont les orange (la cape est dans l'une d'elles).",
        "demain": [
            "Une piscine municipale abandonnée : carreaux fendus ou manquants par plaques, flaques au fond des bassins vides, traînées de calcaire sous les bouches d'arrivée d'eau.",
            "La tour des plongeoirs reçoit de vrais <b>plongeoirs</b> (planche et pied) à chaque plateforme ; les ancrages du grappin ne bougent pas.",
            "Les <b>lignes de nage</b> gisent en vrac au fond du bassin de 50 m, tombées quand on l'a vidé ; des <b>échelles de bassin</b> en inox aux bords.",
            "Deux <b>horloges de bassin</b> au-dessus des gradins, arrêtées ; <b>transats</b> et <b>bouées</b> sur les plages ; <b>grilles d'évacuation</b> au sol.",
            "Au Vestiaire, les cabines actuelles reçoivent des <b>portes de cabine</b> à voyant (celle de la cape garde sa couleur orange) ; casiers, douches, lavabos et bancs restent.",
            "Des <b>lampes de service</b> dans les couloirs techniques et sous les gradins.",
        ]},
    "cuve": {
        "aujourdhui": "Béton et cuivre, six colonnes en tuyaux Create, trois stations de pompage sur la Coursive, panneaux HAUT, MÉDIAN, BAS.",
        "demain": [
            "Le béton se tache en bandes horizontales aux trois niveaux d'eau : on lit les niveaux sans panneau.",
            "Des <b>conduites en fonte</b> courent le long de la paroi entre les colonnes et entrent dans le mur au-dessus des bouches A, B, C "
            "(avec <b>brides</b> boulonnées) : jamais devant une bouche, qu'on passe à la nage.",
            "À chaque niveau, une <b>bouée</b> et une <b>lampe de service</b> près du balcon, à la place des panneaux.",
            "Au fond, des <b>grilles d'évacuation</b> autour de la vanne D. Le Drain garde son puits ; ses parois passent au carrelage sale.",
        ]},
    "a": {
        "aujourdhui": "Galerie noyée, salle des lits avec trois murets de sable et de gravier, salle de la Pompe A, chambre cachée.",
        "demain": [
            "Les trois lits deviennent des rangées de <b>filtres à sable</b> vitrés : même emprise, donc même slalom qu'aujourd'hui.",
            "Des <b>conduites</b> au plafond descendent dans chaque filtre ; les <b>anguilles</b> se cachent dans les plus grosses.",
            "Lampes de service éteintes, sauf autour de la Pompe A : la lumière montre où aller.",
        ]},
    "b": {
        "aujourdhui": "Collecteur en pente, salle des chaudières noyée, trois plaques lestées, halle haute sèche avec passerelles coupées et jets de vapeur.",
        "demain": [
            "Les passerelles de la halle haute passent en <b>caillebotis</b> : on voit le vide sous ses pieds ; les trous restent aux mêmes places.",
            "Des <b>armoires électriques</b> près de la Pompe B, éteintes ; elles s'allument quand la pompe repart.",
            "Des <b>hublots</b> dans la paroi de la salle des chaudières donnent sur l'eau du collecteur.",
            "Conduites et brides le long des chaudières ; le crabe de rouille remplace les blazes.",
        ]},
    "c": {
        "aujourdhui": "Un puits noyé à trois étages séparés par deux grilles de cuivre. Étage 1 : deux valves aux deux bouts de la chambre, "
                      "à tourner à moins de 5 s d'écart (chrono), qui ouvrent la trappe 1. Étage 2 : le Scaphandrier rouillé et ses quatre cristaux ; "
                      "sa mort ouvre la trappe 2 et la grille de la salle de la Pompe C. Étage 3 : une vague de monstres, puis la pompe.",
        "demain": [
            "Des <b>rotors de turbine</b> de rechange au mur et sur des chariots, arrêtés : la salle redevient une salle des machines.",
            "Des <b>conduites</b> le long du puits, des <b>hublots</b> dans sa paroi ; les grilles et les trappes ne changent pas.",
            "<b>Caillebotis</b> et <b>armoires électriques</b> dans la salle de la Pompe C, qui s'allument quand elle repart.",
        ]},
    "cheminee": {
        "aujourdhui": "Galerie, puits à rampe en lacets fermé en haut par un barrage de planches que la cape brise, turbine qui tourne dès le départ, "
                      "bassin du haut, trois ancrages jusqu'au Poste (cabine vitrée, cadrans, levier général).",
        "demain": [
            "<b>Lampes de service</b> le long de la rampe, une par lacet ; un <b>rotor de turbine</b> en marche à côté de la turbine.",
            "Le Poste reçoit des <b>armoires électriques</b> sous les cadrans actuels, et un sol en <b>caillebotis</b>.",
        ]},
    "reservoir": {
        "aujourdhui": "Grand réservoir noyé, onze piliers en ruine, quatre bondes, cristaux du Léviathan.",
        "demain": [
            "Des <b>hublots</b> dans la paroi, des <b>conduites</b> brisées qui pendent des piliers, des <b>lampes</b> mortes.",
            "Les cristaux et le Léviathan ne changent pas.",
        ]},
}


def img(chemin):
    return Path(chemin).relative_to(ICI).as_posix()


def section_zones():
    h = []
    for cle, z in vues.ZONES.items():
        d = DECOR[cle]
        fichiers = sorted((ICI / "vues").glob(f"actuel_{cle}_y*.png"), key=lambda p: int(p.stem.split("_y")[1]))
        figs = "".join(f'<figure><img src="{img(f)}"><figcaption>Aujourd\'hui, vu de dessus, coupé à la hauteur {f.stem.split("_y")[1]}.</figcaption></figure>'
                       for f in fichiers[:3])
        nouveaux = [b for b in blocs.CATALOGUE if cle in b["zones"]]
        vign = "".join(f'<span><img src="apercus/{b["id"]}.png">{b["nom"]}</span>' for b in nouveaux)
        mons = [m["nom"] for m in monstres.MONSTRES if cle in m["zones"]]
        milieu = {"sec": "sec, on y marche", "noye": "noyé, on y nage", "mixte": "sec et noyé"}[z["milieu"]]
        h.append(f'<div class="zone"><h2>{z["titre"]}</h2><p class="sub">Milieu : {milieu}.</p>'
                 f'<div class="vues">{figs}</div><p><b>Aujourd\'hui.</b> {d["aujourdhui"]}</p>'
                 f'<h3>Le nouveau décor {P}</h3>{ul(*d["demain"])}'
                 + (f'<h3>Nouveaux blocs</h3><div class="vignettes">{vign}</div>' if nouveaux else "")
                 + f'<h3>Monstres</h3><p>{", ".join(mons) + " ; " if mons else ""}{monstres.MINECRAFT.get(cle, "")}</p></div>')
    return "".join(h)


def section_blocs():
    collision = {"pleine": "pleine (un bloc entier)", "partielle": "partielle (on peut passer à côté)", "aucune": "aucune (on passe au travers)"}
    h = [f'<h2 class="pb">Les nouveaux blocs {P}</h2><p>Faits avec Blockbench, garde ceux que tu veux. Les fichiers <code>.bbmodel</code> '
         "s'ouvrent et se retouchent dans Blockbench. Un bloc à collision ne se pose jamais sur un passage, une échelle ou un trou de nage.</p>"]
    for b in blocs.CATALOGUE:
        etats = ", ".join(e.replace("_", " ") for e in b["etats"]) or "un seul"
        zones = ", ".join(vues.ZONES[z]["titre"] for z in b["zones"])
        h.append(f'<div class="bloc"><img src="apercus/{b["id"]}.png"><div><h3>{b["nom"]}</h3><p>{b["role"]}</p>'
                 f'<p><b>États :</b> {etats}. <b>Collision :</b> {collision[b["collision"]]}.</p><p><b>Où :</b> {zones}.</p></div></div>')
    h.append("<h3>Les blocs de la Station qui restent</h3><p>Banc, manomètre, casier, chaudière, douche, lavabo, échelle de service, "
             "planche, plaque lestée, pompe, volant, vanne, levier, carreaux de bassin, margelle blanche, garde-corps : réemployés tels quels.</p>")
    return "".join(h)


def section_monstres():
    h = [f'<h2 class="pb">Les monstres</h2><p>Plus aucun zombie ni squelette {D}. Dans l\'eau, les noyés et les gardiens de Minecraft '
         f"restent là où ils ont du sens ; ailleurs, des monstres à nous {P}. Le Scaphandrier rouillé et le Léviathan ne changent pas.</p>"]
    for m in monstres.MONSTRES:
        choix = f" {O} Un seul des deux, à toi de choisir." if m["choix"] else ""
        milieu = {"terre": "au sec", "eau": "dans l'eau", "les_deux": "au sec et dans l'eau"}[m["milieu"]]
        zones = ", ".join(vues.ZONES[z]["titre"] for z in m["zones"])
        h.append(f'<div class="bloc"><img src="apercus/monstres/{m["id"]}.png"><div><h3>{m["nom"]}</h3><p>{m["combat"]}</p>'
                 f'<p><b>Vit :</b> {milieu}. <b>Où :</b> {zones}. <b>Remplace :</b> {m["remplace"]}.{choix}</p></div></div>')
    h.append("<h3>Les monstres de Minecraft gardés</h3>" + table(["Zone", "Monstres"], [[vues.ZONES[k]["titre"], v] for k, v in monstres.MINECRAFT.items()], ["35%", None]))
    return "".join(h)


def section_scenes():
    noms = {"depart": "Le départ", "volant_1": "Volant rouge", "volant_2": "Volant jaune", "volant_3": "Volant bleu", "cape": "La cape",
            "mise_en_eau": "La mise en eau", "bouches": "Les bouches", "plaques_b": "Plaques de la Chaufferie",
            "levier_sas": "Le levier du Sas", "valves_c": "Les deux valves", "scaphandrier": "Le Scaphandrier", "pompe_1": "Première pompe", "pompe_2": "Deuxième pompe", "pompe_3": "Troisième pompe", "poste": "Le Poste", "bonde": "La bonde",
            "leviathan": "Le Léviathan", "sortie": "La sortie"}
    lignes = [[f'<b>{noms[e]}</b><br>{"retouchée" if s["existe"] else "nouvelle"}', s["declencheur"], s["camera"], s["comprendre"]]
              for e, s in ((e, scenes.SCENES[e]) for e in scenes.ETAPES)]
    return (f'<h2 class="pb">Les cinématiques {D}</h2><p>Aucun texte à l\'écran : ni titre, ni sous-titre, ni barre d\'action. '
            "Chaque étape a sa scène, qui montre ce qui vient de s'ouvrir et le chemin pour y aller. La caméra devient invisible pour tous "
            f"(aujourd'hui, un spectateur la voit avec Shoulder Surfing).</p><div class=\"call\">{scenes.REDIFFUSION} {P}</div>"
            + table(["Étape", "Quand", "Ce que montre la caméra", "Ce qu'on comprend"], lignes, ["15%", "20%", "40%", "25%"]))


def section_retraits():
    inv = scenes.inventaire_textes()
    retires = [t for t in inv if t["remplace_par"]]
    gardes = [t for t in inv if not t["remplace_par"]]
    vus, lignes_g = set(), []
    for t in gardes:
        if t["garde"] not in vus:
            vus.add(t["garde"])
            lignes_g.append(t["garde"])
    return (f'<h2 class="pb">Ce qui disparaît {D}</h2>' + ul(*scenes.RETRAITS)
            + f"<p>En tout, {len(retires)} textes du donjon actuel disparaissent ; chacun est remplacé par une scène (liste en annexe).</p>"
            + f"<h3>Ce qui reste {P}</h3>" + ul(*lignes_g, *scenes.RESTE_MOD))


def annexe():
    noms = {e: e.replace("_", " ") for e in scenes.ETAPES}
    def lisible(t):
        if t["fichier"] == "panneau":
            return f"Panneau « {t['texte']} »"
        if any(c in t["texte"] for c in ('bossbar', 'execute', 'function')):
            return "Barre du chrono des valves (en haut de l'écran)" if "chrono" in t["texte"] else "Barre « Station : pompes n/3 » (en haut de l'écran)"
        return t["texte"].replace("\\'", "'").replace("{nom.upper()}", "HAUT / MÉDIAN / BAS")[:90]
    lignes = [[lisible(t), noms.get(t["remplace_par"], "gardé")] for t in scenes.inventaire_textes()]
    return '<h2 class="pb">Annexe : les textes du donjon actuel</h2>' + table(["Texte affiché aujourd'hui", "Remplacé par la scène"], lignes, ["70%", None])


def section_suite():
    return ('<h2>La suite</h2>'
            + ul("Tu corriges ce dossier : blocs gardés ou retirés, scènes, le chrono des valves, et les messages du Léviathan.",
                 "Puis on construit zone par zone, chacune jouable depuis l'entrée et installée dans ton monde avec ton accord, jeu fermé : "
                 "1. Hall et Vestiaire ; 2. Cuve et Drain ; 3. Filtration ; 4. Chaufferie ; 5. Turbines ; 6. Cheminée, Poste, Réservoir et Exutoire.",
                 "Le chemin et les énigmes ne bougent pas ; tes retouches faites en jeu sont gardées. Si l'une tombe là où le décor change, je te la montre avant.",
                 "Les nouveaux blocs et monstres demandent une nouvelle version du mod donjon (4.28.0 au plus tôt), accordée avec le travail sur le donjon 1."))


def document():
    vign = "".join(f'<span><img src="apercus/{b["id"]}.png">{b["nom"]}</span>' for b in blocs.CATALOGUE[:8])
    debut = (f'<h1>Donjon de la Station — la refonte</h1><p class="sub">Dossier de conception, décembre 2026. Le donjon 2, revu comme le donjon 3.</p>'
             f'<div class="call"><b>Ce qui reste</b> {D} : tout le chemin et toutes les énigmes, des trois volants du Hall au Léviathan. '
             "La taille des salles, les passages, les échelles, les ancrages du grappin et les trous de nage ne bougent pas.</div>"
             f'<div class="call"><b>Ce qui change</b> {D} : le décor de chaque salle, pour faire vraiment piscine puis station de pompage ; '
             "de nouveaux blocs faits avec Blockbench ; des monstres qui ont du sens (plus de zombies ni de squelettes) ; des cinématiques "
             "sans aucun texte, qui montrent seules où aller ; plus aucun panneau ni objectif écrit.</div>"
             f'<h3>Quelques-uns des nouveaux blocs</h3><div class="vignettes">{vign}</div>'
             f"<p>Les étiquettes : {D} déjà décidé avec toi ; {P} ma proposition, à corriger ; {O} un choix à faire.</p>")
    return (f'<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><style>{CSS}</style></head><body>'
            + debut + section_zones() + section_blocs() + section_monstres() + section_scenes() + section_retraits() + section_suite() + annexe()
            + "</body></html>")


if __name__ == "__main__":
    preparer()
    HTML.write_text(document(), encoding="utf-8")
    subprocess.run([chrome(), "--headless=new", "--disable-gpu", "--no-pdf-header-footer", f"--print-to-pdf={PDF}", HTML.as_uri()], check=True)
    print(PDF)
