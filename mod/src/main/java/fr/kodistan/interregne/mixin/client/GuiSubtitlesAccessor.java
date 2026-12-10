package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The vanilla subtitles: the arena's kill feed gives way to them on a short screen (ArenaHudLayer).
 */
@Mixin(value = Gui.class, remap = false)
public interface GuiSubtitlesAccessor
{
    @Accessor("subtitleOverlay")
    SubtitleOverlay interregne$subtitleOverlay();
}
