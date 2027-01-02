## Ce qui est mesuré, et comment

- **Sorts et flèches : mesure directe.** Un joueur de test qui porte le build lance chaque sort par le même chemin que la touche d'un joueur, à 2, 4,5 et 8 blocs ; on garde la distance qui fait le plus mal. Chaque touche est ensuite redonnée, même source et même force, à un joueur qui porte vraiment chacun des 16 builds. Le contrôle en bas de page compare ce rejeu à de vrais lancers.
- **Coups d'arme : produit de deux mesures.** Le GameTest donne le dégât d'un coup plein de l'arme contre chaque armure, le vrai client donne la force de chaque coup de l'enchaînement Better Combat. Deux cases sont contrôlées en direct (`essais-client.md`).
- **Cible** : 20 points de vie, immobile, sans soin, sans sort de défense ni bonus. C'est donc le **meilleur cas** de l'attaquant : un sort qui dure (hydre, mur, tempête, blizzard, élémentaire) suppose que la cible y reste jusqu'au bout.
- **Sort bref** : ses dégâts tombent en une seconde au plus. C'est lui qu'il faut lire pour un duel où chacun bouge.
- **Écarté et mesuré à part** : coups critiques, esquive, bonus des builds.
- Mesuré hors de l'arène, entre deux équipes ennemies : l'arène n'ajoute rien aux dégâts, sauf le métal brûlant de l'arène du Feu.
- Dégâts « avant armure » : ce que le coup vaudrait sur un joueur sans armure. 2 dégâts = 1 cœur.
- **Les sorts ignorent l'armure.** Un sort de 10 fait 10 sur les 16 builds : ses colonnes se ressemblent donc presque toutes. Coups d'arme, flèches et techniques d'arme passent par l'armure : 10 font 9,2 sur un mage ou un prêtre, 8,0 sur un archer, 7,2 sur un voleur, 4,0 (niveau 1) ou 3,3 (niveau 2) sur un paladin ou un guerrier.
- **Limites.** Une flèche tire son dégât au hasard (20 flèches par armure et par niveau) : « 1 à 2 » va de la plus forte à la plus faible. Au niveau 2, sur un mage, un archer ou un voleur, 6 à 12 flèches sur 20 éliminent en un coup. Un sort qui vise seul (hydre, blizzard, projectiles) varie de quelques pour cent d'un lancer à l'autre. Les Projectiles arcaniques n'ont pas touché la cible immobile à 4,5 blocs (touchée à 2 et 8) ; la cause n'est pas connue.
- **Écart non expliqué.** Le Barrage arcanique rejoué fait 134, le même lancé pour de vrai sur un Givre Ricochet n'en fait que 88 (21 touches sur 30), à deux passages de suite. Un lancer élimine dans les deux cas, mais le temps « entre l'appui et la mort » de ce sort est à prendre avec réserve.

