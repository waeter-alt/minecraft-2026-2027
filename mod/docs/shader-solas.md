# Shader Solas : réglages Kodistan

Shader retenu par Duncan le 2026-12-08 : **Solas V3.9** (Modrinth, `launcher/pack/shaderpacks/solas-shader.pw.toml`).
On ne modifie pas son code : on livre un fichier de réglages, `launcher/pack/shaderpacks/Solas Shader V3.9.zip.txt`,
que le pack installe chez les joueurs et que `syncEnv` recopie dans le client de test. Une mise à jour de Solas reste
donc un simple changement d'URL et de hash.

## Ce qui est livré

| Fichier | Rôle |
|---|---|
| `launcher/pack/shaderpacks/Solas Shader V3.9.zip.txt` | réglages Kodistan (ci-dessous) |
| `launcher/pack/config/iris.properties` | Solas activé au premier lancement ; marqué `preserve` dans l'index : si un joueur coupe le shader, une mise à jour du pack ne le rallume pas |
| `complementary-unbound.pw.toml` | retiré : Solas le remplace |

Réglages Kodistan, par rapport aux réglages d'usine de Solas :

```
GENERATED_NORMALS=false     relief généré sur les textures
GENERATED_SPECULAR=false    brillance générée sur les textures
shadowMapResolution=1024    au lieu de 2048
shadowDistance=128.0        au lieu de 192
VOXEL_VOLUME_SIZE=128       volume de la lumière colorée (lanternes), au lieu de 192
```

Tout le reste est gardé : nuages volumétriques, rayons de soleil, brume colorée des lanternes, aurores, bloom,
reflets, ombres d'écran, couleurs et tonemap d'origine.

## Mesures (2026-12-10)

Banc `ShaderBench` (voir plus bas), monde `Cite_test_80`, 1920x1080, distance de rendu 12, 4 vues : place à midi,
axe sud le matin, vue haute au coucher du soleil, place de nuit. Temps GPU médian par image, moyenne des 4 vues,
RTX 4070 Ti Super. Chaque réglage est encadré par une mesure des réglages d'usine pour retirer la dérive
(la référence est restée entre 3,74 et 4,06 ms sur toute la série).

| Réglage | ms GPU | vs usine | Ce qu'on perd à l'œil |
|---|---|---|---|
| Usine (= profil HIGH de Solas) | 3,95 | — | — |
| ULTRA | 5,45 | +38 % | — |
| **Kodistan** | **2,87 à 3,00** | **−24 à −28 %** | rien de visible, même en gros plan et de nuit |
| MEDIUM | 2,24 | −42 % | nuages volumétriques (remplacés par des nuages plats), brume colorée de nuit |
| LOW | 1,94 | −50 % | en plus : rayons de soleil, bloom, réfraction de l'eau |
| Sans shader | 0,54 | −86 % | tout |

Pris un par un, les effets coûtent peu (nuages volumétriques −11 %, relief généré −6 %, ombres 1024 −3 %,
voxels 128 −3 %, rayons −4 %, SSAO et ombres d'écran ~0). C'est la combinaison relief généré + taille des ombres
et du volume de lumière qui fait le gain (−24 à −28 % ensemble selon la série, contre ~−12 % additionnés).

## Estimation par carte graphique (1080p, GPU seul)

Ordre de grandeur obtenu en multipliant nos mesures par l'écart de puissance de chaque carte avec la 4070 Ti Super
(scores 3DMark Time Spy). À prendre comme une tendance, pas comme une promesse : le processeur, la mémoire et
Distant Horizons s'y ajoutent.

| Carte | Usine | Kodistan | MEDIUM | LOW |
|---|---|---|---|---|
| RTX 3060 / RX 6600 | ~90 i/s | ~130 | ~165 | ~190 |
| GTX 1660 Super | ~65 | ~85 | ~110 | ~130 |
| GTX 1060 6 Go | ~45 | ~60 | ~80 | ~90 |
| GTX 1050 Ti / Radeon 680M | ~25 | ~35 | ~45 | ~50 |
| Intel Iris Xe (portable) | ~18 | ~25 | ~32 | ~37 |

Sur une puce Intel sous Windows et sur Mac, Solas coupe tout seul la lumière colorée par voxels (pilotes
incompatibles) : le rendu de nuit y est plus simple, et un peu moins coûteux.

**Pour un joueur qui rame quand même** : Options → Vidéo → Packs de shaders → Paramètres du shader → Profil
**MEDIUM**, puis **LOW**. Ces deux profils sont exactement ceux du tableau.

## Profil automatique selon la carte graphique

Au premier écran titre, le mod (`client/shader/ShaderAuto.java`, règles dans `ShaderTier.java`) lit le nom de la
carte et choisit un profil, en visant ~60 i/s en 1080p d'après le tableau ci-dessus :

| Profil | Fichier | Cartes |
|---|---|---|
| Haut | réglages Kodistan (ceux du pack) | RTX (sauf 2050), GTX 1660 et 1070/1080, RX 5600 et plus, RX 9000, Arc A5xx/A7xx/B5xx, Apple Pro/Max/Ultra |
| Moyen | profil MEDIUM de Solas | GTX 1650 / 1060 / 970, RTX 2050, RX 470-590 / 5500 / 6400-6500, Radeon 780M et plus, Arc A380, Apple M de base, carte inconnue |
| Bas | profil LOW de Solas | GTX 1050 / 960, MX, GT, RX 550, Radeon 680M et intégrées, Intel Iris Xe, Arc intégrée |
| Aucun | shader coupé une fois | Intel HD / UHD Graphics, rendu logiciel (llvmpipe, pilote de base Microsoft) |

Un message sur l'écran titre dit le profil choisi et où le changer. Garde-fous :
- le fichier de réglages n'est remplacé que s'il est encore celui du pack ou celui que le mod a écrit la fois
  d'avant ; dès qu'un joueur change une option dans le menu de Solas, on n'y touche plus ;
- le shader n'est coupé qu'une fois : un joueur qui le rallume le garde ;
- le choix est noté dans `config/interregne-shader.properties` (le supprimer refait le choix) ;
- rien ne se passe si le shader actif n'est pas Solas, ni dans le client de test, sauf carte simulée :
  `INTERREGNE_SHADER_GPU="Intel(R) Iris(R) Xe Graphics" ./gradlew runClient`.

Vérifié en jeu le 2026-12-10 avec des cartes simulées : Iris Xe → Bas et message ; relancement → rien ne change, pas
de message ; option changée par le joueur → laissée telle quelle ; Intel UHD 620 → shader coupé. Les cartes
réelles ne sont reconnues que par leur nom : une carte mal classée se corrige dans `ShaderTier` et son test.

## Pas encore couvert

- **Distant Horizons** : coût mesuré sous Solas le 2026-12-21 (environ ÷2 en images par seconde sur la 4070 Ti Super,
  toujours > 115 i/s), config livrée par le pack ; voir `distant-horizons.md`.
- Aucune mesure sur une vraie petite machine : l'estimation ci-dessus est extrapolée d'une seule carte.
- Le classement des cartes n'a été essayé qu'avec des noms simulés, jamais sur une vraie petite machine.

## Refaire les mesures : `ShaderBench`

Outil de dev (`client/dev/ShaderBench.java`) : ouvre un monde, applique chaque fichier de réglages en rechargeant
Iris à chaud, attend que le rendu se stabilise à chaque vue, chronomètre le GPU par requêtes OpenGL (indépendant du
plafond d'images du mode arrière-plan, levé à 240 i/s le temps de chaque mesure) et photographie chaque vue.
Les entrées versionnées sont dans `mod/tools/shaderbench/` (vues, réglages comparés, requête).

Depuis `mod/`, client fermé :

```
mkdir -p run/client/shaderbench && cp tools/shaderbench/request.properties run/client/shaderbench/
./gradlew runClient
```

Le client se ferme seul à la fin (~10 min pour 13 réglages). Résultats : `run/client/shaderbench/out/results.csv`
et une capture `<réglage>__<vue>.png` par mesure ; `run/client/shaderbench/done.txt` liste les erreurs. Les réglages
du shader sont remis comme avant à la fin. Pour comparer un réglage, ajouter un `.txt` dans
`tools/shaderbench/configs/` (une ligne `OPTION=valeur` par option changée, `off.txt` = sans shader).
