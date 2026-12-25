package fr.kodistan.interregne.mixin.client;

import com.ldtteam.blockui.views.BOWindow;
import com.ldtteam.structurize.client.gui.WindowExtendedBuildTool;
import com.minecolonies.core.client.gui.WindowSuggestBuildTool;
import fr.kodistan.interregne.client.build.BaguettePortee;
import fr.kodistan.interregne.client.build.BuildMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A hut block set down by hand offers "use the build tool": that opens our build mode with this very hut, its ghost on the
 * spot the block was meant for, instead of Structurize's window.
 */
@Mixin(value = WindowSuggestBuildTool.class, remap = false)
public abstract class WindowSuggestBuildToolMixin
{
    @Shadow
    @Final
    private BlockPos pos;

    @Shadow
    @Final
    private BlockState building;

    /** Where the wand stays closed, before the hut and the wand change hands: the window closes and the line over the hotbar shows. */
    @Inject(method = "buildToolClicked", at = @At("HEAD"), cancellable = true)
    private void interregne$horsDeSaVille(final CallbackInfo ci)
    {
        if (!BaguettePortee.ouvre())
        {
            ((BOWindow) (Object) this).close();
            ci.cancel();
        }
    }

    @Redirect(method = "buildToolClicked", at = @At(value = "INVOKE", target = "Lcom/ldtteam/structurize/client/gui/WindowExtendedBuildTool;open()V"))
    private void interregne$openBuildMode(final WindowExtendedBuildTool window)
    {
        BuildMode.openFor(building.getBlock(), pos);
    }
}
