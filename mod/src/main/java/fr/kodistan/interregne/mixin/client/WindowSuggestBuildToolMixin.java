package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.client.gui.WindowExtendedBuildTool;
import com.minecolonies.core.client.gui.WindowSuggestBuildTool;
import fr.kodistan.interregne.client.build.BuildMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A hut block set down by hand offers "use the build tool": that opens our build mode, not Structurize's window.
 */
@Mixin(value = WindowSuggestBuildTool.class, remap = false)
public abstract class WindowSuggestBuildToolMixin
{
    @Redirect(method = "buildToolClicked", at = @At(value = "INVOKE", target = "Lcom/ldtteam/structurize/client/gui/WindowExtendedBuildTool;open()V"))
    private void interregne$openBuildMode(final WindowExtendedBuildTool window)
    {
        BuildMode.open();
    }
}
