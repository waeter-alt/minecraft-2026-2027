package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the Feu's flood lasts, no lava of its box flows: the layers are whole lakes open on every side, which vanilla
 * would pour away (and then take back one cell at a time once they are gone).
 */
@Mixin(FlowingFluid.class)
public abstract class ArenaFrozenLavaMixin
{
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void interregne$holdTheFloodStill(final Level level, final BlockPos pos, final FluidState state, final CallbackInfo ci)
    {
        if (state.is(FluidTags.LAVA) && FeuGimmick.holdsStill(level, pos))
        {
            ci.cancel();
        }
    }
}
