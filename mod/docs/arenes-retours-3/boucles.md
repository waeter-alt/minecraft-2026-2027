# Boucles musicales des 7 arènes (critère 1)

Règle et mode d'emploi : [`../musiques.md`](../musiques.md), « Boucles des morceaux d'arène ». Aucun `.ogg` modifié, rien de publié.

## Les 7 raccords (`python tools/boucles_musique.py --verifier`, code 0)

| Morceau (arène) | BPM | Boucle | Mesures | Saut / 99e centile | Énergie dB (bornes) | Spectre dB / max | Écart de longueur |
|---|---|---|---|---|---|---|---|
| blizzard_kalopsia (Croissant) | 135,0 | 0:17,9 → 3:29,9 | 108 | 0,006 / 0,118 | +0,7 (-3,7 à +2,8) | 11,1 / 11,4 | -1,4 ms |
| karacho (Feu) | 124,0 | 0:40,2 → 1:57,6 | 40 | 0,007 / 0,091 | +4,2 (-2,6 à +6,8) | 7,8 / 9,8 | +1,3 ms |
| megalomaniac (Ténèbres) | 128,05 | 1:16,7 → 3:31,7 | 72 | 0,034 / 0,080 | +2,8 (-5,8 à +5,5) | 4,1 / 9,3 | +8,1 ms |
| spider_eggs (Piège) | 128,0 | 0:46,9 → 3:09,4 | 76 | 0,004 / 0,112 | +4,2 (-1,7 à +8,9) | 6,6 / 12,0 | +1,5 ms |
| starjunk_grimestar (Portes) | 140,0 | 0:53,6 → 2:29,6 | 56 | 0,029 / 0,118 | +2,5 (-1,7 à +6,1) | 13,5 / 15,9 | -0,7 ms |
| starjunk_groove_district (Abysses) | 125,0 | 1:06,1 → 2:38,3 | 48 | 0,012 / 0,090 | +1,4 (-7,2 à +6,4) | 12,8 / 15,6 | -1,5 ms |
| starjunk_lx_777 (Jungle) | 170,0 | 0:50,5 → 2:09,5 | 56 | 0,054 / 0,137 | -2,6 (-3,6 à +2,4) | 15,2 / 15,8 | +1,4 ms |

Fondu : 50 ms partout. Le contrôle a été essayé sur des points faux (un temps de trop, 35 ms de décalage, boucle prise dans l'intro) : il échoue sur les trois.

## Ce qui n'est pas prouvé

- **Personne n'a écouté.** Les extraits à écouter : `.claude/oneshot/arenes-retours-3/boucles/<morceau>-jonction.wav` (la jonction est à 5 s).
- Le contrôle mesure le signal, pas la musique : une boucle en mesure peut tomber au milieu d'une phrase. LX-777 et Grimestar passent au plus près du seuil de spectre, Kalopsia aussi.
- Les tempos mesurés ne sont pas ceux que la doc donnait (129, 129, 123, 112) : les répétitions à longue distance de chaque morceau confirment les valeurs mesurées.
- Megalomaniac n'a pas un tempo parfaitement régulier (128,03 à 128,16 selon la distance) : sa longueur est à 8 ms d'un nombre entier de mesures, contre moins de 2 ms pour les autres.
- Des morceaux ont une fin qu'on n'entend jamais en arène (après la fin de boucle), surtout Spider Eggs (après 3:09 sur 4:53) et Karacho (après 1:58 sur 2:37).
