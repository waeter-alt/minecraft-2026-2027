package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.objective.ArenaCarriedEntity;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Registration of the objectives (hill, relic, door) (mod/docs/arenes-gameplay.md, 2.4): the entity of a relic on the
 * ground, and the hooks of {@link ArenaObjectives} into the shared points. Called once from {@link ArenaRegistries}.
 */
public final class ArenaObjectiveParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    /** Never saved: the objectives put it back where it should be, from their own state. */
    public static final Supplier<EntityType<ArenaCarriedEntity>> CARRIED = ENTITIES.register("arena_carried",
      () -> EntityType.Builder.<ArenaCarriedEntity>of(ArenaCarriedEntity::new, MobCategory.MISC)
             .sized(0.6F, 0.6F)
             .clientTrackingRange(10)
             .updateInterval(4)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_carried"));

    private ArenaObjectiveParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ArenaObjectives.register();
    }
}
