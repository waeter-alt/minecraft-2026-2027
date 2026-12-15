# Largages : fumée et coffre qui surgit du sol (critères 6 et 15)

## La fumée

- Magenta (`ArenaCrateEntity.PLUME_COLOR`), particule `arena_plume`, environ 25 blocs de haut (pied serré, volutes larges à partir de 4 blocs), à pleine lumière et vue sans limite de distance.
- Arène ouverte : pendant les 10 s d'annonce, le serveur envoie la zone (`ArenaFxPayload`, canal `largage`) et le client y monte le panache ; la colonne `END_ROD` reste. Ensuite la caisse l'émet elle-même, en tombant puis posée, tant qu'elle n'est pas ouverte.
- Un plafond l'arrête.

## Le coffre qui surgit du sol (Abysses, Piège, Ténèbres)

- Même rythme (`arena.airdropMinutes`), mêmes contenus, même annonce et même ouverture que les largages. `/essai largage` le déclenche. Le socle doré reste en plus.
- Dès l'annonce, l'entité est là, sous le sol : le sol se fend (modèle `art/arene/fissure.bbmodel`), des éclats sautent, une colonne de lumière monte jusqu'au plafond. Ni cliquable ni solide.
- Au bout de 10 s le coffre sort en 1 s ; le coffre précédent non ouvert disparaît à ce moment.
- **Aucun bloc n'est changé** : rien à remettre en état. L'entité n'est jamais sauvée, la fermeture la retire.
- Trois `zonesLargage` par arène fermée : sol plein de 3x3, 2 cases libres, hors pièges, presses et dalles à arc. `/arene verifier` le contrôle (le ciel n'est pas demandé, l'eau compte comme libre).

## Commandes de développement

`/arene dev largage` (zone au hasard), `zone <numéro>` (celle du fichier), `ici` (à côté de soi).

## Preuves

- GameTests `ArenaAirdropTests` : enfoui à 199 ticks et non ouvrable, sortie, posé, ancien coffre retiré à l'émergence, fermeture, blocs identiques.
- Captures avec Solas, depuis `mod/` sous `heavy.sh` : `SOLAS=1 ORDRES=tools/captures-arenes/retours3-largages-pilote.txt bash ../atelier/scripts/pilote-arene.sh` (images dans `run/client1/playdriver/out/`).

## Reste à faire

- Le bandeau « LARGAGE » dit encore « Un coffre tombe du ciel ! » en arène fermée. La phrase existe (`interregne.arena.airdrop.rising`) ; il faut la choisir dans `client/arena/Announcer.airdrop()` selon `ClientArena.arena().kind()`.
