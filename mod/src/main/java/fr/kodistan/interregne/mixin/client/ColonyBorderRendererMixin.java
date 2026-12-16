package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.render.worldevent.ColonyBorderRenderer;
import com.minecolonies.core.client.render.worldevent.WorldEventContext;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The town's red border grid, drawn by MineColonies whenever the wand is in hand, stood in front of everything during the
 * tutorial (naif-3, 103, 156). In the world it waits for the tutorial's end; the build mode keeps it, where it helps.
 */
@Mixin(value = ColonyBorderRenderer.class, remap = false)
public abstract class ColonyBorderRendererMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void interregne$noGridInTheWorldDuringTheTutorial(final WorldEventContext ctx, final CallbackInfo ci)
    {
        if (ClientTutorial.guide() && !BuildMode.active())
        {
            ci.cancel();
        }
    }
}
