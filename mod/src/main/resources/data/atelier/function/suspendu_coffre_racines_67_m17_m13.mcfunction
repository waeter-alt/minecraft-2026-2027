# [claude-build] Le coffre de Minecraft en 67 -17 -13 devient un coffre des racines, contenu et butin gardes.
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
execute in interregne:donjon_1 run data modify storage atelier:coffre_racines c set from block 67 -17 -13
execute in interregne:donjon_1 run setblock 67 -17 -13 donjon:coffre_racines[facing=south]
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.Items run data modify block 67 -17 -13 Items set from storage atelier:coffre_racines c.Items
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTable run data modify block 67 -17 -13 LootTable set from storage atelier:coffre_racines c.LootTable
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTableSeed run data modify block 67 -17 -13 LootTableSeed set from storage atelier:coffre_racines c.LootTableSeed
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
