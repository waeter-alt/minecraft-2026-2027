package fr.kodistan.interregne.arena.gimmick;

import com.mojang.serialization.MapCodec;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of what the gimmick of Croissant de glace adds, called once from {@code ArenaRegistries}:
 * <ul>
 *   <li>the {@link BrazierBlock} (the 6 warm spots of the Blizzard, and the great fire at the top of the tower, out until
 *   it is taken);</li>
 *   <li>the knockback rule ({@link CroissantGimmick#onKnockBack}) and the capture listener of the Feu de la tour.</li>
 * </ul>
 * Its {@code /arene dev} trigger goes through {@code /arene dev gimmick feu} ({@link CroissantGimmick#devTrigger}); the
 * Blizzard through {@code /arene dev evenement blizzard actif}.
 */
public final class CroissantParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredBlock<BrazierBlock> BRAZIER = BLOCKS.registerBlock("arena_brazier", BrazierBlock::new,
      BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_BLACK)
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .sound(SoundType.STONE)
        .pushReaction(PushReaction.BLOCK)
        .noOcclusion()
        .lightLevel(state -> state.getValue(BrazierBlock.LIT) ? 15 : 0));

    public static final DeferredItem<BlockItem> BRAZIER_ITEM = ITEMS.registerSimpleBlockItem("arena_brazier", BRAZIER);

    private CroissantParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, CroissantGimmick::onKnockBack);
        ArenaObjectives.addCaptureListener(CroissantGimmick.INSTANCE::onCapture);
    }

    /**
     * The brazier of the Croissant de glace (mod/docs/arenes-gameplay.md, 4.1): a black iron bowl on a foot, full light and
     * big flames while {@link #LIT}. The 6 of the Blizzard are always lit; the great fire at the top of the tower is out
     * until the Feu de la tour is taken. Unbreakable, like the rest of the arena; its model is a provisional one, to be
     * made in Blockbench.
     */
    public static final class BrazierBlock extends Block
    {
        public static final MapCodec<BrazierBlock> CODEC = simpleCodec(BrazierBlock::new);
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        private static final VoxelShape SHAPE = Shapes.or(Block.box(4, 0, 4, 12, 2, 12), Block.box(6, 2, 6, 10, 8, 10),
          Block.box(1, 8, 1, 15, 13, 15));

        public BrazierBlock(final Properties properties)
        {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(LIT, true));
        }

        @Override
        protected MapCodec<? extends Block> codec()
        {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
        {
            builder.add(LIT);
        }

        @Override
        protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
        {
            return SHAPE;
        }

        @Override
        public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random)
        {
            if (!state.getValue(LIT))
            {
                return;
            }
            final double x = pos.getX() + 0.5;
            final double y = pos.getY() + 0.8;
            final double z = pos.getZ() + 0.5;
            for (int i = 0; i < 3; i++)
            {
                level.addParticle(ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.6, y + random.nextDouble() * 0.3,
                  z + (random.nextDouble() - 0.5) * 0.6, 0, 0.03 + random.nextDouble() * 0.03, 0);
            }
            if (random.nextInt(3) == 0)
            {
                level.addParticle(ParticleTypes.LAVA, x, y + 0.1, z, 0, 0, 0);
            }
            if (random.nextInt(2) == 0)
            {
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x + (random.nextDouble() - 0.5) * 0.4, y + 0.4,
                  z + (random.nextDouble() - 0.5) * 0.4, 0, 0.05, 0);
            }
            if (random.nextInt(8) == 0)
            {
                level.playLocalSound(x, y, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS,
                  0.7F + random.nextFloat() * 0.3F, 0.8F + random.nextFloat() * 0.4F, false);
            }
        }
    }
}
