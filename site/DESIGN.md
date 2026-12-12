# Site du launcher — version « high end » : cahier des charges

Document de référence pour les trois lots (A assets Blender, B moteur de rendu, C intégration) et pour les critiques. En cas de doute, ce fichier tranche ; s'il se trompe, on le corrige ici avant de coder autre chose.

État de départ (captures du 2026-12-02) : table vue de haut à 57°, textures 16×16 en `NearestFilter`, police Pixelify Sans partout, 6 objets (coffre, bougie, chope, pièces, 2 dés, carte), fond noir uni, boutons gris/verts « bouton Minecraft ». Lisible et sympathique, mais plat, sombre, sans profondeur ni matière : rien ne donne envie de toucher.

Cible en une phrase : **une table de taverne peinte à la main, chaude et magique, qu'on a envie de fouiller objet par objet, avec en son centre le coffre emblème qui s'ouvre comme un trésor.**

---

## 1. Direction artistique

### 1.1 Principes

1. **Peint, pas pixelisé.** Plus aucune texture 16×16 en `NearestFilter` visible au cadrage normal. Toutes les surfaces sont peintes en haute résolution (≈ 128 à 256 px par bloc) : dégradés, usure, arêtes éclaircies, creux assombris, lumière « du dessus » intégrée à la peinture.
2. **L'ADN Minecraft reste lisible dans les formes, pas dans les pixels.** Silhouettes en blocs, proportions cubiques, planches calées sur la grille d'un bloc (4 planches par bloc), pierre taillée en blocs, lingots/pépites d'or, émeraudes. Toutes les arêtes sont **biseautées** (chanfrein 0,03 à 0,08 bloc) pour accrocher la lumière : c'est ce qui donne le côté « trapu et précieux ».
3. **Hearthstone est une référence de style, rien de plus.** On en reprend l'esprit : formes chunky, matières lisibles, or qui brille, lumière de bougie, contre-jour, bloom doux, petites réactions à chaque clic. On ne copie aucun asset, logo, carte, police, ni l'UI de Blizzard. Pas de « plateau de jeu » imité, pas de cadre de carte, pas de gemmes de mana.
4. **Contraste chaud / froid.** Tout est chaud (bois, or, bougie, âtre) sauf deux accents froids : la lune par la fenêtre (contre-jour bleuté) et la magie (violet arcanique du sceau, cyan des champignons et lucioles). Ces accents guident l'œil vers ce qui est cliquable.
5. **Centre dégagé, bords foisonnants.** Le coffre trône au centre avec de l'air autour. Les objets s'accumulent vers les bords et l'arrière, comme sur une vraie table de joueurs. Le bas-centre reste vide (zone du bouton d'appel).

### 1.2 Palette (hex)

| Rôle | Ombre profonde | Ombre | Base | Lumière | Éclat |
| --- | --- | --- | --- | --- | --- |
| Nuit / vide | `#0d0704` | `#140a06` | `#1e0f08` | — | — |
| Bois de table (noyer) | `#2a160b` | `#3e2213` | `#6b3f22` | `#8a5530` | `#b9773f` |
| Bois du coffre (chêne doré) | `#4a2812` | `#7a4520` | `#c07a3a` | `#d9964f` | `#f0b96e` |
| Or | `#6e430b` | `#b97a17` | `#f2b636` | `#ffd86b` | `#fff3c4` |
| Fer / acier | `#2b2e34` | `#4a4f58` | `#8d96a3` | `#c9d1da` | `#eef3f8` |
| Velours (intérieur du coffre) | `#2e0810` | `#4d0f18` | `#8e1f2a` | `#b8343e` | — |
| Cire à cacheter | `#4e120d` | `#7a1c15` | `#a3271f` | `#c9473c` | — |
| Parchemin | `#8a5a2b` (bords brûlés) | `#c9a46a` | `#e3c58d` | `#f1dfb4` | `#fbf1d6` |
| Encre | `#1f1208` | `#3b2412` | `#5a3a1c` | — | — |
| Encre rouge (enluminure) | — | `#6c1a14` | `#8e2a1d` | `#b8452f` | — |
| Magie arcanique (sceau, gemme) | `#3b1670` | `#7c3aed` | `#b46cf2` | `#d9b3ff` | `#f3e6ff` |
| Magie féerique (champignons, lucioles) | `#0e4f4a` | `#1f9e90` | `#4fe3d0` | `#a8fff2` | — |
| Émeraude (bouton de téléchargement) | `#0b3a1c` | `#17562c` | `#2f8f4e` | `#5fcf7c` | `#c9ffd8` |
| Lumière bougie | — | — | `#ffb35c` | `#ffd59a` | — |
| Lumière âtre | — | — | `#ff7a2e` | `#ffa257` | — |
| Lune | — | — | `#7f9fff` | `#b9ccff` | — |

Règle : un objet peint utilise au plus 3 rampes de la palette (bois + métal + un accent). Les accents saturés (violet, cyan, émeraude, rouge cire) sont réservés aux points d'intérêt.

### 1.3 Matériaux

Tous les objets 3D utilisent `MeshStandardMaterial` avec une **couleur de base peinte et cuite** (la peinture contient déjà l'occlusion des creux, l'usure des arêtes et un léger dégradé vertical). L'éclairage temps réel vient par-dessus pour le relief et le mouvement des flammes.

| Matériau | Rugosité | Métal | Émissif | Notes |
| --- | --- | --- | --- | --- |
| Bois (table, coffre, chope, étagères) | 0,75 | 0 | — | Veinure peinte, planches calées sur la grille, nœuds, arêtes plus claires |
| Or (coins, engrenages, sceau, pièces) | 0,32 | 0,85 | `#3a2400` ×0,3 | Réfléchit l'environnement ; liseré clair peint sur chaque arête |
| Fer (cerclages, loquets, dague) | 0,45 | 0,7 | — | Rivets peints en relief, rayures fines |
| Velours | 0,95 | 0 | — | Plis peints, plus sombre dans les coins |
| Parchemin / papier | 0,9 | 0 | — | Fibres, taches, bords brûlés |
| Cire | 0,45 | 0 | — | Petit reflet spéculaire |
| Verre (potions, sablier, lanterne) | 0,1 | 0 | — | `transparent`, opacité 0,3 à 0,4 + reflet de Fresnel ; jamais de `transmission` (trop cher) |
| Liquides, gemmes, champignons, runes | 0,2 | 0 | couleur propre ×1,2 à ×3 | L'émissif > 1 nourrit le bloom (voir 1.5) |
| Flammes | — | — | — | Sprites/shader additifs, pas de mesh éclairé |

**Liseré de contre-jour (« rim »)** : injecté par `onBeforeCompile` dans tous les matériaux des objets (terme de Fresnel `pow(1 - N·V, 3)` ajouté à l'émissif). Repos : rim chaud très léger (0,12, `#ffb35c`). Survol : rim doré franc qui pulse (0,9, `#ffd86b`). C'est la surbrillance « à la Hearthstone », sans passe de contour coûteuse.

**Environnement** : `RoomEnvironment` passé dans `PMREMGenerator`, `envMapIntensity` 0,5 sur les métaux et 0,15 sur le reste. Pas de fichier HDR.

### 1.4 Éclairage

Cadre général : intérieur de taverne la nuit. Lumière principale chaude venue d'un lustre au-dessus et devant, contre-jour froid de la lune venu de la fenêtre au fond à droite, lueur orange de l'âtre au fond à gauche.

| Lumière | Type | Couleur | Intensité (point de départ) | Position | Ombres |
| --- | --- | --- | --- | --- | --- |
| Key « lustre » | Directionnelle | `#ffd6a0` | 2,2 | (-4, 16, 9) | Oui, 2048 (1024 en qualité basse), PCFSoft, caméra d'ombre serrée sur la table |
| Fill | Hémisphérique | ciel `#6b4a8a`, sol `#2a1608` | 0,55 | — | — |
| Rim lune | Directionnelle | `#7f9fff` | 1,3 | (12, 9, -16) | Non |
| Âtre | Point | `#ff7a2e` | 90, scintille | (-12, 4, -14) | Non |
| Bougies (×3) | Point | `#ffb35c` | 22 chacune, scintillent | flammes du bougeoir | Une seule ombre (la bougie centrale), qualité haute seulement |
| Lanterne | Point | `#ffc46b` | 14 | flamme de la lanterne | Non |
| Intérieur du coffre | Point | `#ffc46b` → `#d9b3ff` | 0 → 28 (chronologie) | (0, 1.4, 0) dans le coffre | Non |
| Champignons | Point | `#4fe3d0` | 4 | au-dessus du pot | Non |

**Ombres de contact** : sous chaque objet, une tache d'ombre douce (décalque à dégradé radial, mode multiply, opacité 0,55) générée en code d'après l'empreinte de l'objet. C'est indispensable pour « poser » les objets ; l'ombre portée du key ne suffit pas.

**Tone mapping** : `THREE.NeutralToneMapping` (préserve la saturation des couleurs peintes), exposition 1,0. Ne pas revenir à ACES : il délave les dorés et les rouges.

### 1.5 Post-process

Chaîne `EffectComposer` (addons Three.js r170) :

1. `RenderPass` dans une cible `HalfFloatType` avec MSAA (`samples: 4` en haute qualité, 0 en basse).
2. `UnrealBloomPass` : force 0,55, rayon 0,6, seuil 0,85 (seuls les émissifs > 1, les flammes et les reflets d'or très vifs fleurissent). Demi-résolution en qualité basse, force 0,4.
3. Passe d'étalonnage maison (un seul `ShaderPass`) : relèvement chaud des ombres (`#2a1408`, 6 %), saturation ×1,12, contraste ×1,05, vignette (0,35, douce, ovale), grain animé très léger (0,02, coupé en qualité basse et en `prefers-reduced-motion`).
4. `OutputPass` (tone mapping + sRGB).

Pas de `BokehPass` : le flou du décor de fond est cuit dans les images (voir 2.2). Pas de `OutlinePass`.

### 1.6 Typographie

Google Fonts, une seule feuille :
`https://fonts.googleapis.com/css2?family=Cinzel+Decorative:wght@700;900&family=Cinzel:wght@500;600;700&family=Alegreya:ital,wght@0,400;0,500;0,700;1,400&family=Pixelify+Sans:wght@500;600&display=swap`

| Usage | Police | Détail |
| --- | --- | --- |
| Titre « Interrègne » | Cinzel Decorative 900 | Texte en dégradé or (`#fff1b8` → `#f2c14e` → `#b8861f`) par `background-clip: text`, contour sombre (`-webkit-text-stroke` 1px `#3a1f08` ou ombres empilées), halo chaud flou, reflet lumineux qui balaie le mot toutes les 7 s |
| Surtitres, titres de sections, boutons, info-bulles (nom d'objet) | Cinzel 600–700 | Capitales espacées (0,18 à 0,3 em) pour les surtitres |
| Corps de texte (parchemin, livre, lettre, fragments de lore) | Alegreya 400/500, italique pour les citations | 16–18 px, interligne 1,5 |
| Clin d'œil Minecraft (accent seulement) | Pixelify Sans 600 | Chiffres du compteur de curiosités, touches clavier (`Échap`), petit tampon « 1.21.1 ». Jamais pour un paragraphe |

### 1.7 Interface

- **Boutons ornés** (`.btn-orne`) : âme en cuir/bois laqué sombre (`#3b1d0e` → `#24110a`), cadre or biseauté (dégradé `#fff1b8` / `#f2c14e` / `#b8861f` / `#6b4410` en plusieurs `box-shadow` ou `border-image` SVG inline), deux petites gemmes losanges aux extrémités (pseudo-éléments), texte Cinzel 700 crème avec ombre portée. Survol : le cadre s'éclaire, halo doré, un reflet traverse le bouton. Appui : enfoncement de 2 px. Focus clavier : anneau doré visible.
- **Bouton « Ouvrir le coffre »** : variante or, la plus grosse de l'écran d'accueil, avec une petite clé dessinée en SVG (pas de pixel art agrandi).
- **Bouton de téléchargement** (`.btn-orne--emeraude`) : âme vert émeraude facettée (clin d'œil à l'émeraude de Minecraft) dans le cadre or, icône de flèche/coffre en SVG, sous-ligne « Zip pour Windows ».
- **Parchemin enluminé** : texture de parchemin peinte (`assets/ui/parchment.webp`), bords brûlés et irréguliers (masque CSS), rouleaux en bois foncé à embouts dorés, lettrine enluminée (première lettre du paragraphe d'accroche en Cinzel Decorative, or sur fond rouge encre, petit filigrane), coins en filigrane doré (SVG inline), un sceau de cire en haut. Les numéros d'étapes sont des **sceaux de cire rouges** ronds avec chiffres romains en Cinzel.
- **Info-bulle d'objet** : petite étiquette parchemin qui suit le curseur (décalée de 18 px), nom en Cinzel 700, une ligne d'action en Alegreya italique (« Clic : lancer les dés »). Apparition en 120 ms, jamais plus d'une à la fois.
- **Compteur de curiosités** : médaillon en haut à droite (« Curiosités 3/21 », chiffres en Pixelify Sans), qui tinte et grossit à chaque nouvelle découverte. Un toast parchemin apparaît en bas à gauche avec le fragment de lore débloqué (5 s, ou jusqu'au clic).
- **Fenêtres de lecture** (livre, lettre, carte, affiche) : même composant parchemin que la page de téléchargement, plein écran sur mobile, fermeture par Échap, clic hors cadre, ou bouton orné « Refermer ».
- **Bouton son** : icône SVG de cloche/luth en haut à droite, à côté du compteur. Coupé par défaut, l'état est mémorisé (`localStorage` dans un `try/catch`).

### 1.8 Ambiance sonore (optionnelle, coupée par défaut)

WebAudio procédural, aucun fichier audio. Volume maître bas (−18 dB), tout passe par un `GainNode` unique coupé tant que le joueur n'a pas activé le son.

| Son | Recette |
| --- | --- |
| Ambiance âtre | bruit rose filtré passe-bas (600 Hz) + crépitements aléatoires (bruit blanc très court, passe-haut 2 kHz, 0,5 à 3 par seconde) |
| Pièce qui tinte | 3 sinusoïdes inharmoniques (2,1 / 3,4 / 5,6 kHz) à décroissance rapide (0,25 s) |
| Dés qui roulent | rafales de bruit filtré passe-bande (900 Hz) à chaque rebond |
| Mécanisme du coffre | clics secs (bruit 10 ms) au rythme des engrenages, puis « chtonk » grave (sinus 90 Hz glissant) quand le sceau s'envole |
| Magie (sceau, potion violette, curiosité découverte) | carillon : 4 sinusoïdes en arpège majeur, réverb simple (delay + feedback) |
| Souffler une bougie | bruit filtré passe-bas qui décroît en 0,4 s |
| Bulles / chope | sinus courts à fréquence montante, aléatoires |

---

## 2. Inventaire de la scène

### 2.1 Repère, cadrage, zones

- **Unité** : 1 unité Three.js = 1 bloc Minecraft. Axe Y vers le haut, plateau de la table à `y = 0`, X vers la droite, Z vers la caméra.
- **Table** : plateau `x ∈ [-15, 15]`, `z ∈ [-9, 8]`, épaisseur 1,2. Le bord arrière (`z = -9`) est visible en haut de l'image ; derrière, le décor de taverne.
- **Caméra d'accueil** : élévation **42°** (au lieu de 57°, pour voir le fond de la taverne), FOV vertical 35°, regard sur `(0, 0.5, 0.8)`. En 16:9, le décor occupe la bande haute (~20 % de l'image), sous le titre. En portrait, élévation 52° et cadrage serré sur le coffre ; un glissé horizontal fait voyager la caméra le long de la table (`x ∈ [-9, 9]`).
- **Zone du coffre** : `x ∈ [-2.6, 2.6]`, `z ∈ [-1.8, 1.8]`, avec ~1,5 bloc d'air autour.
- **Zone réservée au bouton d'appel** : `x ∈ [-3.5, 3.5]`, `z ∈ [5.5, 8]` : rien de cliquable, seulement le bois et deux ou trois pièces éparses.
- **Largeur visible** : la perspective rétrécit l'avant. Rang avant (`z ≈ 5`) : rester dans `|x| < 9.5`. Rang arrière (`z ≈ -6`) : `|x| < 14`.

### 2.2 Objets sur la table (positions de départ ; le manifeste fait foi)

| # | id | Objet | Position (x, z) | Taille approx. (l × h × p) | Rôle narratif |
| --- | --- | --- | --- | --- | --- |
| 0 | `chest` | **Coffre emblème** | (0, 0) | 5 × 3,2 × 3,4 | Le cœur : contient le launcher |
| 1 | `table` | Table de taverne (plateau + rebord, taches, entailles, ronds de chope) | (0, 0) | 30 × 1,2 × 17 | Support |
| 2 | `map` | **Plan de la Cité impériale** déplié, coins roulés, maintenu par des pièces | (-8.8, 0.6), rotY 0,12 | 6 × 0,1 × 4,4 | La capitale : 19 lieux cliquables |
| 3 | `pawns` | Figurines sur la carte : chevalier, tour, deux étendards (rouge, bleu) | sur la carte | 0,5 × 0,8 × 0,5 chacune | Les colonies rivales |
| 4 | `compass` | Boussole en laiton | (-12.4, 2.8) | 1 × 0,3 × 1 | L'aventure |
| 5 | `shield` | Écu armorié (blason) sur un petit support | (-12.5, -6.5), rotY 0,35 | 1,8 × 2,4 × 0,6 | La diplomatie |
| 6 | `scrolls` | Botte de trois parchemins roulés, ruban rouge | (-13.0, -2.6), rotY 0,8 | 2,2 × 0,6 × 1,2 | Les avis et proclamations |
| 7 | `lantern` | Lanterne de fer à volet, verre ambré | (-8.8, -5.8) | 1 × 2,2 × 1 | La nuit, les lucioles |
| 8 | `book` | **Livre de lore** (grimoire relié cuir, coins dorés, signet) | (-4.8, -4.6), rotY 0,25 | 2,2 × 0,55 × 1,6 | Le savoir du serveur |
| 9 | `candles` | Bougeoir en laiton à trois bougies de cire coulée | (4.6, -4.8) | 2 × 2,4 × 1 | La lumière |
| 10 | `hourglass` | Sablier à montants de bois | (8.2, -5.2) | 0,9 × 1,8 × 0,9 | Le temps, la saison |
| 11 | `mushrooms` | Pot de terre avec champignons lumineux (bioluminescence cyan/violet) | (12.2, -6.2) | 1,2 × 1,6 × 1,2 | Le féérique, les profondeurs |
| 12 | `mug` | Chope de bois cerclée, mousse généreuse | (7.2, -1.4), rotY -0,45 | 1,4 × 2 × 1,4 | La taverne |
| 13 | `potions` | Râtelier de trois fioles (rouge, bleue, violette) | (10.4, 1.4), rotY -0,2 | 2,4 × 1,6 × 0,8 | L'alchimie |
| 14 | `purse` | Bourse de cuir à cordon, pièces qui en débordent | (-4.6, 2.6) | 1,2 × 1 × 1,1 | La richesse |
| 15 | `coins` | Piles de Couronnes (pièces d'or frappées d'une couronne) + pièces éparses | autour de (-3.6, 3.8) et épars | Ø 0,42 × 0,09 par pièce | L'économie (Couronnes) |
| 16 | `dice` | Deux dés en os + gobelet de cuir renversé | dés (4.8, 2.8) et (5.4, 3.4), gobelet (6.2, 2.0) | dé 0,5 ; gobelet 0,8 × 1 | Le hasard |
| 17 | `dagger` | Dague à pommeau-gemme | (-7.6, 5.4), rotY -0,4 | 2,2 × 0,25 × 0,5 | Le danger |
| 18 | `key` | Grande clé ouvragée | (-5.0, 5.8), rotY 0,6 | 1,4 × 0,15 × 0,5 | Le secret |
| 19 | `letter` | Lettre pliée scellée de cire | (5.2, 5.4), rotY 0,2 | 1,8 × 0,1 × 1,2 | L'invitation |
| 20 | `sword` | Épée courte posée en biais, garde dorée | (8.4, 4.2), rotY 0,5 | 3,6 × 0,3 × 0,8 | La guerre |
| 21 | `cat` (bonus) | Chat roux voxel endormi, enroulé | (12.8, -2.4), rotY -0,6 | 2 × 0,9 × 1,3 | Le compagnon, easter egg |

Détails de dressage, sans interaction : quelques pièces isolées, une plume dans un encrier près du livre, des miettes de pain, une tache de cire, deux entailles dans le bois, un rond de chope. Tout cela vit dans la texture de la table ou dans des objets du lot A s'il reste du temps (priorité 3).

### 2.3 Décor de fond (taverne floue)

Deux plaques peintes, cuites dans Blender avec profondeur de champ, posées derrière la table, face à la caméra :

- **`bg_far`** (le mur du fond, opaque) : mur de pierre et colombages ; **cheminée** en pierre à gauche (âtre béant, bûches, crémaillère, chaudron) ; au centre, **étagères** chargées (bocaux, tonneaux, livres, fromages, bouteilles) ; à droite, **fenêtre à meneaux** donnant sur la nuit (pleine lune, étoiles, silhouette de collines et d'un donjon lointain) ; **poutres** au plafond ; **lustre** à bougies flou en haut au centre.
- **`bg_mid`** (avec transparence, plus proche) : poteau de bois à gauche, deux **bannières** suspendues (rouge et or ; bleu nuit et argent, motifs héraldiques génériques), tonneau et banc dans l'ombre. Décalée en parallaxe par rapport à `bg_far`.

Éléments animés en code par-dessus les plaques (positions données par les « hotspots » du manifeste) : flammes de l'âtre (shader de flamme additif + lumière qui scintille), braises qui montent, halo de lune et étoile filante dans la fenêtre, petites flammes du lustre, ondulation légère des bannières (déformation de sommets sur une grille, ou décalage UV).

### 2.4 Particules

| Système | Où | Nombre (haute / basse) | Aspect |
| --- | --- | --- | --- |
| Poussière dorée | dans les faisceaux de lumière au-dessus de la table | 160 / 60 | points ronds doux, `#ffd9a0`, dérive lente, scintillement |
| Lucioles | autour de la lanterne, des champignons, de la fenêtre | 24 / 10 | cyan `#a8fff2` ou or, halo, trajectoires en huit, clignotent |
| Braises | âtre (fond) | 40 / 15 | orange, montent en zigzag et s'éteignent |
| Étincelles magiques | coffre (sceau, ouverture), potions, curiosités | réserve de 300 / 120 | or et violet, gravité faible |
| Fumée | bougie soufflée, dague plantée | réserve de 40 / 20 | sprites gris doux qui montent et s'étalent |
| Bulles / mousse | potions, chope | réserve de 60 / 30 | petites sphères claires |

Un seul matériau de points maison (`ShaderMaterial`, disque doux, taille atténuée par la distance, mélange additif), une géométrie par système.

---

## 3. Interactions

### 3.1 Règles communes

- **Survol** d'un objet interactif : rim doré qui pulse, objet soulevé de 0,06 à 0,12 bloc, curseur « main », info-bulle (nom + action). Sur écran tactile : un toucher déclenche l'action et affiche l'info-bulle 2 s.
- **Clic** : chaque objet réagit, toujours avec un retour visuel (et un son si le son est activé). Le premier clic sur un objet compte comme **curiosité découverte** et débloque son fragment de lore (toast).
- **Accessibilité** : une liste de boutons invisibles mais focalisables (« Objets de la table ») déclenche les mêmes actions au clavier ; le focus allume le rim de l'objet correspondant.
- **`prefers-reduced-motion`** : pas de parallaxe, pas de secousses, pas de vol de caméra (coupes franches + fondus), particules réduites ; les actions donnent leur résultat immédiatement.
- **Compteur** : `N = 21` curiosités (les 21 lignes marquées ✦ ci-dessous). Progression mémorisée dans `localStorage` (dans un `try/catch`, la page marche sans).

### 3.2 Liste

| # | Cible | Survol | Clic / geste | ✦ |
| --- | --- | --- | --- | --- |
| 1 | Coffre | Se soulève, la gemme s'allume, les engrenages accélèrent, les runes du sceau luisent | Ouverture (chronologie conservée), plongée, parchemin de téléchargement | ✦ |
| 2 | Dés | Rim | Les deux dés sont lancés (arc, rebonds, rotations), s'arrêtent sur des faces tirées au sort ; une bulle affiche le total. Double six : « Coup critique ! » et pluie d'étincelles d'or. Double un : « Échec critique… » et petit nuage de fumée | ✦ |
| 3 | Gobelet à dés | Rim | Le gobelet se redresse, avale les dés, secoue, les relance | |
| 4 | Piles de Couronnes | Rim | Une pièce saute, tourne en l'air, retombe en tintant ; compteur « Couronnes : n ». Au 10e clic, la pile s'effondre et se reconstruit | ✦ |
| 5 | Bourse | Se gonfle | Le cordon se relâche, une gerbe de pièces jaillit, roule, puis revient | ✦ |
| 6 | Bougies (×3) | Flamme plus haute | Clic sur une bougie : on la souffle (filet de fumée, la lumière baisse). Reclic : elle se rallume avec une étincelle. Les trois éteintes : la pièce s'assombrit et des **runes d'encre lunaire** apparaissent sur la table, autour du coffre (easter egg) | ✦ |
| 7 | Lanterne | Le verre s'éclaire | Le volet s'ouvre, une volée de lucioles s'échappe, fait le tour de la table, puis revient | ✦ |
| 8 | Livre de lore | Le signet bouge | La couverture s'ouvre, pages qui tournent, puis fenêtre « livre » avec 6 chapitres navigables (voir 3.3) | ✦ |
| 9 | Plan de la Cité impériale | Les coins frémissent | La caméra se penche sur le plan (vol de 0,8 s) ; fenêtre « plan » avec 19 sceaux numérotés et une liste par quartier (voir 3.3) ; Échap ou clic ailleurs ramène la caméra | ✦ |
| 10 | Figurines | Rim | Le pion clique, saute et se déplace sur un autre lieu de la carte ; les deux étendards qui se croisent « s'affrontent » (petite secousse + étincelles) | ✦ |
| 11 | Boussole | **L'aiguille suit le curseur en permanence** | L'aiguille s'affole puis pointe vers l'objet pas encore découvert le plus proche (aide à l'exploration) | ✦ |
| 12 | Chope | La mousse frémit | La mousse déborde (particules) avec un « glouglou » ; 3 clics : chope vide, la caméra tangue doucement une seconde (hoquet), puis la chope se remplit seule | ✦ |
| 13 | Potions (×3) | La fiole visée luit | La fiole bouillonne (bulles, lueur) : rouge = pulsation chaude ; bleue = brume froide qui coule sur la table ; violette = étincelles arcaniques. Ordre rouge → bleue → violette : un **feu follet** s'échappe et vole jusqu'au coffre (easter egg) | ✦ |
| 14 | Sablier | Le sable scintille | Le sablier se retourne (rotation 180° avec rebond), le sable s'écoule pour de bon (30 s) | ✦ |
| 15 | Dague | Reflet qui glisse sur la lame | La dague tournoie et se **plante** dans la table (secousse légère, éclats) ; reclic : on l'arrache | ✦ |
| 16 | Épée courte | Reflet sur la lame | L'épée se soulève, pivote pointe vers le haut dans un éclat de lumière, puis se repose | ✦ |
| 17 | Écu armorié | Rim | L'écu pivote et révèle un autre blason ; chaque clic fait défiler 4 blasons de royaumes imaginaires | ✦ |
| 18 | Lettre scellée | Le sceau luit | Le sceau de cire se brise (éclats), la lettre se déplie : fenêtre « lettre » manuscrite (invitation au voyageur, voir 3.3) | ✦ |
| 19 | Clé | Rim | La clé se soulève et suit le curseur ; posée sur le coffre, elle tourne dans la serrure et déclenche une **ouverture spéciale** (éclat doré supplémentaire). Ailleurs : elle retourne à sa place | ✦ |
| 20 | Parchemins roulés | Rim | Un parchemin roule sur la table et se déroule : fenêtre « avis » (proclamation ou avis de recherche, au hasard parmi 3) | ✦ |
| 21 | Champignons | Lueur qui respire | Les chapeaux s'illuminent fort, nuage de spores lumineuses ; les lucioles proches se rassemblent | ✦ |
| 22 | Lucioles | — | Clic sur une luciole : elle est attrapée (petit flash) ; 5 attrapées : « Chasseur de lucioles », elles forment brièvement une couronne au-dessus du coffre | |
| 23 | Cheminée (fond) | Le feu monte | Les flammes s'emballent, gerbe de braises, crépitement | ✦ |
| 24 | Fenêtre / lune (fond) | Halo plus fort | Une étoile filante traverse la fenêtre ; info-bulle « Fais un vœu… » | |
| 25 | Chat (bonus) | Oreille qui tourne | Le chat s'étire, change de position, ronronne ; 3 clics : il vient se coucher sur le coffre fermé | |
| 26 | Table (bois vide) | — | Petit « toc », un peu de poussière se soulève | |
| 27 | Souris / gyroscope | — | Parallaxe douce de la caméra (souris sur PC ; gyroscope sur mobile si autorisé, demande d'autorisation iOS au premier toucher) | |
| 28 | Glisser (mobile) | — | Voyage horizontal le long de la table | |
| 29 | Clavier | — | Taper « kodistan » : toutes les flammes deviennent dorées, la gemme passe à l'arc-en-ciel 10 s (easter egg) | |
| 30 | Toutes les curiosités | — | 21/21 : fanfare de carillons, médaillon « Maître des curiosités », et le sceau du coffre devient doré la prochaine fois qu'il s'ouvre | |

Si un objet du lot A manque, son interaction est remplacée par la même réaction sur le placeholder ; rien ne doit planter.

### 3.3 Textes de lore (brouillon, à garder vagues et évocateurs)

Ton : chaleureux, un peu mystérieux, au tutoiement comme le reste du site. On évoque, on ne promet aucune fonctionnalité précise.

**Fragments débloqués (toast, un par curiosité)** — exemples :

- Coffre : « Ce qu'il renferme ne t'attendra pas éternellement. »
- Carte : « Les frontières se dessinent à l'encre fraîche. Personne ne sait encore qui les tiendra. »
- Figurines : « Chaque colonie commence avec trois maisons et une ambition démesurée. »
- Écu : « Une alliance se scelle autour d'une chope. Elle se rompt parfois autour d'une autre. »
- Épée : « Aux Marches, on raconte que les murailles ne protègent que ceux qui savent les défendre. »
- Dague : « Toutes les lames ne se tirent pas au grand jour. »
- Couronnes : « Ici, l'or se gagne, se prête, se perd… et se rend parfois à l'Empire. »
- Bourse : « Les marchands disent qu'une route bien tenue vaut dix coffres pleins. »
- Livre : « Quelqu'un a déjà écrit la fin de cette histoire. Les pages sont encore blanches. »
- Champignons : « Sous les montagnes, il y a des lumières qui ne viennent pas du soleil. »
- Lanterne : « Les lucioles ne s'aventurent jamais seules dans les Profondeurs. Elles ont raison. »
- Potions : « L'alchimiste jure que la violette est sans danger. L'alchimiste a menti une fois. »
- Sablier : « Un Interrègne ne dure qu'une saison. Ce qu'on y bâtit doit lui survivre. »
- Bougies : « Éteins la lumière, et lis ce que la table cache. »
- Chope : « À la taverne, on ne parle pas de guerre. On la prépare. »
- Dés : « Le hasard est le seul roi qui ne se renverse pas. »
- Lettre : « On t'attendait. »
- Clé : « Certaines serrures attendent la bonne main plus que la bonne clé. »
- Parchemins : « L'Arène paie en gloire. Le sable, lui, ne rend rien. »
- Boussole : « Elle n'indique pas le nord. Elle indique ce que tu n'as pas encore vu. »
- Cheminée : « Les meilleures histoires se racontent près du feu, et finissent rarement près de lui. »

**Livre (6 chapitres)** : I. L'Interrègne (le trône est vide, l'Empire veille, une saison pour faire ses preuves) — II. Les Colonies (fonder, bâtir, faire grandir un peuple) — III. La Diplomatie (alliances, serments, trahisons) — IV. La Guerre (sièges, murailles, étendards) — V. Les Profondeurs (donjons, reliques, ce qui dort sous la pierre) — VI. L'Arène (gloire, sable et spectateurs). Chaque chapitre : 60 à 100 mots, une lettrine, une petite vignette SVG.

**Plan de la Cité impériale (19 lieux)** : remplace l'ancienne « carte du royaume », dont les lieux étaient inventés. Plan peint d'après le plan chiffré validé (`mc-cite-imperiale/.../cite_imperiale/plan.json`, peinture : `art/site/paint_city.py`) ; un sceau par boutique ou service (banque, Hôtel des Ventes, étals, église et salle des portails, écuries, forge, taverne, atelier d'armes, tour du mage, enchanteur, apothicaire, bazar, bijouterie, casino, stand de tir) et par repère (palais, place du Croissant, hôtel de ville, porte sud). Textes dans `site/js/lore.js` (`PLACES`), tirés uniquement des fiches de la cité.

**Lettre** : invitation manuscrite (« Voyageur, si cette lettre te trouve, c'est que la taverne t'a reconnu… »), signée « Les Intendants », qui renvoie vers le coffre.

**Avis (parchemins)** : 1) proclamation de l'ouverture de l'Interrègne ; 2) avis de recherche humoristique (« Recherché : le voleur de la chope du tavernier ») ; 3) affiche de l'Arène.

---

## 4. Plan technique

### 4.1 Décision : le coffre est refait dans Blender

Le coffre est **remodelé dans Blender** à l'identique en silhouette et en dimensions (`CH = { w: 5, h: 2.2, d: 3.4, t: 0.25, lidH: 0.9 }`), avec des nœuds nommés pour chaque pièce animée. Raison : seule la modélisation + peinture cuite donne les biseaux, l'usure et les liserés dorés visés ; en code on plafonnerait à des boîtes arrondies uniformes. La chronologie (`applyTimeline`) ne change pas : elle anime les nœuds du GLB au lieu des groupes construits en code.

Le coffre construit en code reste comme **repli** (chargement en cours, GLB absent ou cassé), avec des textures lissées (`LinearFilter`) et `RoundedBoxGeometry`, pour qu'aucune frame ne montre du gros pixel.

### 4.2 Blender (lot A) ou code (lot B) ?

| Blender (GLB + textures peintes cuites) | Code |
| --- | --- |
| Coffre, table, tous les objets de 2.2, plaques de décor `bg_far` / `bg_mid`, texture de parchemin pour l'UI | Éclairage, ombres de contact, post-process, particules, flammes (shader), lune et étoile filante, eau/brume, animation de tous les nœuds, rim/surbrillance, physique simplifiée des dés et pièces, caméra, placeholders |

Pas d'animation exportée des GLB : le code anime les nœuds (rotations, échelles, positions), ce qui garde la chronologie pilotable par `?t=`.

### 4.3 Architecture des fichiers

```
site/
  index.html            HTML, import map (lot B : import map seulement ; lot C : le reste)
  style.css             lot C
  main.js               point d'entrée minimal : importe js/app.js (lot B puis C)
  DESIGN.md             ce document
  README.md             mis à jour par le lot C
  js/
    config.js           DOWNLOAD_URL, réglages globaux, lecture de ?t= ?open ?q=
    engine/             LOT B
      index.js          createEngine() : point d'entrée et API (voir 4.6)
      quality.js        niveaux de qualité, détection, déclassement automatique
      renderer.js       renderer, composer, passes
      postfx.js         passe d'étalonnage (shader)
      lighting.js       lumières, scintillement, API bougies
      materials.js      rim/fresnel, surbrillance, matériaux de repli
      assets.js         lecture du manifeste, GLTFLoader, placeholders, progression
      background.js     plaques, flammes de l'âtre, fenêtre, bannières
      particles.js      systèmes de particules et API emit()
      shadows.js        ombres de contact
      camera.js         cadrage, parallaxe, gyroscope, pan mobile, focus sur objet
      chest.js          coffre : liaison GLB/repli + chronologie (port de applyTimeline)
      fallback-chest.js coffre en code (repli)
    interactions/       LOT C
      registry.js       survol, clic, info-bulle, compteur, focus clavier
      props/*.js        un fichier par objet (dice.js, coins.js, candles.js…)
      easter-eggs.js
    ui/                 LOT C
      overlays.js       livre, carte, lettre, avis (composant parchemin)
      hud.js            compteur, toasts, bouton son, écran de chargement
    audio.js            LOT C
    lore.js             LOT C (textes)
  assets/               LOT A
    manifest.json       contrat d'assets (voir 4.4)
    models/*.glb
    bg/*.webp
    ui/*.webp
```

Import map à ajouter par le lot B :

```json
{ "imports": {
  "three": "https://cdn.jsdelivr.net/npm/three@0.170.0/build/three.module.js",
  "three/addons/": "https://cdn.jsdelivr.net/npm/three@0.170.0/examples/jsm/"
} }
```

### 4.4 Contrat d'assets : `site/assets/manifest.json`

Le squelette complet est déjà écrit (`site/assets/manifest.json`) avec toutes les entrées, positions, nœuds et placeholders. **Le lot A en est propriétaire** : il passe chaque `status` de `"todo"` à `"done"` quand le fichier existe, et corrige `footprint`/nœuds si besoin. **Le lot B le lit** et ne l'écrit jamais. Toute entrée dont le fichier manque ou échoue au chargement est remplacée par son `placeholder` sans erreur bloquante.

Champs d'une entrée de `models` :

| Champ | Sens |
| --- | --- |
| `id` | identifiant stable (sert aux interactions et au compteur) |
| `file` | chemin relatif à `site/assets/` |
| `status` | `todo` / `done` |
| `priority` | `critical` (chargé avant d'afficher la scène : `chest`, `table`, `bg_far`), `high`, `normal`, `bonus` |
| `position`, `rotationY`, `scale` | pose sur la table (repère 2.1) ; `scale` vaut 1 si le modèle est déjà à l'échelle (1 unité Blender = 1 bloc) |
| `pivot` | où est l'origine du modèle (par défaut : centre de l'empreinte au sol, `y = 0` au contact de la table) |
| `footprint` | `[l, h, p]` : sert au placeholder, à l'ombre de contact et à la zone de clic |
| `placeholder` | `{ "shape": "box" \| "cylinder", "color": "#hex" }` |
| `nodes` | nœuds nommés exigés, avec leur rôle et leur pivot |
| `interactive`, `label`, `hint` | pour l'info-bulle |

Conventions Blender → glTF (à respecter par le lot A) :

- Noms de nœuds en `[a-z0-9_]` uniquement (le loader Three.js abîme les autres caractères).
- Les **pivots** des pièces animées sont des **Empties** placés à la position du pivot, **rotation nulle et échelle 1** (les axes locaux = axes du monde) ; la géométrie est enfant de l'Empty, transformations appliquées. Ainsi le code peut faire `node.rotation.z = …` sans surprise.
- Export : `export_yup=True` (Blender Z-haut devient Y-haut : un point Blender `(x, y, z)` arrive en Three `(x, z, -y)`). Toutes les positions de ce document et du manifeste sont en **repère Three.js**.
- `export_format='GLB'`, `export_image_format='WEBP'` (si l'option n'existe pas dans cette version, exporter en PNG puis vérifier le poids), `export_apply=True`, pas de Draco, pas d'animation, matériaux Principled simples (une image de couleur de base cuite par atlas, rugosité/métal en facteurs, émissif + `emission strength` > 1 pour ce qui doit fleurir).

### 4.5 Nœuds du coffre (repère Three.js, origine = centre de la base, au sol)

| Nœud | Pivot | Animé par le code |
| --- | --- | --- |
| `chest_root` | (0, 0, 0) | soulèvement au survol (`position.y`) |
| `body` | (0, 0, 0) | statique : caisse, cerclages, bandes, coins dorés, pieds, plaque de serrure, velours, pièces du fond |
| `lid_L` | (-2.5, 2.2, 0) | `rotation.z = +open` (0 → 2,05 rad) ; géométrie de `x = -2.5` à `x = 0` |
| `lid_R` | (2.5, 2.2, 0) | `rotation.z = -open` ; géométrie de `x = 0` à `x = 2.5` |
| `seal` | (0, 3.16, 0) | `position.y` (+0,9 à l'envol) |
| `seal_spin` | enfant de `seal`, (0, 0, 0) | `rotation.y` (3 π), `scale` (1 → 0) |
| `seal_runes` | enfant de `seal_spin` | intensité émissive (runes gravées qui s'allument pendant la rotation) |
| `gem` | enfant de `seal_spin`, (0, 0.2, 0) | intensité émissive (matériau nommé `gem`) |
| `latch_L_front`, `latch_L_back`, `latch_R_front`, `latch_R_back` | enfants de `seal`, en (∓0.6, -0.02, ±0.42) | `scale.x` (1 → 0) : la géométrie part du pivot et s'étend vers l'extérieur (1,4 de long) |
| `gear_L_big`, `gear_R_big` | (∓1.0, 1.05, 1.8), rayon 0,48 | `rotation.z` |
| `gear_L_small`, `gear_R_small` | (∓1.05, 1.75, 1.8), rayon 0,22 | `rotation.z` |
| `scroll_roll` | (0, 0.67, 0.1), rotY 0,12 | statique (peut briller) |
| `inner_light` | Empty en (0, 1.4, 0) | position de la lumière intérieure |
| `keyhole` | Empty devant la serrure (0, 1.35, 1.82) | cible de la clé (interaction 19) |

Embellissements attendus (sans changer la silhouette) : planches biseautées peintes, cerclages en fer avec rivets, coins dorés ciselés, engrenages dorés à rayons ajourés, disque du sceau gravé de runes, gemme taillée qui luit de l'intérieur, plaque de serrure ouvragée, velours plissé, intérieur des battants doublé.

### 4.6 API du moteur (lot B → lot C)

`createEngine({ canvas, manifestUrl, quality })` renvoie une promesse de :

```
engine.scene, engine.camera, engine.renderer
engine.ready                      // promesse : assets critiques chargés
engine.onProgress(cb)             // (chargés, total) pour l'écran de chargement
engine.get(id)                    // Object3D racine d'un asset (GLB ou placeholder)
engine.node(id, name)             // nœud nommé d'un asset (null si absent)
engine.pick(clientX, clientY)     // { id, node, point } de l'objet interactif sous le pointeur, ou null
engine.setHover(id | null)        // rim + soulèvement
engine.chest                      // { open({ instant, special }), close(), state, onChange(cb), T }
engine.camera.focus(id | null, { duration })  // se pencher sur un objet / revenir
engine.camera.setPan(x)           // pan horizontal (mobile)
engine.camera.shake(force, durée)
engine.lights.candle(i, on)       // bougies 0..2
engine.lights.flare(id, force, durée)
engine.fx.emit(type, position, n, options)  // 'sparks' | 'smoke' | 'bubbles' | 'foam' | 'spores' | 'fireflies' | 'embers' | 'shards'
engine.fx.fireflies               // accès aux lucioles (positions, capture)
engine.bg.hotspot(name)           // 'hearth' | 'window' | … → position monde
engine.onTick(cb)                 // cb(dt, time) à chaque frame
engine.quality                    // 'high' | 'low'
```

Le lot B implémente aussi : `?t=`, `?open`, `?q=low|high`, Échap pour refermer, `skip-link`, repli `no-webgl`, `prefers-reduced-motion`, et garde le parchemin de téléchargement fonctionnel tel qu'il est aujourd'hui (le lot C le rhabille).

### 4.7 Qualité et performances

| | Haute (PC) | Basse (mobile, GPU faible, ou `?q=low`) |
| --- | --- | --- |
| `pixelRatio` | min(dpr, 2) | min(dpr, 1.25) |
| Ombres | key 2048 + bougie centrale 1024 | key 1024, pas d'ombre de point |
| MSAA | 4 | 0 |
| Bloom | pleine résolution | demi-résolution |
| Grain | oui | non |
| Particules | pleines | ~40 % |
| Chat, détails bonus | oui | oui (légers) |

Détection : mobile (`pointer: coarse` + largeur < 900) → basse. Puis mesure des 3 premières secondes : moyenne < 40 fps → passage en basse sans recharger. Budget : < 150 000 triangles pour toute la scène ; < 120 draw calls en haute qualité (regrouper les pièces en `InstancedMesh`).

**Poids** (dossier `site/` entier) : cible **≤ 12 Mo**, plafond dur 25 Mo.

| Lot | Budget |
| --- | --- |
| `chest.glb` | ≤ 2,5 Mo (atlas 2048) |
| `table.glb` | ≤ 1 Mo (texture répétable 1024 + atlas de détails) |
| Objets (20 GLB, atlas 512 à 1024) | ≤ 4,5 Mo au total, ≤ 350 Ko chacun sauf carte (≤ 600 Ko, texture 2048×1536) |
| `bg_far.webp` + `bg_mid.webp` (2560×1280) | ≤ 1,4 Mo |
| `ui/*.webp` | ≤ 0,6 Mo |
| Code + CSS + HTML | ≤ 0,3 Mo |

Chargement : `critical` d'abord (coffre, table, fond), écran de chargement (sceau doré qui tourne, « La taverne s'éveille… ») ; le reste arrive en fondu, objet par objet.

### 4.8 Méthode de peinture (lot A)

Pour chaque asset, dans `art/site/` :

1. **Modélisation** en blocs, biseau (modificateur Bevel, largeur 0,03 à 0,08, 2 segments, limite par angle), légères irrégularités (planches décalées de ±0,01, petites rotations) pour l'aspect artisanal.
2. **Shader « peint »** (procédural, uniquement pour la cuisson) : rampes de couleur de la palette 1.2 sur bruits à deux échelles ; veinure du bois par texture Wave déformée, planches calées sur la grille (4 par bloc) ; **arêtes éclaircies** (nœud Bevel ou Pointiness → couleur claire) ; **creux assombris** (nœud AO, distance 0,2) ; dégradé « lumière du haut » (+10 à 15 % sur les faces orientées vers le haut) ; variation de teinte par pièce.
3. **Cuisson** : UV Smart Project (marge 0,02) ou dépliage propre pour les pièces vues de près ; cuisson Cycles de type Émission (le shader peint envoie sa couleur finale dans Emission) vers une image atlas ; enregistrement en WEBP.
4. **Matériau d'export** : Principled BSDF avec l'atlas en couleur de base, rugosité/métal du tableau 1.3, émissif pour gemmes, runes, liquides, champignons.
5. **Contrôle** : rendu d'aperçu de chaque asset (vue 3/4 et vue de la caméra du site) dans `art/site/previews/`, regardé avant de passer `status` à `done` ; script de vérification (`check_assets.py`) : nœuds exigés présents, triangles, poids, taille de l'empreinte.

Plaques de fond : scène Blender de la taverne en blocs peints, rendue (EEVEE) avec profondeur de champ (le mur du fond franchement flou, comme vu par un objectif mis au point sur la table), 2560×1280, WEBP qualité 82. Les positions des hotspots (âtre, fenêtre, lustre, bannières) sont reportées en UV dans le manifeste.

Blender : `C:/Program Files/Blender Foundation/Blender 5.3/blender.exe`, en ligne de commande `blender -b --factory-startup --python script.py -- args`. Vérifier les noms d'options de cette version (moteur EEVEE, options de l'exporteur glTF) par introspection (`bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items`, `bpy.ops.export_scene.gltf.get_rna_type()`) plutôt que de les supposer.

---

## 5. Répartition du travail

Les lots A et B tournent **en parallèle** et ne touchent pas les mêmes fichiers. Le lot C passe après.

### Lot A — assets Blender

- **Touche seulement** `art/site/` et `site/assets/` (y compris `manifest.json`, dont il est propriétaire).
- Livre : scripts bpy régénérables (`art/site/common.py`, `build_chest.py`, `build_table.py`, `build_props.py <id|all>`, `render_backgrounds.py`, `paint_ui.py`, `check_assets.py`, `build_all.sh`), GLB dans `site/assets/models/`, plaques dans `site/assets/bg/`, textures d'UI dans `site/assets/ui/`, aperçus dans `art/site/previews/`.
- Ordre : 1) coffre (nœuds exacts de 4.5) ; 2) table ; 3) `bg_far` + `bg_mid` ; 4) objets `high` (carte, livre, bougies, chope, pièces, dés, potions, lanterne) ; 5) objets `normal` ; 6) `ui/parchment.webp` ; 7) `cat` et détails bonus.
- Met à jour `status`, `footprint`, `hotspots` dans le manifeste au fil de l'eau.
- Ne touche à aucun `.js`, `.css`, `.html`.

### Lot B — moteur de rendu

- **Touche seulement** `site/main.js`, `site/js/config.js`, `site/js/engine/**`, et dans `index.html` uniquement l'import map (et un `<link rel="modulepreload">` si utile).
- Livre : tout 1.3 à 1.5, 2.3 (animation des plaques), 2.4, 4.1 (coffre GLB + repli), 4.3 à 4.7 ; placeholders pour tout asset absent ; chronologie du coffre intacte ; nouveau cadrage (2.1) ; API 4.6 documentée en tête de `js/engine/index.js`.
- Garde l'interface HTML actuelle fonctionnelle (bouton, parchemin, Échap, `skip-link`, replis) sans la rhabiller.
- Ne touche ni `style.css`, ni le contenu HTML, ni `site/assets/`.

### Lot C — intégration (après A et B)

- **Touche** `index.html`, `style.css`, `js/interactions/**`, `js/ui/**`, `js/audio.js`, `js/lore.js`, `README.md`, et le branchement dans `js/app.js` / `main.js`. Peut corriger le moteur à la marge si un bug bloque, en le signalant.
- Livre : les 30 interactions de 3.2 (au moins les 21 ✦), compteur, toasts, fenêtres livre/carte/lettre/avis, textes 3.3, typographie et boutons 1.6–1.7, parchemin enluminé, son 1.8, écran de chargement, accessibilité clavier, mobile 390 px, README à jour (nouveaux outils, structure, chronologie).
- Scripts Playwright de test d'interactions (survol, clic de chaque objet, ouverture/fermeture/réouverture, fenêtres) dans le dossier de captures.

---

## 6. Barème de jugement final (sur 10)

Les critiques capturent au minimum : accueil desktop (1600×900) et mobile (390×844), `?t=1.2`, `?t=2.6`, `?open`, survol de 3 objets, fenêtres livre / carte / lettre, compteur après 5 découvertes, et regardent chaque PNG.

| # | Critère | Points | Ce qui vaut le maximum |
| --- | --- | --- | --- |
| 1 | **Style peint « high end » avec ADN Minecraft** | 2 | Aucune texture pixelisée visible au cadrage normal ; arêtes biseautées qui accrochent la lumière ; matières lisibles (bois, or, fer, velours, verre) ; silhouettes en blocs reconnaissables ; palette chaude cohérente avec accents froids ; aucun emprunt à Blizzard |
| 2 | **Coffre emblème** | 1,5 | Même silhouette et mêmes mécanismes (loquets, engrenages, sceau, deux battants) ; plus riche et plus précieux qu'avant ; ouverture spectaculaire (runes, étincelles, lumière intérieure) ; chronologie et `?t=` intacts |
| 3 | **Richesse et composition de la scène** | 1,5 | ≥ 15 objets visibles sur desktop, variés et racontant le monde ; décor de taverne en profondeur (âtre vivant, fenêtre, étagères, bannières) ; particules ; centre dégagé, bords foisonnants, rien de coupé bêtement |
| 4 | **Lumière et post-process** | 1 | Lumière chaude de bougie + contre-jour froid ; ombres de contact ; bloom qui souligne sans baver ; ni zone brûlée ni bouillie noire |
| 5 | **Interactivité** | 1,5 | ≥ 20 interactions qui marchent, chacune avec un vrai retour visuel ; info-bulles ; compteur de curiosités ; lore révélé progressivement ; au moins 3 easter eggs |
| 6 | **Interface et typographie** | 1 | Titre or ciselé, boutons ornés, parchemin enluminé, textes français corrects et lisibles, aucune police pixel pour le corps ; parcours de téléchargement limpide |
| 7 | **Technique et robustesse** | 1 | Zéro erreur console ; `site/` ≤ 12 Mo (0,5 pt perdu entre 12 et 25 Mo) ; ouverture → Échap → réouverture sans bug ; replis no-webgl / no-js / reduced-motion ; placeholders sans plantage ; niveau de qualité basse fonctionnel |
| 8 | **Mobile 390 px** | 0,5 | Coffre et bouton visibles d'emblée, exploration par glissé, fenêtres lisibles plein écran, aucun débordement horizontal |

**Acceptation** : note ≥ 8,5/10, aucun critère sous 60 % de son maximum, et aucun défaut éliminatoire.

**Défauts éliminatoires** (note plafonnée à 5 tant qu'ils existent) : textures en gros pixels (`NearestFilter`) sur le coffre, la table ou un objet principal ; erreur JavaScript qui casse la scène ; bouton de téléchargement inaccessible ; chronologie du coffre cassée ou silhouette du coffre changée ; `site/` > 25 Mo ; asset, logo ou police de Blizzard ; texte de lore qui promet une fonctionnalité précise.
