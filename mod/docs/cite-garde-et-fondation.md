# Terres de la cité impériale et limites de fondation (pretest-complet, décembre 2026)

## Terres de la cité (`cite/CiteGarde`)

Source : la zone de la cité sauvegardée (`Empire.cityZone`, la même que la musique : murs, tours, barbacane, début du pont), élargie de `cite.marge` blocs (120 par défaut : talus, fleuve, berges). Pas de colonie MineColonies : la cité n'est la ville de personne.

Dedans, **sauf Intendant (tout mode de jeu) ou opérateur en créatif** :

| Refusé | Comment |
|---|---|
| Casser, poser (y compris tout bloc changé par un objet : briquet, cire, poudre d'os…) | `BreakEvent`, `EntityPlaceEvent` |
| Seaux, bateaux, wagonnets, œufs, cadres, tableaux, porte-armures, laisses, cristaux de l'End | `RightClickItem` / objet refusé au clic sur un bloc |
| Piétiner, labourer, écorcer, aplanir | `FarmlandTrampleEvent`, `BlockToolModificationEvent` |
| Ouvrir un conteneur **vanilla** du décor, vider un pot, prendre le livre d'un pupitre, éditer un panneau, manger un gâteau, régler un bloc musical ou un répéteur… | `RightClickBlock`, liste `CiteGarde.decorFige` |
| Frapper, vider ou tourner un cadre, casser ou dépouiller un porte-armure, frapper, attacher, tondre ou monter un animal qui n'est pas à soi, toucher un PNJ | `AttackEntityEvent`, `EntityInteract(Specific)`, `ProjectileImpactEvent`, dégâts |
| Combat entre joueurs (l'un des deux dans les terres) | dégâts annulés, sauf `cite.citePvp = true` |

Pour tout le monde : explosions et feu sans effet sur les blocs (le feu s'éteint à son premier tic ; un feu sur netherrack reste allumé sans s'étendre : `CiteFireBlockMixin`), aucun monstre n'apparaît (sauf commande ou œuf) ni ne dégrade, aucun piston du dehors ne pousse dedans, la lave et l'eau ne changent aucun bloc, aucune ville ne revendique un tronçon qui touche les terres (`ChunkClaimCiteMixin`).

Reste permis à tous : portes, trappes, portillons, boutons, leviers, cloches, lits, tables d'artisanat, coffre de l'Ender, **tout bloc d'un mod** (comptoirs, tableaux, portails, sièges, trône, Table de Liaison, banque, hôtel des ventes, stand de tir, tables du casino, MineColonies), les PNJ et son propre cheval. Message court en barre d'action, au plus une fois toutes les 2 s.

Config serveur (`[cite]`) : `garde` (vrai), `marge` (120), `citePvp` (faux : la cité est la zone sûre décrite par Duncan, faubourgs compris).

## Limites de fondation (`colony/FondationLimites`, `colony/Fondation`)

Config serveur (`[fondation]`), 0 = règle levée :

- `citeExclusion` = 300 : de l'ancre de l'hôtel de ville au **bord** de la cité (zone ci-dessus, sans la marge) ;
- `espacementVilles` = 900 : centre à centre avec toute autre ville ;
- `rayonRoyaume` = 3000 : depuis le centre de la cité.
- **Limite dite au joueur** : pendant le tutoriel, un joueur sans ville qui dépasse `rayonRoyaume` voit un message rouge en haut, puis la marque « Hors de l'Empire » tant qu'il est dehors (`client/tutorial/LimiteEmpire`, `LimiteHud`). Même calcul que le refus (`FondationLimites.horsEmpire`). Rien avant de la franchir, rien une fois la ville fondée ou le tutoriel passé.

Ne s'appliquent **que dans la dimension d'un monde qui a une cité** : monde du tuto, SandboxV2 et mondes de test fondent comme avant. Créatif et Intendants y sont soumis aussi ; une ville déjà fondée n'est jamais touchée.

Où le refus tombe :

1. mode construction : ligne rouge « Trop près de la cité impériale : éloigne-toi encore de 240 blocs. » (idem camp et navire de départ) ; le client connaît la cité et les centres de toutes les villes (`FondationPayload`, à la connexion et à chaque fondation ou suppression) ;
2. serveur, avant toute pose : `SurvivalHandlerMixin` (message rouge, rien n'est posé) ;
3. filets : `GetColonyInfoMessageMixin` (clic sur un hôtel de ville posé autrement) et `CreateColonyMessageMixin` envoient notre fenêtre de refus (`RefusFondation`), qui ramasse le bloc.

## Tuto

Au premier login sur le vrai monde, le joueur apparaît dans la cité. Tant qu'il est à moins de `citeExclusion` du bord, « Fonde ta ville » dit « Sors par le pont-levis, au sud, puis éloigne-toi encore de N blocs. » (puis « Éloigne-toi encore de N blocs. » passé le pont), la flèche dorée vise le bout du pont puis un point permis droit devant, et le geste de la baguette se tait. Tout se recalcule à chaque image : rien n'est retenu, une déconnexion en route ou un second joueur (qui a déjà une ville) ne change rien.

## Tests

- JUnit : `FondationLimitesTest` (299/300, 899/900, 3000/3001, sans cité, chemin de sortie), `RefusFondationTest`, `ConseilsChoixTest.carteSortieDeLaCite`.
- GameTests `CiteGardeTests` : chaque refus et son témoin (dehors, ou Intendant), et les trois chemins serveur de la fondation à 299 blocs, en survie et en créatif, Intendant compris.
