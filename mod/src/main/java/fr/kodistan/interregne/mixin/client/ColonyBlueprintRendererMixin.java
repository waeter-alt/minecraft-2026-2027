package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.minecolonies.core.client.render.worldevent.ColonyBlueprintRenderer;
import com.minecolonies.core.client.render.worldevent.WorldEventContext;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.catalogue.NearPreviewRefresh;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

/**
 * The ghost of a neighbouring building at its maximum level, drawn while a blueprint is previewed next to it, was slow: MineColonies
 * looked for the neighbours only when the player had walked 12.5 blocks and loaded what it found once a second. Look again as soon as
 * the preview moves, and load every other tick.
 */
@Mixin(value = ColonyBlueprintRenderer.class, remap = false)
public abstract class ColonyBlueprintRendererMixin
{
    @Shadow
    private static BlockPos lastCacheRebuild;

    @Inject(method = "renderBlueprints", at = @At("HEAD"))
    private static void interregne$lookAgainWhenThePreviewMoves(final WorldEventContext ctx, final CallbackInfo ci)
    {
        if (NearPreviewRefresh.previewMoved())
        {
            lastCacheRebuild = null;
        }
    }

    /**
     * In the build mode during the tutorial, the neighbours' maximum level is only outlined (their boxes, drawn apart): the
     * town hall's level-5 ghost, a castle around the level-1 building, filled the screen and hid what was being placed
     * (naif-1, 024). Once the tutorial is finished they come back whole: the end card points at them.
     */
    @WrapWithCondition(method = "renderBlueprints", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/core/client/render/worldevent/WorldEventContext;renderBlueprint(Lcom/ldtteam/structurize/storage/rendering/types/BlueprintPreviewData;Ljava/util/Collection;)V"))
    private static boolean interregne$outlineOnlyDuringTheTutorial(final WorldEventContext context, final BlueprintPreviewData preview, final Collection<?> positions)
    {
        return !(BuildMode.active() && ClientTutorial.guide());
    }

    @ModifyConstant(method = "renderBlueprints", constant = @Constant(longValue = 20L))
    private static long interregne$loadPendingBlueprintsSooner(final long every)
    {
        return 2L;
    }
}
