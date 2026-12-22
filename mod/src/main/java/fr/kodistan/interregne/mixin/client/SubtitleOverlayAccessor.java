package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * The subtitles drawn at the last frame, one line each, stacked up from the bottom right corner (ArenaHudLayer).
 */
@Mixin(value = SubtitleOverlay.class, remap = false)
public interface SubtitleOverlayAccessor
{
    @Accessor("audibleSubtitles")
    List<?> interregne$audibleSubtitles();
}
