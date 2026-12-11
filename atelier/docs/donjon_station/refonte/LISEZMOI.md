# Donjon de la Station : la refonte (conception, rien dans le jeu)

Le dossier à lire : `Donjon de la Station - refonte - dossier de conception.pdf`.
Ce qu'il met en œuvre : `../refonte_decor_conception.md`. Le plan de travail : `../refonte_plan_dossier.md`.

Ces scripts demandent `nbtlib` et Pillow : le Python du venv `D:\PROJET\Minecraft\Minecraft_build\.venv\Scripts\python.exe` les a. Depuis la racine du dépôt :

```
python atelier/docs/donjon_station/refonte/build_dossier.py     # refait le PDF (Edge ou Chrome)
python atelier/docs/donjon_station/refonte/vues.py              # refait les vues de l'état actuel
python atelier/docs/donjon_station/refonte/blocs.py             # réécrit les .bbmodel des blocs (écrase les retouches Blockbench)
python atelier/docs/donjon_station/refonte/rendu.py             # refait les aperçus des blocs
python atelier/docs/donjon_station/refonte/monstres.py          # réécrit les .bbmodel des monstres (écrase les retouches Blockbench)
python atelier/docs/donjon_station/refonte/scenes.py            # liste les textes du donjon actuel et la scène qui remplace chacun
python -m unittest atelier.tests.test_station_refonte -v        # les contrôles
```

| Fichier | Contenu |
|---|---|
| `build_dossier.py` | Le texte du dossier, et le décor prévu zone par zone (`DECOR`). Ne refait les images que si elles manquent. |
| `vues.py` | Les vues de dessus de l'état actuel, tirées du générateur (`atelier/scripts/station_*.py`) avec les retouches de Luca. |
| `blocs.py`, `rendu.py` | Les nouveaux blocs (`CATALOGUE`), leurs modèles et leurs aperçus. `rendu.py` vient du dossier de la Tour des Souffles. |
| `monstres.py` | Les nouveaux monstres (`MONSTRES`), leurs modèles d'entité en box UV, et les monstres de Minecraft gardés. |
| `scenes.py` | Une scène par étape (`ETAPES`, `SCENES`) et l'inventaire des textes retirés. |
| `modeles/` | Les `.bbmodel` (textures incluses) et les textures. Une fois retouchés dans Blockbench, ce sont eux la source. |
| `vues/`, `apercus/` | Les images mises dans le PDF. |
