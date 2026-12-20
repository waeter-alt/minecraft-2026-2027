# Réseau magique : les cercles

Un cercle s'ouvre au-dessus du toit que les objets quittent, son jumeau au-dessus de celui où ils arrivent. Le serveur
n'envoie qu'un paquet par transfert (`MagicTransferPayload`), le client joue toute l'animation (`client/warehouse/`).
Les huttes passent chacune leur tour dans la période de balayage (`SweepRota`). Image : `tools/gen_cercle_magique.py`.

- **Jour** : un disque violet sombre passe sous les traits, sinon leur lumière se perd dans le ciel. Rien la nuit.
- **Loin** (fondu entre 50 et 140 blocs) : dessin plus gras, plus grand, dressé vers l'œil, avec une colonne de lumière ;
  la brume ne l'efface qu'au-delà de la distance de rendu.
- **Shaders** : la lumière se dessine à `AFTER_PARTICLES`. Plus tôt, Solas repeint son ciel et sa brume par-dessus et
  les cercles disparaissent. Toujours vérifier avec Solas.
- **Objets** : au-delà de 20 blocs, seulement les faces utiles, en un seul lot.

## Mesures du 2026-12-20 (30 huttes, 10 livraisons toutes les 10 s, 3 passes, même séance)

`bash tools/reseau_banc.sh mesure <nom>` sous `heavy.sh`. Les mesures ci-dessous ajoutent `solas.txt` aux
`configs/` du banc pour avoir trois passes avec Solas.

| | Repos | Comètes | Cercles |
|---|---|---|---|
| Paquets/s par joueur | 0 | 954 | 4 |
| Octets/s par joueur | 0 | 55 957 | 249 |
| Pic du réseau sur le serveur, médian / max (ms) | 0,04 / 0,12 | 1,43 / 3,05 | 0,23 / 0,54 |
| Réseau, moyenne par tick (ms) | 0,003 | 0,015 | 0,021 |
| Image, processeur, entrepôt (ms), sans / avec Solas | 1,00 / 1,66 | 0,99 / 1,70 | 1,08 / 1,81 |
| Image, processeur, vue du ciel | 0,73 / 1,42 | 0,72 / 1,41 | 0,79 / 1,53 |
| Image, processeur, de loin | 0,60 / 1,17 | 0,61 / 1,21 | 0,62 / 1,22 |
| Image, carte graphique, entrepôt | 1,22 / 1,77 | 1,23 / 1,81 | 1,24 / 1,84 |
| Tick du client, entrepôt | 0,72 / 0,56 | 0,70 / 0,52 | 0,73 / 0,54 |

Ce que ces chiffres mesurent : « pic » est le pire tick du réseau seul (`MagicNetwork.lastTickNanos`) par tranche de
10 s, pas le tick entier ; les octets sont comptés après encodage, avant compression ; le temps d'image est celui du fil de
rendu, sans le tick du client, mesuré à part ; le décodage des paquets n'est compté nulle part.
