package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The safe zone's bar, just above the hotbar (mod/docs/arenes-gameplay.md, 3.1 and 12): « Zone sûre · Éjection dans
 * 12 s » and a bar that empties until the pad throws the player out; red and pulsing for the last 3 seconds.
 * Nothing out of a safe zone.
 */
public final class SafeZoneHud implements HudPart
{
    private static final int GREEN = 0xFF6CF0A8;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int LOW = 0xFFFF5555;
    private static final int BACK = 0x90000000;
    private static final int TRACK = 0xFF2A2A2A;
    private static final int MIN_WIDTH = 104;
    private static final int HEIGHT = 18;
    private static final int LOW_TICKS = 60;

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
        final Minecraft mc = Minecraft.getInstance();
        final Font font = mc.font;
        final int left = GimmickHudLayer.ticksLeft(state.safeZoneTicks());
        final int total = Math.max(1, state.safeZoneTotal());
        final boolean low = left <= LOW_TICKS;
        final Component label = Component.translatable("interregne.arena.zone.safe");
        final Component eject = Component.translatable("interregne.arena.zone.eject", Mth.ceil(left / 20.0));
        final String dot = " · ";
        final int textWidth = font.width(label) + font.width(dot) + font.width(eject);
        final int width = Math.max(MIN_WIDTH, textWidth + 8);
        final int x = (graphics.guiWidth() - width) / 2;
        final int top = y - HEIGHT;
        graphics.fill(x, top, x + width, y, BACK);

        int textX = x + (width - textWidth) / 2;
        graphics.drawString(font, label, textX, top + 3, GREEN, true);
        textX += font.width(label);
        graphics.drawString(font, dot, textX, top + 3, TEXT, true);
        textX += font.width(dot);
        final boolean pulse = low && (mc.level == null || mc.level.getGameTime() / 5 % 2 == 0);
        graphics.drawString(font, eject, textX, top + 3, pulse ? LOW : TEXT, true);

        final int barLeft = x + 4;
        final int barRight = x + width - 4;
        final int barTop = top + 13;
        graphics.fill(barLeft, barTop, barRight, barTop + 3, TRACK);
        final int filled = Math.round((barRight - barLeft) * Mth.clamp(left / (float) total, 0, 1));
        graphics.fill(barLeft, barTop, barLeft + filled, barTop + 3, low ? LOW : GREEN);
        GimmickHudLayer.span(x, x + width);
        return HEIGHT + 2;
    }
}
