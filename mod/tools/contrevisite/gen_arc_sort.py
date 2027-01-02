"""Écrit tools/contrevisite/arc_sort.txt (S16) : arc puis sort (Trait de feu, bâton « wizards:wand_fire ») entre deux joueurs de deux villes.
  python -I -X utf8 tools/contrevisite/gen_arc_sort.py        depuis mod/ ; la commande qui joue le déroulé est en tête de arc_sort.txt

Règle vérifiée : dans une ville où il n'est pas membre, hors d'un assaut, un joueur n'en blesse aucun autre, même en tirant du dehors.
Hors des villes, chez soi sur un visiteur, et pendant un assaut, les coups portent.
Les PV sont relevés juste après le coup, puis 5 s plus tard (le feu). La touche « utiliser » du pilote ne tient que 3 ticks : les
attributs de vitesse de tir et d'incantation raccourcissent le geste, le reste passe par le vrai chemin (touche, paquet, projectile)."""
L = []
a = L.append
N = {1: "Duncan", 2: "Luca"}
a("""# S16 : arc et sort entre deux joueurs de deux villes. Écrit par gen_arc_sort.py, ne pas retoucher à la main. Depuis mod/ :
#   ONESHOT_TIMEOUT=5400 XMX_SERVEUR=3G XMX_CLIENT=2560M MONDE=run/client/saves/SandboxV2 bash ~/.claude/skills/oneshot/heavy.sh "arc et sort" -- bash tools/partie_finale.sh fichier tools/contrevisite/arc_sort.txt
== Deux villes
depart monde
serveur-start
rcon setworldspawn 700 40 30
rcon playtest fonder Valombre
client-start 1
client-start 2
1: connect localhost:$PORT
ok connecté :: Duncan rejoint le serveur
2: connect localhost:$PORT
ok connecté :: Luca rejoint le serveur
1: wait 60
1: tuto off
2: tuto off
rcon minecolonies colony list
ok-rcon Valombre :: la seconde ville existe
rcon minecolonies colony setowner 1 Duncan
rcon minecolonies colony setowner 2 Luca
rcon gamemode survival @a
rcon gamerule naturalRegeneration false
rcon gamerule doMobSpawning false
rcon time set noon
rcon gamerule doDaylightCycle false
rcon effect clear @a
rcon clear @a
rcon difficulty normal""")
for j in N.values():
    a(f"""rcon item replace entity {j} hotbar.0 with minecraft:bow
rcon item replace entity {j} hotbar.1 with wizards:wand_fire
rcon item replace entity {j} hotbar.7 with minecraft:stone_sword
rcon item replace entity {j} hotbar.2 with minecraft:arrow 64
rcon item replace entity {j} hotbar.3 with runes:fire_stone 64
rcon attribute {j} ranged_weapon:haste base set 1000
rcon attribute {j} spell_power:haste base set 1000""")


# Un appui de 3 ticks se perd parfois : deux appuis, et les munitions disent si le coup est parti
GESTE = dict(arc="T: press key.use\nT: wait 6", sort="T: press key.use\nT: wait 8\nT: press key.use\nT: wait 6",
             epee="T: hit minecraft:player\nT: wait 2")


def parti(arme, refuse):
    if arme == 'epee':
        return 'note épée'
    if refuse:
        return "ok 2=64 minecraft:arrow :: l'arc refuse de se tendre dans la ville d'un autre"
    return 'ko %s :: le coup est parti (munition dépensée)' % ('2=64 minecraft:arrow' if arme == 'arc' else '3=64 runes:fire_stone')


def coup(t, tireur, cible, yaw, arme, blesse, label, nom, refuse=False):
    """t tire de « tireur » vers « cible » (x y z), regard yaw. blesse : les PV de l'autre doivent-ils baisser ?"""
    c = 3 - t
    a(f"""rcon effect give @a minecraft:instant_health 1 5
rcon execute as @a run data merge entity @s {{Fire:0s}}
rcon tp {N[c]} {cible} 0 0
rcon tp {N[t]} {tireur} {yaw} 4
{t}: slot {dict(arc=0, sort=1, epee=7)[arme]}
{t}: look {yaw} 4
{t}: wait 40
{c}: state
ok vie 20.0 :: (départ à 20 PV) {label}
rcon item replace entity {N[t]} hotbar.2 with minecraft:arrow 64
rcon item replace entity {N[t]} hotbar.3 with runes:fire_stone 64
{t}: wait 5
{GESTE[arme].replace('T:', f'{t}:')}
{t}: inv
{parti(arme, refuse)}
capture {t} {nom}
{t}: wait 6
{c}: state
{'ko' if blesse else 'ok'} vie 20.0 :: {label} : {'blesse' if blesse else 'aucun dégât'}
{t}: wait 100
{c}: state
{'note' if blesse else 'ok vie 20.0 ::'} {label}, 5 s plus tard (feu){'' if blesse else ' : aucun dégât'}
rcon data get entity {N[c]} Fire""")


VALOMBRE = ("712.5 38 30.5", "712.5 38 26.5")
SANDBOX = ("60.5 38 24.5", "60.5 38 20.5")
DEHORS = ("400.5 38 30.5", "400.5 38 26.5")
for titre, (tireur, cible), chez, cle in (("en paix, chez Luca", VALOMBRE, 2, "v2"), ("en paix, chez Duncan", SANDBOX, 1, "v1"),
                                          ("en paix, hors des villes", DEHORS, None, "hors")):
    a("== " + titre)
    for t in (1, 2):
        for arme in ("arc", "sort"):
            coup(t, tireur, cible, 180, arme, chez in (None, t), f"{titre} : {arme} de {N[t]}", f"{cle}-{arme}-{t}", arme == "arc" and chez not in (None, t))
coup(1, "400.5 38 28.5", "400.5 38 26.5", 180, "epee", True, "en paix, hors des villes : épée de Duncan", "hors-epee-1")
a("""== en paix, Duncan tire du dehors sur Luca, dans sa ville (frontière en x 608)
rcon tp Duncan 605.5 38 90.5
1: wait 40
1: say /minecolonies whereami""")
for arme in ("arc", "sort"):
    coup(1, "605.5 38 90.5", "610.5 38 90.5", -90, arme, False, f"en paix, par-dessus la frontière : {arme} de Duncan", f"front-{arme}-1")
a("""== Assaut de Sandbox (Duncan) sur Valombre (Luca)
rcon war assaut-de 1 2 2 0
ok-rcon Attaque lancée :: assaut engagé
# La bataille commence une fois le terrain chargé et le point de départ trouvé
1: wait 200
# Sans défenseur, deux soldats prennent l'hôtel de ville en une demi-minute et la guerre finit avant les tirs : ils attendent
rcon execute as @e[type=interregne:legionnaire] run data merge entity @s {NoAI:1b}
1: wait 40
rcon execute as @e[type=interregne:legionnaire] run data merge entity @s {NoAI:1b}
rcon execute as @e[type=interregne:legionnaire] run data get entity @s Pos""")
for t in (1, 2):
    for arme in ("arc", "sort"):
        coup(t, *VALOMBRE, 180, arme, True, f"assaut : {arme} de {N[t]}", f"assaut-{arme}-{t}")
a("== Luca contre une troupe d'assaut (les deux premières secondes près d'un joueur, elle est intouchable)")
for arme in ("arc", "sort"):
    a(f"""rcon effect give @a minecraft:instant_health 1 5
rcon execute as @e[type=interregne:legionnaire] run data merge entity @s {{NoAI:1b}}
rcon execute at @e[type=interregne:legionnaire,limit=1] run tp Luca ~ ~ ~4 180 4
2: slot {0 if arme == 'arc' else 1}
2: look 180 4
2: wait 70
rcon execute as @e[type=interregne:legionnaire] run data get entity @s Health
{GESTE[arme].replace('T:', '2:')}
2: inv
capture 2 troupe-{arme}
2: wait 10
rcon execute as @e[type=interregne:legionnaire] run data get entity @s Health
2: wait 30""")
a("""== Fin
client-quit 1
client-quit 2
serveur-stop""")
open('tools/contrevisite/arc_sort.txt', 'w', encoding='utf-8', newline='\n').write('\n'.join(L) + '\n')
