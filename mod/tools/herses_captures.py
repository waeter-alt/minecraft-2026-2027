"""Écrit les ordres PlayDriver des captures de herses (tools/herses_captures.sh) sur la sortie standard.
Scène de /herses_banc : hôtel de ville en 3000 -39 3000, porte sud en z 3028 (mur en x), porte est en x 3028 (mur en z)."""

SOL = -39
PORTES = {
    # nom : (point à d blocs dehors, lacet, bloc visé, face)
    "x": (lambda d: (3000.5, 3028.5 + d), 180, (3000, SOL + 1, 3028), "south"),
    "z": (lambda d: (3028.5 + d, 3000.5), 90, (3028, SOL + 1, 3000), "east"),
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
            for l, h, e in ((1280, 720, 2), (1280, 720, 3)):
                print(f"taille {l} {h} {e}\nwait 20\nshot bulle_ouvrir_{l}x{h}_{e}")
            print("taille 1280 720 2")
        clic(porte)
        print("wait 40")
        if niveau == 3 and porte == "x":
            for l, h, e in ((1280, 720, 2), (1280, 720, 3)):
                print(f"taille {l} {h} {e}\nwait 20\nshot bulle_fermer_{l}x{h}_{e}")
            print("taille 1280 720 2")
    if niveau == 3:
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
# Le tuto en cours : son geste, sa carte et sa flèche, puis un de ses bandeaux et la guerre au même instant
aller("x", 3, 0)
print("say /herses_banc tuto\nslot 1\nwait 80\ngeste\nshot tuto_geste\nslot 0\nwait 20\ngeste\nshot tuto_sceptre")
print("say /herses_banc bandeau")
for i in range(12):
    print(f"wait 20\nshot tuto_bandeau_{i:02d}")
print("taille 1280 720 3\nsay /herses_banc paix\nwait 60\nsay /herses_banc guerre")
for i in range(6):
    print(f"wait 20\nlook {180 + 30 * i} -10\nwait 2\nshot tuto_fleche_{i:02d}")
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
