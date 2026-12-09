package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlockEntity;
import fr.kodistan.interregne.cite.eglise.HorlogeBlockEntity;
import fr.kodistan.interregne.cite.jeux.AmpouleBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Block entities of the city kit, all drawn on the client only (no data, no server tick, no packet): the casino bulb,
 * the two clocks (two types, so each renderer has its own view distance) and the cloth banner. Registered by
 * {@link KitBlocks#register}.
 */
public final class KitBlockEntities
{
    public static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InterregneMod.MODID);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmpouleBlockEntity>> AMPOULE = TYPES.register("ampoule_casino",
      () -> BlockEntityType.Builder.of(AmpouleBlockEntity::new, KitBlocks.AMPOULE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HorlogeBlockEntity>> HORLOGE_CLOCHER = TYPES.register("horloge_clocher",
      () -> BlockEntityType.Builder.of((pos, state) -> new HorlogeBlockEntity(KitBlockEntities.HORLOGE_CLOCHER.get(), pos, state), KitBlocks.HORLOGE_CLOCHER.get())
        .build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HorlogeBlockEntity>> HORLOGE_LANTERNON = TYPES.register("horloge_lanternon",
      () -> BlockEntityType.Builder.of((pos, state) -> new HorlogeBlockEntity(KitBlockEntities.HORLOGE_LANTERNON.get(), pos, state),
        KitBlocks.HORLOGE_LANTERNON.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BanniereTissuBlockEntity>> BANNIERE_TISSU = TYPES.register("banniere_imperiale_tissu",
      () -> BlockEntityType.Builder.of(BanniereTissuBlockEntity::new, KitBlocks.BANNIERE_TISSU.get()).build(null));

    private KitBlockEntities()
    {
    }

    static void register(final IEventBus modBus)
    {
        TYPES.register(modBus);
    }
}
