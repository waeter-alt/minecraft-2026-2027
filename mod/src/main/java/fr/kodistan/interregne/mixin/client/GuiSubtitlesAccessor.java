package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.SubtitleOverlay;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The vanilla subtitles: the arena's kill feed gives way to them on a short screen (ArenaHudLayer). The vanilla title and
 * its subtitle: the Influence gauge in the spotlight keeps above them, the feed and the free parts out of them. Whether the
 * held item's name and the action bar show now: in an arena both are written over the spell bar (BarreSorts).
 */
@Mixin(value = Gui.class, remap = false)
public interface GuiSubtitlesAccessor
{
    @Accessor("subtitleOverlay")
    SubtitleOverlay interregne$subtitleOverlay();

    @Nullable
    @Accessor("title")
    Component interregne$title();

    @Nullable
    @Accessor("subtitle")
    Component interregne$subtitle();

    @Accessor("titleTime")
    int interregne$titleTime();

    @Accessor("toolHighlightTimer")
    int interregne$nomObjet();

    @Accessor("overlayMessageTime")
    int interregne$message();
}
