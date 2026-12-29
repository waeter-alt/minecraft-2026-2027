package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.deplacement.Retenue;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un bâtiment vient de changer de place et son journal n'est pas encore sur le disque : voir {@link Retenue}. */
@Mixin(ChunkMap.class)
public abstract class RetenueChunkMixin
{
    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void interregne$retenir(final ChunkAccess chunk, final CallbackInfoReturnable<Boolean> cir)
    {
        if (Retenue.chunkRetenu(level, chunk.getPos()))
        {
            // Faux : /save-all flush recommence tant qu'on répond vrai
            cir.setReturnValue(false);
        }
    }
}
