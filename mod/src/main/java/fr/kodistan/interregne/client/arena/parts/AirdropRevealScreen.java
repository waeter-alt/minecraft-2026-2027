package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.AirdropReveal;
import fr.kodistan.interregne.arena.ArenaSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.ArrayList;
import java.util.List;

/**
 * The airdrop reveal (mod/docs/arenes-retours-3/roue.md), timed by {@link AirdropReveal}: a band of five equal cells
 * under a fixed marker, which passes the crates' real rewards fast then slows to a stop on the one won while the
 * tension rises; at the lock the band jolts, the screen flashes in the rarity's colour and the reward grows out of its
 * cell with rays, a ring and its name; then the screen closes by itself. Each item is centred on what shows of it
 * ({@link ItemBounds}).
 */
public final class AirdropRevealScreen extends Screen
{
    /** A cell of the band, and what an item takes of it, in GUI units. */
    public static final int CELL = 34;
    public static final int ITEM_BOX = 22;
    private static final int STEP = CELL + 2;
    private static final int BAND = 5 * STEP - 2;
    /** Room above and below the cells, for the one under the marker to swell. */
    private static final int MARGIN = 5;
    private static final int RAYS = 12;
    private static final int PANEL = 0x101018;
    private static final int GOLD = 0xFFFFC83C;

    private final ItemStack reward;
    /** The different items of the draw, the reward first: the band goes round them, so that two neighbours differ. */
    private final List<ItemStack> kinds = new ArrayList<>();
    private final int colour;
    /** A capture's frozen time in ticks, NaN in play. */
    private final double frozen;
    private int ticks;
    private int lastCentred;
    private boolean lockPlayed;
    private boolean rewardPlayed;
    private long openedAt;

    public AirdropRevealScreen(final ItemStack reward, final List<ItemStack> decoys, final double frozen)
    {
        super(Component.translatable("interregne.arena.airdrop.reveal"));
        this.reward = reward;
        kinds.add(reward);
        for (final ItemStack decoy : decoys)
        {
            if (!decoy.isEmpty() && kinds.stream().noneMatch(kind -> ItemStack.isSameItem(kind, decoy)))
            {
                kinds.add(decoy);
            }
        }
        this.colour = colour(reward);
        this.frozen = frozen;
    }

    /** The rarity's colour; gold for a common item, a white burst would not read as a prize. */
    static int colour(final ItemStack stack)
    {
        final Integer rgb = stack.getRarity().color().getColor();
        return stack.getRarity() == Rarity.COMMON || rgb == null ? GOLD : 0xFF000000 | rgb;
    }

    /** The item at this place of the band, the reward's being {@link AirdropReveal#SPIN_ITEMS}. */
    private ItemStack at(final int place)
    {
        return kinds.get(Math.floorMod(place - AirdropReveal.SPIN_ITEMS, kinds.size()));
    }

    private double time()
    {
        if (!Double.isNaN(frozen))
        {
            return frozen;
        }
        final Minecraft mc = Minecraft.getInstance();
        return Math.min(AirdropReveal.TOTAL_TICKS, ticks + mc.getTimer().getGameTimeDeltaPartialTick(false));
    }

    @Override
    protected void init()
    {
        if (openedAt == 0)
        {
            openedAt = System.nanoTime();
        }
    }

    @Override
    public void tick()
    {
        if (!Double.isNaN(frozen))
        {
            return;
        }
        ticks++;
        if (AirdropReveal.over(ticks))
        {
            onClose();
        }
    }

    @Override
    public void onClose()
    {
        if (Double.isNaN(frozen))
        {
            InterregneMod.LOGGER.info("Arène : révélation du largage fermée après {} ms ({} ticks)", (System.nanoTime() - openedAt) / 1_000_000, ticks);
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // No blur nor the menu's dark gradient: see render
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // Measured before the first frame shows them, not while the band runs
        for (final ItemStack kind : kinds)
        {
            ItemBounds.of(graphics, kind);
        }
        final double t = time();
        final double tension = AirdropReveal.tension(t);
        final double burst = AirdropReveal.burst(t);
        // The arena stays seen behind, darker as the wait goes on
        graphics.fill(0, 0, width, height, argb(0x50 + 0x50 * tension, 0));
        super.render(graphics, mouseX, mouseY, partialTick);
        sounds(t);

        final int cx = width / 2 + (int) Math.round(AirdropReveal.shake(t));
        final int cy = height / 2;
        band(graphics, cx, cy, t, tension);
        if (!AirdropReveal.locked(t))
        {
            marker(graphics, cx, cy, t);
            return;
        }
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        // Above the items of the band, which fade out behind the reward
        pose.translate(0, 0, 250);
        graphics.fill(cx - BAND / 2 - 4, cy - CELL / 2 - MARGIN, cx + BAND / 2 + 4, cy + CELL / 2 + MARGIN,
          argb(0xC0 * Math.min(1, burst * 3), PANEL));
        flash(graphics, burst);
        rays(graphics, cx, cy, burst);
        ring(graphics, cx, cy, burst);
        won(graphics, cx, cy, t);
        if (burst >= 0.08)
        {
            name(graphics, cx, cy, burst);
        }
        pose.popPose();
    }

    private void band(final GuiGraphics graphics, final int cx, final int cy, final double t, final double tension)
    {
        final int left = cx - BAND / 2;
        final int right = cx + BAND / 2;
        final int top = cy - CELL / 2 - MARGIN;
        final int bottom = cy + CELL / 2 + MARGIN;
        graphics.fill(left - 4, top, right + 4, bottom, argb(0xF0, PANEL));
        // Its two edges light up as the wait goes on, in the rarity's colour once the reward is known
        final int edge = AirdropReveal.locked(t) ? colour : argb(0x40 + 0xBF * tension, 0xFFFFFF);
        graphics.fill(left - 4, top - 1, right + 4, top, edge);
        graphics.fill(left - 4, bottom, right + 4, bottom + 1, edge);

        final double offset = AirdropReveal.offset(t);
        final PoseStack pose = graphics.pose();
        graphics.enableScissor(left, top, right, bottom);
        for (int place = (int) offset - 3; place <= (int) offset + 4; place++)
        {
            final float x = (float) (cx + (place - offset) * STEP);
            if (Math.abs(x - cx) >= (BAND + CELL) / 2F || AirdropReveal.locked(t) && place == AirdropReveal.SPIN_ITEMS)
            {
                continue;
            }
            // The cell under the marker swells, more and more as the band slows
            final float swell = (float) (1 + 0.18 * tension * Math.max(0, 1 - Math.abs(x - cx) / STEP));
            pose.pushPose();
            // Swollen, it goes over its neighbours, not under the next one
            pose.translate(x, cy, swell > 1 ? 20 : 0);
            pose.scale(swell, swell, 1);
            cell(graphics, at(place), ITEM_BOX);
            pose.popPose();
        }
        graphics.disableScissor();
        // Both ends fade into the dark, over the items
        pose.pushPose();
        pose.translate(0, 0, 200);
        for (int i = 0; i < CELL; i++)
        {
            final int shade = argb(0xF0 * (1 - (double) i / CELL), PANEL);
            graphics.fill(left + i, top, left + i + 1, bottom, shade);
            graphics.fill(right - i - 1, top, right - i, bottom, shade);
        }
        pose.popPose();
    }

    /** One cell around (0, 0): a plain square, the item's rarity in a line at its foot, the item dead centre. */
    private static void cell(final GuiGraphics graphics, final ItemStack stack, final int box)
    {
        final int half = CELL / 2;
        graphics.fill(-half, -half, half, half, 0xFF262633);
        graphics.fill(-half, half - 2, half, half, colour(stack));
        ItemBounds.draw(graphics, stack, 0, 0, box);
    }

    /** The fixed pointer over the middle: it gets kicked by each item that passes. */
    private void marker(final GuiGraphics graphics, final int cx, final int cy, final double t)
    {
        final double passed = AirdropReveal.offset(t) + 0.5 - AirdropReveal.centred(t);
        final int kick = passed < 0.3 && t > 0 ? 2 : 0;
        final int white = argb(0xFF, 0xFFFFFF);
        final int top = cy - CELL / 2 - MARGIN - 7 - kick;
        final int bottom = cy + CELL / 2 + MARGIN + 7 + kick;
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, 0, 220);
        for (int row = 0; row < 6; row++)
        {
            graphics.fill(cx - 6 + row, top + row, cx + 6 - row, top + row + 1, white);
            graphics.fill(cx - 6 + row, bottom - row - 1, cx + 6 - row, bottom - row, white);
        }
        pose.popPose();
    }

    /** A flash of the rarity's colour over the whole screen, at the lock, gone in a third of the burst. */
    private void flash(final GuiGraphics graphics, final double burst)
    {
        final double strength = Math.max(0, 1 - burst * 3);
        if (strength > 0)
        {
            graphics.fill(0, 0, width, height, argb(0x70 * strength, colour));
        }
    }

    /** Rays turning slowly out of the reward. */
    private void rays(final GuiGraphics graphics, final int cx, final int cy, final double burst)
    {
        final PoseStack pose = graphics.pose();
        final int base = argb(0xE0 * (1 - burst * 0.4), colour);
        final int length = (int) (CELL * (1.2 + 2.0 * Math.min(1, burst * 2.5)));
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(Axis.ZP.rotationDegrees((float) (burst * 40)));
        for (int i = 0; i < RAYS; i++)
        {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(360F / RAYS * i));
            final int wide = i % 2 == 0 ? 6 : 3;
            graphics.fillGradient(-wide, -length, wide, -CELL / 2, base & 0xFFFFFF, base);
            pose.popPose();
        }
        pose.popPose();
    }

    /** A round shock wave running out of the reward. */
    private void ring(final GuiGraphics graphics, final int cx, final int cy, final double burst)
    {
        final double fade = 1 - burst;
        if (fade <= 0.05)
        {
            return;
        }
        final double radius = CELL * (0.8 + 3.0 * (1 - fade * fade));
        final int dot = argb(0xFF * fade, 0xFFFFFF);
        for (int i = 0; i < 180; i++)
        {
            final double angle = Math.PI * 2 * i / 180;
            final int x = cx + (int) Math.round(Math.cos(angle) * radius);
            final int y = cy + (int) Math.round(Math.sin(angle) * radius);
            graphics.fill(x - 1, y - 1, x + 2, y + 2, dot);
        }
    }

    /** The reward out of its cell, growing with it. */
    private void won(final GuiGraphics graphics, final int cx, final int cy, final double t)
    {
        final float scale = (float) AirdropReveal.rewardScale(t);
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, cy, 10);
        pose.scale(scale, scale, 1);
        final int half = CELL / 2;
        graphics.fill(-half - 2, -half - 2, half + 2, half + 2, colour);
        graphics.fill(-half, -half, half, half, 0xFF262633);
        graphics.fill(-half, -half, half, half, argb(0x40, colour));
        ItemBounds.draw(graphics, reward, 0, 0, ITEM_BOX);
        pose.popPose();
    }

    private void name(final GuiGraphics graphics, final int cx, final int cy, final double burst)
    {
        final Component name = reward.getHoverName().copy().withStyle(ChatFormatting.BOLD);
        final double alpha = 255 * Math.min(1, burst * 4);
        final int half = font.width(name) / 2;
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, cy + CELL * (float) AirdropReveal.PEAK_SCALE / 2 + 8, 300);
        pose.scale(1.5F, 1.5F, 1);
        graphics.fill(-half - 4, -3, half + 4, 11, argb(alpha * 0.9, PANEL));
        graphics.drawString(font, name, -half, 0, argb(alpha, colour));
        pose.popPose();
    }

    private static int argb(final double alpha, final int rgb)
    {
        return (rgb & 0xFFFFFF) | ((int) Math.max(0, Math.min(255, alpha)) << 24);
    }

    /** A tick each time an item comes under the marker, higher and higher; the lock, then the reward two ticks after. */
    private void sounds(final double t)
    {
        if (!Double.isNaN(frozen))
        {
            return;
        }
        final int centred = AirdropReveal.centred(t);
        if (centred > lastCentred && !AirdropReveal.locked(t))
        {
            lastCentred = centred;
            play(ArenaSounds.WHEEL_TICK, 1.0F + 0.06F * centred, 0.6F);
        }
        if (AirdropReveal.locked(t) && !lockPlayed)
        {
            lockPlayed = true;
            play(ArenaSounds.WHEEL_LOCK, 1.0F, 1.0F);
            play(rewardSound(reward), 1.0F, 2.0F);
        }
        if (t >= AirdropReveal.LOCK_TICKS + 2 && !rewardPlayed)
        {
            rewardPlayed = true;
            play(ArenaSounds.WHEEL_REWARD, 1.0F, 1.0F);
        }
    }

    /** GachaAddiction's sound for this rarity (0 to 4 in its table), the level-up sound without the mod. */
    private static SoundEvent rewardSound(final ItemStack stack)
    {
        final int level = Math.min(4, stack.getRarity().ordinal());
        final SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.fromNamespaceAndPath("gachaaddiction", "level" + level));
        return sound == null ? SoundEvents.PLAYER_LEVELUP : sound;
    }

    private static void play(final SoundEvent sound, final float pitch, final float volume)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** For the captures: the screen at this time of the reveal, without sound and without closing. */
    public static AirdropRevealScreen frozenAt(final ItemStack reward, final List<ItemStack> decoys, final double ticks)
    {
        return new AirdropRevealScreen(reward, decoys, ticks);
    }
}
