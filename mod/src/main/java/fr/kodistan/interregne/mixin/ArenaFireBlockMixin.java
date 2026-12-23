package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fire never spreads in an arena (mod/docs/mode-pvp.md, 3.2): doFireTick reads false there, as the arenas had it with
 * their own command blocks. The rule itself is global and stays untouched for the colonies.
 */
@Mixin(FireBlock.class)
public abstract class ArenaFireBlockMixin
{
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean interregne$noFireTickInArena(final GameRules rules, final GameRules.Key<GameRules.BooleanValue> key, final BlockState state,
      final ServerLevel level, final BlockPos pos, final RandomSource random)
    {
        return rules.getBoolean(key) && !ArenaDimensions.isArena(level.dimension());
    }
}
