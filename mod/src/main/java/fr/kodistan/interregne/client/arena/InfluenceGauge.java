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
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Influence gauge of the PvP HUD (mod/docs/arenes-retours-1/9-jauge.md), under the bonuses top left: the session's
 * Influence on a velvet plate, with a 2 pixel bar under the figure.
 * <ul>
 *   <li>While the player captures a hill, the gauge makes the same trip as for a gain and stays out: its capture bar
 *   takes all its width, with the percentage and the hill's name, the plate shakes faster and faster and the figure
 *   blinks gold. It goes back {@link #CAPTURE_LINGER_MS} after the capture stops. The capture is worked out here from
 *   the objectives the client already has (position, radius, height, progress, contested, holder), run on between two
 *   packets: no network change.</li>
 *   <li>Each gain the server sends (channel {@code influence}: kill, bounty, streak, objective) puts the gauge in the
 *   spotlight (docs/oneshot/arenes-retours-2-conception.md, 3.2): it slides above the crosshair and grows about five
 *   times longer ({@link Phase#GO}), shows the « +N » in its source's colour and the source in words
 *   ({@link Phase#HOLD}, longer with each new gain, 3 s at most), then goes back ({@link Phase#RETURN}). Its place is
 *   chosen as it sets off ({@link InfluenceSpotlight#place}); when that place gets cut (the top centre stack, a vanilla
 *   title), a gain's trip goes back at once, while a capture's trip moves to the place that fits now. Where nothing
 *   fits, it grows where it is. An elimination's announcement stays above it ({@link #aimTop}).</li>
 *   <li>Each « +N » pops in the plate, then flashes, chimes, and the figure rolls up.</li>
 * </ul>
 */
public final class InfluenceGauge
{
    /** The channel of the gains, {@code ArenaScoring.INFLUENCE_CHANNEL} on the server. */
    public static final String CHANNEL = "influence";

    public static final int HEIGHT = InfluenceSpotlight.ROW;
    private static final int ICON = 12;
    private static final ResourceLocation ICON_TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");
    private static final ResourceLocation GAIN_SOUND = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene.influence.gain");

    private static final int VELVET = 0xE02E1A52;
    private static final int VELVET_EDGE = 0xFF140A28;
    private static final int VELVET_LIGHT = 0xFF4E3282;
    private static final int PURPLE = 0xFFB27CFF;
    private static final int GOLD = 0xFFFFC940;
    private static final int TRACK = 0x80000000;
    private static final int SOURCE_TEXT = 0xFFE8DDFF;

    private static final int KILL_COLOUR = 0xFFFFFFFF;
    private static final int BOUNTY_COLOUR = 0xFFFFD34A;
    private static final int STREAK_COLOUR = 0xFFFF9A1F;
    private static final int OBJECTIVE_COLOUR = 0xFF5BE36B;

    static final long GO_MS = 180;
    static final long HOLD_MS = 1600;
    /** A new gain makes the hold longer, never past this from the hold's start. */
    static final long HOLD_MAX_MS = 3000;
    static final long RETURN_MS = 250;
    /** A « +N » jumps and fades in over this, then counts: flash, chime, roll. */
    static final long POP_MS = 300;
    static final long ROLL_MS = 600;
    static final long FLASH_MS = 300;
    /** The « +N » in the spotlight, this many times the font. */
    private static final float GAIN_SIZE = 1.25F;
    /** A capture is run on from the last two packets at most this long after the last one (one comes a second). */
    private static final long EXTRAPOLATE_MS = 1200;
    /** A hill's height when its details have none: the server checks from 1 under its centre to its height. */
    private static final double HILL_HEIGHT = 4;
    /** The gauge stays out this long after the capture stops: a step on the hill's edge does not send it back and forth. */
    static final long CAPTURE_LINGER_MS = 600;
    /** A capture grown where it is looks this often for its place above the crosshair again. */
    private static final long RETRY_MS = 500;

    /** Where the gauge is in its trip to the spotlight. */
    enum Phase
    {
        REST, GO, HOLD, RETURN
    }

    /** A gain not counted yet: it pops, then lands. */
    private record Gain(int amount, long start)
    {
    }

    private static final List<Gain> PENDING = new ArrayList<>();
    private static long flashAt = Long.MIN_VALUE / 2;
    private static boolean rolling;
    private static long rollFrom;
    private static long rollTo;
    private static long rollStart;
    private static long seenEntry = -1;

    private static Phase phase = Phase.REST;
    private static long goStart;
    /** Until when the gains keep it out; a capture keeps it out past that. */
    private static long holdEnd;
    /** Since when the gains now shown add up: they hold it {@link #HOLD_MAX_MS} at most from there. */
    private static long gainsSince;
    /** The last frame the player was capturing. */
    private static long captureSeenAt = Long.MIN_VALUE / 2;
    /** When the place was last chosen. */
    private static long placedAt;
    private static long returnStart;
    /** The place taken, chosen at the first frame of the trip; null before. */
    @Nullable
    private static InfluenceSpotlight.Rect place;
    private static boolean grownInPlace;
    /** Where the trip starts from, and where the return does: the plate as last drawn. */
    @Nullable
    private static InfluenceSpotlight.Rect from;
    @Nullable
    private static InfluenceSpotlight.Rect lastDrawn;
    /** The « +N » shown in the spotlight (the gains of this trip added up), its source, when the last one came. */
    private static int shownGain;
    private static String shownSource = "";
    private static long popAt = Long.MIN_VALUE / 2;

    /** The capture: the payload last seen, the two last values received and when, the value drawn. */
    private static ArenaGimmickPayload seenState;
    private static float lastValue = -1;
    private static long lastAt;
    private static float prevValue = -1;
    private static long prevAt;
    private static float shownCapture;
    /** The hill being captured, the last one told. */
    private static String capturedId = "";

    /** UiShot: the clock stands still at this moment, 0 for the real one. */
    private static long frozenAt;
    /** UiShot: frames drawn since the capture was set up, and how many of them work the place out again. */
    private static int demoFrames;
    private static final int DEMO_SETTLE_FRAMES = 4;

    private InfluenceGauge()
    {
    }

    /** What a UiShot capture shows. */
    public enum Demo
    {
        /** The gauge at rest. */
        REST,
        /** The player in a hill at 60 % (the objectives must have it around the player): out, for the capture. */
        CAPTURE,
        /** The same with a kill just paid, its « +5 » shown. */
        CAPTURE_GAIN,
        /** In the spotlight, a second « +N » popping, a flash just gone off, the figure rolling up. */
        GAINS,
        /** In the middle of the spotlight's hold, « +12 » for a bounty. */
        SPOTLIGHT
    }

    static long now()
    {
        return frozenAt != 0 ? frozenAt : System.currentTimeMillis();
    }

    /** The gauge back to rest, the clock running (each HUD capture starts with it). */
    public static void reset()
    {
        PENDING.clear();
        flashAt = Long.MIN_VALUE / 2;
        rolling = false;
        phase = Phase.REST;
        place = null;
        from = null;
        lastDrawn = null;
        grownInPlace = false;
        shownGain = 0;
        shownSource = "";
        popAt = Long.MIN_VALUE / 2;
        seenState = null;
        lastValue = -1;
        prevValue = -1;
        shownCapture = 0;
        capturedId = "";
        captureSeenAt = Long.MIN_VALUE / 2;
        gainsSince = 0;
        placedAt = 0;
        frozenAt = 0;
        demoFrames = 0;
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
        switch (demo)
        {
            case CAPTURE, CAPTURE_GAIN ->
            {
                shownCapture = 0.6F;
                captureSeenAt = now;
                startTrip(now - GO_MS - HOLD_MS);
                holdEnd = goStart;
                if (demo == Demo.CAPTURE_GAIN)
                {
                    holdEnd = now + HOLD_MS;
                    shownGain = 5;
                    shownSource = "kill";
                    popAt = now - POP_MS;
                }
            }
            case GAINS ->
            {
                startTrip(now - GO_MS - HOLD_MS / 4);
                shownGain = 12;
                shownSource = "prime";
                popAt = now - POP_MS / 2;
                shownGain += 5;
                shownSource = "kill";
                PENDING.add(new Gain(5, now - POP_MS / 2));
                flashAt = now - FLASH_MS / 3;
                rolling = true;
                rollStart = now - ROLL_MS / 2;
                rollFrom = 20;
                rollTo = 32;
            }
            case SPOTLIGHT ->
            {
                startTrip(now - GO_MS - HOLD_MS / 2);
                shownGain = 12;
                shownSource = "prime";
                popAt = goStart;
            }
            default ->
            {
            }
        }
    }

    /** The channel {@code influence}: kind = the source, strength = the amount. */
    static void onFx(final ArenaFxPayload payload)
    {
        onGain(payload.kind(), Math.round(payload.strength()));
    }

    /** A gain of Influence just paid to this player: the gauge comes to the spotlight, or stays there longer. */
    public static void onGain(final String source, final int amount)
    {
        if (amount <= 0)
        {
            return;
        }
        final long now = now();
        advance(now);
        PENDING.add(new Gain(amount, now));
        if (phase != Phase.GO && phase != Phase.HOLD)
        {
            // From rest, or on the way back: off again from where the plate is
            from = lastDrawn;
            startTrip(now);
            shownGain = amount;
        }
        else if (shownGain <= 0 || now >= holdEnd)
        {
            // Out for a capture: the gains start afresh
            shownGain = amount;
            gainsSince = now;
            holdEnd = now + HOLD_MS;
        }
        else
        {
            shownGain += amount;
            holdEnd = Math.min(Math.max(holdEnd, now + HOLD_MS), gainsSince + HOLD_MAX_MS);
        }
        shownSource = source;
        popAt = now;
    }

    private static void startTrip(final long start)
    {
        phase = Phase.GO;
        goStart = start;
        holdEnd = start + GO_MS + HOLD_MS;
        gainsSince = start + GO_MS;
        place = null;
        grownInPlace = false;
    }

    /** The phase at this moment. */
    private static void advance(final long now)
    {
        if (phase == Phase.GO && now - goStart >= GO_MS)
        {
            phase = Phase.HOLD;
        }
        if (phase == Phase.HOLD && now >= holdEnd)
        {
            if (now - captureSeenAt >= CAPTURE_LINGER_MS)
            {
                goBack(Math.max(holdEnd, captureSeenAt + CAPTURE_LINGER_MS));
            }
            else
            {
                // Kept out by the capture: the last gains make room for the percentage
                shownGain = 0;
            }
        }
        if (phase == Phase.RETURN && now - returnStart >= RETURN_MS)
        {
            phase = Phase.REST;
            place = null;
            from = null;
        }
    }

    /**
     * The capture at this moment, and the trip it makes: while one runs, the gauge is out (sent off like for a gain) and
     * stays there; it goes back {@link #CAPTURE_LINGER_MS} after the last moment it ran.
     */
    static void captureTrip(final long now, final boolean capturing)
    {
        if (capturing)
        {
            captureSeenAt = now;
        }
        advance(now);
        if (capturing && (phase == Phase.REST || phase == Phase.RETURN))
        {
            from = lastDrawn;
            startTrip(now);
            holdEnd = now;
            shownGain = 0;
        }
    }

    /** Where the gauge is in its trip, for the tests. */
    static Phase phase()
    {
        return phase;
    }

    /** The « +N » the gauge out shows, 0 when none: it then shows the capture. */
    static int shownGain()
    {
        return shownGain;
    }

    /** For the tests: the clock stopped at this moment. */
    static void clock(final long at)
    {
        frozenAt = at;
    }

    /** The top of the gauge's place above the crosshair, in the HUD's scaled space, while it is out there; -1 else. */
    static int aimTop()
    {
        return (phase == Phase.GO || phase == Phase.HOLD) && place != null && !grownInPlace ? place.top() : -1;
    }

    private static void goBack(final long at)
    {
        phase = Phase.RETURN;
        returnStart = at;
        from = lastDrawn != null ? lastDrawn : place;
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

    /** The key of the source in words. */
    static String sourceKey(final String source)
    {
        return "interregne.arena.influence.source." + switch (source)
        {
            case "prime" -> "bounty";
            case "serie" -> "streak";
            case "objectif" -> "objective";
            default -> "kill";
        };
    }

    /**
     * Draws the gauge, at rest or in the spotlight, in the HUD's scaled space.
     *
     * @param influence   the session's Influence the server last told
     * @param columnTop   the top of the left column (the bonuses above the gauge)
     * @param columnRight the right edge of the bonuses above
     * @param scene       what the last frame drew, its column left out (worked out here)
     * @return the right edge of the gauge's place at rest
     */
    static int draw(final GuiGraphics graphics, final Font font, final int x, final int y, final long influence, final int columnTop,
      final int columnRight, final InfluenceSpotlight.Scene scene, final float scale)
    {
        final long now = now();
        // Another arena entered (or another UiShot capture set up): the old gains and a frozen demo go
        if (seenEntry != ClientArena.enteredAtMillis())
        {
            reset();
        }
        land(now);
        final float capture = capture(now);
        final boolean capturing = capture >= 0;
        captureTrip(now, capturing);
        final long figure = figure(now, influence);

        final String text = Long.toString(figure);
        final int restWidth = 3 + ICON + 3 + Math.max(font.width(text), font.width("000")) + 4;
        final InfluenceSpotlight.Rect rest = new InfluenceSpotlight.Rect(x, y, x + restWidth, y + HEIGHT);
        final InfluenceSpotlight.Scene full = new InfluenceSpotlight.Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(),
          new InfluenceSpotlight.Rect(x, columnTop, Math.max(columnRight, rest.right()), rest.bottom()), scene.feed(), scene.title(),
          scene.announcement());

        if (frozenAt != 0 && (phase == Phase.GO || phase == Phase.HOLD) && demoFrames < DEMO_SETTLE_FRAMES)
        {
            // A capture's first frames still see the last capture's HUD: its place is worked out again for a few frames,
            // then kept as in a real trip
            demoFrames++;
            place = null;
        }
        if (phase == Phase.GO || phase == Phase.HOLD)
        {
            if (place == null)
            {
                place = choose(full, x, y, restWidth);
                placedAt = now;
                if (from == null)
                {
                    from = rest;
                }
            }
            if (grownInPlace ? InfluenceSpotlight.collidesInPlace(place, full) : InfluenceSpotlight.collides(place, full))
            {
                if (capturing)
                {
                    // A capture lasts: to the place that fits now rather than back and off again
                    moveTo(choose(full, x, y, restWidth), now);
                }
                else
                {
                    goBack(now);
                }
            }
            else if (capturing && grownInPlace && now - placedAt >= RETRY_MS)
            {
                placedAt = now;
                final InfluenceSpotlight.Rect above = InfluenceSpotlight.place(full, restWidth);
                if (above != null)
                {
                    grownInPlace = false;
                    moveTo(above, now);
                }
            }
        }

        final InfluenceSpotlight.Rect shown;
        final boolean wide;
        switch (phase)
        {
            case GO ->
            {
                final float t = ease((now - goStart) / (float) GO_MS);
                shown = lerp(from, place, t);
                // Already long when it only changes place: its content stays
                wide = t >= 0.8F || from.width() >= InfluenceSpotlight.LEAST * restWidth;
            }
            case HOLD ->
            {
                shown = place;
                wide = true;
            }
            case RETURN ->
            {
                final float t = ease((now - returnStart) / (float) RETURN_MS);
                shown = lerp(from, rest, t);
                wide = t < 0.3F;
            }
            default ->
            {
                shown = rest;
                wide = false;
            }
        }
        lastDrawn = shown;

        int dx = 0;
        int dy = 0;
        if (capturing)
        {
            // ±1 pixel, faster as the bar fills
            final double speed = 0.015 + 0.05 * capture;
            dx = (int) Math.round(Math.sin(now * speed));
            dy = (int) Math.round(Math.cos(now * speed * 1.3));
        }
        final int left = shown.left() + dx;
        final int top = shown.top() + dy;
        final int right = shown.right() + dx;
        final int bottom = shown.bottom() + dy;

        final long sinceFlash = now - flashAt;
        final boolean flash = sinceFlash >= 0 && sinceFlash < FLASH_MS;
        final float fade = flash ? 1F - sinceFlash / (float) FLASH_MS : 0F;
        if (flash)
        {
            graphics.fill(left - 2, top - 2, right + 2, bottom + 2, (int) (fade * 0x90) << 24 | 0xFFFFFF);
        }
        InterregneHud.roundedPlate(graphics, left, top, right, bottom, VELVET, VELVET_EDGE, VELVET_LIGHT);
        graphics.blit(ICON_TEXTURE, left + 3, top + 3, ICON, ICON, 0, 0, 16, 16, 16, 16);
        final boolean blink = capturing && (now / 250) % 2 == 0;
        final int textX = left + 3 + ICON + 3;
        graphics.drawString(font, text, textX, top + 3, blink ? GOLD : PURPLE, true);
        final int figureRight = textX + Math.max(font.width(text), font.width("000"));
        final int barRight = wide ? right - 4 : figureRight;
        // Thicker while it shows a capture out there
        final int barTop = top + HEIGHT - (wide && capturing ? 5 : 4);
        graphics.fill(textX, barTop, barRight, top + HEIGHT - 2, TRACK);
        if (capturing && capture > 0)
        {
            graphics.fill(textX, barTop, textX + Math.round((barRight - textX) * Math.min(1F, capture)), top + HEIGHT - 2, GOLD);
        }
        if (wide)
        {
            wideContent(graphics, font, now, capture, figureRight + 6, textX, top, right, bottom);
        }
        if (flash)
        {
            graphics.fill(left + 1, top + 1, right - 1, bottom - 1, (int) (fade * 0x50) << 24 | 0xFFFFFF);
        }

        // The place is kept for the trip: the kill feed and the markers drawn after keep out of all of it
        final InfluenceSpotlight.Rect taken = phase == Phase.GO || phase == Phase.HOLD ? place : shown;
        GimmickHudLayer.cover((Math.min(taken.left(), left) - 1) * scale, (Math.min(taken.top(), top) - 1) * scale,
          (Math.max(taken.right(), right) + 1) * scale, (Math.max(taken.bottom(), bottom) + 1) * scale);
        return rest.right();
    }

    /** The place above the crosshair, else the gauge grown where it is. */
    private static InfluenceSpotlight.Rect choose(final InfluenceSpotlight.Scene full, final int x, final int y, final int restWidth)
    {
        final InfluenceSpotlight.Rect above = InfluenceSpotlight.place(full, restWidth);
        grownInPlace = above == null;
        return above != null ? above : InfluenceSpotlight.inPlace(full, x, y, restWidth);
    }

    /** Slides from where the plate is to another place, when it is another one. */
    private static void moveTo(final InfluenceSpotlight.Rect next, final long now)
    {
        if (next.equals(place))
        {
            return;
        }
        from = lastDrawn;
        place = next;
        goStart = now;
        phase = Phase.GO;
    }

    /**
     * The spotlight's content after the figure: the « +N » in its source's colour, jumping in, then the source in words;
     * without a gain during a capture, the percentage in gold then the hill's name. The words go under the figure on a
     * second row, else beside the number when there is room.
     */
    private static void wideContent(final GuiGraphics graphics, final Font font, final long now, final float capture, final int numberX,
      final int textX, final int top, final int right, final int bottom)
    {
        final String number;
        final String words;
        final int numberColour;
        float popped = 1F;
        if (shownGain > 0)
        {
            number = "+" + shownGain;
            words = Component.translatable(sourceKey(shownSource)).getString();
            popped = Math.min(1F, Math.max(0F, (now - popAt) / (float) POP_MS));
            numberColour = Math.max(8, Math.round(255 * popped)) << 24 | (colour(shownSource) & 0xFFFFFF);
        }
        else if (capture >= 0)
        {
            number = Math.round(Math.min(1F, capture) * 100) + " %";
            words = ObjectiveHud.name(capturedId).getString();
            numberColour = GOLD;
        }
        else
        {
            return;
        }
        final float numberWidth = font.width(number) * GAIN_SIZE;
        if (numberX + numberWidth > right - 4)
        {
            return;
        }
        // A small jump: up 3 pixels, back down as it shows
        final float jump = -3F * (float) Math.sin(Math.PI * popped);
        graphics.pose().pushPose();
        graphics.pose().translate(numberX, top + 2 + jump, 0);
        graphics.pose().scale(GAIN_SIZE, GAIN_SIZE, 1);
        graphics.drawString(font, number, 0, 0, numberColour, true);
        graphics.pose().popPose();

        if (bottom - top >= InfluenceSpotlight.ROW + InfluenceSpotlight.SOURCE_ROW)
        {
            if (textX + font.width(words) <= right - 4)
            {
                graphics.drawString(font, words, textX, top + InfluenceSpotlight.ROW - 1, SOURCE_TEXT, true);
            }
        }
        else
        {
            final int wordsX = Math.round(numberX + numberWidth) + 6;
            if (wordsX + font.width(words) <= right - 4)
            {
                graphics.drawString(font, words, wordsX, top + 4, SOURCE_TEXT, true);
            }
        }
    }

    private static float ease(final float t)
    {
        final float c = Math.min(1F, Math.max(0F, t));
        // Smooth start and end
        return c * c * (3F - 2F * c);
    }

    private static InfluenceSpotlight.Rect lerp(@Nullable final InfluenceSpotlight.Rect a, final InfluenceSpotlight.Rect b, final float t)
    {
        if (a == null)
        {
            return b;
        }
        return new InfluenceSpotlight.Rect(Math.round(a.left() + (b.left() - a.left()) * t), Math.round(a.top() + (b.top() - a.top()) * t),
          Math.round(a.right() + (b.right() - a.right()) * t), Math.round(a.bottom() + (b.bottom() - a.bottom()) * t));
    }

    /** The gains whose pop is over: counted, flash and chime. */
    private static void land(final long now)
    {
        for (int i = PENDING.size() - 1; i >= 0; i--)
        {
            final Gain gain = PENDING.get(i);
            if (now - gain.start() >= POP_MS)
            {
                PENDING.remove(i);
                flashAt = now;
                if (frozenAt == 0)
                {
                    chime(gain.amount());
                }
            }
        }
    }

    private static void chime(final int amount)
    {
        // Higher for a bigger gain
        final float pitch = 0.9F + 0.35F * Math.min(1F, amount / 36F);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(GAIN_SOUND, SoundSource.MASTER, 0.6F, pitch,
          SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /**
     * The figure drawn: the Influence the server told, less what is still popping (it counts once landed), rolled from
     * the old value to the new over {@link #ROLL_MS}. A lower total with a gain still popping is the server's state
     * arriving after the gain: the figure never rolls down for it.
     */
    private static long figure(final long now, final long influence)
    {
        long pending = 0;
        for (final Gain gain : PENDING)
        {
            pending += gain.amount();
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
        else if (target < rollTo && PENDING.isEmpty())
        {
            // Lower without a gain popping (a new session): straight to it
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
            if (inHill(objective.pos(), detail.getFloat("rayon"), detail.contains("hauteur") ? detail.getFloat("hauteur") : HILL_HEIGHT, at)
              && objective.progress() > best)
            {
                best = objective.progress();
                capturedId = objective.id();
            }
        }
        return best;
    }

    static boolean inHill(final Vec3 centre, final double radius, final Vec3 at)
    {
        return inHill(centre, radius, HILL_HEIGHT, at);
    }

    static boolean inHill(final Vec3 centre, final double radius, final double height, final Vec3 at)
    {
        final double dx = at.x - centre.x;
        final double dz = at.z - centre.z;
        return dx * dx + dz * dz <= radius * radius && at.y >= centre.y - 1 && at.y <= centre.y + height;
    }
}
