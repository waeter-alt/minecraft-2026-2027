package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.core.entity.ai.combat.AttackMoveAI;
import com.minecolonies.core.entity.ai.combat.CombatUtils;
import com.minecolonies.core.entity.ai.workers.guard.RangerCombatAI;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.war.Force;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An archère always shoots, with no bow, with the strength, the rhythm, the aim and the bonuses of her level ({@link Force}):
 * the same as the archère who storms the town.
 */
@Mixin(value = RangerCombatAI.class, remap = false)
public abstract class RangerCombatAIMixin extends AttackMoveAI<EntityCitizen>
{
    private RangerCombatAIMixin(final EntityCitizen user, final ITickRateStateMachine<?> machine)
    {
        super(user, machine);
    }

    @Unique
    private int interregne$niveau()
    {
        final ICitizenData citizen = user.getCitizenData();
        return citizen == null ? 1 : Force.niveau(citizen);
    }

    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void interregne$noBow(final CallbackInfoReturnable<Boolean> cir)
    {
        cir.setReturnValue(true);
    }

    @Inject(method = "calculateDamage", at = @At("HEAD"), cancellable = true)
    private void interregne$troopDamage(final AbstractArrow arrow, final CallbackInfoReturnable<Double> cir)
    {
        cir.setReturnValue(Force.degats(Garrison.ARCHERE, interregne$niveau()));
    }

    /** One less: the next arrow waits for the clock to have passed this delay, not reached it. */
    @Inject(method = "getAttackDelay", at = @At("HEAD"), cancellable = true)
    private void interregne$cadence(final CallbackInfoReturnable<Integer> cir)
    {
        cir.setReturnValue(Force.CADENCE_ARC - 1);
    }

    /** MineColonies gives more to a high tower and to a fixed post: here the level alone counts, and the height. */
    @Inject(method = "getAttackDistance", at = @At("HEAD"), cancellable = true)
    private void interregne$portee(final CallbackInfoReturnable<Double> cir)
    {
        cir.setReturnValue(Force.portee(interregne$niveau(), user, target));
    }

    @Redirect(method = "doAttack", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/core/entity/ai/combat/CombatUtils;createArrowForShooter(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/entity/projectile/AbstractArrow;"))
    private AbstractArrow interregne$fleche(final LivingEntity tireuse, @Local(argsOnly = true) final LivingEntity cible)
    {
        return Force.fleche(tireuse, cible, interregne$niveau());
    }

    @Redirect(method = "doAttack", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/core/entity/ai/combat/CombatUtils;shootArrow(Lnet/minecraft/world/entity/projectile/AbstractArrow;Lnet/minecraft/world/entity/LivingEntity;F)V"))
    private void interregne$tir(final AbstractArrow arrow, final LivingEntity cible, final float ecart)
    {
        if (arrow instanceof Force.Fleche fleche)
        {
            Force.tirer(fleche, cible);
            return;
        }
        CombatUtils.shootArrow(arrow, cible, ecart);
    }
}
