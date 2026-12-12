package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Entities of the city kit: the seat of the benches. Registered by {@link KitBlocks#register}.
 */
public final class KitEntities
{
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    public static final Supplier<EntityType<Siege>> SIEGE = ENTITIES.register("siege",
      () -> EntityType.Builder.<Siege>of(Siege::new, MobCategory.MISC).sized(0.0001F, 0.0001F).passengerAttachments(Siege.SEAT_HEIGHT)
        .noSave().noSummon().fireImmune().clientTrackingRange(10).build("siege"));

    private KitEntities()
    {
    }

    static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
    }
}
