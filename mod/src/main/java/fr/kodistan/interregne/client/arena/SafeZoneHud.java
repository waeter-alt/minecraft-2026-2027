package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Zone sûre » just above the hotbar, as long as the player is sheltered in their starting room (mod/docs/arenes-gameplay.md,
 * « Arriver et revenir »): nothing can happen to them there, for as long as they like. Nothing out of it.
 */
public final class SafeZoneHud implements HudPart
{
    private static final int GREEN = 0xFF6CF0A8;
    private static final int BACK = 0x90000000;
    private static final int HEIGHT = 13;

    @Override
    public Anchor anchor()
    {
        return Anchor.ABOVE_HOTBAR;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || !state.inSafeZone())
        {
            return 0;
        }
        final Font font = Minecraft.getInstance().font;
        final Component label = Component.translatable("interregne.arena.zone.safe");
        final int width = font.width(label) + 10;
        final int x = (graphics.guiWidth() - width) / 2;
        final int top = y - HEIGHT;
        graphics.fill(x, top, x + width, y, BACK);
        graphics.drawString(font, label, x + 5, top + 3, GREEN, true);
        GimmickHudLayer.span(x, x + width);
        return HEIGHT + 2;
    }
}
