package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

/**
 * The blocks of the church and the portal hall: the portal surface, the runic stone of the frames, the five stained
 * glass blocks of the windows, the clock face and the group board panel. Models, textures and blockstates come from
 * {@code art/cite-eglise/gen_eglise.py}. The city builds them through {@link EgliseMats}, which falls back to a
 * vanilla block where the registry has none (the checks run without the game).
 */
public final class EgliseBlocks
{
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    public static final DeferredRegister.Items  ITEMS  = DeferredRegister.createItems(InterregneMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, InterregneMod.MODID);

    private static final List<DeferredItem<BlockItem>> ALL_ITEMS = new ArrayList<>();

    private static final List<double[]> CLOCK_BOX = List.of(new double[] {0, 0, 12, 16, 16, 16});
    private static final List<double[]> BOARD_BOX = List.of(new double[] {0, 0, 11, 16, 16, 16});

    public static final DeferredBlock<PortalBlock> PORTAIL = register("portail_surface", () -> new PortalBlock(BlockBehaviour.Properties.of().noCollission()
      .noOcclusion().strength(-1f, 3_600_000f).lightLevel(s -> 11).noLootTable().pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> PIERRE_RUNIQUE = register("pierre_runique", () -> new Block(BlockBehaviour.Properties.of().strength(3f, 8f)
      .lightLevel(s -> 6).sound(SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> VITRAIL_BLEU   = glass("vitrail_bleu");
    public static final DeferredBlock<Block> VITRAIL_ROUGE  = glass("vitrail_rouge");
    public static final DeferredBlock<Block> VITRAIL_OR     = glass("vitrail_or");
    public static final DeferredBlock<Block> VITRAIL_VERT   = glass("vitrail_vert");
    public static final DeferredBlock<Block> VITRAIL_VIOLET = glass("vitrail_violet");
    public static final DeferredBlock<Block> CADRAN = register("cadran_horloge", () -> new fr.kodistan.interregne.cite.kit.KitFacingBlock(
      BlockBehaviour.Properties.of().strength(2f, 6f).lightLevel(s -> 3).noOcclusion().sound(SoundType.STONE), CLOCK_BOX));
    public static final DeferredBlock<Block> TABLEAU = register("tableau_groupes", () -> new GroupBoardBlock(
      BlockBehaviour.Properties.of().strength(1.5f, 6f).noOcclusion().sound(SoundType.WOOD), BOARD_BOX));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("cite_eglise", () -> CreativeModeTab.builder()
      .title(Component.translatable("itemGroup.interregne.cite_eglise"))
      .icon(() -> PIERRE_RUNIQUE.get().asItem().getDefaultInstance())
      .displayItems((parameters, output) -> ALL_ITEMS.forEach(item -> output.accept(item.get())))
      .build());

    private EgliseBlocks()
    {
    }

    private static <B extends Block> DeferredBlock<B> register(final String id, final java.util.function.Supplier<B> block)
    {
        final DeferredBlock<B> registered = BLOCKS.register(id, block);
        ALL_ITEMS.add(ITEMS.registerSimpleBlockItem(id, registered));
        return registered;
    }

    private static DeferredBlock<Block> glass(final String id)
    {
        return register(id, () -> new TransparentBlock(BlockBehaviour.Properties.of().strength(0.8f).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 7)
          .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
