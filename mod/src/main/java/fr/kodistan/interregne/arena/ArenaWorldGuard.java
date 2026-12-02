package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * Keeps an arena as built (mod/docs/mode-pvp.md, 3.2). The game rules the arenas set with command blocks are global,
 * so they are gone; these guards replace them, per dimension: no monster ever appears, explosions break no block. Fire
 * that does not spread is a mixin (FireBlockMixin, LavaFluidMixin): no event covers it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaWorldGuard
{
    private ArenaWorldGuard()
    {
    }

    /** A hostile creature that is not one of ours (the counter clerk, the reinforcement soldiers). */
    public static boolean forbidden(final EntityType<?> type, final boolean hostile)
    {
        return (hostile || type.getCategory() == MobCategory.MONSTER)
          && !InterregneMod.MODID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace());
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(final FinalizeSpawnEvent event)
    {
        if (ArenaDimensions.isArena(event.getLevel().getLevel()) && forbidden(event.getEntity().getType(), event.getEntity() instanceof Enemy))
        {
            event.setSpawnCancelled(true);
        }
    }

    @SubscribeEvent
    public static void onSpawnPlacement(final MobSpawnEvent.SpawnPlacementCheck event)
    {
        if (ArenaDimensions.isArena(event.getLevel().getLevel()) && forbidden(event.getEntityType(), false))
        {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    @SubscribeEvent
    public static void onExplosion(final ExplosionEvent.Detonate event)
    {
        if (ArenaDimensions.isArena(event.getLevel()))
        {
            event.getAffectedBlocks().clear();
        }
    }
}
