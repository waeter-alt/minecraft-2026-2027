package fr.kodistan.interregne.client.arena;

import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.network.ArenaHitPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The hit marker (mod/docs/arenes-gameplay.md, 5, item 7): four short strokes around the crosshair at each blow
 * landed, white, gold for a critical one, bigger and red for a kill, with a short « tac » and the « ding » of a kill,
 * for the hitter alone. It follows Shoulder Surfing's crosshair like the bat's circle. A life shard taken shows its
 * « +4 PV » under the crosshair.
 */
public final class HitMarkerHud implements HudPart
{
    private static final SoundEvent HIT = ArenaSounds.of("arene.touche");
    private static final SoundEvent KILL = ArenaSounds.of("arene.kill");

    private static final int WHITE = 0xFFFFFF;
    private static final int GOLD = 0xFFC940;
    private static final int RED = 0xFF3B30;
    private static final int GREEN = 0x5CFF7A;
    private static final long HIT_MS = 260;
    private static final long KILL_MS = 520;
    private static final long POP_MS = 1100;

    @Nullable
    private static ArenaHitPayload.Kind kind;
    private static long hitAt;
    private static int popAmount;
    private static long popAt;
    /** UiShot: the marker and the « +PV » held at their full size, never fading. */
    private static boolean frozen;

    public static void onHit(final ArenaHitPayload payload)
    {
        // A kill is never hidden by the normal blow that comes with it
        if (kind == ArenaHitPayload.Kind.KILL && payload.kind() != ArenaHitPayload.Kind.KILL && System.currentTimeMillis() - hitAt < KILL_MS)
        {
            return;
        }
        kind = payload.kind();
        hitAt = System.currentTimeMillis();
        frozen = false;
        final Minecraft mc = Minecraft.getInstance();
        switch (payload.kind())
        {
            case NORMAL -> mc.getSoundManager().play(SimpleSoundInstance.forUI(HIT, 1.0F, 0.55F));
            case CRITICAL -> mc.getSoundManager().play(SimpleSoundInstance.forUI(HIT, 1.0F, 0.75F));
            case KILL ->
            {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(KILL, 1.0F, 1.0F));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(HIT, 1.2F, 0.8F));
            }
        }
    }

    /** A life shard taken: its health shown under the crosshair for a moment. */
    public static void pop(final int health)
    {
        popAmount = health;
        popAt = System.currentTimeMillis();
    }

    /** Fake data for the UiShot captures, held still. */
    public static void demo(@Nullable final ArenaHitPayload.Kind shown, final int pop)
    {
        kind = shown;
        hitAt = System.currentTimeMillis();
        popAmount = pop;
        popAt = pop > 0 ? System.currentTimeMillis() : 0;
        frozen = true;
    }

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    /** First of the free parts: it stays on the crosshair, the others keep out of its « +PV ». */
    @Override
    public int order()
    {
        return -10;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final Minecraft mc = Minecraft.getInstance();
        final long now = System.currentTimeMillis();
        final float[] center = ArenaHudLayer.crosshairPos(graphics);
        final float scale = scale(mc);
        if (kind != null)
        {
            final long life = kind == ArenaHitPayload.Kind.KILL ? KILL_MS : HIT_MS;
            final long age = frozen ? 0 : now - hitAt;
            if (age < life)
            {
                marker(graphics, center[0], center[1], scale, kind, 1F - (float) age / life);
            }
        }
        if (popAmount > 0)
        {
            final long age = frozen ? POP_MS / 4 : now - popAt;
            if (age < POP_MS)
            {
                pop(graphics, mc.font, center[0], center[1], scale, (float) age / POP_MS);
            }
        }
        return 0;
    }

    static float scale(final Minecraft mc)
    {
        final double guiScale = mc.getWindow().getGuiScale();
        return guiScale > 2 ? (float) (1.95 / guiScale) : 1F;
    }

    private static void marker(final GuiGraphics graphics, final float x, final float y, final float scale, final ArenaHitPayload.Kind shown,
      final float left)
    {
        final boolean kill = shown == ArenaHitPayload.Kind.KILL;
        final int color = kill ? RED : shown == ArenaHitPayload.Kind.CRITICAL ? GOLD : WHITE;
        final int alpha = Mth.clamp((int) (255 * Math.min(1F, left * 2F)), 0, 255);
        if (alpha < 8)
        {
            return;
        }
        // A kill pops out a little, then settles
        final float grow = kill ? 1F + 0.35F * left : 1F;
        final int gap = kill ? 4 : 3;
        final int length = kill ? 6 : 4;
        final int thick = kill ? 2 : 1;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale * grow, scale * grow, 1);
        for (int arm = 0; arm < 4; arm++)
        {
            graphics.pose().pushPose();
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(45 + 90 * arm));
            // A dark edge so it reads on snow and on sky
            graphics.fill(gap - 1, -thick / 2 - 1, gap + length + 1, -thick / 2 + thick + 1, (alpha / 2) << 24);
            graphics.fill(gap, -thick / 2, gap + length, -thick / 2 + thick, (alpha << 24) | color);
            graphics.pose().popPose();
        }
        graphics.pose().popPose();
    }

    private static void pop(final GuiGraphics graphics, final Font font, final float x, final float y, final float scale, final float age)
    {
        final String text = Component.translatableWithFallback("interregne.arena.shard.picked", "+%s PV", popAmount).getString();
        final int alpha = Mth.clamp((int) (255 * Math.min(1F, (1F - age) * 2.5F)), 0, 255);
        if (alpha < 8)
        {
            return;
        }
        graphics.pose().pushPose();
        // Beside the crosshair, drifting away from it: under it sits the big announcement of the kill that dropped the shard
        graphics.pose().translate(x + (12 + 6 * age) * scale, y - 4 * scale, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 1, 1, (alpha << 24) | 0x0A2A10, false);
        graphics.drawString(font, text, 0, 0, (alpha << 24) | GREEN, false);
        graphics.pose().popPose();
        final float left = x + (12 + 6 * age) * scale;
        GimmickHudLayer.cover(left, y - 4 * scale, left + (font.width(text) + 1) * scale, y + 6 * scale);
    }
}
