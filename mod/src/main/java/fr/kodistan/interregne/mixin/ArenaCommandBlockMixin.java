package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaDimensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BaseCommandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The command blocks kept in an arena never report to the operators (mod/docs/mode-pvp.md, 3.3): the arenas turned
 * commandBlockOutput off themselves, a global rule the import removes. Without this, the particles of Les Portes alone
 * sent some 45 grey lines a second to every op on the server, whatever their dimension, and into the server log.
 * TrackOutput does not help: shouldInformAdmins never reads it.
 */
@Mixin(BaseCommandBlock.class)
public abstract class ArenaCommandBlockMixin
{
    @Shadow
    public abstract ServerLevel getLevel();

    @Inject(method = "shouldInformAdmins", at = @At("HEAD"), cancellable = true)
    private void interregne$silentInArena(final CallbackInfoReturnable<Boolean> cir)
    {
        if (ArenaDimensions.isArena(getLevel().dimension()))
        {
            cir.setReturnValue(false);
        }
    }
}
