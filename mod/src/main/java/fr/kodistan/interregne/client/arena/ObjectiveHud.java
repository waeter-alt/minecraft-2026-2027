package fr.kodistan.interregne.client.arena;

import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The objectives on the HUD (mod/docs/arenes-gameplay.md, 2.5 and 12):
 * <ul>
 *   <li>{@link Panel}, top centre under the event banner: the last announcement in big for 3 s (« Duncan prend La
 *   Forge »), then one compact row per objective (icon, name, state on the right, bar under it: green for one's side,
 *   red for an enemy, blinking when contested), and « no opponent: no gain » when a capture would pay nothing;</li>
 *   <li>{@link Arrows}: where each objective is, a marker with its distance when it is in view, an arrow at the edge of
 *   the screen when it is not. A door about to open shows only in its last 10 s.</li>
 * </ul>
 * Same scale rule as the PvP HUD: drawn smaller from a GUI scale of 3 up.
 */
public final class ObjectiveHud
{
    static final double SCREEN_SIZE = 1.95;
    static final int GOLD = 0xFFFFC940;
    static final int WHITE = 0xFFFFFFFF;
    static final int GREY = 0xFFA8A8A8;
    static final int OWN = 0xFF5CE65C;
    static final int ENEMY = 0xFFFF5A4A;
    static final int RED = 0xFFFF3030;
    static final int PLATE = 0xC0181410;
    static final int PLATE_EDGE = 0xFF000000;
    static final int PLATE_LIGHT = 0xFF4A3B2A;
    static final int BAR_BACK = 0xFF2A2420;
    static final int ROW_MIN = 150;
    static final int ROW_HEIGHT = 20;
    /** Extra height of a row that also says what taking it gives, on its own plate under the bar. */
    static final int EFFECT_HEIGHT = 10;
    /** The effect line: light parchment, readable on the dark plate whatever the sky or stone behind. */
    static final int EFFECT = 0xFFE0D3B0;
    static final int MAX_ROWS = 3;
    static final long FLASH_MILLIS = 3000;
    /** A door that has not opened yet shows its arrow only this close to opening. */
    static final int DOOR_SOON_TICKS = 200;
    /** Room left free on each side of the top centre (bonuses and Influence on the left, kill feed on the right). */
    static final int SIDE = 90;

    private static int lastSeq = -1;
    private static long flashAt;
    private static CompoundTag flash = new CompoundTag();
    /** The bar shown for each row, run towards the last value received (a packet a second would make it jump). */
    private static final Map<Integer, float[]> SHOWN = new HashMap<>();

    /** UiShot: the announcement stays up for the whole capture run. */
    private static boolean holdFlash;

    private ObjectiveHud()
    {
    }

    /** For the UiShot captures: the last announcement shown for as long as the capture takes. */
    public static void holdFlashForDemo(final boolean hold)
    {
        holdFlash = hold;
        lastSeq = -1;
    }

    static float scale()
    {
        final double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        return guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
    }

    /** One objective row as drawn: what the payload says, plus its details (countdowns, carrier). */
    record Row(ArenaGimmickPayload.Objective objective, int opensIn, int ground, int holdLeft, UUID carrier, double radius)
    {
        boolean waiting()
        {
            return opensIn > 0;
        }
    }

    static List<Row> rows(final ArenaGimmickPayload state)
    {
        final Map<Integer, CompoundTag> details = new HashMap<>();
        if (state.extra().contains(ArenaObjectives.EXTRA_LIST, Tag.TAG_LIST))
        {
            final ListTag list = state.extra().getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
            {
                final CompoundTag tag = list.getCompound(i);
                details.put(tag.getInt("i"), tag);
            }
        }
        final java.util.ArrayList<Row> rows = new java.util.ArrayList<>();
        for (int i = 0; i < state.objectives().size(); i++)
        {
            final CompoundTag detail = details.getOrDefault(i, new CompoundTag());
            rows.add(new Row(state.objectives().get(i), detail.contains("attente") ? GimmickHudLayer.ticksLeft(detail.getInt("attente")) : 0,
              detail.contains("sol") ? GimmickHudLayer.ticksLeft(detail.getInt("sol")) : -1,
              detail.contains("reste") ? GimmickHudLayer.ticksLeft(detail.getInt("reste")) : 0,
              detail.hasUUID("porteur") ? detail.getUUID("porteur") : ArenaEventPayload.NOBODY, detail.contains("rayon") ? detail.getFloat("rayon") : -1));
        }
        return rows;
    }

    static boolean mine(final Row row)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getUUID().equals(row.carrier());
    }

    /** One's own side holds it: oneself by name (no colony), or one's colony. */
    static boolean ownSide(final ArenaGimmickPayload.Objective objective)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || objective.holderName().isEmpty())
        {
            return false;
        }
        if (objective.holderName().equals(mc.player.getGameProfile().getName()))
        {
            return true;
        }
        return objective.holderColony() >= 0 && Announcer.ownSide(ArenaEventPayload.NOBODY, objective.holderColony());
    }

    static Component name(final String id)
    {
        return Component.translatableWithFallback("interregne.arena.objective." + id, id);
    }

    /** What taking an objective gives, until its key is in the language files (retours 1, point 5). */
    private static final Map<String, String> EFFECT_FALLBACK = Map.of(
      "noyau", "Surcharge : tous les pièges contre l'ennemi",
      "forge", "Lame en fusion et marche sur la lave",
      "relique", "Bénédiction : vitesse, plané infini, régénération");

    /**
     * The short line inside the plate of an objective nobody holds yet, under its bar, saying what taking it does
     * ({@code interregne.arena.objective.<id>.effect}), also while it waits to open; null when it has none, once it is
     * held, or while the player stands in its circle capturing it (the capture bar speaks then).
     */
    static Component effect(final Row row)
    {
        final ArenaGimmickPayload.Objective objective = row.objective();
        if (!objective.holderName().isEmpty() || mine(row))
        {
            return null;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (row.radius() > 0 && mc.player != null && ArenaObjectives.ZONE.equals(objective.type())
          && InfluenceGauge.inHill(objective.pos(), row.radius(), mc.player.position()))
        {
            return null;
        }
        final String key = "interregne.arena.objective." + objective.id() + ".effect";
        if (I18n.exists(key))
        {
            return Component.translatable(key);
        }
        final String fallback = EFFECT_FALLBACK.get(objective.id());
        return fallback == null ? null : Component.literal(fallback);
    }

    static int seconds(final int ticks)
    {
        return (ticks + 19) / 20;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Top centre: the announcement, the rows, the no-gain line. */
    public static final class Panel implements HudPart
    {
        @Override
        public Anchor anchor()
        {
            return Anchor.TOP_CENTER;
        }

        @Override
        public int order()
        {
            return 10;
        }

        @Override
        public int render(final GuiGraphics graphics, final DeltaTracker delta, final int top)
        {
            final ArenaGimmickPayload state = GimmickHudLayer.state();
            if (state == null)
            {
                return 0;
            }
            final Minecraft mc = Minecraft.getInstance();
            final Font font = mc.font;
            final float scale = scale();
            final int width = (int) (graphics.guiWidth() / scale);
            final long now = System.currentTimeMillis();
            if (state.extra().contains(ArenaObjectives.EXTRA_ANNOUNCE, Tag.TAG_COMPOUND))
            {
                final CompoundTag tag = state.extra().getCompound(ArenaObjectives.EXTRA_ANNOUNCE);
                if (tag.getInt("seq") != lastSeq)
                {
                    lastSeq = tag.getInt("seq");
                    flash = tag.copy();
                    flashAt = now;
                }
            }
            final List<Row> rows = rows(state);
            final boolean flashing = !flash.isEmpty() && (holdFlash || now - flashAt < FLASH_MILLIS);
            if (rows.isEmpty() && !flashing)
            {
                return 0;
            }
            graphics.pose().pushPose();
            graphics.pose().scale(scale, scale, 1);
            int y = (int) Math.ceil(top / scale);
            final int start = y;
            if (flashing)
            {
                y += announcement(graphics, font, width, y, now);
            }
            boolean unpaid = false;
            final int shown = Math.min(MAX_ROWS, rows.size());
            int rowWidth = ROW_MIN;
            final Component[] effects = new Component[shown];
            for (int i = 0; i < shown; i++)
            {
                rowWidth = Math.max(rowWidth, font.width(name(rows.get(i).objective().id())) + 14 + 8 + font.width(status(rows.get(i))) + 6);
                effects[i] = effect(rows.get(i));
                if (effects[i] != null)
                {
                    rowWidth = Math.max(rowWidth, font.width(effects[i]) + 8);
                }
            }
            rowWidth = Math.max(Math.min(ROW_MIN, width - 8), Math.min(rowWidth, width - 2 * SIDE));
            for (int i = 0; i < shown; i++)
            {
                final Row row = rows.get(i);
                y += row(graphics, font, row, effects[i], i, (width - rowWidth) / 2, y, rowWidth) + 2;
                unpaid |= row.objective().unpaid() && !ClientArena.incognito();
            }
            if (unpaid && shown > 0)
            {
                // On a plate of its own: bare grey text vanished against a light sky or stone
                final Component line = Component.translatable("interregne.arena.objective.no_gain");
                final int lineWidth = Math.min(font.width(line) + 8, width - 4);
                final int left = (width - lineWidth) / 2;
                InterregneHud.roundedPlate(graphics, left, y, left + lineWidth, y + font.lineHeight + 3, PLATE, PLATE_EDGE, PLATE_LIGHT);
                fitted(graphics, font, line, left, y + 2, lineWidth, EFFECT);
                y += font.lineHeight + 4;
            }
            graphics.pose().popPose();
            final int covered = Math.max(rowWidth, flashing ? width - 2 * SIDE : 0);
            // The markers and arrows keep out of it
            GimmickHudLayer.span((width - covered) / 2F * scale, (width + covered) / 2F * scale);
            return (int) Math.ceil((y - start + 2) * scale);
        }

        /** A line centred on a box, made smaller rather than cut when the box is narrower. */
        private static void fitted(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int boxWidth, final int colour)
        {
            final int textWidth = font.width(text);
            final float fit = Math.min(1F, (boxWidth - 8F) / Math.max(1, textWidth));
            graphics.pose().pushPose();
            graphics.pose().translate(x + (boxWidth - textWidth * fit) / 2F, y + (1 - fit) * font.lineHeight / 2F, 0);
            graphics.pose().scale(fit, fit, 1);
            graphics.drawString(font, text, 0, 0, colour, true);
            graphics.pose().popPose();
        }

        /** The last announcement, 1.5 times the text size, fading out in its last half second. */
        private static int announcement(final GuiGraphics graphics, final Font font, final int width, final int y, final long now)
        {
            final String key = flash.getString("cle");
            final Component objective = name(flash.getString("obj"));
            final String who = flash.getString("qui");
            final Component text = switch (key)
            {
                case "captured" -> Component.translatable("interregne.arena.objective.captured", who, objective);
                case "carrier" -> Component.translatable("interregne.arena.objective.carrier", who, objective);
                case "dropped" -> Component.translatable("interregne.arena.objective.dropped", objective);
                case "returned" -> Component.translatable("interregne.arena.objective.returned", objective);
                case "moved" -> Component.translatable("interregne.arena.objective.moved", objective);
                default -> Component.translatable("interregne.arena.objective.opened", objective);
            };
            final Minecraft mc = Minecraft.getInstance();
            final boolean self = mc.player != null && flash.hasUUID("uuid") && mc.player.getUUID().equals(flash.getUUID("uuid"));
            final int colour;
            if (who.isEmpty())
            {
                colour = GOLD;
            }
            else if (self || Announcer.ownSide(flash.hasUUID("uuid") ? flash.getUUID("uuid") : ArenaEventPayload.NOBODY, flash.getInt("camp")))
            {
                colour = OWN;
            }
            else
            {
                colour = ENEMY;
            }
            final long left = holdFlash ? FLASH_MILLIS : FLASH_MILLIS - (now - flashAt);
            final int alpha = (int) (255 * Math.max(0.1, Math.min(1, left / 500.0)));
            final float big = Math.min(1.5F, (width - 2F * SIDE) / Math.max(1, font.width(text)));
            graphics.pose().pushPose();
            graphics.pose().translate((width - font.width(text) * big) / 2F, y, 0);
            graphics.pose().scale(big, big, 1);
            graphics.drawString(font, text, 0, 0, (alpha << 24) | (colour & 0xFFFFFF), true);
            graphics.pose().popPose();
            return (int) Math.ceil(font.lineHeight * big) + 3;
        }

        private static String status(final Row row)
        {
            final ArenaGimmickPayload.Objective objective = row.objective();
            switch (objective.type())
            {
                case ArenaObjectives.ZONE ->
                {
                    if (row.waiting())
                    {
                        return Component.translatableWithFallback("interregne.arena.objective.in", "dans %s s", seconds(row.opensIn())).getString();
                    }
                    if (objective.contested())
                    {
                        return Component.translatable("interregne.arena.objective.contested").getString();
                    }
                    return objective.holderName();
                }
                case ArenaObjectives.CARRIER ->
                {
                    if (mine(row))
                    {
                        return Component.translatable("interregne.arena.objective.hold").getString() + " " + seconds(row.holdLeft()) + " s";
                    }
                    if (row.ground() >= 0)
                    {
                        return Component.translatableWithFallback("interregne.arena.objective.ground", "à terre %s s", seconds(row.ground())).getString();
                    }
                    return objective.holderName();
                }
                default ->
                {
                    if (row.waiting())
                    {
                        return Component.translatableWithFallback("interregne.arena.objective.in", "dans %s s", seconds(row.opensIn())).getString();
                    }
                    return Component.translatableWithFallback("interregne.arena.objective.open", "ouverte").getString();
                }
            }
        }

        /**
         * One objective on its plate; what taking it gives, when there is something to say, goes under the bar on the
         * same plate so it reads as that objective's line and never sits bare between two rows. Returns its height.
         */
        private static int row(final GuiGraphics graphics, final Font font, final Row row, final Component effect, final int index, final int x, final int y,
          final int width)
        {
            final ArenaGimmickPayload.Objective objective = row.objective();
            final int height = ROW_HEIGHT + (effect == null ? 0 : EFFECT_HEIGHT);
            InterregneHud.roundedPlate(graphics, x, y, x + width, y + height, PLATE, PLATE_EDGE, PLATE_LIGHT);
            if (effect != null)
            {
                fitted(graphics, font, effect, x, y + ROW_HEIGHT - 1, width, EFFECT);
            }
            final boolean blink = (System.currentTimeMillis() / 250) % 2 == 0;
            final int barColour;
            if (objective.type().equals(ArenaObjectives.DOOR))
            {
                barColour = GOLD;
            }
            else if (objective.contested())
            {
                barColour = blink ? RED : WHITE;
            }
            else if (mine(row) || ownSide(objective))
            {
                barColour = OWN;
            }
            else if (!objective.holderName().isEmpty())
            {
                barColour = ENEMY;
            }
            else
            {
                barColour = WHITE;
            }
            icon(graphics, objective.type(), x + 4, y + 3, row.waiting() ? GREY : barColour == WHITE ? GOLD : barColour);
            final String status = status(row);
            final int room = width - 15 - 4 - (status.isEmpty() ? 0 : font.width(status) + 6);
            String name = name(objective.id()).getString();
            if (font.width(name) > room)
            {
                name = font.plainSubstrByWidth(name, Math.max(0, room - font.width("…"))) + "…";
            }
            graphics.drawString(font, name, x + 15, y + 3, row.waiting() ? GREY : WHITE, true);
            if (!status.isEmpty())
            {
                final int statusColour;
                if (objective.contested())
                {
                    statusColour = blink ? RED : WHITE;
                }
                else if (row.waiting() || row.ground() >= 0)
                {
                    statusColour = GREY;
                }
                else if (objective.holderName().isEmpty())
                {
                    statusColour = GOLD;
                }
                else
                {
                    statusColour = holderColour(objective, mine(row));
                }
                graphics.drawString(font, status, x + width - 4 - font.width(status), y + 3, statusColour, true);
            }
            final int barLeft = x + 4;
            final int barRight = x + width - 4;
            final int barTop = y + 13;
            graphics.fill(barLeft, barTop, barRight, barTop + 4, BAR_BACK);
            final float value = smooth(index, objective.id(), row.waiting() ? 0 : objective.progress());
            final int filled = barLeft + Math.round((barRight - barLeft) * value);
            if (filled > barLeft)
            {
                graphics.fill(barLeft, barTop, filled, barTop + 4, barColour);
                graphics.fill(barLeft, barTop, filled, barTop + 1, 0x40FFFFFF);
            }
            return height;
        }

        private static int holderColour(final ArenaGimmickPayload.Objective objective, final boolean mine)
        {
            if (mine || ownSide(objective))
            {
                return OWN;
            }
            final Integer colony = objective.holderColony() >= 0 ? ColonyColors.ofColony(objective.holderColony(), true) : null;
            return colony == null ? ENEMY : 0xFF000000 | colony;
        }

        /** The value drawn moves at most a twentieth of the bar per frame towards the one received, so it fills smoothly. */
        private static float smooth(final int index, final String id, final float target)
        {
            final float[] shown = SHOWN.computeIfAbsent(index * 31 + id.hashCode(), key -> new float[] {target});
            final float step = 0.02F;
            if (Math.abs(shown[0] - target) <= step || target == 0 || target == 1)
            {
                shown[0] = target;
            }
            else
            {
                shown[0] += Math.signum(target - shown[0]) * step;
            }
            return shown[0];
        }
    }

    /** A small icon in fills: a diamond for a hill, a gem on a stand for a relic, an arch for a door. 9 px square. */
    static void icon(final GuiGraphics graphics, final String type, final int x, final int y, final int colour)
    {
        switch (type)
        {
            case ArenaObjectives.ZONE ->
            {
                for (int row = 0; row < 9; row++)
                {
                    final int half = 4 - Math.abs(row - 4);
                    graphics.fill(x + 4 - half, y + row, x + 5 + half, y + row + 1, colour);
                }
            }
            case ArenaObjectives.CARRIER ->
            {
                for (int row = 0; row < 6; row++)
                {
                    final int half = row < 3 ? row + 1 : 5 - row;
                    graphics.fill(x + 4 - half, y + row, x + 5 + half, y + row + 1, colour);
                }
                graphics.fill(x + 2, y + 7, x + 7, y + 9, colour);
            }
            default ->
            {
                graphics.fill(x + 1, y + 2, x + 3, y + 9, colour);
                graphics.fill(x + 6, y + 2, x + 8, y + 9, colour);
                graphics.fill(x + 2, y, x + 7, y + 2, colour);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Markers in view, arrows at the edge for what is out of view. */
    public static final class Arrows implements HudPart
    {
        static final int EDGE = 18;
        /** Markers and arrows stay above the hotbar, the health and the food. */
        static final int BOTTOM = 64;

        /** Half the size of an arrow with its icon, at scale 1. */
        private static final int ARROW_REACH = 16;

        /**
         * Where a marker or an arrow centred on (x, y), reaching {@code left}, {@code up}, {@code right} and {@code down}
         * from it, is drawn: there, or beside what the HUD shows there (panel, kill feed, announcement), above the hotbar.
         */
        private static int[] keepOut(final int x, final int y, final float left, final float up, final float right, final float down, final int height)
        {
            final int wanted = Math.min(y, height - BOTTOM);
            final int[] at = GimmickHudLayer.place(x - left, wanted - up, left + right, up + down, 0, height - BOTTOM + down);
            return at == null ? new int[] {x, wanted} : new int[] {Math.round(at[0] + left), Math.round(at[1] + up)};
        }

        @Override
        public Anchor anchor()
        {
            return Anchor.FREE;
        }

        @Override
        public int render(final GuiGraphics graphics, final DeltaTracker delta, final int ignored)
        {
            final ArenaGimmickPayload state = GimmickHudLayer.state();
            final Minecraft mc = Minecraft.getInstance();
            if (state == null || mc.player == null)
            {
                return 0;
            }
            final Camera camera = mc.gameRenderer.getMainCamera();
            final Vec3 eye = camera.getPosition();
            final Vector3f look = camera.getLookVector();
            final Vector3f up = camera.getUpVector();
            final Vector3f left = camera.getLeftVector();
            final int width = graphics.guiWidth();
            final int height = graphics.guiHeight();
            final double focal = (height / 2.0) / Math.tan(Math.toRadians(mc.options.fov().get() / 2.0));
            int index = 0;
            for (final Row row : rows(state))
            {
                if (index++ >= MAX_ROWS)
                {
                    break;
                }
                final ArenaGimmickPayload.Objective objective = row.objective();
                if (mine(row) || objective.type().equals(ArenaObjectives.DOOR) && row.waiting() && row.opensIn() > DOOR_SOON_TICKS)
                {
                    continue;
                }
                final Vec3 target = objective.pos().add(0, objective.type().equals(ArenaObjectives.ZONE) ? 1.5 : 0.5, 0);
                final Vec3 d = target.subtract(eye);
                final double x = -(d.x * left.x() + d.y * left.y() + d.z * left.z());
                final double y = d.x * up.x() + d.y * up.y() + d.z * up.z();
                final double z = d.x * look.x() + d.y * look.y() + d.z * look.z();
                final int colour = colour(row);
                final int distance = (int) Math.round(d.length());
                if (z > 0.1)
                {
                    final double sx = width / 2.0 + x / z * focal;
                    final double sy = height / 2.0 - y / z * focal;
                    if (sx >= EDGE && sx <= width - EDGE && sy >= EDGE && sy <= height - BOTTOM)
                    {
                        final float scale = scale();
                        final float half = Math.max(6, mc.font.width(distance + " m") / 2F + 1) * scale;
                        final int[] at = keepOut((int) sx, (int) sy, half, 11 * scale, half, 10 * scale, height);
                        marker(graphics, mc.font, objective.type(), at[0], at[1], colour, distance);
                        continue;
                    }
                }
                // Out of view: the direction on the screen plane (left/right and up/down hold behind the camera too)
                final double ax = Math.abs(x) + Math.abs(y) < 1.0E-3 ? 0 : x;
                final double ay = Math.abs(x) + Math.abs(y) < 1.0E-3 ? 1 : -y;
                final double angle = Math.atan2(ay, ax);
                final double hx = width / 2.0 - EDGE;
                final double cos = Math.cos(angle);
                final double sin = Math.sin(angle);
                // Up to the top edge, down to just above the hotbar
                final double hy = sin < 0 ? height / 2.0 - EDGE : height / 2.0 - BOTTOM;
                final double t = Math.min(Math.abs(cos) < 1.0E-6 ? Double.MAX_VALUE : hx / Math.abs(cos), Math.abs(sin) < 1.0E-6 ? Double.MAX_VALUE : hy / Math.abs(sin));
                final int ex = (int) Math.round(width / 2.0 + cos * t);
                final float reach = ARROW_REACH * scale();
                final int[] at = keepOut(ex, (int) Math.round(height / 2.0 + sin * t), reach, reach, reach, reach, height);
                arrow(graphics, objective.type(), at[0], at[1], (float) angle, colour);
            }
            return 0;
        }

        private static int colour(final Row row)
        {
            final ArenaGimmickPayload.Objective objective = row.objective();
            if (objective.type().equals(ArenaObjectives.DOOR) || objective.holderName().isEmpty())
            {
                return GOLD;
            }
            if (objective.contested())
            {
                return RED;
            }
            return ownSide(objective) ? OWN : ENEMY;
        }

        private static void marker(final GuiGraphics graphics, final Font font, final String type, final int x, final int y, final int colour,
          final int distance)
        {
            final float scale = scale();
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(scale, scale, 1);
            icon(graphics, type, -5, -9, 0xFF000000);
            icon(graphics, type, -4, -10, colour);
            final String text = distance + " m";
            graphics.drawString(font, text, -font.width(text) / 2, 1, colour, true);
            graphics.pose().popPose();
        }

        /** A triangle pointing outward, the objective's icon just inside it. */
        private static void arrow(final GuiGraphics graphics, final String type, final float x, final float y, final float angle, final int colour)
        {
            final float scale = scale();
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.pose().pushPose();
            graphics.pose().mulPose(Axis.ZP.rotation(angle));
            for (int c = 0; c <= 8; c++)
            {
                final int half = Math.round(6 * (1 - c / 8F));
                graphics.fill(c - 1, -half - 1, c + 1, half + 1, 0xFF000000);
            }
            for (int c = 0; c <= 7; c++)
            {
                final int half = Math.round(5 * (1 - c / 7F));
                graphics.fill(c, -half, c + 1, half + 1, colour);
            }
            graphics.pose().popPose();
            final int ix = (int) Math.round(-Math.cos(angle) * 11) - 4;
            final int iy = (int) Math.round(-Math.sin(angle) * 11) - 4;
            icon(graphics, type, ix + 1, iy + 1, 0xFF000000);
            icon(graphics, type, ix, iy, colour);
            graphics.pose().popPose();
        }
    }
}
