package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.items.ItemBuildTool;
import fr.kodistan.interregne.client.build.BuildMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The build wand opens our build mode (catalogue, then the view from above) instead of Structurize's build tool window.
 * Both of its uses, in the air and on a block, go through this one method; the scan and shape tools are other items.
 */
@Mixin(value = ItemBuildTool.class, remap = false)
public abstract class ItemBuildToolMixin
{
    @Inject(method = "openBuildToolWindow", at = @At("HEAD"), cancellable = true)
    private static void interregne$openBuildMode(final BlockPos pos, final int groundStyle, final HolderLookup.Provider provider, final CallbackInfo ci)
    {
        BuildMode.open();
        ci.cancel();
    }
}
