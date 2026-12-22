# [claude-build] Le coffre de Minecraft en 181 -3 -11 devient un coffre des racines, contenu et butin gardes.
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
execute in interregne:donjon_1 run data modify storage atelier:coffre_racines c set from block 181 -3 -11
execute in interregne:donjon_1 run setblock 181 -3 -11 donjon:coffre_racines[facing=east]
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.Items run data modify block 181 -3 -11 Items set from storage atelier:coffre_racines c.Items
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTable run data modify block 181 -3 -11 LootTable set from storage atelier:coffre_racines c.LootTable
execute in interregne:donjon_1 run execute if data storage atelier:coffre_racines c.LootTableSeed run data modify block 181 -3 -11 LootTableSeed set from storage atelier:coffre_racines c.LootTableSeed
execute in interregne:donjon_1 run data remove storage atelier:coffre_racines c
