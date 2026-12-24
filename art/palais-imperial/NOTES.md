# Refonte du palais impérial : état des maquettes (pause du 24/12/2026)

Rien n'est branché au jeu, le monde n'a pas été modifié. La page n'est pas construite ni envoyée à Duncan.

## Fait
- `outils/` : extraction du palais actuel (lecture seule), générateur des trois silhouettes (Lame, Couronne, Porte) et de l'intérieur, rendu Blender, classements, page.
- `outils/scenes/` : copie des scripts de scène. Ils tournent depuis `.claude/maquettes-palais/` (hors git, avec les rendus et `site.npz`).
- `trones/` : les deux trônes Blockbench (« lames » et « faille »).

## Images : à refaire
Les rendus présents datent d'avant les dernières corrections (éclairage intérieur, caméras, portail, piliers écartés à x 33 et 36, stèles plus grandes). Les corrections sont dans le code ; seuls les maillages de l'intérieur et des trônes sont régénérés. Le lot a été arrêté pendant les classements : les vues dans la cité (`v_*`) et `comparaison.png` n'ont pas été rendues dans ce lot.

## Consigne de Duncan reçue juste avant la pause : soigner surtout les stèles (A)
« j'attend une maquette de cette histoire de stèle, parceque pour l'instant ça me parle pas mais je vais te laisser l'occasion de m'impressionner »
- image forte de la salle du trône depuis l'entrée, à hauteur de joueur, avec l'ambiance ;
- gros plan d'une stèle : vrai modèle sculpté (matière, bannière, nom gravé, couronne de la première) ;
- montée d'une stèle qui en dépasse une autre : animation courte ou 3 images ;
- si les stèles restent banales, le dire et pousser B ou C. B et C restent dans la page.

Les stèles actuelles sont de simples boîtes à face peinte : à remplacer. Piste, non commencée :
- un modèle Blockbench taillé, dans la famille du trône en lames ; socle fixe devant, fût qui coulisse hors du sol, donc un seul modèle pour toutes les hauteurs ;
- tête : bannière et nom en grand, lisibles depuis l'entrée ; socle : rang et Influence, lisibles de près ;
- cinq places fixes de chaque côté du trône, en arc ; la couronne passe d'une stèle à l'autre lors d'un dépassement.

## Reste à faire
1. Modéliser la stèle, l'intégrer à `classement.py`, préparer les 3 images de la montée.
2. Relancer dans l'ordre `trones.py`, `interieur.py`, `classements.py`, `cite.py`, `plans.py` (il écrit `lot.json`), puis `rendre.sh lot.json`.
3. Relire chaque image en gros plan, dos compris. La porte secrète apparaissait comme un trou noir à droite de l'estrade : `palais.py` a été retouché, à vérifier.
4. Construire la page avec `page.py` (jamais lancé), y ajouter les images de A, vérifier les cotes citées (hauteur au-dessus du plus haut pilier : 17 blocs, pas 18 ; largeur libre du duel, piliers déplacés).
5. L'envoyer à Duncan : quatre choix (silhouette, plan, trône, classement).
6. Fermer la vue hors écran `v1` dans Blockbench.

À la reprise finie, supprimer ce fichier ou le réduire à ce qui sert encore.
