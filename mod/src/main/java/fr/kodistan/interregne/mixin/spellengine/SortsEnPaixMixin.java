package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.pvp.PaixDesVilles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A spell's fire, slowness or push is not damage: where a town forbids the harm, the whole harmful spell passes by the
 * player. Healing stays free.
 */
@Mixin(targets = "net.spell_engine.internals.target.EntityRelations", remap = false)
public abstract class SortsEnPaixMixin
{
    @Inject(method = "actionAllowed", at = @At("HEAD"), cancellable = true)
    private static void interregne$paixDesVilles(@Coerce final Object focus, @Coerce final Object intent, final LivingEntity from, final Entity to, final CallbackInfoReturnable<Boolean> cir)
    {
        if (from instanceof ServerPlayer lanceur && to instanceof ServerPlayer vise && "HARMFUL".equals(((Enum<?>) intent).name())
              && PaixDesVilles.protege(lanceur, vise))
        {
            cir.setReturnValue(false);
        }
    }
}
