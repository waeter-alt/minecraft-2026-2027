package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.kodistan.interregne.arena.ArenaFaim;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A peaceful world heals its players every second, even in the middle of a fight: not in an arena. */
@Mixin(Player.class)
public abstract class ArenaFaimPaisibleMixin
{
    @ModifyExpressionValue(method = "aiStep",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean interregne$noPeacefulHealingInAnArena(final boolean regeneration)
    {
        return regeneration && !ArenaFaim.still((Player) (Object) this);
    }
}
