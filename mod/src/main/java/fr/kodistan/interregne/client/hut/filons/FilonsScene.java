package fr.kodistan.interregne.client.hut.filons;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a game of Les filons like the prototype's canvas: a rock face, glowing nuggets with their specks of gold, the
 * time bar and the score above, the countdown and the result over it. The scene keeps the prototype's 16:9 frame at
 * whatever width the hut window's column has; shapes are drawn in GUI pixels and the text at the GUI's own size, so it
 * stays sharp and readable at every GUI scale.
 */
public final class FilonsScene
{
    private static final ResourceLocation STONE = ResourceLocation.withDefaultNamespace("textures/block/stone.png");
    private static final int FG = 0xFFF0E7D4;
    private static final int MUTED = 0xFFA8997D;
    private static final int GOOD = 0xFF86C96F;
    private static final int NUGGET = 0xFF3B352F;

    private FilonsScene()
    {
    }

    /**
     * The scene's height for a width: the prototype's 16:9.
     */
    public static int height(final int width)
    {
        return width * 9 / 16;
    }

    /**
     * Draws the game in this rectangle; {@code crosshair} is the aim in the 320 × 180 frame when aiming like Valorant,
     * null with the normal cursor.
     */
    public static void render(final GuiGraphics graphics, final Font font, final FilonsGame game, final int x, final int y, final int width, final int height,
      @Nullable final double[] crosshair)
    {
        final double s = width / FilonsAim.WIDTH;
        graphics.enableScissor(x, y, x + width, y + height);
        rock(graphics, x, y, width, height, s);

        for (final FilonsGame.Target target : game.targets())
        {
            nugget(graphics, game, target, x, y, s);
        }
        final int speck = Math.max(1, (int) Math.round(2 * s));
        for (final FilonsGame.Particle p : game.particles())
        {
            final int px = x + (int) Math.round(p.x * s);
            final int py = y + (int) Math.round(p.y * s);
            graphics.fill(px, py, px + speck, py + speck, p.color);
        }
        for (final FilonsGame.Floater f : game.floaters())
        {
            final int alpha = (int) (Math.max(0.05, Math.min(1, f.life)) * 255);
            final int color = alpha << 24 | FilonsGame.GOLD & 0xFFFFFF;
            final Component text = Component.literal(f.text).withStyle(ChatFormatting.BOLD);
            graphics.drawString(font, text, x + (int) Math.round(f.x * s) - font.width(text) / 2, y + (int) Math.round(f.y * s) - 4, color, true);
        }
        hud(graphics, font, game, x, y, width, s);

        switch (game.state())
        {
            case READY -> centred(graphics, font, List.of(Component.literal("Prêt…")), x, y, width, height, FG, 2f);
            case DONE -> result(graphics, font, game, x, y, width, height);
            default ->
            {
            }
        }
        if (crosshair != null && game.state() != FilonsGame.State.DONE)
        {
            crosshair(graphics, x + (int) Math.round(crosshair[0] * s), y + (int) Math.round(crosshair[1] * s));
        }
        graphics.disableScissor();
        // A thin frame, like the prototype's canvas border
        graphics.renderOutline(x, y, width, height, 0xFF3A3226);
    }

    /**
     * Stone tiles (a texture pixel about two scene pixels, the prototype's coarse grain), darkened to its warm grey.
     */
    private static void rock(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final double s)
    {
        final int tile = Math.max(16, (int) Math.round(32 * s));
        for (int ty = 0; ty < height; ty += tile)
        {
            for (int tx = 0; tx < width; tx += tile)
            {
                graphics.blit(STONE, x + tx, y + ty, tile, tile, 0f, 0f, 16, 16, 16, 16);
            }
        }
        graphics.fill(x, y, x + width, y + height, 0x9C2E2720);
    }

    private static void nugget(final GuiGraphics graphics, final FilonsGame game, final FilonsGame.Target target, final int x, final int y, final double s)
    {
        // It pops in over 80 ms
        final double grow = Math.max(0.3, Math.min(1, (game.time() - target.born) / 0.08));
        final int cx = x + (int) Math.round(target.x * s);
        final int cy = y + (int) Math.round(target.y * s);
        final double r = target.radius * s * grow;
        final double glow = target.radius * s * 2.2;
        disc(graphics, cx, cy, glow, 0x16FFD65A);
        disc(graphics, cx, cy, glow * 0.75, 0x1CFFD65A);
        disc(graphics, cx, cy, glow * 0.55, 0x24FFD65A);
        disc(graphics, cx, cy, r, FilonsGame.GOLD);
        disc(graphics, cx, cy, r - 1, NUGGET);
        final int dot = Math.max(1, (int) Math.round(3 * s));
        for (int n = 0; n < target.dots.length; n++)
        {
            final int color = n % 3 == 0 ? FilonsGame.GOLD2 : n % 3 == 1 ? FilonsGame.GOLD : FilonsGame.GOLD3;
            final int dx = cx + (int) Math.round(target.dots[n][0] * s * grow * target.radius / 9);
            final int dy = cy + (int) Math.round(target.dots[n][1] * s * grow * target.radius / 9);
            graphics.fill(dx, dy, dx + dot, dy + dot, color);
        }
    }

    /**
     * A filled disc, one row of pixels at a time.
     */
    private static void disc(final GuiGraphics graphics, final int cx, final int cy, final double r, final int color)
    {
        if (r < 0.5)
        {
            return;
        }
        final int rows = (int) Math.floor(r);
        for (int dy = -rows; dy <= rows; dy++)
        {
            final int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            graphics.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    /**
     * Nuggets and bonus on the first line with the time bar between them, precision and record on the second (a third when
     * the scene is too narrow for both), like the prototype's.
     */
    private static void hud(final GuiGraphics graphics, final Font font, final FilonsGame game, final int x, final int y, final int width, final double s)
    {
        final int pad = Math.max(4, (int) Math.round(8 * s));
        final int row1 = y + Math.max(3, (int) Math.round(10 * s) - 4);
        final String nuggets = "Pépites " + game.hits();
        final String bonus = "+" + game.bonusPercent() + " %";
        graphics.drawString(font, nuggets, x + pad, row1, FG, true);
        graphics.drawString(font, bonus, x + width - pad - font.width(bonus), row1, FilonsGame.GOLD, true);

        // The time bar: centred, as wide as the prototype's, never over the two figures
        final int left = x + pad + font.width(nuggets) + 6;
        final int right = x + width - pad - font.width(bonus) - 6;
        final int full = Math.min((int) Math.round(120 * s), right - left);
        if (full > 8)
        {
            final int bx = Math.max(left, Math.min(right - full, x + (width - full) / 2));
            final int bh = Math.max(3, (int) Math.round(6 * s));
            final int by = row1 + 4 - bh / 2;
            graphics.fill(bx, by, bx + full, by + bh, 0x66000000);
            graphics.fill(bx, by, bx + (int) Math.round(full * game.left()), by + bh, FilonsGame.GOLD);
        }

        final String precision = "Précision " + game.precision();
        final String record = game.recordAffiche();
        final int row2 = row1 + 11;
        graphics.drawString(font, precision, x + pad, row2, MUTED, true);
        if (record == null)
        {
            return;
        }
        if (font.width(precision) + font.width(record) + 3 * pad <= width)
        {
            graphics.drawString(font, record, x + width - pad - font.width(record), row2, MUTED, true);
        }
        else
        {
            graphics.drawString(font, record, x + pad, row2 + 10, MUTED, true);
        }
    }

    /**
     * The result over the darkened game: the nuggets big, the record line, precision and bonus.
     */
    private static void result(final GuiGraphics graphics, final Font font, final FilonsGame game, final int x, final int y, final int width, final int height)
    {
        graphics.fill(x, y, x + width, y + height, 0xB30B0907);
        final Component big = Component.literal(game.hits() + (game.hits() > 1 ? " pépites" : " pépite")).withStyle(ChatFormatting.BOLD);
        final float scale = Math.max(1f, Math.min(2f, (width - 12) / (float) font.width(big)));
        final List<FormattedCharSequence> lines = new ArrayList<>();
        final String recordLine = game.ligneRecord();
        if (recordLine != null)
        {
            lines.addAll(font.split(Component.literal(recordLine), width - 12));
        }
        final List<FormattedCharSequence> rest = font.split(Component.literal((game.shots() == 0 ? "" : "Précision " + game.precision() + "  ·  ") + "bonus +" + game.bonusPercent() + " %"), width - 12);

        final int bigH = Math.round(9 * scale);
        final int total = bigH + 6 + lines.size() * 11 + rest.size() * 10;
        int ty = y + Math.max(2, (height - total) / 2);
        graphics.pose().pushPose();
        graphics.pose().translate(x + (width - font.width(big) * scale) / 2f, ty, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(font, big, 0, 0, FilonsGame.GOLD, true);
        graphics.pose().popPose();
        ty += bigH + 6;
        for (final FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x + (width - font.width(line)) / 2, ty, game.newRecord() ? GOOD : FG, true);
            ty += 11;
        }
        for (final FormattedCharSequence line : rest)
        {
            graphics.drawString(font, line, x + (width - font.width(line)) / 2, ty, FG, true);
            ty += 10;
        }
    }

    private static void centred(final GuiGraphics graphics, final Font font, final List<Component> lines, final int x, final int y, final int width, final int height,
      final int color, final float scale)
    {
        int ty = y + (int) ((height - lines.size() * 10 * scale) / 2);
        for (final Component line : lines)
        {
            graphics.pose().pushPose();
            graphics.pose().translate(x + (width - font.width(line) * scale) / 2f, ty, 0);
            graphics.pose().scale(scale, scale, 1f);
            graphics.drawString(font, line, 0, 0, color, true);
            graphics.pose().popPose();
            ty += (int) (10 * scale);
        }
    }

    /**
     * A small Valorant-like crosshair: four white arms around a gap, outlined in black so it shows on gold and rock alike.
     */
    private static void crosshair(final GuiGraphics graphics, final int cx, final int cy)
    {
        final int gap = 2;
        final int arm = 4;
        // Outline
        graphics.fill(cx - gap - arm - 1, cy - 1, cx - gap + 1, cy + 2, 0xFF000000);
        graphics.fill(cx + gap, cy - 1, cx + gap + arm + 2, cy + 2, 0xFF000000);
        graphics.fill(cx - 1, cy - gap - arm - 1, cx + 2, cy - gap + 1, 0xFF000000);
        graphics.fill(cx - 1, cy + gap, cx + 2, cy + gap + arm + 2, 0xFF000000);
        // Arms
        graphics.fill(cx - gap - arm, cy, cx - gap, cy + 1, 0xFFFFFFFF);
        graphics.fill(cx + gap + 1, cy, cx + gap + arm + 1, cy + 1, 0xFFFFFFFF);
        graphics.fill(cx, cy - gap - arm, cx + 1, cy - gap, 0xFFFFFFFF);
        graphics.fill(cx, cy + gap + 1, cx + 1, cy + gap + arm + 1, 0xFFFFFFFF);
        graphics.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
    }
}
