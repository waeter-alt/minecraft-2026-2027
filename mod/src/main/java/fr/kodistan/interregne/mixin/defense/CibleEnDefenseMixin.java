package fr.kodistan.interregne.mixin.defense;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.api.entity.other.AbstractFastMinecoloniesEntity;
import com.minecolonies.core.entity.ai.combat.AttackMoveAI;
import com.minecolonies.core.entity.ai.workers.guard.RangerCombatAI;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.minecolonies.core.entity.pathfinding.pathresults.PathResult;
import fr.kodistan.interregne.war.DefenseVille;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An archère with a post ({@link DefenseVille#ordre}) shoots from it: she neither walks up to her target nor backs away from
 * it. Without one both methods are MineColonies' own.
 */
@Mixin(value = RangerCombatAI.class, remap = false)
public abstract class CibleEnDefenseMixin extends AttackMoveAI<EntityCitizen>
{
    private CibleEnDefenseMixin(final EntityCitizen user, final ITickRateStateMachine<?> machine)
    {
        super(user, machine);
    }

    @Inject(method = "moveInAttackPosition", at = @At("HEAD"), cancellable = true)
    private void interregne$tirerDuPoste(final LivingEntity cible, final CallbackInfoReturnable<PathResult<?>> cir)
    {
        if (DefenseVille.ordre(user) != null)
        {
            cir.setReturnValue(null);
        }
    }

    @WrapOperation(method = "doAttack", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/core/entity/pathfinding/navigation/EntityNavigationUtils;walkAwayFrom(Lcom/minecolonies/api/entity/other/AbstractFastMinecoloniesEntity;Lnet/minecraft/core/BlockPos;ID)Z"))
    private boolean interregne$sansReculer(final AbstractFastMinecoloniesEntity archere, final BlockPos loin, final int distance, final double vitesse, final Operation<Boolean> reculer)
    {
        return DefenseVille.ordre(user) == null && reculer.call(archere, loin, distance, vitesse);
    }
}
