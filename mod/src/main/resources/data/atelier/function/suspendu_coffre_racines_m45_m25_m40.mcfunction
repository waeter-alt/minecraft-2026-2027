# [claude-build] Le coffre de Minecraft en -45 -25 -40 devient un coffre des racines, contenu et butin gardes.
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
execute in interregne:donjon_1 run data modify storage atelier:coffre_racines c set from block -45 -25 -40
execute in interregne:donjon_1 run setblock -45 -25 -40 donjon:coffre_racines[facing=south]
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.Items run data modify block -45 -25 -40 Items set from storage atelier:coffre_racines c.Items
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTable run data modify block -45 -25 -40 LootTable set from storage atelier:coffre_racines c.LootTable
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTableSeed run data modify block -45 -25 -40 LootTableSeed set from storage atelier:coffre_racines c.LootTableSeed
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
