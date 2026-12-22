package fr.kodistan.interregne.arena.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * An arena pedestal (mod/docs/mode-pvp.md, 5.1): low enough to walk onto, the pickup is made by passing over it. Put by
 * the arena's fixtures where its file says; what it holds lives on the server ({@code ArenaPickups}), its block entity
 * only shows it. Unbreakable, like the rest of the arena. Its model is a provisional one, to be made in Blockbench.
 */
public final class ArenaPedestalBlock extends BaseEntityBlock
{
    public static final MapCodec<ArenaPedestalBlock> CODEC = simpleCodec(ArenaPedestalBlock::new);

    private static final VoxelShape SHAPE = Shapes.or(box(0, 0, 0, 16, 3, 16), box(2, 3, 2, 14, 6, 14));

    public ArenaPedestalBlock(final Properties properties)
    {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec()
    {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state)
    {
        return new ArenaPedestalBlockEntity(pos, state);
    }
}
