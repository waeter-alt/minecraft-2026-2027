# [claude-build] Le coffre de Minecraft en -19 -5 14 devient un coffre des racines, contenu et butin gardes.
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
execute in interregne:donjon_1 run data modify storage atelier:coffre_racines c set from block -19 -5 14
execute in interregne:donjon_1 run setblock -19 -5 14 donjon:coffre_racines[facing=north]
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.Items run data modify block -19 -5 14 Items set from storage atelier:coffre_racines c.Items
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTable run data modify block -19 -5 14 LootTable set from storage atelier:coffre_racines c.LootTable
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTableSeed run data modify block -19 -5 14 LootTableSeed set from storage atelier:coffre_racines c.LootTableSeed
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
