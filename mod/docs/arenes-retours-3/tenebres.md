# Le noir de la Panne (critère 11)

**Personne n'a joué.** Prouvé avec un vrai combattant (PlayDriver), avec Solas et sans.

## Pourquoi

Solas ignore l'effet Obscurité et le brouillard de Minecraft : pendant la Panne, on y voyait presque comme d'habitude.

## Ce qui est codé

- `client/arena/gimmick/TenebresDarkness` : après le rendu du monde (donc après la dernière passe du shader), la profondeur de l'image est copiée, et un shader à nous (`shaders/core/arena_darkness.*`) noircit à 97 % ce qui est loin des yeux. Net jusqu'à 2 blocs, noir à partir de 3,5.
- Porteur de la Flamme, joueur à moins de 6 blocs de lui, ou bonus de vue de la Flamme : net jusqu'à 11 blocs, noir à partir de 16, teinte chaude. L'ouverture et la fermeture prennent 10 ticks.
- La Flamme elle-même se voit de loin, dans une bulle de 4 blocs : autour de son porteur, **ou là où elle attend** (sanctuaire, sol où elle est tombée).
- Les ondes de bruit sont dessinées après le noir.
- Le brouillard et le voile léger de la Panne sont retirés. Le clignotement de préavis reste (voile à 0,82).
- L'interface, le contour lumineux du porteur et les repères d'objectif restent visibles.

La profondeur se lit bien sous Iris avec Solas : le repli par coquilles noires prévu par la conception n'a pas été codé.

Les distances (2 / 3,5 / 11 / 16 blocs, bulle de 4, 97 %) sont des constantes en tête de `TenebresDarkness`, pas des réglages du serveur.

## Luminance mesurée

Arène des Ténèbres, fenêtre 960×600, luminance de 0 à 255. « Décor lointain » : la bande x 100-320, y 0-200 du tiers haut, sans interface. « Tiers haut entier » : avec le bandeau et les jauges, d'où une médiane qui ne descend pas à 0 quand le bandeau couvre du noir.

| Capture | Décor lointain, moyenne | Tiers haut entier, moyenne |
|---|---|---|
| avant la Panne, Solas | 26,2 | 21,4 |
| Panne, loin de la Flamme, Solas (cour) | 0,4 | 16,1 |
| Panne, loin de la Flamme, sans shader (cour) | 0,2 | 14,6 |
| Panne, ruines, Solas | 0,1 | 8,4 |
| Panne, Flamme posée à 8 blocs, Solas | 0,1 | 8,5 |
| Panne, Flamme posée à 8 blocs, sans shader | 0,0 | 8,3 |
| Panne, porteur de la Flamme, Solas (cour) | 21,2 | 29,8 |
| Panne, porteur de la Flamme, sans shader (cour) | 15,3 | 29,0 |

Dans la cour, le tiers haut entier reste vers 15 parce qu'un mur à moins de 3 blocs occupe la moitié droite : il est censé se voir.

## Revoir

- Captures d'arène, spectateur : `tools/captures-arenes/retours3-tenebres-tenebres.txt` (commandes en tête). Pas lancées par cette tâche.
- UiShot `arene-noir` (données factices dans le monde ouvert : noir, Flamme au loin, porteur, onde). Pas lancée par cette tâche.
- Vrai combattant : `SOLAS=1 ORDRES=<fichier> bash ../atelier/scripts/pilote-arene.sh`, avec

```
wait 100
say /execute in minecraft:overworld run tp @s 0.5 200 0.5
say /gamemode creative
say /essai arene tenebres
waitchat 9000 à l'abri
wait 100
say /arene dev evenement panne actif
wait 40
say /tp @s 18 88.7 18 135 5
wait 140
shot noir-solas
press toggleShaders
wait 200
shot noir-sans
press toggleShaders
wait 200
say /arene dev gimmick onde
wait 14
shot onde
say /tp @s 0.5 90 0.5
wait 40
say /tp @s 6 90 6 135 5
wait 100
shot porteur
quit
```

Le passage en `0.5 90 0.5`, au sanctuaire, fait prendre la Flamme.

## Pas prouvé

- Le mode « Fabuleux » des graphismes et une fenêtre redimensionnée en pleine Panne.
- Le coût en images par seconde (une copie de la profondeur et un quad par image, pendant la Panne seulement).
- La lisibilité à l'écran pour un joueur : à juger par Duncan.
