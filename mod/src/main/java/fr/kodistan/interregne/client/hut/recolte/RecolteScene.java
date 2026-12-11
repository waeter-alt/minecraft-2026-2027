package fr.kodistan.interregne.client.hut.recolte;

import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.DepotTuning;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Draws a game of La récolte in the order of the mock-up's {@code frame()}: the sky, then the world under the camera's
 * zoom and shake (clouds, the imperial city, hills, ground, the crate, the heap, the falling resources, sparks), the
 * rising texts, then the HUD without zoom (flash, time bar, crate name, bonus gauge, streak, milestone banner,
 * countdown) and the compact result at the top, which leaves the heap in sight.
 * <p>
 * The scene keeps the mock-up's 320 × 200 frame at the width it is given; shapes are drawn in its units on a
 * {@link Canvas}. Text is Minecraft's, outlined in black like the mock-up's stroked text, at the mock-up's size (its
 * cap height: size × scale / 9 GUI units) but never under 1 GUI unit, so the small labels stay readable at every GUI
 * scale. The end result has a lower floor (two screen pixels per font pixel) so it stays compact and leaves the heap
 * in sight; see {@link #result}.
 */
public final class RecolteScene
{
    /**
     * The result's last line when the caller gives none.
     */
    public static final String HINT = "Encaisse la réserve pour l'envoyer à l'entrepôt";

    private static final int W = RecolteGame.W;
    private static final int H = RecolteGame.H;
    private static final int SKY_TOP = 0xFF5B88B8;
    private static final int SKY_LOW = 0xFFA9C6D8;
    private static final int HILLS = 0xFF6F9A4A;
    private static final int GRASS = 0xFF5C8A3A;
    private static final int GRASS_EDGE = 0xFF7FB24F;
    private static final int SOIL = 0xFF7A5A3A;
    private static final int SOIL_DOT = 0xFF6A4C30;
    private static final int TXT = 0xFFEEE3CF;
    private static final int DIM = 0xFFA8987D;
    private static final int RED = 0xFFE0574A;
    private static final int OUTLINE = 0xD9000000;

    private RecolteScene()
    {
    }

    /**
     * The scene's height for a width: the mock-up's 320 × 200.
     */
    public static int height(final int width)
    {
        return width * H / W;
    }

    /**
     * The mouse's x in the scene's frame (0 to 320), for {@link RecolteGame#moveTo}.
     */
    public static double sceneX(final double mouseX, final int x, final int width)
    {
        return Math.max(0, Math.min(W, (mouseX - x) * W / Math.max(1, width)));
    }

    public static void render(final GuiGraphics graphics, final Font font, final RecolteGame game, final Crate crate, final int x, final int y, final int width,
      final int height)
    {
        render(graphics, font, game, crate, x, y, width, height, HINT);
    }

    /**
     * Draws the game in this rectangle, for a colony producing {@code crate}; {@code hint} is the result's last line
     * (where to cash the reserve).
     */
    public static void render(final GuiGraphics graphics, final Font font, final RecolteGame game, @Nullable final Crate crate, final int x, final int y,
      final int width, final int height, final String hint)
    {
        final RecolteSkins.Skin sk = RecolteSkins.of(crate);
        final double s = width / (double) W;
        final double t = game.clock();
        final RecolteGame.State state = game.state();
        final Canvas c = new Canvas(graphics);

        c.flush();
        graphics.enableScissor(x, y, x + width, y + height);
        c.push();
        c.translate(x, y);
        c.scale(s, s);

        // ----- the world, under the zoom and the shake -----
        final double zoom = game.zoom();
        final double shake = game.shake();
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final double shx = shake > 0 ? (random.nextDouble() - 0.5) * shake * 10 : 0;
        final double shy = shake > 0 ? (random.nextDouble() - 0.5) * shake * 10 : 0;
        c.gradient(0, 0, W, H, SKY_TOP, SKY_LOW);
        final double ox = W / 2.0 * (1 - zoom) + shx;
        final double oy = RecolteGame.GROUND * (1 - zoom) + shy;
        c.push();
        c.translate(ox, oy);
        c.scale(zoom, zoom);
        world(c, game, sk, state, t);
        c.pop();

        // Texts rising from the world, at their place under the camera but at their own size
        for (final RecolteGame.Floater f : game.floaters())
        {
            c.alpha(f.alpha());
            draw(c, font, bold(f.text).getVisualOrderText(), ox + zoom * f.x, oy + zoom * f.shownY(), f.color, floaterScale(f.size, s) * f.pop(),
              Align.CENTER, s);
            c.alpha(1);
        }

        // ----- the HUD, without zoom -----
        c.layer();
        if (game.flash() > 0)
        {
            c.alpha(game.flash() * 0.35);
            c.rect(0, 0, W, H, 0xFFFFF8D0);
            c.alpha(1);
        }
        c.rect(8, 8, W - 16, 5, 0x66000000);
        final double tf = game.left();
        c.rect(9, 9, (W - 18) * tf, 3, tf < 0.3 ? RED : RecolteGame.GOLD);

        final int b = game.bonusPercent();
        final boolean full = b >= DepotTuning.BONUS_MAX;
        final double gx = W - 118;
        final double gy = 17;
        final double gw = 108;
        c.rect(gx, gy, gw, 8, 0x73000000);
        final double share = Math.min(1, b / (double) DepotTuning.BONUS_MAX);
        c.rect(gx + 1, gy + 1, (gw - 2) * share, 6, full ? rainbow(t) : RecolteGame.GOLD);
        c.rect(gx + 1, gy + 1, (gw - 2) * share, 2, 0x59FFFFFF);
        // Rows of the mock-up (21, 32, 58), pushed down only when the GUI scale's text floor makes a row taller than the
        // scene leaves for it (a small scene at a big GUI scale): no text then runs over the timer, the row above or the banner
        final double row1 = Math.max(gy + 4, 14 + 4.5 * scale(8, 1, s) / s);
        final double row1Bottom = row1 + 6.5 * scale(8, 1, s) / s;
        final double row2 = Math.max(32, row1Bottom + 1 + 4.5 * scale(7, 1, s) / s);
        final double row2Bottom = row2 + 6.5 * scale(7, 1, s) / s;
        final String bonus = "+" + b + " %";
        text(c, font, bonus, gx - 4, row1, full ? RecolteGame.GREEN : RecolteGame.CREAM, 8, Align.RIGHT, 1 + game.punch() * 0.45, s);
        final boolean streakShown = game.streak() >= 3 && state != RecolteGame.State.DONE && state != RecolteGame.State.IDLE;
        if (streakShown)
        {
            text(c, font, "Série ×" + game.streak(), W - 10, row2, RecolteGame.GREEN, 6, Align.RIGHT, 1 + game.punch() * 0.25, s);
        }
        // The crate's name always on the same row whatever the crate and during a catch's punch: the row is chosen from the
        // longest name against the widest bonus and streak at their full punch, with a clear gap. First row when it fits,
        // else the second (except under the result), else not at all: the crate's skin already says it
        final double gap = Math.max(6, 4 / s);
        double nameWidth = 0;
        for (final RecolteSkins.Skin any : RecolteSkins.all())
        {
            nameWidth = Math.max(nameWidth, width(font, any.name(), 7, 1, s));
        }
        final double bonusRoom = gx - 4 - width(font, "+" + DepotTuning.BONUS_MAX + " %", 8, 1.45, s);
        final double streakRoom = W - 10 - width(font, "Série ×" + DepotTuning.MAX_PLAUSIBLE_CATCHES, 6, 1.25, s);
        if (10 + nameWidth + gap <= bonusRoom)
        {
            text(c, font, sk.name(), 10, row1, RecolteGame.CREAM, 7, Align.LEFT, 1, s);
        }
        else if (state != RecolteGame.State.DONE && 10 + nameWidth + gap <= streakRoom)
        {
            text(c, font, sk.name(), 10, row2, RecolteGame.CREAM, 7, Align.LEFT, 1, s);
        }

        final RecolteGame.Banner banner = game.banner();
        if (banner != null)
        {
            c.alpha(banner.alpha());
            final double bannerY = Math.max(58, row2Bottom + 1 + 4.5 * scale(13, 1, s) / s);
            text(c, font, banner.text, W / 2.0, bannerY, banner.color, 13, Align.CENTER, banner.scale(), s);
            c.alpha(1);
        }
        if (state == RecolteGame.State.READY && game.countdown() > 0)
        {
            text(c, font, String.valueOf(game.countdown()), W / 2.0, 80, RecolteGame.CREAM, 24, Align.CENTER, 1 + game.countdownPulse() * 0.4, s);
        }
        if (state == RecolteGame.State.DONE)
        {
            c.layer();
            c.alpha(Math.min(1, game.overTime() * 4));
            result(c, font, game, s, hint, Math.max(30, row1Bottom + 1));
            c.alpha(1);
        }

        c.pop();
        c.flush();
        graphics.disableScissor();
        // The mock-up's canvas border
        graphics.renderOutline(x, y, width, height, 0xFF4A4034);
    }

    private static void world(final Canvas c, final RecolteGame game, final RecolteSkins.Skin sk, final RecolteGame.State state, final double t)
    {
        c.rect(-200, 30, 30, 6, 0xB3FFFFFF);
        c.rect(30, 30, 30, 6, 0xB3FFFFFF);
        c.rect(36, 26, 18, 4, 0xB3FFFFFF);
        c.rect(220, 46, 40, 6, 0x99FFFFFF);
        c.rect(228, 42, 22, 4, 0x99FFFFFF);
        RecolteCity.draw(c, t);

        final int n = (W + 400) / 8 + 1;
        final double[] hills = new double[n * 2];
        for (int i = 0; i < n; i++)
        {
            final double hx = -200 + i * 8;
            hills[2 * i] = hx;
            hills[2 * i + 1] = 140 + Math.sin(hx / 37) * 10;
        }
        c.under(hills, H + 80, HILLS);
        c.rect(-200, RecolteGame.GROUND, W + 400, 120, GRASS);
        c.rect(-200, RecolteGame.GROUND, W + 400, 2, GRASS_EDGE);
        c.rect(-200, RecolteGame.GROUND + 6, W + 400, 120, SOIL);
        for (int x = -200; x < W + 200; x += 16)
        {
            // The mock-up's ((x/16) % 2) * 6, fractions and signs included
            c.rect(x + ((x / 16.0) % 2) * 6, RecolteGame.GROUND + 10, 4, 3, SOIL_DOT);
        }

        final double bx = game.boxX();
        RecolteSprites.box(c, bx, sk, game.boxSquash());
        final double heap = state == RecolteGame.State.IDLE ? RecolteGame.heapHeight(12) : game.heap();
        RecolteSprites.heap(c, sk, bx, RecolteGame.RIM_Y, heap, game.heapSquash(), t, game.glow());

        // Resources in flight, in front of the heap; wheat sways while it falls
        if (game.running())
        {
            for (final RecolteGame.Item it : game.items())
            {
                final double rot = sk.item() == RecolteSkins.Kind.WHEAT && !it.bounced ? Math.sin(t * 1000 / 180 + it.rot * 3) * 0.45 : it.rot;
                RecolteSprites.item(c, sk.item(), it.x, it.y, rot, 1.1);
            }
        }
        for (final RecolteGame.Particle p : game.particles())
        {
            c.alpha(p.alpha());
            if (p.star)
            {
                RecolteSprites.star(c, p.x, p.y, p.size * 1.4, p.color);
            }
            else
            {
                c.rect(p.x - p.size / 2, p.y - p.size / 2, p.size, p.size, p.color);
            }
        }
        c.alpha(1);
    }

    /**
     * The compact result at the top (the mock-up's 50,30 → 270,76), starting under the bonus at {@code top}. Its text
     * floor is two screen pixels per font pixel rather than one GUI unit: at a big GUI scale the scene is small, and a
     * one-GUI-unit floor made the panel five rows tall, hiding the heap it must leave in sight. When a line still does
     * not fit, the panel widens to the scene; if it then reaches past the mock-up's bottom, the hint (the cash button
     * under the scene says the same) is left out.
     */
    private static void result(final Canvas c, final Font font, final RecolteGame game, final double s, final String hint, final double top)
    {
        final double floor = Math.min(1, 2 / Math.max(1, Minecraft.getInstance().getWindow().getGuiScale()));
        final int b = game.bonusPercent();
        final String title = "Récolte terminée !  +" + b + " %" + (b >= DepotTuning.BONUS_MAX ? " (max)" : "");
        final String stats = game.caught() + " attrapées · " + game.missed() + " tombées · meilleure série " + game.best();
        ResultLayout layout = ResultLayout.of(font, s, floor, top, title, stats, hint);
        if (hint != null && !hint.isEmpty() && top + layout.height > RESULT_BOTTOM)
        {
            layout = ResultLayout.of(font, s, floor, top, title, stats, null);
        }
        c.rect(layout.x, top, layout.width, layout.height, 0xE6140F0C);
        c.rect(layout.x, top, layout.width, 2, RecolteGame.GOLD);
        for (int i = 0; i < layout.rows.size(); i++)
        {
            final double[] m = layout.metrics.get(i);
            draw(c, font, layout.rows.get(i), layout.x + layout.width / 2, top + m[0], (int) m[2], m[1], Align.CENTER, s);
        }
    }

    /**
     * Where the mock-up's result panel ends (30 + 46), plus a little room for the push under the bonus row.
     */
    private static final double RESULT_BOTTOM = 80;

    private record ResultLayout(double x, double width, double height, List<FormattedCharSequence> rows, List<double[]> metrics)
    {
        static ResultLayout of(final Font font, final double s, final double floor, final double top, final String title, final String stats,
          @Nullable final String hint)
        {
            final String[] texts = {title, stats, hint};
            final int[] colors = {RecolteGame.GOLD, TXT, DIM};
            final double[] sizes = {8.5, 6, 5.5};
            final double[] minRows = {14, 12, 12};
            boolean fits = true;
            for (int i = 0; i < texts.length; i++)
            {
                if (texts[i] != null && font.width(bold(texts[i])) * scale(sizes[i], 1, s, floor) > 220 * s - 8)
                {
                    fits = false;
                }
            }
            final double panelX = fits ? 50 : 8;
            final double panelW = W - 2 * panelX;
            final double avail = panelW * s - 8;

            final List<FormattedCharSequence> rows = new ArrayList<>();
            final List<double[]> metrics = new ArrayList<>();
            double used = 5;
            for (int i = 0; i < texts.length; i++)
            {
                if (texts[i] == null || texts[i].isEmpty())
                {
                    continue;
                }
                final double k = scale(sizes[i], 1, s, floor);
                final List<FormattedCharSequence> split = font.split(bold(texts[i]), Math.max(20, (int) Math.floor(avail / k)));
                for (int r = 0; r < split.size(); r++)
                {
                    final double rowH = Math.max(r == 0 ? minRows[i] : 0, (9 * k + 1) / s);
                    rows.add(split.get(r));
                    metrics.add(new double[] {used + rowH / 2, k, colors[i], rowH});
                    used += rowH;
                }
            }
            return new ResultLayout(panelX, panelW, Math.max(46, used + 4), rows, metrics);
        }
    }

    private enum Align
    {
        LEFT, CENTER, RIGHT
    }

    private static Component bold(final String text)
    {
        return Component.literal(text).withStyle(ChatFormatting.BOLD);
    }

    /**
     * The text's scale in GUI units: the mock-up's size (as cap height), never under 1, then its pop.
     */
    private static double scale(final double size, final double pop, final double s)
    {
        return scale(size, pop, s, 1);
    }

    private static double scale(final double size, final double pop, final double s, final double floor)
    {
        return Math.max(floor, size * s / 9) * pop;
    }

    /**
     * A rising text's scale in GUI units: the mock-up's size, rounded down to whole screen pixels per font pixel (never
     * bigger than the mock-up, Minecraft's font being wider than its own), never under one screen pixel. Not the HUD's
     * 1 GUI unit floor: in a scene narrower than the mock-up, it made the « +1 % » of every catch (4 to 8 a second)
     * cover the heap.
     */
    private static double floaterScale(final double size, final double s)
    {
        final double gui = Minecraft.getInstance().getWindow().getGuiScale();
        return Math.max(1, Math.floor(size * s / 9 * gui)) / gui;
    }

    private static double width(final Font font, final String text, final double size, final double pop, final double s)
    {
        return font.width(bold(text)) * scale(size, pop, s) / s;
    }

    /**
     * Text centred vertically on (x, y) of the scene's frame; returns its left edge in that frame.
     */
    private static double text(final Canvas c, final Font font, final String text, final double x, final double y, final int color, final double size, final Align align,
      final double pop, final double s)
    {
        return draw(c, font, bold(text).getVisualOrderText(), x, y, color, scale(size, pop, s), align, s);
    }

    private static double draw(final Canvas c, final Font font, final FormattedCharSequence text, final double x, final double y, final int color, final double k,
      final Align align, final double s)
    {
        final double w = font.width(text);
        final double dx = switch (align)
        {
            case LEFT -> 0;
            case CENTER -> -w / 2;
            case RIGHT -> -w;
        };
        final double left = x + dx * k / s;
        // Font turns an alpha under 4 into opaque: a text that faded out is simply not drawn
        if (c.alpha() * (color >>> 24) / 255.0 < 0.02)
        {
            return left;
        }
        c.push();
        c.pose().translate(x, y, c.z());
        c.scale(k / s, k / s);
        font.drawInBatch8xOutline(text, (float) dx, -3.5f, c.tint(color), c.tint(OUTLINE), c.pose().last().pose(), c.graphics().bufferSource(),
          LightTexture.FULL_BRIGHT);
        c.pop();
        return left;
    }

    /**
     * The mock-up's hsl(t × 200, 90 %, 65 %): the bonus gauge cycling through the rainbow at BONUS MAX.
     */
    private static int rainbow(final double t)
    {
        final double h = ((t * 200) % 360 + 360) % 360 / 360;
        final double l = 0.65;
        final double sat = 0.9;
        final double q = l < 0.5 ? l * (1 + sat) : l + sat - l * sat;
        final double p = 2 * l - q;
        final int r = (int) Math.round(hue(p, q, h + 1 / 3.0) * 255);
        final int g = (int) Math.round(hue(p, q, h) * 255);
        final int bl = (int) Math.round(hue(p, q, h - 1 / 3.0) * 255);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static double hue(final double p, final double q, double t)
    {
        if (t < 0)
        {
            t += 1;
        }
        if (t > 1)
        {
            t -= 1;
        }
        if (t < 1 / 6.0)
        {
            return p + (q - p) * 6 * t;
        }
        if (t < 1 / 2.0)
        {
            return q;
        }
        if (t < 2 / 3.0)
        {
            return p + (q - p) * (2 / 3.0 - t) * 6;
        }
        return p;
    }
}
