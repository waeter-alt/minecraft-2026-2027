package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Influence gauge of the PvP HUD (mod/docs/arenes-retours-1/9-jauge.md), under the bonuses top left: the session's
 * Influence on a velvet plate, with a 2 pixel bar under the figure.
 * <ul>
 *   <li>While the player captures a hill, the bar fills with the capture, the plate shakes faster and faster and the
 *   figure blinks gold. The capture is worked out here from the objectives the client already has (position, radius,
 *   progress, contested, holder), run on between two packets: no network change.</li>
 *   <li>Each gain the server sends (channel {@code influence}: kill, bounty, streak, objective) flies as a « +N » from
 *   the right of the crosshair to the right of the gauge, then flashes, chimes, and the figure rolls up.</li>
 * </ul>
 */
public final class InfluenceGauge
{
    /** The channel of the gains, {@code ArenaScoring.INFLUENCE_CHANNEL} on the server. */
    public static final String CHANNEL = "influence";

    public static final int HEIGHT = 18;
    private static final int ICON = 12;
    private static final ResourceLocation ICON_TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");
    private static final ResourceLocation GAIN_SOUND = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene.influence.gain");

    private static final int VELVET = 0xE02E1A52;
    private static final int VELVET_EDGE = 0xFF140A28;
    private static final int VELVET_LIGHT = 0xFF4E3282;
    private static final int PURPLE = 0xFFB27CFF;
    private static final int GOLD = 0xFFFFC940;
    private static final int TRACK = 0x80000000;

    private static final int KILL_COLOUR = 0xFFFFFFFF;
    private static final int BOUNTY_COLOUR = 0xFFFFD34A;
    private static final int STREAK_COLOUR = 0xFFFF9A1F;
    private static final int OBJECTIVE_COLOUR = 0xFF5BE36B;

    static final long FLY_MS = 800;
    static final long STAGGER_MS = 120;
    static final long ROLL_MS = 600;
    static final long FLASH_MS = 300;
    static final int MAX_FLYING = 4;
    /** The « +N » start this far left of the crosshair (its right edge) and this far above it. */
    private static final int START_CLEAR = 24;
    private static final int START_RISE = 18;
    /** A capture is run on from the last two packets at most this long after the last one (one comes a second). */
    private static final long EXTRAPOLATE_MS = 1200;
    /** Height of a hill, which the client is not told: the server checks from 1 under its centre to its height. */
    private static final double HILL_HEIGHT = 4;

    /** A « +N » on its way. */
    static final class Flyer
    {
        int amount;
        final int colour;
        final long start;

        Flyer(final int amount, final int colour, final long start)
        {
            this.amount = amount;
            this.colour = colour;
            this.start = start;
        }
    }

    private static final List<Flyer> FLYING = new ArrayList<>();
    private static long lastStart;
    private static long flashAt = Long.MIN_VALUE / 2;
    private static boolean rolling;
    private static long rollFrom;
    private static long rollTo;
    private static long rollStart;
    private static long seenEntry = -1;

    /** The capture: the payload last seen, the two last values received and when, the value drawn. */
    private static ArenaGimmickPayload seenState;
    private static float lastValue = -1;
    private static long lastAt;
    private static float prevValue = -1;
    private static long prevAt;
    private static float shownCapture;

    /** UiShot: the clock stands still at this moment, 0 for the real one. */
    private static long frozenAt;

    private InfluenceGauge()
    {
    }

    /** What a UiShot capture shows. */
    public enum Demo
    {
        /** The gauge at rest. */
        REST,
        /** The player in a hill at 60 % (the objectives must have it around the player). */
        CAPTURE,
        /** Two « +N » flying, a flash just gone off, the figure rolling up. */
        GAINS
    }

    static long now()
    {
        return frozenAt != 0 ? frozenAt : System.currentTimeMillis();
    }

    /** The gauge back to rest, the clock running (each HUD capture starts with it). */
    public static void reset()
    {
        FLYING.clear();
        lastStart = 0;
        flashAt = Long.MIN_VALUE / 2;
        rolling = false;
        seenState = null;
        lastValue = -1;
        prevValue = -1;
        shownCapture = 0;
        frozenAt = 0;
        seenEntry = ClientArena.enteredAtMillis();
    }

    /**
     * Fake data for the UiShot captures, the clock stopped. Call after the arena state is set (its Influence is the
     * figure shown); {@link Demo#CAPTURE} also needs the objectives set, with a hill around the player.
     */
    public static void demo(final Demo demo)
    {
        reset();
        final long now = System.currentTimeMillis();
        frozenAt = now;
        if (demo == Demo.CAPTURE)
        {
            shownCapture = 0.6F;
        }
        else if (demo == Demo.GAINS)
        {
            FLYING.add(new Flyer(12, BOUNTY_COLOUR, now - FLY_MS * 3 / 4));
            FLYING.add(new Flyer(5, KILL_COLOUR, now - FLY_MS * 9 / 20));
            lastStart = now - FLY_MS * 9 / 20;
            flashAt = now - FLASH_MS / 3;
            rolling = true;
            rollStart = now - ROLL_MS / 2;
            rollFrom = 12;
            rollTo = 20;
        }
    }

    /** The channel {@code influence}: kind = the source, strength = the amount. */
    static void onFx(final ArenaFxPayload payload)
    {
        onGain(payload.kind(), Math.round(payload.strength()));
    }

    /** A gain of Influence just paid to this player: a « +N » takes off. */
    public static void onGain(final String source, final int amount)
    {
        if (amount <= 0)
        {
            return;
        }
        final long now = now();
        if (FLYING.size() >= MAX_FLYING)
        {
            // Never more than four on screen: the next ones add to the last one leaving
            FLYING.get(FLYING.size() - 1).amount += amount;
            return;
        }
        final long start = Math.max(now, lastStart + STAGGER_MS);
        lastStart = start;
        FLYING.add(new Flyer(amount, colour(source), start));
    }

    static int colour(final String source)
    {
        return switch (source)
        {
            case "prime" -> BOUNTY_COLOUR;
            case "serie" -> STREAK_COLOUR;
            case "objectif" -> OBJECTIVE_COLOUR;
            default -> KILL_COLOUR;
        };
    }

    /**
     * Draws the gauge and the « +N » on their way, in the HUD's scaled space.
     *
     * @param influence   the session's Influence the server last told
     * @param columnRight the right edge of the bonuses above: the « +N » never cross that column
     * @return the right edge of the gauge
     */
    static int draw(final GuiGraphics graphics, final Font font, final int x, final int y, final long influence, final int columnRight,
      final float scale)
    {
        final long now = now();
        // Another arena entered (or another UiShot capture set up): the old gains and a frozen demo go
        if (seenEntry != ClientArena.enteredAtMillis())
        {
            reset();
        }
        land(now);
        final long figure = figure(now, influence);
        final float capture = capture(now);
        final boolean capturing = capture >= 0;

        final String text = Long.toString(figure);
        final int textX = x + 3 + ICON + 3;
        final int right = textX + Math.max(font.width(text), font.width("000")) + 4;
        int dx = 0;
        int dy = 0;
        if (capturing)
        {
            // ±1 pixel, faster as the bar fills
            final double speed = 0.015 + 0.05 * capture;
            dx = (int) Math.round(Math.sin(now * speed));
            dy = (int) Math.round(Math.cos(now * speed * 1.3));
        }
        final int left = x + dx;
        final int top = y + dy;
        final int plateRight = right + dx;

        final long sinceFlash = now - flashAt;
        final boolean flash = sinceFlash >= 0 && sinceFlash < FLASH_MS;
        final float fade = flash ? 1F - sinceFlash / (float) FLASH_MS : 0F;
        if (flash)
        {
            graphics.fill(left - 2, top - 2, plateRight + 2, top + HEIGHT + 2, (int) (fade * 0x90) << 24 | 0xFFFFFF);
        }
        InterregneHud.roundedPlate(graphics, left, top, plateRight, top + HEIGHT, VELVET, VELVET_EDGE, VELVET_LIGHT);
        graphics.blit(ICON_TEXTURE, left + 3, top + 3, ICON, ICON, 0, 0, 16, 16, 16, 16);
        final boolean blink = capturing && (now / 250) % 2 == 0;
        graphics.drawString(font, text, textX + dx, top + 3, blink ? GOLD : PURPLE, true);
        final int barLeft = textX + dx;
        final int barRight = plateRight - 4;
        graphics.fill(barLeft, top + HEIGHT - 4, barRight, top + HEIGHT - 2, TRACK);
        if (capturing && capture > 0)
        {
            graphics.fill(barLeft, top + HEIGHT - 4, barLeft + Math.round((barRight - barLeft) * Math.min(1F, capture)), top + HEIGHT - 2, GOLD);
        }
        if (flash)
        {
            graphics.fill(left + 1, top + 1, plateRight - 1, top + HEIGHT - 1, (int) (fade * 0x50) << 24 | 0xFFFFFF);
        }

        flyers(graphics, font, now, Math.max(right, columnRight) + 4, y + HEIGHT / 2 - 4, scale);
        return right;
    }

    /** The « +N » that arrived: removed, flash and chime. */
    private static void land(final long now)
    {
        for (int i = FLYING.size() - 1; i >= 0; i--)
        {
            final Flyer flyer = FLYING.get(i);
            if (now - flyer.start >= FLY_MS)
            {
                FLYING.remove(i);
                flashAt = now;
                if (frozenAt == 0)
                {
                    chime(flyer.amount);
                }
            }
        }
    }

    private static void chime(final int amount)
    {
        // Higher for a bigger gain
        final float pitch = 0.9F + Math.min(0.9F, amount / 40F);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(GAIN_SOUND, SoundSource.MASTER, 0.6F, pitch,
          SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /**
     * The figure drawn: the Influence the server told, less what is still on its way (it counts once arrived), rolled
     * from the old value to the new over {@link #ROLL_MS}. A lower total with a « +N » in the air is the server's state
     * arriving after the gain: the figure never rolls down for it.
     */
    private static long figure(final long now, final long influence)
    {
        long pending = 0;
        for (final Flyer flyer : FLYING)
        {
            pending += flyer.amount;
        }
        final long target = Math.max(0, influence - pending);
        if (!rolling)
        {
            rolling = true;
            rollFrom = target;
            rollTo = target;
            rollStart = now;
        }
        else if (target > rollTo)
        {
            rollFrom = rolled(now);
            rollTo = target;
            rollStart = now;
        }
        else if (target < rollTo && FLYING.isEmpty())
        {
            // Lower without a gain flying (a new session): straight to it
            rollFrom = target;
            rollTo = target;
            rollStart = now;
        }
        return rolled(now);
    }

    private static long rolled(final long now)
    {
        final float t = Math.min(1F, Math.max(0F, (now - rollStart) / (float) ROLL_MS));
        final float eased = 1F - (1F - t) * (1F - t);
        return rollFrom + Math.round((rollTo - rollFrom) * eased);
    }

    private static void flyers(final GuiGraphics graphics, final Font font, final long now, final int endX, final int endY, final float scale)
    {
        if (FLYING.isEmpty())
        {
            return;
        }
        final int width = (int) (graphics.guiWidth() / scale);
        final int height = (int) (graphics.guiHeight() / scale);
        // From the left of the crosshair, up and left to the gauge's right: the path never crosses the crosshair, its hit
        // marker, the « +N PV » on its right or the big announcement under it (retours 1, point 9: they piled up there)
        final float startRight = width / 2F - START_CLEAR;
        final float startY = height / 2F - START_RISE;
        for (final Flyer flyer : FLYING)
        {
            final long elapsed = now - flyer.start;
            if (elapsed < 0)
            {
                continue;
            }
            final String text = "+" + flyer.amount;
            final float t = Math.min(1F, elapsed / (float) FLY_MS);
            final float eased = t * t;
            final float size = 1.6F - 0.8F * eased;
            final float startX = Math.max(endX, startRight - font.width(text) * 1.6F);
            final float px = startX + (endX - startX) * eased;
            final float py = startY + (Math.max(endY, 0) - startY) * eased;
            final int alpha = Math.max(4, (int) (255 * Math.min(1F, elapsed / 80F)));
            graphics.pose().pushPose();
            graphics.pose().translate(px, py, 0);
            graphics.pose().scale(size, size, 1);
            graphics.drawString(font, text, 0, 0, alpha << 24 | (flyer.colour & 0xFFFFFF), true);
            graphics.pose().popPose();
            // The objective markers, placed after, step aside rather than sit on it
            GimmickHudLayer.cover(px * scale, py * scale, (px + (font.width(text) + 1) * size) * scale, (py + font.lineHeight * size) * scale);
        }
    }

    /**
     * The capture this player is making, 0 to 1, or -1 when none: in the radius of an open hill nobody contests, that
     * nobody holds or their side holds. Run on between two packets at the pace of the last two, and eased.
     */
    static float capture(final long now)
    {
        final float received = received();
        if (frozenAt != 0)
        {
            return received < 0 ? -1 : shownCapture;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (received < 0)
        {
            lastValue = -1;
            prevValue = -1;
            seenState = state;
            shownCapture = 0;
            return -1;
        }
        if (state != seenState || lastValue < 0)
        {
            seenState = state;
            prevValue = lastValue;
            prevAt = lastAt;
            lastValue = received;
            lastAt = now;
        }
        float target = lastValue;
        if (prevValue >= 0 && lastAt > prevAt && now - lastAt < EXTRAPOLATE_MS && lastValue > prevValue)
        {
            final float rate = (lastValue - prevValue) / (lastAt - prevAt);
            target = Math.min(1F, lastValue + rate * (now - lastAt));
        }
        shownCapture += (target - shownCapture) * 0.2F;
        return shownCapture;
    }

    /** The capture as the last objectives received tell it, -1 when the player makes none. */
    private static float received()
    {
        final Minecraft mc = Minecraft.getInstance();
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || mc.player == null)
        {
            return -1;
        }
        final Map<Integer, CompoundTag> details = new HashMap<>();
        if (state.extra().contains(ArenaObjectives.EXTRA_LIST, Tag.TAG_LIST))
        {
            final ListTag list = state.extra().getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
            {
                details.put(list.getCompound(i).getInt("i"), list.getCompound(i));
            }
        }
        final Vec3 at = mc.player.position();
        float best = -1;
        for (int i = 0; i < state.objectives().size(); i++)
        {
            final ArenaGimmickPayload.Objective objective = state.objectives().get(i);
            final CompoundTag detail = details.get(i);
            if (!ArenaObjectives.ZONE.equals(objective.type()) || objective.contested() || detail == null || !detail.contains("rayon"))
            {
                continue;
            }
            if (detail.contains("attente") && GimmickHudLayer.ticksLeft(detail.getInt("attente")) > 0)
            {
                continue;
            }
            if (!objective.holderName().isEmpty() && !ObjectiveHud.ownSide(objective))
            {
                continue;
            }
            if (inHill(objective.pos(), detail.getFloat("rayon"), at))
            {
                best = Math.max(best, objective.progress());
            }
        }
        return best;
    }

    static boolean inHill(final Vec3 centre, final double radius, final Vec3 at)
    {
        final double dx = at.x - centre.x;
        final double dz = at.z - centre.z;
        return dx * dx + dz * dz <= radius * radius && at.y >= centre.y - 1 && at.y <= centre.y + HILL_HEIGHT;
    }
}
