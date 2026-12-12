# Site du launcher (one page)

Page unique pour télécharger le launcher du serveur Kodistan. On arrive sur une table de taverne peinte, un soir, couverte d'objets à fouiller (dés, Couronnes, potions, carte, grimoire, chat…). Au centre, le coffre à mécanismes : on l'ouvre, la caméra plonge dedans et un parchemin enluminé se déroule avec le bouton de téléchargement et les 4 étapes d'installation.

Direction artistique : rendu peint « high end » (biseaux, or, velours, verre, lumière de bougie, bloom) qui garde l'ADN Minecraft (silhouettes en blocs). La référence complète (objets, interactions, barème de jugement) est dans **`DESIGN.md`**.

**Le coffre est le design emblématique du projet** : Duncan veut le réutiliser dans les donjons. Toute retouche de sa forme ou de son animation doit rester compatible avec cette idée (même silhouette, mêmes mécanismes : loquets, engrenages, sceau, deux battants, même chronologie).

## Ce qu'il faut pour travailler dessus

- **Python** (déjà requis par `mod/tools/`) pour servir le dossier en local ;
- **un navigateur** récent (WebGL 2) ;
- pour régénérer les modèles et les décors seulement : **Blender 5.3** en ligne de commande (voir plus bas).

Pas de build, pas de `npm` : des fichiers statiques et des modules ES. Three.js r170 est chargé depuis jsDelivr via l'import map de `index.html`. Polices Google Fonts : Cinzel Decorative (titre), Cinzel (titres et boutons), Alegreya (texte), Pixelify Sans (petits accents seulement : version, compteur).

## Lancer l'aperçu

Depuis la racine du repo :

```bash
python -m http.server 8080 --directory site
```

puis ouvrir http://localhost:8080. Ouvrir `index.html` en double-clic ne marche pas : les modules ES exigent un serveur.

Avec Claude Code (app de bureau) : la config `site-launcher` de `.claude/launch.json` (versionnée) fait la même chose depuis le panneau Browser.

## Outils de polish (paramètres d'URL)

| URL | Effet |
| --- | --- |
| `?t=1.8` | fige l'animation d'ouverture à cet instant (en secondes, de 0 à 3.7) ; idéal pour régler une étape image par image |
| `?open` | ouvre directement le coffre, parchemin déplié |
| `?q=low` / `?q=high` | force un niveau de qualité (sinon détection, puis déclassement automatique si les fps chutent) |
| `?assets=all` | charge aussi les entrées du manifeste encore en statut `todo` |
| `?debug` | affiche fps, draw calls et triangles en bas à gauche, et explique les replis dans la console |
| (aucun) | état normal : coffre fermé |

Chronologie de l'ouverture (`js/engine/chest.js` et `js/engine/camera.js`) :

| Secondes | Ce qui se passe |
| --- | --- |
| 0 → 0.5 | les loquets se rétractent |
| 0.35 → 1.35 | le sceau tourne, ses runes s'allument |
| 1.1 → 1.6 | le sceau s'envole (gerbe d'étincelles à 1.45) |
| 1.35 → 2.5 | les battants s'ouvrent |
| 1.5 → 2.4 | la lumière intérieure monte |
| 2.0 → 3.7 | la caméra plonge dans le coffre |
| 3.7 | le parchemin se déroule (CSS) |

La fermeture (bouton ou Échap) rejoue la même chronologie à l'envers, 1,7 fois plus vite.

## Où toucher quoi

```
site/
  index.html              textes : titre, parchemin, 4 étapes ; import map Three.js
  style.css               toute l'interface (titre or, boutons ornés, parchemin, HUD, fenêtres, mobile, replis)
  main.js                 point d'entrée (importe js/app.js)
  DESIGN.md               direction artistique, inventaire, 30 interactions, plan technique, barème
  assets/manifest.json    contrat d'assets : fichiers, positions, nœuds, hotspots, cadrage des décors
  assets/models/*.glb     coffre, table, objets (générés par Blender, ne pas retoucher à la main)
  assets/bg/*.webp        décor de taverne flou (plan lointain + plan intermédiaire)
  assets/ui/              parchemin
  js/config.js            DOWNLOAD_URL et lecture des paramètres d'URL
  js/app.js               branchement : moteur, interface, parchemin, Échap, sons du coffre
  js/engine/              moteur de rendu : scène, lumières, post-process, coffre, caméra, particules, décor
  js/lore.js              TOUS les textes de lore : 21 curiosités, livre, carte, lettre, avis, blasons, secrets
  js/audio.js             sons procéduraux WebAudio (aucun fichier son), coupés par défaut
  js/ui/hud.js            chargement, compteur de curiosités, info-bulles, bulles, toasts
  js/ui/overlays.js       fenêtres de lecture : livre (6 chapitres), plan de la Cité impériale (19 lieux), lettre, avis
  js/interactions/        registre (pointeur, découvertes, liste clavier), kit (tweens), easter eggs
  js/interactions/props/  un fichier par objet de la table (survol, clic)
```

- **`js/config.js`** : `DOWNLOAD_URL`, le zip de la release GitHub « launcher » (remplacé sous le même nom à chaque version).
- **Changer un texte de lore** : uniquement `js/lore.js`. Rester vague et évocateur, ne jamais promettre une fonctionnalité précise du serveur.
- **Changer la réaction d'un objet** : `js/interactions/props/<objet>.js`. Chaque objet déclare `ids`, `curiosity`, `info()` (info-bulle), `hover()`, `click()`. Les animations passent par `kit.tween()`, piloté par la boucle du moteur : il respecte reduced-motion et `engine.advance()` dans les tests.
- **Placer ou remplacer un objet** : `assets/manifest.json` (le moteur y lit positions, rotations, nœuds, hotspots). Un objet absent ou en échec de chargement est remplacé par un placeholder ; son interaction réagit quand même.
- **Cadrage du décor de fond** : `"view": {"vTop": v}` sur `bg_far` / `bg_mid` dans le manifeste (v de l'image calée en haut de l'écran). Réglé pour que l'âtre (à gauche) et la fenêtre (à droite) se voient au-dessus de la table.

## Interactions

30 interactions (détail dans `DESIGN.md` §3.2). 21 objets sont des **curiosités** : la première découverte de chacune affiche un fragment de lore et fait avancer le médaillon « Curiosités x/21 » (mémorisé dans le navigateur, clé `interregne.curiosites`). À 21/21 : fanfare, médaillon « Maître des curiosités » et sceau doré à la prochaine ouverture.

Secrets : les 3 bougies soufflées (runes lunaires), potions rouge → bleue → violette (feu follet), 5 lucioles attrapées (couronne), 3 clics sur le chat (il se couche sur le coffre), double six aux dés, la clé glissée sur le coffre (ouverture spéciale), « kodistan » tapé au clavier.

Accessibilité : la liste « Objets de la table » (au clavier, Tab après le lien d'évitement) donne accès à tous les objets, cheminée et fenêtre comprises ; Entrée = clic. Les fenêtres de lecture gardent le focus et se ferment par Échap, la croix ou un clic à côté.

Son : bouton en haut à droite, coupé par défaut, choix mémorisé (`interregne.son`).

## Régénérer les assets (Blender)

Les scripts sont dans `art/site/` et écrivent directement dans `site/assets/` et le manifeste (sans écraser les clés qu'ils ne gèrent pas, comme `view`) :

```bash
art/site/build_all.sh              # tout : coffre, table, décors, objets, parchemin, puis check_assets.py
art/site/build_all.sh --fast       # décors en aperçu (48 échantillons au lieu de 160)
art/site/blender.sh build_props.py all   # un seul script
```

Blender est cherché dans la variable `BLENDER`, sinon à `C:/Program Files/Blender Foundation/Blender 5.3/blender.exe`. `check_assets.py` vérifie poids, triangles, nœuds attendus et hotspots. Les aperçus de rendu vont dans `art/site/previews/`.

## Vérifier un changement

- Tester sur PC (1600×900) **et** en largeur mobile (390×844) : en portrait, la caméra recadre et on explore la table en glissant le doigt.
- Tester ouverture → Échap → réouverture, et l'ouverture par la clé glissée sur le coffre.
- Ouvrir une fenêtre de lecture (livre, carte, lettre, avis) puis Échap : le coffre doit rester fermé.
- Console sans erreur (y compris en `?q=low`).
- Sans WebGL ou sans JavaScript, le parchemin s'affiche directement : ne pas casser ce repli (`body.no-webgl`, `.no-js` dans `style.css`). Avec `prefers-reduced-motion`, l'ouverture et les réactions sont instantanées.
- Poids : `site/` doit rester sous 12 Mo (≈ 6 Mo aujourd'hui).
- Piège Claude Code : si le panneau Browser est masqué, ses captures d'écran sont figées et trompeuses. Afficher le panneau, ou vérifier par `get_page_text` / lecture de pixels WebGL.
- Tests automatisés (Playwright) : piloter la simulation avec `window.__engine.advance(s)` **pas à pas** (1/30 s) en rendant la main aux promesses entre deux pas, sinon les animations enchaînées par `await` ne progressent pas. `window.__app` expose le registre, les objets et les fenêtres pour lire les états.

## Publier

En ligne sur <https://waeter-alt.github.io/minecraft-2026-2027/>. GitHub Pages sert la branche `gh-pages`, qui ne contient que le dossier `site/` (sans les `.md`). **Merger dans `main` ne met pas le site à jour** : après le merge, depuis un `main` à jour, en Git Bash :

```bash
export GIT_INDEX_FILE="$(mktemp -u)"
git read-tree HEAD:site
git rm -qf --cached -- '*.md'
git update-index --add --cacheinfo 100644,"$(git hash-object -w --stdin </dev/null)",.nojekyll
git fetch origin gh-pages
git push origin "$(git commit-tree "$(git write-tree)" -p FETCH_HEAD -m "Publication du site"):refs/heads/gh-pages"
rm -f "$GIT_INDEX_FILE"; unset GIT_INDEX_FILE
```

## Défauts connus

- Environ 165 draw calls en qualité haute (cible 120) : sur une machine modeste, le déclassement automatique passe en qualité basse.
- Le décor de fond est une image fixe : âtre, fenêtre et étagères ne se voient qu'en partie au-dessus de la table, et presque pas en portrait mobile (cheminée et fenêtre restent accessibles par la liste « Objets de la table »).
