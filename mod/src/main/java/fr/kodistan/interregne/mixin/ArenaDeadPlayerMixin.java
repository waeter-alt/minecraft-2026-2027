package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaTeams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A dead player of the arena (mod/docs/mode-pvp.md, 3.6) stays in adventure mode with a hitbox: no projectile stops
 * on them, else an arrow or a spell would bounce in mid-air on someone invisible. The client does not know who is
 * dead, but the dead team is synced to it: its own arrows must not bounce there either.
 */
@Mixin(Player.class)
public abstract class ArenaDeadPlayerMixin
{
    @Inject(method = "canBeHitByProjectile", at = @At("HEAD"), cancellable = true)
    private void interregne$deadAreNotHit(final CallbackInfoReturnable<Boolean> cir)
    {
        final Player self = (Player) (Object) this;
        final PlayerTeam team = self.getTeam();
        if (self instanceof ServerPlayer player ? ArenaDeath.isDead(player) || ArenaIncognito.is(player) : team != null && ArenaTeams.DEAD.equals(team.getName()))
        {
            cir.setReturnValue(false);
        }
    }
}
