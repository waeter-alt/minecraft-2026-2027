# Passation : refonte haut de gamme du site launcher

État au 2026-12-02. Branche `feature/site-hd` (worktree `side-projects/mc-site-hd`, partie de `origin/main` 6cd074a). Rien n'est poussé et il n'y a pas de PR.

## À garder tel quel : le cadre portrait (demande de Duncan, 2026-12-02)

Duncan a demandé un cadre photo posé **sur la table** (`site/js/interactions/props/portrait.js`, médias dans `site/assets/portrait/`).

- Chaque clic joue la voix suivante. Les trois voix tournent en boucle ; ce sont ses propres enregistrements, recoupés de leurs silences.
- À chaque clic, le cadre pivote sur son chevalet et montre la photo suivante (3 photos d'un ami).
- C'est un clin d'œil voulu, hors curiosités, qui ne change pas le compteur x/21.
- **Ne pas le supprimer, ne pas styliser ni remplacer les photos, ne pas couper les voix.**
- On peut seulement améliorer la finition du cadre (matière, ombre, placement s'il gêne vraiment).
- Dans Chromium headless, le pivot paraît bloqué parce que la page tourne à environ 1 image/s. Avec `engine.advance()`, il fonctionne.

## Objectif

Demande de Duncan : reprendre le site « coffre de taverne » (`site/`), qui est trop pixelisé, et en faire une version léchée et haut de gamme.

- Le rendu doit être très proche de celui d'Hearthstone, tout en gardant le fond d'esthétique Minecraft.
- Le résultat doit être professionnel et féérique. Il doit appeler à l'aventure et donner envie au joueur d'en apprendre plus.
- Il faut beaucoup d'interactivité, et plus d'objets et de détails sur la table et dans le fond.
- Blender peut être installé si besoin.
- Le travail se fait en workflow autonome, avec des tests, jusqu'à ce que le résultat soit jugé satisfaisant. Duncan n'est prévenu qu'au rendu final.

## Ce qui est fait

Commits, du plus ancien au plus récent :

| Hash | Contenu |
| --- | --- |
| f32dda5c | `site/DESIGN.md` : cahier des charges (DA, inventaire de la scène, 30 interactions, barème sur 10) |
| ee965b30 | `art/site/` : scripts Blender (bpy) qui régénèrent tous les modèles et fonds ; les aperçus sont ignorés par git |
| 2f71d9df | `site/assets/` : 23 GLB (coffre, table, 21 objets dont le chat et l'encrier), 2 fonds de taverne webp, texture de parchemin, `manifest.json` |
| 0b7bf036 | `site/js/engine/` + `site/js/config.js` : moteur de rendu Three.js r170 en modules |
| 3ded7ea3 | Interactions (`site/js/interactions/`), UI (`site/js/ui/`), lore (`site/js/lore.js`), son (`site/js/audio.js`), `index.html`, `style.css`, `main.js` (réduit à un import), README réécrit |
| (ce commit) | ce document |

Le workflow a déroulé 4 étapes sur 5 : direction artistique, lot A (assets Blender) et lot B (moteur) en parallèle, puis lot C (intégration et interactions). La boucle critique → corrections ne s'est pas exécutée : elle a été arrêtée au démarrage de la première critique, à la demande de passation. Le critique ne modifie aucun fichier, donc rien n'est à défaire.

## Décisions prises, et pourquoi

**Direction artistique (agent « direction »)**

- **Surfaces peintes à la main puis cuites dans Blender**, à environ 128-256 px par bloc. Les arêtes sont biseautées et les silhouettes restent calées sur la grille d'un bloc : c'est ce qui garde l'ADN Minecraft sans les gros pixels 16x16 en NearestFilter.
- **Lumière** : bougie, âtre et lustre en chaud, avec deux accents froids (la lune en contre-jour, la magie violet/cyan) pour la profondeur et le côté féérique.
- **NeutralToneMapping plutôt qu'ACES**, parce qu'ACES délave les dorés.
- **Contre-jour par Fresnel injecté dans les matériaux**, réutilisé comme surbrillance au survol. On évite ainsi l'OutlinePass, plus coûteux et moins « peint ».
- **Pas de BokehPass** : le flou du fond est cuit dans les plaques de fond, ce qui coûte moins cher à l'exécution.
- **Chaîne de post-process** : bloom (seuil 0,85), puis une passe d'étalonnage (relèvement chaud, saturation, vignette, grain), puis OutputPass.
- **Typographie** : Cinzel Decorative pour le titre, Cinzel pour l'UI, Alegreya pour le corps. Pixelify Sans reste comme clin d'œil, limité au compteur et aux touches.
- **Bouton de téléchargement à âme émeraude**, en clin d'œil Minecraft. Le parchemin est enluminé, avec une lettrine et des numéros d'étapes en sceaux de cire.
- **Caméra** : 57° → 42° pour faire voir la taverne floue sous le titre. En portrait, elle passe à 52° avec un glissé horizontal pour parcourir la table.
- **Coffre refait dans Blender à l'identique.** Il garde les mêmes dimensions `CH` et la même chronologie. Ses nœuds sont nommés : `lid_L`/`lid_R` (pivots aux bords extérieurs), `seal`, `seal_spin`, `seal_runes`, `gem`, `latch_*` ×4, `gear_*` ×4, `scroll_roll`, `inner_light`, `keyhole`. Raison : c'est l'emblème du projet et il sera réutilisé dans les donjons, donc silhouette et mécanismes ne bougent pas. L'ancien coffre en code reste comme repli (`fallback-chest.js`).
- **30 interactions, dont 21 « curiosités » comptées.** Chacune révèle un fragment de lore volontairement vague, pour ne promettre aucune fonctionnalité précise. S'y ajoutent 7 secrets : bougies éteintes → runes, potions dans l'ordre rouge→bleu→violet → feu follet, clé glissée sur le coffre, « kodistan » tapé au clavier, 21/21, double six, couronne de lucioles.
- **Architecture en modules ES sous `site/js/`**, toujours sans build ni npm (importmap jsDelivr). Raison : il fallait faire avancer le moteur (lot B) et l'interactivité (lot C) en parallèle sans conflits de fichiers.
- **Deux niveaux de qualité (haute et basse)**, avec déclassement automatique si les fps chutent. Budget de poids : 12 Mo visés, 25 Mo au maximum.

**Lot A (assets Blender)**

- Chaque GLB a une racine `<id>_root` (Empty) pour ne pas entrer en conflit avec les noms de nœuds exigés. La géométrie est en enfant `<nom>_geo`, et les pivots sont des Empties sans rotation, à l'échelle 1.
- Les majuscules des noms de nœuds (`lid_L`…) sont gardées telles que le manifest les donne. C'est sans risque dans Three.js.
- Export : Y-up, modificateurs appliqués, textures WebP, ni Draco ni animation. Toute l'animation est faite en code, pour garder la chronologie `?t=`.
- Les fonds sont rendus en Cycles, avec un flou de profondeur fait en post-traitement plutôt qu'avec le DOF physique d'EEVEE.
- Le blason du bouclier est un atlas 2×2. On change de blason en décalant `texture.offset`.
- Ajout hors cahier des charges : un encrier décoratif (`inkwell`, non interactif).
- `check_assets.py` (Python pur) vérifie les nœuds, les triangles, le poids, l'emprise, l'absence de Draco et d'animation, et la taille totale.

**Lot B (moteur)**

- Les assets passent par `manifest.json`, avec des placeholders propres si un fichier manque, sans aucune erreur console.
- `engine.advance(s)` fait avancer la simulation sans rendre, ce qui rend les tests déterministes. SwiftShader en headless tourne à environ 1-2 fps.
- Les maillages anonymes sont fusionnés par matériau (`batchStatic`), et l'ombre ponctuelle de la bougie n'est recalculée qu'une image sur trois. Raison : les draw calls (614 → environ 300 avec les ombres).
- Le feu de l'âtre est un quad shader avec une seule lueur.
- L'API moteur est documentée en tête de `site/js/engine/index.js`.

**Lot C (intégration)**

- `view.vTop` est ajouté par plaque de fond dans le manifest (0,56 pour `bg_far`, 0,8 pour `bg_mid`). Raison : à 42° en 16:9, seule une bande d'environ 9:1 du fond est visible, et l'âtre et la fenêtre étaient cachés derrière la table. La mise à jour du manifest par les scripts d'art fusionne les clés, donc ce réglage survit à une régénération.
- `engine.setLowPower(bool)` rend une image sur quatre pendant qu'une fenêtre de lecture est ouverte.
- La liste au clavier (22 entrées), le piège de focus dans les fenêtres et le lien d'évitement en premier dans l'ordre de tabulation servent l'accessibilité.

**Session principale (orchestration)**

- Le travail se fait dans une worktree séparée partie de `origin/main`, parce que le checkout principal est sur `feature/mode-construction`, avec beaucoup de changements non commités sans rapport.
- Blender 5.3 est installé via winget (`C:/Program Files/Blender Foundation/Blender 5.3/blender.exe`). Il ne sert qu'à régénérer les assets : le site tourne sans lui.
- Les outils de capture (Playwright plus Chromium headless) sont **hors du repo**, dans le scratchpad de la session. On ne les a pas ajoutés au repo, pour ne pas introduire une dépendance npm non déclarée dans `env.gradle`.

## Ce qui reste, dans l'ordre

1. **Boucle critique → corrections, à relancer.** C'est la prochaine action exacte.
   - Un agent critique, sans aucune écriture, fait des captures à `?t=0`, `0.6`, `1.2`, `2.0`, `2.6`, `?open`, sur desktop 1600×900 et mobile 390×844.
   - Il survole et clique au moins 12 objets, puis enchaîne ouverture → Échap → réouverture.
   - Il note sur le barème §6 de `DESIGN.md`. Si la note est sous 8,5 ou s'il reste un défaut bloquant ou majeur, un agent correcteur s'en charge. On répète jusqu'à 5 tours.
   - Le script du workflow est réutilisable : `site-hd-polish-wf_de67092e-a51.js`, dans les scripts de workflow de la session. Il ne peut pas être repris en cache depuis une autre session : il faut relancer seulement les phases Polish et Finalize, avec le rapport du lot C (résumé plus bas) comme contexte.
2. **Réduire les draw calls** : environ 165 en qualité haute, pour une cible de 120. Il faut texturer le coffre avec un atlas d'environ 3 matériaux (bois, métal, émissif) au lieu de 56 appels, et limiter chaque GLB à 1 ou 2 matériaux.
3. **Tester en vrai sur un GPU réel.** Toutes les vérifications ont été faites en Chromium headless avec SwiftShader, donc aucune mesure de fps ni aucun ressenti d'animation n'est fiable. Il faut ouvrir `python -m http.server 8080 --directory site` (ou la config `site-launcher` de `.claude/launch.json`) et jouer avec la page.
4. **Corriger les défauts connus** (liste plus bas).
5. **Finalisation** :
   - remplir `DOWNLOAD_URL` dans `site/js/config.js` ;
   - choisir l'hébergement ;
   - pousser la branche et ouvrir une PR vers `main`. Le merge est décidé par Duncan.

## Tests et vérifications

**Vu, et comment** : Playwright avec Chromium headless (SwiftShader). Chaque agent a regardé ses PNG.

- Lot B : 10 captures (accueil, `?t=1.2`, `?t=2.6`, `?open`, `?q=low`, desktop et mobile), zéro erreur et zéro warning console hors stalls SwiftShader. Également vérifiés :
  - le pick sur le coffre et sur la chope ;
  - Échap pendant l'ouverture, puis réouverture ;
  - le mode reduced-motion ;
  - le repli sans WebGL.
- Lot C : 28 interactions sur 30 testées par de vrais clics de pointeur, avec captures avant et après. Également vérifiés :
  - la liste au clavier et le piège de focus ;
  - le mobile 390 px sans débordement horizontal (accueil, livre, parchemin ouvert) ;
  - le reduced-motion ;
  - `?q=low` ;
  - les replis sans WebGL et sans JS.
- Lot A : un aperçu Blender par asset, regardé, avec les défauts visibles corrigés (coins du livre, étagère des potions, chevron inversé, mousse de la chope, plume, pièces de la bourse).
- Session principale : une capture desktop de l'accueil après le lot C a été regardée. Elle est cohérente avec la cible : rendu peint, chaud, table chargée, fond de taverne visible, titre doré.
- Poids de `site/` : 5,8 Mo.

**Pas vu ou pas testé**

- La note du barème : aucune critique indépendante n'a eu lieu. Le lot C s'est auto-évalué à 9,2/10, ce qui n'a pas de valeur de validation.
- L'interaction 27, la parallaxe souris : elle est active mais sans assertion dédiée. Le gyroscope n'est pas testé.
- L'interaction 30, le final 21/21 : le code est là mais aucun test ne découvre les 21 curiosités.
- Les performances réelles : fps et déclassement automatique sur une vraie machine et sur un vrai mobile.
- Les navigateurs Firefox et Safari.
- Le son (WebAudio) n'a pas été écouté.

**Où sont les captures et les scripts de test** : hors du repo, dans le scratchpad de la session d'origine (`…/scratchpad/shot/`). Il contient `shot.mjs`, `runs/lot-b/`, `runs/lot-c/` et `lotc/` (`inter.mjs`, `views.mjs`, `lib.mjs`, `helpers.js`). Ce dossier est temporaire et peut disparaître. Si ces outils doivent servir à d'autres, les déplacer dans le repo et déclarer Playwright dans `env.gradle`.

## Problèmes connus

- Environ 165 draw calls en qualité haute (voir « Ce qui reste », point 2).
- En portrait, le fond de taverne est à peine visible. L'âtre et la fenêtre restent accessibles par la liste au clavier.
- (Réglé, fix2-1) Les bulles ne montent plus au-dessus du titre ni du HUD, et la bulle du blason remplace la précédente au lieu de s'empiler.
- Le feu peint dans le fond est un peu rose-blanc ; les flammes animées en code le recouvrent.
- La répétition des planches de la table se voit aux jointures des blocs.
- (Réglé, fix2-1) Le chat est refait (`build_cat` + peinture `fur` dans `common.py`) : blocs très biseautés, larges bandes tigrées fondues, oreilles en coin.
- Le cuir de la bourse a de grosses craquelures.
- Les gemmes paraissent parfois rose pâle.
- Les pions sont petits et simples.
- La bordure intérieure du blason est plus large en bas.
- `DOWNLOAD_URL` est vide : le bouton affiche « demande le zip aux organisateurs ».
- Le sceau de la lettre est un demi-cercle volontaire (sceau brisé), qui peut être pris pour un bug.

- Chromium headless (SwiftShader) laisse parfois les transitions CSS en attente plusieurs secondes après une réouverture du coffre ou l'ouverture d'une fenêtre : l'état (`body.is-open`) est pourtant juste. Attendre ~7 s avant la capture, ou vérifier sur un vrai GPU.
- Le titre réserve 240 px de chaque côté pour le HUD (`--hud-reserve`) à partir de 1100 px ; entre 601 et 1099 px il passe sous le HUD. Sa taille saute donc un peu à 1100 px (≈ 61 → 46 px).

## Fichiers encore ouverts

Aucun. La worktree est propre après ce commit. Seuls `art/site/previews/` (environ 40 Mo d'aperçus régénérables) restent sur le disque, ignorés par git via `art/site/.gitignore`. Aucun serveur ni workflow ne tourne : le workflow a été arrêté.
