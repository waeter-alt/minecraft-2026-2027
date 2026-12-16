package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.render.worldevent.ColonyBorderRenderer;
import com.minecolonies.core.client.render.worldevent.WorldEventContext;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.ClientConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The town's red border grid, drawn by MineColonies whenever the wand is in hand, stood in front of everything and was
 * taken for a bug in the sky, during the tutorial and after it (naif-3, 103, 156; naif-5b, 126-128). Only the build mode
 * keeps it, where it helps; the client config {@code buildings.grilleHorsConstruction} brings it back everywhere.
 */
@Mixin(value = ColonyBorderRenderer.class, remap = false)
public abstract class ColonyBorderRendererMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void interregne$gridOnlyInTheBuildMode(final WorldEventContext ctx, final CallbackInfo ci)
    {
        if (!BuildMode.active() && !ClientConfig.borderOutsideBuildMode())
        {
            ci.cancel();
        }
    }
}
