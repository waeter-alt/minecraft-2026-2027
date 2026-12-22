# Retours 1, point 9 : la jauge d'Influence

Conception : `conception.md`, §C.2 et §D.9.

## Ce qui est fait

- **Jauge** (`client/arena/InfluenceGauge`) : remplace la plaque « +N » du haut à gauche, à la même place, sous les bonus. Plaque de velours violet, étoile d'Influence, chiffre de la session, et une barre de 2 px sous le chiffre. Hauteur 18 px (16 pour les bonus), elle suit l'échelle GUI comme le reste du HUD PvP (taille de l'échelle 2 au-dessus). `ArenaHudLayer.topLeft` ne fait plus que l'appeler, et donne à `GimmickHudLayer.cover` le rectangle des bonus et de la jauge (plus 1 px pour le tremblement).
- **Capture calculée chez le client.** Aucun changement réseau : la jauge lit les objectifs déjà reçus (`ArenaGimmickPayload` : position, `progress`, `contested`, `holderName`, et `rayon` dans le détail). Le joueur capture s'il est dans le rayon d'une colline ouverte (pas en attente), non contestée, que personne ne tient ou que son camp tient (`ObjectiveHud.ownSide`). La hauteur d'une colline n'est pas envoyée : on prend 1 bloc sous le centre à 4 au-dessus (le serveur fait 1 sous le centre à `hauteur`). Entre deux paquets (un par seconde pendant une capture), la valeur est prolongée au rythme des deux derniers, au plus 1,2 s, puis lissée à chaque image.
- Pendant la capture : la barre se remplit en doré, la plaque tremble de ±1 px de plus en plus vite, le chiffre clignote doré (4 fois par seconde).
- **Gains envoyés par le serveur.** `ArenaScoring` envoie au seul joueur payé un `ArenaFxPayload` canal `influence`, sorte = source, force = montant, **après** `Influence.add` et après le nouvel état du HUD : au kill (`prime` pour une interruption de série, `serie` pour un kill à partir de 3 d'affilée, sinon `kill`) et à l'objectif (`objectif`). Rien pour un montant nul. `GimmickFx.handle` aiguille ce canal vers la jauge. Les montants ne changent pas.
- **+N volants** : de la couleur de la source (blanc kill, doré prime, orange série, vert objectif), ils partent à droite du viseur et volent en 0,8 s (accélération, rétrécissent de 1,6 à 0,8) vers la droite de la jauge, à 120 ms d'écart, 4 au plus à l'écran (les suivants s'ajoutent au dernier parti). La trajectoire monte vers la jauge depuis le bas et arrive à droite de la colonne des bonus : elle n'y entre jamais. À l'arrivée : éclat blanc qui s'efface en 300 ms, son `arene.influence.gain` (plus aigu pour un gros gain), et le chiffre défile de l'ancienne à la nouvelle valeur en 0,6 s. Le chiffre affiché ne compte un gain qu'une fois arrivé, et ne redescend jamais pendant qu'un +N vole.
- **Correction au passage** : un objectif payé ne mettait pas à jour le chiffre d'Influence du HUD (seul le kill renvoyait l'état). `ArenaScoring.objective` renvoie maintenant l'état du HUD au joueur payé.

## Preuves

- GameTest `ArenaInfluenceGainTests.aKillSendsTheInfluenceGain` : un premier kill envoie au seul tueur un gain `kill` du montant payé (kill + premier sang) ; un objectif envoie un gain `objectif` exactement quand il paie ; interruption → `prime`, série → `serie`, double kill hors série → `kill`.
- UiShot : `screen=arene-hud-influence` donne trois captures, `arene-hud-influence-repos`, `arene-hud-influence-capture` (colline à soi à 60 % autour du joueur, calculée par le vrai chemin client) et `arene-hud-influence-gains` (deux +N en vol, éclat, chiffre qui défile). `arene-hud-complet` montre maintenant 5 bonus au-dessus de la jauge, avec deux +N en vol. Horloge de la jauge figée pendant ces captures.

## Écarts et ce qui n'est pas prouvé

- Toute l'Influence de l'arène passe par `ArenaScoring` (la prime sur le meneur, `ArenaBounty`, et les récompenses de série ne versent rien à part) : chaque gain est donc montré.
- Le rythme, la lisibilité du vol et le son ne se jugent qu'en jeu, par un humain.
- L'étiquette d'un 5e bonus dans `arene-hud-complet` (`peau_de_fer`) prend l'icône par défaut tant que le point 10 n'a pas ajouté son effet.

## Résultat des preuves (2026-12-11)

- GameTests : un passage, 325 tests requis verts, `aKillSendsTheInfluenceGain` compris (l'objectif y a payé 7 : la branche « objectif » est bien exercée).
- UiShot (`SandboxV2`, client caché) : `arene-hud-influence-repos`, `-capture`, `-gains` aux 3 tailles, 0 ligne `!`. `arene-hud-complet` : 0 ligne `!` à `1553x1011@4` et `@2` ; à `854x480@2`, 5 lignes `on item` : l'annonce « PENTAKILL » passe sur le coffre de la pastille de prime (`BountyHud`), placée à droite sous la pile du centre. Ni la jauge ni les +N n'y sont mêlés ; l'annonce et la prime ne sont pas dans les fichiers de cette tâche, c'est à reprendre au contrôle d'intégration.
