# Défense automatique d'une ville attaquée

Une ville attaquée place ses gardes elle-même. Aucun réglage, aucune touche, rien n'est sauvegardé.

| Phase | Ce que font les gardes | Passe à la suivante quand |
|---|---|---|
| `RASSEMBLEMENT` | derrière la porte ou le mur visé : légionnaires à 4 et 6 blocs de l'axe du mur, archères à 10 et 12. Sans muraille : à mi-chemin de l'étendard et de l'hôtel de ville, dans la ville | les troupes partent à l'assaut |
| `TENIR` | mêmes postes ; un légionnaire poursuit à 8 blocs de son poste au plus et ne sort jamais tant que le mur tient ; sans muraille, voir « Sous les flèches » | le dernier bloc de la brèche est tombé |
| `BRECHE` | les légionnaires bouchent le trou (laisse de 12 blocs), les archères tirent de l'arrière | la ligne cède |
| `REPLI` | tous autour de l'hôtel de ville (laisse de 16 blocs, sauf contre une archère) ; sans retour | l'assaut finit |

La ligne cède :

- **dès que la moitié des gardes présents au début de l'assaut est tombée** (légionnaires, archères et renforts d'alliées confondus ; 2 sur 4, 3 sur 5, 1 sur 2), sans délai : dans une petite garnison, cinq secondes de plus et il ne reste personne. Un garde seul ne se replie pas : quand il tombe, il n'y a plus personne ;
- ou quand elle est débordée : assaillants à plus de 12 blocs à l'intérieur ≥ max(3, le quart des envoyés), pendant 5 s, au moins 20 s après la brèche.

En repli, les gardes courent et ne se retournent pas : ils ne se battent de nouveau qu'une fois passés à 10 blocs des murs de l'hôtel de ville.

**Sous les flèches.** Une archère tire à 16 blocs, à 24 dès le niveau 3, plus loin que la laisse d'un légionnaire. Elle se charge donc :
- en repli, dès que ses flèches atteignent le poste du garde ou le tour de l'hôtel de ville ;
- sur la ligne, sans muraille ou une fois la brèche ouverte, quand il ne reste plus de légionnaire en face : avant, la ligne se garde pour lui ;
- une archère de la ville touchée de plus loin que son arc ne porte prend le poste libre le plus proche d'où elle peut répondre.

## Les deux signaux

| | Formation | Repli |
|---|---|---|
| Quand | les postes viennent d'être donnés | la ligne vient de céder |
| Son | cor du jeu `goat_horn.sound.1` : court (2,5 s), monte d'une octave | `goat_horn.sound.5` : long (7,5 s), descend |
| Dans le monde, 5 s | un rai de lumière sur chaque garde, des vagues au sol qui partent des rangs | le même rai, des vagues qui se resserrent sur l'hôtel de ville, une colonne au-dessus de lui |
| Membre de la ville attaquée | « Tes gardes se mettent en formation » | « Repli des troupes en défense de l'hôtel de ville » |
| Son alliée | « Les gardes alliés sont en formation » | le même |
| L'attaquant et ses alliées | « Les gardes ennemis sont en formation » | « Les gardes ennemis se replient sur l'hôtel de ville » |

- Un membre de la ville attaquée les reçoit où qu'il soit dans ce monde ; les autres à 160 blocs du front ou de l'hôtel de ville au plus. Qui n'a pas de camp ne reçoit rien. L'attaquant apprend la formation quand la moitié des gardes est en place, ou quand il approche : contre la rivale du tuto, en arrivant devant la ville.
- Une fois par joueur et par signal, même s'il se reconnecte. Un joueur absent au moment du signal le reçoit s'il revient dans les 15 s.
- Bleu pour son camp, rouge pour l'autre (`Camps`).
- Le serveur n'envoie qu'un message par joueur (`war/SignalDefense`, `SignalDefensePayload`) : son, lumière et bandeau sont faits par le client (`client/war/SignalDefenseFx`, `BandeauGuerre`, le bandeau des portes qui se ferment). Le bandeau prend son tour avec ceux du tuto ; un nouveau signal remplace le précédent. Il passe sous les barres de la bataille et à côté ou en dessous de la carte du tuto ; elle ne s'efface (5,5 s) que si l'écran n'a pas la place des deux.

**Quand elle commence** : 60 s avant l'arrivée des troupes dans une guerre ; dès que le terrain de la rivale du tuto est chargé, après « Attaquer » (ils y attendent le joueur sans limite de temps, sans manger : ils sont nourris quand l'assaut part) ; à l'apparition des troupes quand rien ne les annonce (attaque de la rivale, « Faire arriver », `/war assaut-de`) : elles restent alors 15 s en rangs, chronomètre arrêté. Les contingents des alliées arrivent au même moment. `WarAssaults.launch`, le lancement immédiat des tests, ne fait pas attendre les troupes.

## Le code

- `war/DefenseVille` : tout. Une instance par ville attaquée, créée par `WarMarches` (marche) ou `WarAssaults.lancer` (sinon), fermée par `WarAssaults.end`, par le retour d'une marche, ou par elle-même si plus rien ne la justifie.
- Un poste n'est donné que sur un sol où l'on tient debout et que l'on atteint à pied depuis l'hôtel de ville. Ce terrain est lu 400 cases par tick au plus.
- Les marches demandées aux gardes passent par une file : 4 par tick, toutes villes confondues. Les poursuites en combat restent celles de MineColonies.
- Un garde qui n'arrive pas à son poste en essaie un autre, un seul. Immobile sans combat depuis 10 à 15 s, il y est posé si aucun joueur ne le voit ; depuis 20 à 24 s, il y est posé même sous les yeux d'un joueur : un défenseur se tient souvent à côté de lui. Une cible hors d'atteinte est laissée 10 s ; la troisième ne retarde plus la remise en place.
- Un monde sans aucun joueur arrête ses créatures au bout de 15 s : `ZoneDeBataille` le tient éveillé dès le rassemblement, sinon les gardes ne bougent qu'à l'arrivée des troupes.
- Plus de gardes que de places : ils se serrent, aucun ne reste sans poste.
- En face, les troupes ne poursuivent personne derrière un mur debout (`WarAssaults.derriereLeMur`) : elles le percent. Devant une muraille ouverte, qui n'a pas d'intérieur, le mur compte s'il coupe la ligne droite entre la troupe et sa cible. Une archère tire encore par-dessus quand elle voit sa cible.
- Journal du serveur : lignes `[défense]`.

## Les deux mixins, et comment les retirer

L'IA des gardes est celle de MineColonies. Deux mixins lui font respecter un poste, et posent une seule question : `DefenseVille.ordre(garde)`. Sans poste, la réponse est `null` et ils rendent la main à la première ligne.

| Classe (`mixin/defense/`) | Cible | Ce qu'elle change, pour un garde à un poste |
|---|---|---|
| `GardeEnDefenseMixin` | `AbstractEntityAIGuard` | ni ronde, ni fuite, ni repas ; une cible hors de la laisse est refusée |
| `CibleEnDefenseMixin` | `RangerCombatAI` | l'archère ne s'approche pas et ne recule pas |

Pour les retirer (montée de MineColonies, doute sur un bug de garde) :

1. supprimer le dossier `src/main/java/fr/kodistan/interregne/mixin/defense/` ;
2. supprimer `src/main/resources/interregne.defense.mixins.json` ;
3. supprimer le bloc `[[mixins]]` de `${mod_id}.defense.mixins.json` dans `src/main/templates/META-INF/neoforge.mods.toml`.

Le mod compile et tourne sans eux : les gardes marchent encore vers leur poste, mais leur IA les en détourne aussitôt (ronde, poursuite). Essai fait le 2027-01-01 sur la suite entière (1034 GameTests, un passage) : six essais de `DefenseTests` échouent alors, `horsAssautLeGardeEstCeluiDeMinecolonies`, `soixanteGardesSansGel`, `lesTroupesAttendentEnRangs`, `sansMurailleEtMurPoseALaMain`, `rassemblementBrecheRepliPatrouille` et `gardesCoincesRemisALeurPoste`. Deux autres ont échoué ce jour-là, `unSoldatTueNeLaisseRien` et `lesBonusNAtteignentQueLesEnnemis` : rejoués seuls, ils passent trois fois sur trois sans les mixins comme avec, ils échouent parfois au hasard. `lesRenfortsSeulsBattentLesGardes` échoue certaines fois seulement. Pour supprimer toute la défense, retirer aussi les appels à `DefenseVille` dans `WarMarches` et `WarAssaults`, et rendre `AllyAid.onAssault` à `WarAssaults.lancer`.

## Preuves

- GameTests `DefenseTests` : phases sur une ville murée, sans muraille, mur posé à la main par un joueur, fin au chronomètre, ville abandonnée, arrêt du serveur, garde mort, garde déchargé puis rechargé, renforts d'une alliée (un poste chacun, puis retour si la marche est annulée), gardes coincés dans un trou, plus de gardes que de places, muraille fermée et muraille ouverte sous les flèches.
- `horsAssautLeGardeEstCeluiDeMinecolonies` : une ville en paix pendant une guerre ailleurs. Chaque règle que les deux mixins changent y est demandée à un garde sans poste (ronde, poste fixe, laisse, repas, fuite, soin, archère qui s'approche et qui recule) ; chacune, forcée exprès, fait échouer le test.
- `soixanteGardesSansGel` : 64 gardes contre 24 troupes. Les chemins sont comptés sur les gardes, quel que soit celui qui les demande : 4 par tick au plus dès qu'ils ont un poste, 32 au combat (16 à 30 relevés). Avant les postes et une fois l'assaut battu, ils font la ronde de MineColonies, qui peut en demander 60 d'un coup (1 ms de tick). La défense n'a droit qu'à un tick de plus de 25 ms, et à aucun de plus de 50 ms ; son pire tick est celui où elle donne les 64 postes : 3 à 10 ms dans la suite entière, 18 à 31 ms quand l'essai tourne seul, 46 ms une fois sur une machine chargée. Le tick du serveur est compté en temps processeur : la charge de la machine n'y entre pas.
- `tools/guerre_simple.sh` : la bataille entière ; `DEROULE=tools/guerre_simple/redemarrage.txt` : vrai arrêt du serveur en plein assaut. Voir [outils-de-test.md](outils-de-test.md), §4 quinquies.
