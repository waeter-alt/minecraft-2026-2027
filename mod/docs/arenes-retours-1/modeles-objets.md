# Modèles des 5 objets d'arène (T10)

Faits dans Blockbench (MCP), format Java Block/Item, texture 16x16 en palette (une case par couleur et par ombrage : dessus clair, côtés, dessous sombre), chaque face pointe sur une case.

| Objet | Identifiant | Source | Export | Texture |
|---|---|---|---|---|
| Grenade | `arena_grenade` | `art/arene/grenade.bbmodel` | `models/item/arena_grenade.json` | `textures/item/arena_grenade.png` |
| Fumigène | `arena_smoke_bomb` | `art/arene/fumigene.bbmodel` | `models/item/arena_smoke_bomb.json` | `textures/item/arena_smoke_bomb.png` |
| Fiole de foudre | `arena_lightning_flask` | `art/arene/fiole_foudre.bbmodel` | `models/item/arena_lightning_flask.json` | `textures/item/arena_lightning_flask.png` |
| Perle de saut | `arena_jump_pearl` | `art/arene/perle_saut.bbmodel` | `models/item/arena_jump_pearl.json` | `textures/item/arena_jump_pearl.png` |
| Totem de dernière chance | `arena_last_chance_totem` | `art/arene/totem_derniere_chance.bbmodel` | `models/item/arena_last_chance_totem.json` | `textures/item/arena_last_chance_totem.png` |

Les identifiants sont ceux de `ArenaItemParts` (T9). Les réglages d'affichage (`display`) sont communs aux cinq et à ajuster à l'oeil après la capture.

## Reste à faire au contrôle d'intégration
`client/dev/arena/ModelShots.OBJECTS` (hors zone de T10) ne liste pas encore ces 5 objets : ajouter `{"grenade","arena_grenade"}, {"fumigene","arena_smoke_bomb"}, {"fiole-foudre","arena_lightning_flask"}, {"perle","arena_jump_pearl"}, {"totem","arena_last_chance_totem"}`, puis capturer `arene-objets` aux 3 tailles et vérifier qu'aucune texture n'est violet-noir. Rendu non encore vérifié dans le jeu (seulement dans Blockbench).
