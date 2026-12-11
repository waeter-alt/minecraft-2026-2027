package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * Keeps an arena as built (mod/docs/mode-pvp.md, 3.2). The game rules the arenas set with command blocks are global,
 * so they are gone; these guards replace them, per dimension: no monster ever appears, explosions break no block and
 * touch only players and living creatures (never a frame, a painting, an armour stand or an item on the ground). Fire
 * that does not spread is a mixin (FireBlockMixin, LavaFluidMixin): no event covers it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaWorldGuard
{
    private ArenaWorldGuard()
    {
    }

    /**
     * A hostile creature that is not an {@link ArenaEntity} (counter clerk, reinforcement soldiers, crate). The rest of
     * the mod gets no pass: the war troops are MineColonies raiders, kept out of the arenas.
     */
    public static boolean forbidden(final Entity entity)
    {
        return !(entity instanceof ArenaEntity) && forbidden(entity.getType(), entity instanceof Enemy);
    }

    /** By type alone, for a natural spawn: ours never spawn that way, every monster is refused. */
    public static boolean forbidden(final EntityType<?> type, final boolean hostile)
    {
        return hostile || type.getCategory() == MobCategory.MONSTER;
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(final FinalizeSpawnEvent event)
    {
        if (ArenaDimensions.isArena(event.getLevel().getLevel()) && forbidden(event.getEntity()))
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
            // The build's frames, paintings and armour stands would break and drop items anyone could pick up
            event.getAffectedEntities().removeIf(entity -> !(entity instanceof LivingEntity) || entity instanceof ArmorStand);
        }
    }
}
