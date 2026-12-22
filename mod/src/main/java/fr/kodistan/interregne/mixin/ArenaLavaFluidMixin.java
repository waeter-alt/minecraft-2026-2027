package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lava sets nothing alight in an arena (the Fire arena has lava rivers next to its builds): same rule as
 * {@link ArenaFireBlockMixin}.
 */
@Mixin(LavaFluid.class)
public abstract class ArenaLavaFluidMixin
{
    @Redirect(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean interregne$noLavaFireInArena(final GameRules rules, final GameRules.Key<GameRules.BooleanValue> key, final Level level,
      final BlockPos pos, final FluidState state, final RandomSource random)
    {
        return rules.getBoolean(key) && !ArenaDimensions.isArena(level.dimension());
    }
}
