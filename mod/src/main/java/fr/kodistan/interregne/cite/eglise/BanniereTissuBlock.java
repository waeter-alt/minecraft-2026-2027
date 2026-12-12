package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * The cloth imperial banner ({@code banniere_imperiale_tissu}), hung from its block by the top, back to the wall, front
 * toward {@code facing}; it waves a little (GeckoLib, {@code client/cite/BanniereTissuRenderer}). Two sizes of the same
 * model ({@link #TAILLE}): the big one, about 5 blocks wide and 9 high (the palace), and the medium one, about 2 wide and 4
 * high (the ramparts). The cloth has no collision: only its rod, the block itself, can be targeted.
 */
public class BanniereTissuBlock extends KitFacingBlock implements EntityBlock
{
    public static final String ID = "banniere_imperiale_tissu";

    /** The banner's size; the blockstate file only keys on {@code facing}, the size is the renderer's business. */
    public enum Taille implements StringRepresentable
    {
        GRANDE("grande", 1.0f, 9),
        MOYENNE("moyenne", 0.42f, 4);

        private final String name;
        /** Scale of the model's width and height (never its depth: the cloth stays in its plane against the wall). */
        public final float echelle;
        /** Rows of blocks the cloth covers, the anchor's included. */
        public final int rangs;

        Taille(final String name, final float echelle, final int rangs)
        {
            this.name = name;
            this.echelle = echelle;
            this.rangs = rangs;
        }

        @Override
        public String getSerializedName()
        {
            return name;
        }
    }

    public static final EnumProperty<Taille> TAILLE = EnumProperty.create("taille", Taille.class);

    private static final List<double[]> BOX = List.of(new double[] {0, 12, 12, 16, 16, 16});

    public BanniereTissuBlock(final Properties properties)
    {
        super(properties, BOX);
        registerDefaultState(defaultBlockState().setValue(TAILLE, Taille.GRANDE));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        super.createBlockStateDefinition(builder);
        builder.add(TAILLE);
    }

    public static Taille taille(final BlockState state)
    {
        return state.hasProperty(TAILLE) ? state.getValue(TAILLE) : Taille.GRANDE;
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return Shapes.empty();
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state)
    {
        return new BanniereTissuBlockEntity(pos, state);
    }
}
