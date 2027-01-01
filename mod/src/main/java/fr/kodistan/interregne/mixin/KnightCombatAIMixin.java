package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.core.entity.ai.combat.AttackMoveAI;
import com.minecolonies.core.entity.ai.workers.guard.KnightCombatAI;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.war.Force;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A légionnaire always strikes, with no sword, with the strength, the rhythm and the bonuses of his level ({@link Force}): the
 * same as the légionnaire who storms the town.
 */
@Mixin(value = KnightCombatAI.class, remap = false)
public abstract class KnightCombatAIMixin extends AttackMoveAI<EntityCitizen>
{
    @Unique
    private final Force.Charge interregne$charge = new Force.Charge();

    private KnightCombatAIMixin(final EntityCitizen user, final ITickRateStateMachine<?> machine)
    {
        super(user, machine);
    }

    /** Asked at each round of the AI while there is a target still worth fighting: when a charge may start. */
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void interregne$bareHanded(final CallbackInfoReturnable<Boolean> cir)
    {
        final ICitizenData citizen = user.getCitizenData();
        if (citizen != null && target != null)
        {
            interregne$charge.lancer(user, target, Force.niveau(citizen));
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "getAttackDamage", at = @At("HEAD"), cancellable = true)
    private void interregne$troopDamage(final CallbackInfoReturnable<Double> cir)
    {
        final ICitizenData citizen = user.getCitizenData();
        if (citizen != null)
        {
            cir.setReturnValue(Force.degats(Garrison.LEGIONNAIRE, Force.niveau(citizen)));
        }
    }

    /** One less: the next blow waits for the clock to have passed this delay, not reached it. */
    @Inject(method = "getAttackDelay", at = @At("HEAD"), cancellable = true)
    private void interregne$cadence(final CallbackInfoReturnable<Integer> cir)
    {
        cir.setReturnValue(Force.CADENCE_MELEE - 1);
    }

    @WrapOperation(method = "doAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean interregne$bonus(final LivingEntity cible, final DamageSource source, final float degats, final Operation<Boolean> coup)
    {
        final boolean touche = coup.call(cible, source, degats);
        if (touche && user.getCitizenData() != null)
        {
            interregne$charge.percuter(user, cible);
            Force.coupLarge(user, cible, Force.niveau(user.getCitizenData()), source, degats);
        }
        return touche;
    }
}
