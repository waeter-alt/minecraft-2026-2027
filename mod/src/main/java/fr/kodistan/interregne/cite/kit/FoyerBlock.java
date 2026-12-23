package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An invisible source of particles ({@code foyer_effets}): chimney smoke, forge sparks, enchantment glyphs, potion bubbles,
 * jewel glints, portal swirl. No collision, no tick on the server: the client draws the particles. The city checks count
 * it as air. Its outline only shows to a player holding it, like the light block.
 */
public class FoyerBlock extends Block
{
    public static final String ID = "foyer_effets";

    public enum Effet implements StringRepresentable
    {
        FUMEE("fumee"), ETINCELLES("etincelles"), ENCHANTEMENT("enchantement"), BULLES("bulles"), SCINTILLEMENT("scintillement"), PORTAIL("portail");

        private final String name;

        Effet(final String name)
        {
            this.name = name;
        }

        @Override
        public String getSerializedName()
        {
            return name;
        }
    }

    public static final EnumProperty<Effet> EFFET = EnumProperty.create("effet", Effet.class);

    private static final VoxelShape OUTLINE = Block.box(4, 4, 4, 12, 12, 12);

    public FoyerBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(EFFET, Effet.FUMEE));
    }

    /**
     * The vanilla particle of each effect.
     */
    public static ParticleOptions particule(final Effet effet)
    {
        return switch (effet)
        {
            case FUMEE -> ParticleTypes.CAMPFIRE_COSY_SMOKE;
            case ETINCELLES -> ParticleTypes.LAVA;
            case ENCHANTEMENT -> ParticleTypes.ENCHANT;
            case BULLES -> ParticleTypes.EFFECT;
            case SCINTILLEMENT -> ParticleTypes.ELECTRIC_SPARK;
            case PORTAIL -> ParticleTypes.PORTAL;
        };
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(EFFET);
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return context.isHoldingItem(asItem()) ? OUTLINE : Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return Shapes.empty();
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random)
    {
        final Effet effet = state.getValue(EFFET);
        final double x = pos.getX() + 0.5;
        final double y = pos.getY() + 0.5;
        final double z = pos.getZ() + 0.5;
        switch (effet)
        {
            case FUMEE -> {
                if (random.nextInt(3) == 0)
                {
                    level.addAlwaysVisibleParticle(particule(effet), true, x + random.nextDouble() / 3 * (random.nextBoolean() ? 1 : -1), y,
                      z + random.nextDouble() / 3 * (random.nextBoolean() ? 1 : -1), 0, 0.07, 0);
                }
            }
            case ETINCELLES -> {
                if (random.nextInt(4) == 0)
                {
                    level.addParticle(particule(effet), x, y, z, 0, 0, 0);
                }
            }
            case ENCHANTEMENT, PORTAIL -> {
                for (int i = 0; i < 3; i++)
                {
                    level.addParticle(particule(effet), x + random.nextGaussian() * 0.6, y + random.nextGaussian() * 0.6, z + random.nextGaussian() * 0.6,
                      random.nextGaussian() * 0.2, random.nextDouble() * 0.4, random.nextGaussian() * 0.2);
                }
            }
            case BULLES, SCINTILLEMENT -> {
                if (random.nextInt(2) == 0)
                {
                    level.addParticle(particule(effet), x + (random.nextDouble() - 0.5), y + random.nextDouble() * 0.5, z + (random.nextDouble() - 0.5), 0, 0.02, 0);
                }
            }
        }
    }
}
