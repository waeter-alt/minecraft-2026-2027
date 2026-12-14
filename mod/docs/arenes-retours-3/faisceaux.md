# Faisceaux des socles coupés au premier plafond (critère 8)

## La règle

Le faisceau d'un socle (12 blocs, 64 pour un socle doré) s'arrête sous le premier bloc au-dessus de lui qui a une collision (`arena/block/PedestalBeam`). Les barrières, les blocs de lumière, l'eau et la lave ne l'arrêtent pas. Un socle enterré n'a donc plus de faisceau visible à l'étage du dessus.

`client/arena/PedestalRenderer` relit la hauteur toutes les 20 ticks par socle : un bloc posé ou cassé au-dessus se voit en moins d'une seconde. Le faisceau part toujours à 1,35 bloc au-dessus du socle (au-dessus de l'objet flottant) ; un bloc juste au-dessus du socle le supprime.

## Ce que ça change dans les arènes

Lu dans les structures :

| Arène | Socles sous un bloc bas | Effet |
|---|---|---|
| Feu | (3,75,19), (-1,75,-21), (2,68,-3) | le faisceau reste dans le sous-sol (roche à 3, 4 et 11 blocs) |
| Abysses | presque tous (2 à 7 blocs : verre, prismarine…) | faisceaux courts ; sous la vitre à 2 blocs, il ne reste qu'un bout de 65 cm |
| Piège, Ténèbres, Croissant, Portes | quelques socles (3 à 21 blocs) | coupés là où ils traversaient |

Le faisceau du socle doré (arènes fermées) est coupé de la même façon : sous un plafond bas, il ne se repère plus de loin.

## Preuves

- GameTests `ArenaBeamTests` : ciel ouvert, bloc à +5, barrière, bloc de lumière, eau et lave traversés, vitre, bloc collé.
- RouteShot (`mod/tools/captures-arenes/retours3-faisceaux-feu.txt`) : au Feu avec Solas, en surface au-dessus des socles enterrés et dans le sous-sol.

Le dessin lui-même (longueur, coupe) n'a pas de test automatique : les captures le montrent.
