package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.kodistan.interregne.routes.BlocsPoses;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

/** The tree of a sapling a player planted is his too: grown, it looks like any wild one and a road felled it. */
@Mixin(TreeGrower.class)
public abstract class ArbrePlanteMixin
{
    @WrapMethod(method = "growTree")
    private boolean interregne$noter(final ServerLevel level, final ChunkGenerator generator, final BlockPos pos, final BlockState state, final RandomSource random,
      final Operation<Boolean> original)
    {
        final BlockState[] avant = BlocsPoses.avantArbre(level, pos);
        final boolean pousse = original.call(level, generator, pos, state, random);
        if (avant != null && pousse)
        {
            BlocsPoses.apresArbre(level, pos, avant);
        }
        return pousse;
    }
}
