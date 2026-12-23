# Réseau magique : les cercles

Un cercle s'ouvre au-dessus du toit que les objets quittent, son jumeau au-dessus de celui où ils arrivent. Le serveur
n'envoie qu'un paquet par transfert (`MagicTransferPayload`), le client joue toute l'animation (`client/warehouse/`).
Les huttes passent chacune leur tour dans la période de balayage (`SweepRota`). Image : `tools/gen_cercle_magique.py`.

- **Chacun son tour** (`CircleTurns`) : au plus `circlesAtOnce` huttes d'une ville ont leur cercle ouvert (3 par défaut,
  réglage serveur), plus celui de l'entrepôt. Le serveur choisit, tous les joueurs voient la même chose. Seul ce qui est
  montré attend : les objets circulent au même rythme, et dans une ville très active un cercle peut s'ouvrir bien après
  le vrai transfert. La hutte qui attend depuis le plus longtemps passe la première.
- **Couleur** (`CircleTint`) : celle de la ville (`ColonyColors`), ramenée à ce qui se voit de jour et de nuit, calculée
  une fois par couleur. Violet tant qu'elle n'est pas connue. La texture est blanche, traits et lueur séparés.
- **Jour** : un disque sombre de la même teinte passe sous les traits, sinon leur lumière se perd dans le ciel ; les
  teintes proches du ciel ont une lueur plus foncée.
- **Loin** (fondu entre 50 et 140 blocs) : toujours à plat, plus grand, dessin plus gras, et une large lueur monte du
  bord. Pas de colonne étroite : vue de côté, elle faisait une croix avec le cercle.
- **Shaders** : la lumière se dessine à `AFTER_PARTICLES`. Plus tôt, Solas repeint son ciel et sa brume par-dessus et
  les cercles disparaissent. Toujours vérifier avec Solas.
- **Objets** : au-delà de 20 blocs, seulement les faces utiles, en un seul lot.

## Mesures du 2026-12-20 (30 huttes pleines, 10 livraisons toutes les 10 s, 3 passes, même séance, rien d'autre en cours)

`bash tools/reseau_banc.sh mesure <nom>` sous `heavy.sh`. Les mesures ci-dessous ajoutent `solas.txt` aux
`configs/` du banc pour avoir trois passes avec Solas.

| | Repos | Comètes | Cercles |
|---|---|---|---|
| Paquets/s par joueur | 0 | 954 | 0,5 |
| Octets/s par joueur | 0 | 55 956 | 31 |
| Pic du réseau sur le serveur, médian / max (ms) | 0,04 / 0,10 | 1,36 / 5,60 | 0,23 / 0,60 |
| Réseau, moyenne par tick (ms) | 0,003 | 0,016 | 0,024 |
| Image, processeur, entrepôt (ms), sans / avec Solas | 0,97 / 1,67 | 0,98 / 1,68 | 1,01 / 1,70 |
| Image, processeur, vue du ciel | 0,72 / 1,41 | 0,73 / 1,44 | 0,76 / 1,47 |
| Image, processeur, de loin | 0,60 / 1,20 | 0,60 / 1,23 | 0,62 / 1,21 |
| Image, carte graphique, entrepôt | 1,24 / 1,75 | 1,23 / 1,76 | 1,22 / 1,78 |
| Tick du client, entrepôt | 0,76 / 0,59 | 0,74 / 0,54 | 0,72 / 0,55 |

D'une séance à l'autre, la même scène varie d'environ 0,03 ms par image : l'écart entre comètes et cercles est de cet ordre.
La moyenne du réseau sur le serveur est un peu plus haute (0,008 ms sur un tick de 50), pour des pics bien plus bas.

Ce que ces chiffres mesurent : « pic » est le pire tick du réseau seul (`MagicNetwork.lastTickNanos`) par tranche de
10 s, pas le tick entier ; les octets sont comptés après encodage, avant compression ; le temps d'image est celui du fil de
rendu, sans le tick du client, mesuré à part ; l'encodage et le décodage des paquets ne sont comptés nulle part. Après la mesure, seule
la valeur d'une couleur a changé (lueur de jour des teintes bleues).
