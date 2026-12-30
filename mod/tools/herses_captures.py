"""Écrit les ordres PlayDriver des captures de herses (tools/herses_captures.sh) sur la sortie standard.
Scène de /herses_banc : hôtel de ville en 3000 -39 3000, porte sud (mur en x) et porte est (mur en z) à 28 blocs, leur herse 3 blocs plus loin, juste derrière la façade.
MARCHE=1 : seulement les troupes en marche sur la route de guerre, alliées puis ennemies, et le geste du tuto avec une épée en main."""

import os
import sys

SOL = -39
PORTES = {
    # nom : (point à d blocs devant la herse, lacet, bloc visé, face)
    "x": (lambda d: (3000.5, 3031.5 + d), 180, (3000, SOL + 1, 3031), "south"),
    "z": (lambda d: (3031.5 + d, 3000.5), 90, (3031, SOL + 1, 3000), "east"),
}


def aller(porte, d, inclinaison):
    x, z = PORTES[porte][0](d)
    print(f"say /tp @s {x} {SOL} {z} {PORTES[porte][1]} {inclinaison}")
    print("wait 15")
    print(f"look {PORTES[porte][1]} {inclinaison}")
    print("wait 3")


def clic(porte):
    print("use {} {} {} {}".format(*PORTES[porte][2], PORTES[porte][3]))


print("""waitscreen 6000 TitleScreen
wait 60
monde Herses_banc
wait 200
say /gamerule sendCommandFeedback false
say /gamemode creative
say /difficulty peaceful
say /time set 3000
say /gamerule doDaylightCycle false
say /weather clear
say /tp @s 3000 -30 3010
wait 200
say /herses_banc monter
waitbar 600 villes fondées
wait 60
taille 1280 720 2""")
if os.environ.get("MARCHE") == "1":
    print("say /difficulty easy\nsay /herses_banc niveau 3\nwaitbar 1200 muraille niveau 3\nwait 200\nsay /herses_banc route\nwait 2400")
    for camp in ("allie", "ennemi"):
        print(f"say /herses_banc marche {camp}\nwait 25")
        for i in range(14):
            print(f"shot marche_{camp}_{i}\nwait 15")
    print("say /difficulty peaceful\nsay /herses_banc paix\nwait 60")
    # L'icône du sort de l'épée et le geste, loin de la porte puis devant elle
    for d in (14, 3):
        aller("x", d, 0)
        if d == 14:
            print("say /herses_banc tuto\ntuto on\nslot 1\nwait 1100")
        for echelle in (2, 3):
            print(f"taille 1280 720 {echelle}\nwait 40\ngeste\nshot sort_{d}_{echelle}")
    print("quit")
    sys.exit()
for niveau in range(1, 6):
    print(f"say /herses_banc niveau {niveau}")
    print(f"waitbar 1200 muraille niveau {niveau}")
    print("wait 220")
    for porte in PORTES:
        aller(porte, 10, -8)
        print(f"shot niveau{niveau}_{porte}_ouverte")
        aller(porte, 3, 0)
        clic(porte)
        print("wait 30")
        aller(porte, 10, -8)
        print(f"shot niveau{niveau}_{porte}_fermee")
        aller(porte, 3, 0)
        if niveau == 3 and porte == "x":
            # Pas de « taille » à la taille déjà en place : avec Solas, Distant Horizons laisse alors une ligne jaune à l'horizon
            print("wait 20\nshot bulle_ouvrir_1280x720_2\ntaille 1280 720 3\nwait 20\nshot bulle_ouvrir_1280x720_3\ntaille 1280 720 2")
            # Avec Solas, « taille » fait refaire tous les blocs à l'écran : un clic trop tôt montre la porte d'avant
            print("wait 300")
        clic(porte)
        print("wait 40")
        if niveau == 3 and porte == "x":
            print("wait 20\nshot bulle_fermer_1280x720_2\ntaille 1280 720 3\nwait 20\nshot bulle_fermer_1280x720_3\ntaille 1280 720 2")
    if niveau == 3:
        # De loin, en survie, par un vrai clic droit : le sceptre ferme et ouvre à 7 blocs sans ouvrir le catalogue (« state »
        # donne l'écran), qui s'ouvre encore à 10 ; puis l'épée et l'icône de son sort
        print("say /gamemode survival\nsay /item replace entity @s hotbar.2 with minecraft:iron_sword\nslot 0")
        aller("x", 20, 0)
        print("wait 20\nshot loin20_ouverte")
        aller("x", 7, 0)
        print("wait 20\nshot loin7_ouverte\npress key.use\nwait 30\nstate\nshot loin7_fermee")
        aller("x", 20, 0)
        print("wait 20\nshot loin20_fermee")
        aller("x", 10, 0)
        print("wait 10\npress key.use\nwait 10\nstate\nclose\nwait 10")
        aller("x", 7, 0)
        print("wait 10\npress key.use\nwait 40\nstate\nshot loin7_rouverte\nslot 2")
        for d in (3, 7):
            aller("x", d, 0)
            print(f"wait 40\nshot epee_{d}_2\npress key.use\nwait 40\nstate\nshot epee_{d}_2_apres")
        aller("x", 3, 0)
        print("taille 1280 720 3\nwait 40\nshot epee_3_3\ntaille 1280 720 2\nwait 300\nslot 0\nsay /gamemode creative\nwait 10")
        # Quatre ticks par seconde : chaque tick de la chute (7) et de la remontée (26) a son image
        aller("x", 4, -10)
        print("say /tick rate 4\nwait 10")
        clic("x")
        for i in range(12):
            print(f"shot chute_{i:02d}")
        print("wait 10")
        clic("x")
        for i in range(8):
            print(f"shot remontee_{i:02d}\nwait 3")
        print("say /tick rate 20\nwait 40")
        aller("x", 10, -8)
        print("say /herses_banc guerre\nwait 45\nshot bandeau_1280x720_2\ntaille 1280 720 3\nwait 10\nshot bandeau_1280x720_3\ntaille 1280 720 2")
        print("wait 150\nsay /herses_banc paix\nwait 70\nshot paix")
# Le tuto en cours, que PlayDriver cache sinon. Ses bandeaux de rattrapage passent d'abord (une quarantaine de secondes) et retiennent sa carte
aller("x", 3, 0)
print("say /herses_banc tuto\ntuto on\nslot 1\nwait 1100\ngeste\nshot tuto_geste\ntaille 1280 720 3\nwait 20\nshot tuto_geste_3\ntaille 1280 720 2\nwait 20\nslot 0\nwait 20\ngeste\nshot tuto_sceptre")
# Un de ses bandeaux et la guerre au même instant
print("say /herses_banc bandeau")
for i in range(16):
    print(f"wait 15\nshot tuto_bandeau_{i:02d}")
# Sa carte et sa flèche, puis la guerre : à 14 blocs de la porte (plus près, la flèche s'efface), le regard baissé jusqu'à
# ce que la flèche vienne en haut de l'écran, à la place du bandeau, puis de côté
REGARDS = ((180, 25), (180, 40), (180, 70), (150, 25), (90, 0), (0, 0))
print("taille 1280 720 3\nsay /herses_banc paix\nwait 200")
aller("x", 14, 0)
for i, (lacet, inclinaison) in enumerate(REGARDS):
    print(f"look {lacet} {inclinaison}\nwait 6\nshot tuto_fleche_avant_{i}")
print("look 180 40\nsay /herses_banc guerre\nwait 20")
for i, (lacet, inclinaison) in enumerate(REGARDS):
    print(f"look {lacet} {inclinaison}\nwait 8\nshot tuto_fleche_{i}")
print("taille 1280 720 2\nwait 120")
# Un étranger enfermé en pleine guerre : la bulle, le clic, puis le dehors
print("say /herses_banc etranger\nwait 40")
aller("x", -3, 0)
print("look 0 0\nwait 10\nshot etranger_dedans\nstate")
clic("x")
print("wait 20\nstate\nshot etranger_dehors\nlook 180 0\nwait 10\nshot etranger_dehors_face_a_la_porte")
clic("x")
print("wait 20\nstate")
print("quit")
