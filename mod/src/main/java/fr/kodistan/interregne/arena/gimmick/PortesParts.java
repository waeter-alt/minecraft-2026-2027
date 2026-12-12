package fr.kodistan.interregne.arena.gimmick;

import com.mojang.serialization.MapCodec;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of what the gimmick of Les Portes adds (its DeferredRegisters, {@code /arene dev} sub-commands and
 * listeners), called once from {@code ArenaRegistries}: the arena's task never edits a shared register.
 * <ul>
 *   <li>the frame of the Porte dorée, {@link GoldenDoorBlock} (lit while its door is open);</li>
 *   <li>the capture listener that throws the first one through the golden door above the crossroads;</li>
 *   <li>the exit hook that forgets a leaving player's portal state.</li>
 * </ul>
 */
public final class PortesParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredBlock<GoldenDoorBlock> GOLDEN_DOOR = BLOCKS.registerBlock("arena_golden_door", GoldenDoorBlock::new,
      BlockBehaviour.Properties.of()
        .mapColor(MapColor.GOLD)
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .sound(SoundType.METAL)
        .pushReaction(PushReaction.BLOCK)
        .lightLevel(state -> state.getValue(GoldenDoorBlock.OPEN) ? 15 : 4));

    public static final DeferredItem<BlockItem> GOLDEN_DOOR_ITEM = ITEMS.registerSimpleBlockItem("arena_golden_door", GOLDEN_DOOR);

    private PortesParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ArenaObjectives.addCaptureListener(PortesGimmick.INSTANCE::onCapture);
        ArenaSessions.addExitHook(PortesGimmick.INSTANCE::forget);
    }

    /**
     * The frame of the Porte dorée (mod/docs/arenes-gameplay.md, 4.5): built into the arena at each of the door's places,
     * {@link #OPEN} while the door is open there (full light), set by {@link PortesGimmick}. Unbreakable, like the rest of
     * the arena; its model is a provisional one, to be made in Blockbench.
     */
    public static final class GoldenDoorBlock extends Block
    {
        public static final MapCodec<GoldenDoorBlock> CODEC = simpleCodec(GoldenDoorBlock::new);
        public static final BooleanProperty OPEN = BooleanProperty.create("ouverte");

        public GoldenDoorBlock(final Properties properties)
        {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(OPEN, false));
        }

        @Override
        protected MapCodec<? extends Block> codec()
        {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
        {
            builder.add(OPEN);
        }
    }
}
