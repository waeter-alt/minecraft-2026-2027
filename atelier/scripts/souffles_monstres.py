"""Les monstres ordinaires de la Tour des Souffles (pas les boss), communs aux etages et aux ailes.

RENFORT : combien de monstres viennent a chaque place prevue (Luca, 9/12 : « rajoute plus de monstres la ou il y en a deja »).
SQUELETTE : un squelette invoque par /summon ne recoit pas d'arc (le jeu n'equipe que ceux qui apparaissent seuls) : sans lui, il tapait a
la main. Arc et casque incassables, jamais laisses a la mort.
"""

RENFORT = 2

SQUELETTE = ('{PersistenceRequired:1b,Tags:["souffles_mob"],'
             'HandItems:[{id:"minecraft:bow",count:1,components:{"minecraft:unbreakable":{}}},{}],HandDropChances:[0.0f,0.0f],'
             'ArmorItems:[{},{},{},{id:"minecraft:leather_helmet",count:1,components:{"minecraft:unbreakable":{}}}],'
             'ArmorDropChances:[0.0f,0.0f,0.0f,0.0f]}')
