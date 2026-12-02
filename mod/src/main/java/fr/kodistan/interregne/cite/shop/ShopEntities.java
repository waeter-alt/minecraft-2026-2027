package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ShopEntities
{
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    public static final Supplier<EntityType<ShopkeeperEntity>> VENDEUR = ENTITIES.register("vendeur",
      () -> EntityType.Builder.<ShopkeeperEntity>of(ShopkeeperEntity::new, MobCategory.MISC).sized(0.6F, 1.8F).clientTrackingRange(10).build("vendeur"));

    private ShopEntities()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
    }

    @SubscribeEvent
    public static void attributes(final EntityAttributeCreationEvent event)
    {
        event.put(VENDEUR.get(), ShopkeeperEntity.attributes().build());
    }
}
