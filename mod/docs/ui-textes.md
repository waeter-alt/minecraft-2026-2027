# Textes dans les interfaces : le contexte implicite

S'applique à tout écran, HUD, carte de tuto, infobulle ou bandeau du mod, qu'il soit neuf ou retouché. Établi avec Duncan le 2026-12-23, après deux tests notés sur 20 écrans.

## Le principe

Le joueur a déjà utilisé des centaines d'interfaces. Il reconnaît d'instinct un bouton Jouer, un classement (sa ligne surlignée, c'est lui), un prix, une grille de boutique, une barre de progression. Un agent qui écrit un écran l'oublie : il explique tout, comme à quelqu'un qui n'aurait jamais vu de jeu. Le joueur, lui, ne lit pas : il scanne l'écran une demi-seconde et cherche son bouton. Chaque phrase en trop noie celle qui compte.

## La règle : deux questions par texte

1. **Sert-il la décision que le joueur prend sur cet écran, maintenant ?**
2. **Peut-il l'apprendre en le faisant, sans que ça lui coûte ?**

On garde si la réponse est **oui à la 1 et non à la 2**. Sinon, on coupe.

Le critère n'est **pas** « est-ce nouveau, est-ce à nous ». La description d'un bâtiment qu'on va poser se garde, qu'il s'agisse de notre Mine à couronnes ou d'un poulailler MineColonies : on s'engage, il faut savoir à quoi il sert, et un débutant comme un joueur d'élite en ont besoin. Les règles d'un mini-jeu se coupent, même s'il est à nous : on apprend en jouant, et se tromper ne coûte rien.

« Coûter », ce n'est pas que des couronnes : c'est aussi du temps (rester bloqué sans savoir pourquoi), l'accès à une fonction (une touche qu'on ne découvrira jamais) ou la certitude d'un état (« est-ce que c'est réglé ? »).

## Toujours garder

Ce n'est pas de l'explication, c'est de la navigation.

- **Les intitulés de section courts** (« PRIX », « DÉBLOQUE », « BOURSE ») : des repères pour l'œil. On coupe des phrases, jamais des repères.
- **La description de ce qu'on va poser, acheter ou engager**, au moment du choix.
- **La raison d'un blocage et son remède** (« L'Hôtel de ville est au niveau 1 : améliore-le d'abord »), même si un bouton gris dit « requis » ailleurs.
- **Les portes vers des fonctions cachées** : touches (« H commandes », « Molette : zoom »), tiroirs (« Raccourcis »).
- **La confirmation d'un état invisible ailleurs** (« Une arrivée est réglée »).
- **Dans les outils d'expert rares** (écrans `/admin`, op-only) : les précisions, ce que fait une action lourde, les contraintes de formulaire (« 60 lettres au plus », « facultatif »). On les ouvre rarement, et chaque bouton a de grosses conséquences.

## Toujours couper

- **Ce que l'écran montre déjà** : deux compteurs identiques, « Ton meilleur 276 » à côté d'un classement où ta ligne est surlignée, une ligne qui redit « Ta place : 1 sur 2 », un nom écrit deux fois, « Il te restera 10 950 ».
- **La narration sur le menu** : la description d'une catégorie (« Les piliers de la ville : … »), « siège de la ville », « aucun bâtiment sans ouvrier, aucune doléance » après « Tout va bien ».
- **Les règles d'un mini-jeu**, le barème des points, ce qui est prêté pour la partie. Si une commande sert pendant la partie (« Maj : abandonner »), elle va dans le HUD de la partie, pas dans le menu.
- **Les récompenses détaillées à l'avance** (« 20 couronnes par point d'avance, 100 au plus ») : le joueur les découvre en jouant.
- **Les détails qui ne servent à aucune décision** : la longueur d'une muraille, la robe d'un cheval, « Hauteur : +1 · 63 blocs » quand l'aperçu le montre, un compteur « Déjà soignés ».
- **Les libellés évidents** : « Inventaire » au-dessus d'une grille d'inventaire, « Prend → Donne » quand une flèche suffit, « Valide ici, ou appuie sur Entrée » sur un bouton vert.
- **Ce que l'appartenance implique déjà** : « Vous partagez tout : bâtiments, trésor… » dans la liste des membres d'une ville. Un avertissement utile va au moment de l'engagement (la confirmation d'invitation), pas sur l'écran de consultation.

Pas d'infobulle « ? » de secours pour y ranger ce qu'on a coupé : une infobulle, c'est le même bruit, juste caché.

## Cas d'école

- **Maître du tir.** On garde le bouton « Jouer » (prix dedans) et le classement. On coupe le bloc des règles (arc prêté, 3 s de préparation, barème des cibles), « Record / Ton meilleur » (ligne 1 et ligne surlignée du classement) et l'encart des couronnes gagnées.
- **Catalogue.** On garde la description du bâtiment sélectionné et « PRIX ». On coupe la description de la catégorie et le compteur « 7 / 8 débloqués · 10 / 52 en tout ».
- **Salle des portails.** On coupe l'encart « Les portails » qui explique le fonctionnement, et la ligne qui redit la place dans la file.
- **Fiche de monture.** On coupe « Ta monture », le nom affiché une deuxième fois sous le cheval, et la robe.
- **Intendance du serveur, onglet Guerres.** Rien à couper : outil d'expert, chaque précision compte.

## Avant de dire qu'un écran est fini

Dans la boucle de captures UiShot (`outils-de-test.md`, section 3) : relire chaque texte de la capture avec les deux questions, puis couper avant de montrer quoi que ce soit. Un écran sans aucune coupe est un résultat normal : on ne coupe pas pour avoir coupé.
