# Piller une caravane, et se venger

Code : `commerce/Pillages` (qui peut, ce qui est gardé, le droit de revanche), `commerce/Contracts` (les coups et le butin), `commerce/EntEscorte` (l'escorte). Tests : `dev/gametest/PillagesTests`.

## Qui peut piller

Aucune guerre n'est nécessaire. Frapper la caravane ou son escorte est refusé, avec la phrase au-dessus de la barre d'objets, dans ces cas :

| Cas | Phrase |
|---|---|
| le jeu est en pause | celle de la pause |
| joueur sans ville | « Il te faut une ville pour piller une caravane. » |
| membre de la ville vendeuse ou acheteuse | « Cette caravane est à ta ville. » |
| sa ville est alliée à la vendeuse ou à l'acheteuse | « X est ton alliée : romps d'abord l'alliance. » |
| sa ville est sous bouclier | « Ta ville est protégée : tu pourras piller dans N min. » |
| sa ville est en tuto | « Finis d'abord le tutoriel : tu pourras piller ensuite. » |
| la vendeuse ou l'acheteuse est sous bouclier | « X est protégée encore N min. » |
| la vendeuse ou l'acheteuse est en tuto | « X est encore dans le tutoriel : sa caravane est protégée. » |

- **En tuto** : le parcours de la ville n'est pas fini et au moins un de ses membres le suit encore. Si tous l'ont passé, la ville n'est plus protégée et peut piller : sinon elle resterait hors d'atteinte pour toujours.
- Ces refus valent aussi entre deux villes en guerre.
- Sur les terres d'une ville, les droits de MineColonies s'appliquent en plus : ils refusent les coups et l'arc à un étranger. Une caravane se pille sur la route.

## L'escorte

- Elle laisse passer tout le monde, même qui aurait le droit de piller.
- Elle riposte dès qu'un coup permis touche la caravane ou un soldat. Tant qu'un soldat vit, la bête et son conducteur ne peuvent pas être blessés.
- Elle attaque à vue un joueur d'une ville en guerre avec la vendeuse ou l'acheteuse, s'il a le droit de piller.
- Elle abandonne un ennemi à plus de 32 blocs, et la caravane repart.

## Le butin

Inchangé : les caisses ou les objets transportés tombent au sol, le reste (séquestre, parts déjà livrées) est réglé comme avant.

## Ce qui est gardé

`Pillages.all()` : ville pillée, ville et joueur pilleurs (identifiant et nom du moment), caisses ou objets perdus, heure réelle. Les 200 derniers. Aucun écran ne les montre encore : c'est la donnée de la future notification.

- **Ville pillée = celle qui perd la marchandise** : la vendeuse pour un contrat entre villes ou une vente à l'Empire, l'acheteuse au retour d'un achat à l'Empire.
- Caravane vide (retour de vente, aller d'achat), ou perdue sans qu'un joueur l'abatte : rien n'est gardé, aucun droit de revanche.

## La revanche

- La ville pillée peut attaquer la ville du pilleur **une fois** sans payer l'Influence, pendant `caravanRevengeSeconds` (3600 s). La route de guerre reste payante si elle manque.
- Un second pillage relance l'heure, il n'ajoute pas une seconde attaque.
- `PrixAttaque` lit le droit, « Attaquer » le consomme, une guerre annulée (`Guerres.annuler`) le rend avec le temps qu'il lui restait au départ des troupes.
- Le bouclier du pilleur bloque la revanche tant qu'il dure.
- La pause du jeu décale la fin du droit. Une ville supprimée ou abandonnée est oubliée, des deux côtés.
- L'attaque gratuite de l'Intendance ne consomme pas le droit.
