package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import fr.kodistan.interregne.colony.Enseignes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The one place every plan goes through when it is read (ghost, catalogue, site, supply camp): its English signs come out
 * in French, the same on both sides.
 */
@Mixin(value = BlueprintUtil.class, remap = false)
public abstract class BlueprintUtilMixin
{
    @Inject(method = "fixTileEntities", at = @At("RETURN"))
    private static void interregne$enseignes(final int version, final ListTag list, final CallbackInfoReturnable<CompoundTag[]> cir)
    {
        for (final CompoundTag bloc : cir.getReturnValue())
        {
            Enseignes.traduire(bloc);
        }
    }
}
