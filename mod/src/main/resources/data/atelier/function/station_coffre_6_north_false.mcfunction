# [claude-build] Le vieux coffre 0 -61 -137 devient un coffre de la Station (meme sens, meme eau, meme contenu).
execute in interregne:donjon_2 run data remove storage atelier:station coffre
execute in interregne:donjon_2 run data modify storage atelier:station coffre set from block 0 -61 -137
execute in interregne:donjon_2 run data remove storage atelier:station coffre.id
execute in interregne:donjon_2 run data remove storage atelier:station coffre.x
execute in interregne:donjon_2 run data remove storage atelier:station coffre.y
execute in interregne:donjon_2 run data remove storage atelier:station coffre.z
execute in interregne:donjon_2 run setblock 0 -61 -137 donjon:coffre_station[facing=north,waterlogged=false]
execute in interregne:donjon_2 run data modify block 0 -61 -137 {} merge from storage atelier:station coffre
# (le contenu copie : Items, ou LootTable et LootTableSeed)
