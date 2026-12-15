# Retours 3, critère 9 : quadruplé, quintuplé, sextuplé justes

## Cause

Le tri de `atelier/arenePVP/sorted` avait rangé des « quintuplé » dans `quadruplé*` (on entendait « quintuplé » à 4) et un vrai « quadruplé » dans `_a_verifier/`. Aucun dossier ne portait la clé `penta` que le jeu cherchait à la 5e élimination : silence.

## Ce que dit chaque clip

`python mod/tools/transcrire_annonceuse.py` (faster-whisper `medium`, lecture seule, sous `heavy.sh`). La troisième colonne est la place du clip dans `Annonceuse LoL.wav` : la voix monte les rangs dans l'ordre, à chaque rang les siennes puis les ennemies.

| Clip de `sorted/` | Place | Transcription libre | Mot le plus probable (écart avec le suivant) | Clé |
|---|---|---|---|---|
| `doublée/doublée1.wav` | 52,9 s | Doublée | doublé (+12,9) | `doublee` |
| `doublée/doublée2.wav` | 56,3 s | Doublée. | doublé (+13,2) | `doublee` |
| `doublée/doublée3.wav` | 59,6 s | Doublée. | doublé (+13,0) | `doublee` |
| `doublée_ennemie/doublée_ennemie1.wav` | 62,9 s | Doublée ennemie. | doublé ennemi (+18,5) | `doublee_ennemie` |
| `doublée_ennemie/doublée_ennemie2.wav` | 66,8 s | Doublé ennemi | doublé ennemi (+18,5) | `doublee_ennemie` |
| `triplée/triplée1.wav` | 70,6 s | Triplé ! | triplé (+11,8) | `triplee` |
| `triplée/triplée2.wav` | 74,0 s | Triplé | triplé (+13,5) | `triplee` |
| `triplée_ennemie/triplée_ennemie1.wav` | 77,3 s | Triplé ennemi | triplé ennemi (+15,0) | `triplee_ennemie` |
| `triplée_ennemie/triplée_ennemie2.wav` | 81,3 s | Triplé ennemi | triplé ennemi (+16,0) | `triplee_ennemie` |
| `quadruplé/quadruplé1.wav` | 85,2 s | Quadrupley | quadruplé (+12,3) | `quadruple` |
| `_a_verifier/clip_001.wav` | 88,9 s | Quadruplez ! | quadruplé (+12,9) | `quadruple` (table) |
| `quadruplé_ennemi/quadruplé_ennemi1.wav` | 92,8 s | Quadruple ennemi | quadruplé ennemi (+14,7) | `quadruple_ennemi` |
| `quadruplé/quadruplé2.wav` | 97,0 s | Qu'a-tu plait ? | quintuplé (+2,7) | `quintuple` (table) |
| `quadruplé/quadruplé3.wav` | 100,6 s | Carte du plaie | quintuplé (+2,4) | `quintuple` (table) |
| `quadruplé_ennemi/quadruplé_ennemi2.wav` | 104,4 s | Qu'un tuplé ennemi. | quintuplé ennemi (+5,8) | `quintuple_ennemi` (table) |
| `quadruplé_ennemi/quadruplé_ennemi3.wav` | 108,5 s | Qu'un tuplé ennemi | quintuplé ennemi (+2,9) | `quintuple_ennemi` (table) |
| `sextuplé/sextuplé1.wav` | 112,8 s | SEXTUPLÉ ! | sextuplé (+12,8) | `sextuple` |
| `sextuplé_ennemi/sextuplé_ennemi1.wav` | 115,6 s | Sextuple ennemi | sextuplé ennemi (+13,3) | `sextuple_ennemi` |

Il existe donc un vrai « quadruplé » (deux prises, une ennemie). Les « quintuplé » sont les moins nets à l'oreille du modèle (écarts de 2 à 6 contre plus de 11 ailleurs) : leur classement repose aussi sur leur place, entre les « quadruplé » et les « sextuplé ». Personne ne les a réécoutés à l'oreille pendant le chantier.

## Règle

- Table versionnée `mod/env/annonceuse.json` (aucun son) : `fichiers` donne la clé d'un clip mal rangé, `exclus` écarte un clip. Sans entrée, la clé reste le nom du dossier. Rien n'est renommé dans `atelier/`.
- En jeu : 4 éliminations « QUADRUPLÉ », 5 « QUINTUPLÉ », 6 et plus « SEXTUPLÉ », avec la voix ennemie pour les autres camps. Le sextuplé paie comme le quintuplé : les montants d'Influence ne changent pas.

## Reconstruire le pack

Le pack est privé et construit localement : un pack construit avant ce correctif garde les anciennes voix. Relancer, jeu fermé, depuis `mod/` :

```bash
./gradlew annonceusePrivee
```

Cette forme écrit aussi dans l'instance du launcher. Pour ne toucher qu'au client de test : `-Pcible=<chemin absolu>/mod/run/client`.
