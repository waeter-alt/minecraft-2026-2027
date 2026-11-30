package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry of the Poste commercial, which raises a colony's trade road ({@link PosteCommercialBlock}). Crafted (lantern,
 * sign, fence, see {@code data/interregne/recipe/poste_commercial.json}) and listed in the commerce creative tab.
 */
public final class Routes
{
    public static final DeferredRegister.Items  ITEMS  = DeferredRegister.createItems(InterregneMod.MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);

    public static final DeferredBlock<PosteCommercialBlock> POSTE_COMMERCIAL = BLOCKS.register("poste_commercial",
      () -> new PosteCommercialBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(2.0F, 4.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> POSTE_COMMERCIAL_ITEM = ITEMS.registerSimpleBlockItem("poste_commercial", POSTE_COMMERCIAL);

    private Routes()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
    }
}
