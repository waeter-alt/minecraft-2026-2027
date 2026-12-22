package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.cite.CiteGarde;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fire leaves the imperial city's blocks whole (cite.CiteGarde): a fire in its lands goes out at its first tick, before it
 * burns or spreads (one on netherrack, a brazier of the decor, stays lit and still), and a fire just outside never burns a
 * block inside. No event covers fire.
 */
@Mixin(FireBlock.class)
public abstract class CiteFireBlockMixin
{
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void interregne$noFireInTheCity(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random, final CallbackInfo ci)
    {
        final Boolean eternel = CiteGarde.feuDansLesTerres(level, pos);
        if (eternel == null)
        {
            return;
        }
        if (!eternel)
        {
            level.removeBlock(pos, false);
        }
        ci.cancel();
    }

    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void interregne$noBurningInTheCity(final Level level, final BlockPos pos, final int chance, final RandomSource random, final int age,
      final Direction face, final CallbackInfo ci)
    {
        if (CiteGarde.protege(level, pos))
        {
            ci.cancel();
        }
    }
}
