# [claude-build] Le butin des coffres vides de la Tour (donjon 4.40.0 ; Luca, 18/12 : « il faut que à chaque passage ce soit bien aléatoire, le
# but sera de refaire plusieurs fois les donjons pour obtenir ses loot ») : un coffre marque NeoForgeData{butin:"tour"} donne a chaque joueur un
# objet Wizard RPG tire par le mod, avec la roue facon case opening ; « scoreboard players add tour butin 1 » (la remise a zero) les regarnit.
# Jamais de LootTable dessus (la roue de Gacha Addiction s'ouvrirait en plus), jamais sur les coffres de la cle d'etain, de la cle du Nid et
# de la paravoile (ils jouent la trouvaille). Mode d'emploi : notes partagees, butin-mode-emploi.md.
import souffles_aile_a as aile_a
import souffles_aile_c as aile_c
import souffles_etage2 as etage2
import souffles_pied as pied

GROUPE = "tour"
MARQUE = '{NeoForgeData:{butin:"tour"}}'
OBJECTIF = "scoreboard objectives add butin dummy"
NOUVEAU_TOUR = f"scoreboard players add {GROUPE} butin 1"
# les coffres vides poses par les structures (gabarit) ; ceux de la victoire (Seraphin, Roc) portent la marque dans leur setblock
COFFRES_VIDES = (*pied.COFFRES, etage2.NICHE, etage2.COFFRE_HAUT, aile_a.COFFRE_13, aile_c.COFFRE_16)


def marquer(txt):
    """Les lignes du tick : un coffre vide des structures dont le chunk est charge recoit la marque (une fois, puis plus rien)."""
    lignes = []
    for c in COFFRES_VIDES:
        p = txt(c)
        lignes.append(f"execute if loaded {p} if block {p} donjon:coffre_souffles unless data block {p} NeoForgeData.butin "
                      f"run data merge block {p} {MARQUE}")
    return lignes
