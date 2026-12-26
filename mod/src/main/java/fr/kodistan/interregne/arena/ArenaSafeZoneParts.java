package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.ArenaLaunchpadBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of the safe zones (spawn balconies), launchpads and drops (mod/docs/arenes-gameplay.md, 3): the
 * launchpad block and its item, and the hooks of {@link ArenaSafeZones} and {@link ArenaLaunch} into the shared points,
 * called once from {@link ArenaRegistries}.
 */
public final class ArenaSafeZoneParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredBlock<ArenaLaunchpadBlock> LAUNCHPAD = BLOCKS.registerBlock("arena_launchpad", ArenaLaunchpadBlock::new,
      BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_CYAN)
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .sound(SoundType.METAL)
        .pushReaction(PushReaction.BLOCK)
        .noOcclusion()
        .lightLevel(state -> 6));

    public static final DeferredItem<BlockItem> LAUNCHPAD_ITEM = ITEMS.registerSimpleBlockItem("arena_launchpad", LAUNCHPAD, new Item.Properties());

    /** Placed and taken away by {@link ArenaSafeZones}: no item. */
    public static final DeferredBlock<ArenaReturnPortalBlock> RETURN_PORTAL = BLOCKS.registerBlock("arene_portail_retour", ArenaReturnPortalBlock::new,
      BlockBehaviour.Properties.of()
        .noCollission()
        .noOcclusion()
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .lightLevel(state -> 11)
        .pushReaction(PushReaction.BLOCK)
        .sound(SoundType.AMETHYST));

    private ArenaSafeZoneParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ArenaSafeZones.register();
        ArenaLaunch.register();
    }
}
