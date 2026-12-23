package fr.kodistan.interregne.mixin;

import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import fr.kodistan.interregne.cite.CiteGarde;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No town claims a chunk of the imperial city's lands (cite.CiteGarde), neither at its founding nor when a building grows:
 * the city is no town's, whatever the founding distance is set to. Releasing a claim is never stopped.
 */
@Mixin(value = ChunkDataHelper.class, remap = false)
public abstract class ChunkClaimCiteMixin
{
    @Inject(method = "tryClaim", at = @At("HEAD"), cancellable = true)
    private static void interregne$notTheCity(final ServerLevel world, final BlockPos chunkBlockPos, final boolean add, final Colony colony,
      final boolean forceOwnerChange, final CallbackInfoReturnable<Boolean> cir)
    {
        if (add && CiteGarde.chunkProtege(world, chunkBlockPos.getX() >> 4, chunkBlockPos.getZ() >> 4))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "tryClaimBuilding", at = @At("HEAD"), cancellable = true)
    private static void interregne$notTheCityForBuildings(final ServerLevel world, final BlockPos chunkBlockPos, final boolean add, final Colony colony,
      final BlockPos buildingPos, final CallbackInfoReturnable<Boolean> cir)
    {
        if (add && CiteGarde.chunkProtege(world, chunkBlockPos.getX() >> 4, chunkBlockPos.getZ() >> 4))
        {
            cir.setReturnValue(false);
        }
    }
}
