package fr.kodistan.interregne.mixin.defense;

import com.minecolonies.api.entity.ai.combat.CombatAIStates;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard;
import fr.kodistan.interregne.mixin.AbstractAISkeletonAccessor;
import fr.kodistan.interregne.war.DefenseVille;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A guard with a post ({@link DefenseVille#ordre}) keeps it: no patrol, no flight, no meal, no foe off his leash. Without one
 * every method here is MineColonies' own.
 */
@Mixin(value = AbstractEntityAIGuard.class, remap = false)
public abstract class GardeEnDefenseMixin
{
    @Unique
    @Nullable
    private DefenseVille.Poste interregne$poste()
    {
        return DefenseVille.ordre(((AbstractAISkeletonAccessor) this).interregne$getWorker());
    }

    /** Patrol, fixed post, following a player, mine, rally banner: all start here. */
    @Inject(method = "decide", at = @At("HEAD"), cancellable = true)
    private void interregne$tenirSonPoste(final CallbackInfoReturnable<IAIState> cir)
    {
        if (interregne$poste() != null)
        {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "shouldFlee", at = @At("HEAD"), cancellable = true)
    private void interregne$sansFuite(final CallbackInfoReturnable<Boolean> cir)
    {
        if (interregne$poste() != null)
        {
            cir.setReturnValue(false);
        }
    }

    /** Already fleeing or healing when the town was attacked. */
    @Inject(method = {"flee", "regen"}, at = @At("HEAD"), cancellable = true)
    private void interregne$revenir(final CallbackInfoReturnable<IAIState> cir)
    {
        if (interregne$poste() != null)
        {
            cir.setReturnValue(CombatAIStates.NO_TARGET);
        }
    }

    /** The first question MineColonies asks of every target, old or new. */
    @Inject(method = "isWithinPersecutionDistance", at = @At("HEAD"), cancellable = true)
    private void interregne$laisse(final BlockPos cible, final double portee, final CallbackInfoReturnable<Boolean> cir)
    {
        final DefenseVille.Poste poste = interregne$poste();
        if (poste != null)
        {
            cir.setReturnValue(poste.accepte(((AbstractAISkeletonAccessor) this).interregne$getWorker(), cible, portee));
        }
    }

    @Inject(method = "canBeInterrupted", at = @At("HEAD"), cancellable = true)
    private void interregne$sansRepas(final CallbackInfoReturnable<Boolean> cir)
    {
        if (interregne$poste() != null)
        {
            cir.setReturnValue(false);
        }
    }
}
