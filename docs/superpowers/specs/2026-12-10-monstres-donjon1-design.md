# Monstres du Donjon Suspendu : nouvelle apparence (design court)

## Pourquoi
Luca (10/12/2026) : les zombies et squelettes de Minecraft ne collent pas à la direction artistique du donjon 1 (racines, pierre gravée, ambre, portes à runes). Seule l'apparence doit changer, le combat reste le même.

## Objectifs
- Deux nouveaux monstres du mod `donjon`, modélisés et animés sous Blockbench, dans le style du donjon :
  - **Sentinelle de racines** (remplace le zombie) : corps de racines tressées autour d'un cœur de pierre gravée, yeux d'ambre lumineux.
  - **Archer d'écorce** (remplace le squelette) : silhouette maigre d'écorce sèche, arc de racine, yeux d'ambre.
- Même combat que le zombie et le squelette : mêmes points de vie, dégâts, vitesse, IA (le squelette tire à l'arc).
- Le datapack du donjon fait apparaître ces deux monstres partout où il faisait apparaître un zombie ou un squelette (salle 1, petite salle, salle de l'énigme, îles du sous-sol 2), et les compte/retire comme avant.

## Hors du sujet
- Pas de nouveau comportement, pas de nouvelle attaque.
- Le Rôdeur des Racines et le Gardien des Racines ne changent pas.
- Les zombies et squelettes du reste du serveur ne changent pas.

## À éviter
- Que ces monstres brûlent au soleil ou se transforment (noyé dans l'eau, vagabond dans la neige poudreuse) : ce ne serait plus eux.
- Toucher au monde de Luca autrement qu'en remplaçant les lignes `summon`/`kill`/compte du datapack (pas de régénération, ses retouches gardées).

## Approches
- **A (retenue par Luca)** : deux nouvelles créatures du mod, qui reprennent le code du zombie et du squelette, avec leur propre modèle et leurs animations.
- B (écartée) : redessiner les zombies et squelettes de Minecraft : tout le serveur changerait.
- C (écartée) : dessiner autrement les vrais zombies du donjon seulement : fragile.

## Comment (mes choix, à corriger si besoin)
- Code : `SentinelleRacines extends Zombie`, `ArcherEcorce extends Skeleton` (même IA et mêmes attributs), sans brûlure au soleil ni conversion ; identifiants `donjon:sentinelle_racines` et `donjon:archer_ecorce`.
- Modèles : comme le levier et la cloche, un script écrit le `.bbmodel` (atelier/modeles/donjon/), puis `bbmodel_vers_java.py` fait la géométrie et les animations (marcher, frapper ; tirer pour l'archer). Rendu avec yeux d'ambre lumineux.
- Butin : le même que le zombie (chair) et le squelette (os, flèches) — à revoir plus tard si Luca le veut.
- Mod donjon 4.28.0, ligne de `mod/env/mods.txt` mise à jour.
- Datapack : `suspendu_retours.py` devient un script de retouches qui remplace aussi `minecraft:zombie` → `donjon:sentinelle_racines` et `minecraft:skeleton` → `donjon:archer_ecorce` dans les fonctions du donjon (summon, kill, tests de présence).
- Essai : serveur d'essai sur une copie du monde, puis installation (jeu fermé, sauvegarde), puis Luca regarde en jeu. Aperçu des deux modèles montré à Luca avant de compiler.
