# Équilibrage : points ouverts

Ce fichier liste ce qui est volontairement laissé brut et que Duncan et l'équipe doivent trancher ensemble avant d'ouvrir le serveur.

## À rediscuter à l'équilibrage

### Commerce

- **Prix libres des contrats.** Rien n'empêche un contrat à 1 pièce la caisse, ni à un prix délirant : le vendeur fixe le prix comme il veut (`unitPrice >= 1` seulement). Un joueur peut donc donner des ressources à un allié, ou s'en servir pour déplacer de l'argent. À revoir ensemble : plancher et plafond liés au marché, ou prix libres assumés.
- **Coût et force des escortes.** Défauts de `Config` : coûts 150 / 400 / 900 / 2 000 / 4 500 Couronnes par contrat, payés à chaque fois (rendus seulement si l'offre est retirée avant le départ) ; compositions 2+1, 3+1, 4+2, 5+3, 6+4 (épéistes + archers). Le palier 1 (deux épéistes en fer et un archer) tue un joueur seul en fer en quelques secondes dans le duel de `CommerceTests` : c'est peut-être plus dur que « buter dessus ». Le coût d'un palier 5 est à comparer à la valeur d'une caravane pleine. À régler : PV, armures, dégâts, et si l'escorte doit coûter à chaque trajet ou par contrat.
- **Mule et conducteur protégés.** Tant qu'un soldat de l'escorte vit, la mule et son conducteur ne peuvent pas être blessés : il faut abattre l'escorte d'abord. Les soldats morts ne reviennent pas. À confirmer, ou à remplacer par une protection partielle.
- **Vitesse des caravanes.** `caravanBlocksPerSecond` = 3 blocs par seconde : un trajet de 600 blocs dure 200 secondes. À mettre en regard de la marche d'un joueur (environ 4 à 5 blocs par seconde) pour savoir si on peut rattraper ou devancer une caravane à pied. La caravane s'arrête tant que son escorte se bat.
- **Capacité par niveau du Relais.** Deux contrats en même temps par niveau (2 à 10), et le niveau du Relais plafonne aussi le palier d'escorte (un palier par niveau). Quantité maximale par contrat : 256 caisses. À revoir selon le volume d'échanges attendu.

### Boutiques de la cité

Catalogues et logique : `cite-imperiale-boutiques.md`. Les prix sont dans `mod/tools/gen_boutiques.py`, choisis pour être cohérents entre eux, **sans test de revenu réel**.

- **Échelle des prix.** Armure de début 110 à 220 la pièce, milieu de jeu 580 à 1 180, netherite 2 300 à 4 600 ; armes de fer 120 à 270, diamant 750 à 1 250, netherite 3 100 à 4 700. À comparer avec ce qu'une colonie rapporte par heure : si une armure complète de milieu de jeu s'achète en une soirée, on a trop bas.
- **Légendaire (armes aether et aeternium).** 7 200 à 11 000, une seule en rayon par arme, qui revient 4 heures après la vente. Le serveur peut donc voir passer une arme légendaire par arme et par 4 heures : à resserrer (stock 0 au lancement, ouverture progressive) si c'est trop.
- **Nuitée** à 60 : elle fixe le point de réapparition à l'auberge. Si elle est trop utile en arène ou en donjon, y interdire la réapparition ou la rendre plus chère.
- **Plats et boissons de l'auberge** (22 à 180) : Force I 1 min 30, Absorption II 2 min, etc. Comparer avec les potions de l'apothicaire (50 à 220) pour que l'auberge ne les remplace pas.
- **Butin de donjon non vendu.** Les uniques d'Arsenal et de Jewelry, les reliques, les ensembles et cristaux d'Armory ne sont dans aucune boutique : à confirmer.

### Guerre : assaut

Règles complètes : `assaut.md`. Toutes les valeurs ci-dessous sont des valeurs de départ, choisies sans test en jeu (constantes en tête de `WarAssaults`, `AssaultGoal`, `AssaultRangedGoal`).

- **Chrono.** Départ 8 min, +90 s par bâtiment ou muraille tombé, +30 s par garde tué, plafond 12 min restantes. À regarder : la marche depuis le point de ralliement mange une partie des 8 minutes de départ.
- **Blocage par la garnison.** Un garde fige le bâtiment s'il est à 24 blocs ou moins et a échangé un coup avec une troupe dans les 10 dernières secondes. À regarder : un garde archer posté dans une tour fermée qui tire par une meurtrière se bat, donc il bloque, alors que les légionnaires ne peuvent pas l'atteindre (seules les archères le peuvent).
- **Portées des troupes.** Légionnaire : cherche à 16 blocs, lâche à 32. Archère : cherche à 24, tire à 16, à 24 dès le niveau 3. Aggro partagée : 16 blocs.
- **Garnison figée pendant l'assaut.** Aucun achat de garde tant qu'un assaut vise la colonie.

#### Force des soldats : même niveau, même force

Une troupe qui attaque et un garde qui défend ont les mêmes chiffres à niveau égal (table unique : `war/Force.java`, preuve : `ForceTests`, mesure en bataille : `/war mesure`). Un contingent allié se bat à son niveau d'achat, pas à celui des écoles de la ville qui le reçoit.

| Niveau | PV lég. | Armure lég. | Coup d'épée | PV arch. | Armure arch. | Flèche (base) |
|---|---|---|---|---|---|---|
| 1 | 24 | 4 | 5 | 20 | 2 | 2 |
| 2 | 28 | 8 | 6 | 22 | 4 | 2,5 |
| 3 | 32 | 12 | 7 | 26 | 6 | 3 |
| 4 | 36 | 16 | 8 | 30 | 8 | 3,5 |
| 5 | 40 | 20 | 10 | 34 | 12 | 4 |

- **Flèche.** Les dégâts réels sont la base multipliée par la vitesse de la flèche à l'impact (1,6 au départ). Écart 2,0 des deux côtés ; la visée suit la courbe réelle, pour que 24 blocs soient atteignables.
- **Cadence.** Un coup d'épée toutes les 20 ticks, une flèche toutes les 40. Contre un bâtiment ou un mur, rien ne change : un coup toutes les 10 ticks, et ces flèches-là ne blessent personne.
- **Plafond de MineColonies.** Un habitant ne perd jamais plus de 20 % de ses PV par coup. Ce plafond est levé quand une troupe d'assaut frappe un garde, et seulement là (`PlafondDegatsGardeMixin`).
- **Feu.** Une troupe brûle comme un garde (MineColonies ignorait une partie des brûlures de ses pillards). Les flèches de la tourelle de niveau 5 lui font donc plus mal qu'avant.

Bonus de niveau, les mêmes dans les deux camps. Ils ne touchent ni membre, ni allié, ni habitant de la même ville. Les chiffres sont à confirmer en jeu.

| Bonus | Dès | Effet |
|---|---|---|
| Coup large (légionnaire) | 3 | la cible et 2 autres ennemis à 2,5 blocs d'elle au plus, à 60 % des dégâts |
| Charge (légionnaire) | 5 | élan vers une cible à 4-10 blocs, le coup qui suit la repousse ; une fois toutes les 10 s |
| Longue portée (archère) | 3 | tire à 24 blocs au lieu de 16 ; la hauteur s'ajoute, à tous les niveaux |
| Flèches enflammées (archère) | 5 | 5 s de brûlure, jamais de feu sur les blocs |

Deux exceptions, pour le tutoriel : la ville rivale attaque avec les valeurs faibles de MineColonies, et ses gardes ont 40 PV sans armure.

### PvP et items de donjon

- **Toucher un joueur en plein grappin décroche le grappin (codé dans `GrappinEvenements`).** Pour récompenser l'adresse de celui qui atteint un adversaire en vol, alors que le grappin le rend difficile à toucher : dès qu'un joueur accroché subit des dégâts, **quel qu'en soit le type** (mêlée, flèche, magie, feu, etc.), son grappin se décroche. Pas de distinction par source, c'est plus simple à écrire, à tester et à expliquer aux joueurs. La chute ne compte pas : elle est déjà annulée tant qu'on est tenu par la corde. Un coup totalement absorbé (dégâts à 0 après armure ou bouclier) ne décroche pas. À trancher à l'équilibrage : la règle vaut aujourd'hui aussi contre les monstres et l'environnement, pas seulement entre joueurs ; et il n'y a aucun délai avant de pouvoir relancer un crochet juste après.
