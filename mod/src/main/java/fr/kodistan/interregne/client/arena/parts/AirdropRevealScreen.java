package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.AirdropReveal;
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

import java.util.ArrayList;
import java.util.List;

/**
 * The airdrop reveal (mod/docs/mode-pvp.md, 5.7; Duncan, 2026-12-12): one second, timed by {@link AirdropReveal}. A
 * single slot in the middle of the screen, a wheel that passes the crates' real rewards fast then slows to a stop on
 * the one won, a burst in its rarity's colour, then the screen closes by itself. Sounds of GachaAddiction, played by
 * name so that this mod never depends on its classes: its tick between items is vanilla's button click, its reward
 * sound is {@code gachaaddiction:level<rarity>} (its own default table); without the mod, the level-up sound.
 * GachaAddiction's own settings are never touched: every other chest keeps its animation.
 */
public final class AirdropRevealScreen extends Screen
{
    /** One item of the wheel, in GUI units: the items are drawn half again as big as in an inventory. */
    private static final int SLOT = 28;
    private static final float ITEM_SCALE = 1.5F;
    private static final int RAYS = 12;
    private static final int GREY = 0xFFAAAAAA;

    private final ItemStack reward;
    /** The wheel, top to bottom of its run: the decoys, then the reward last. */
    private final List<ItemStack> wheel;
    private final int colour;
    /** A capture's frozen time in ticks, NaN in play. */
    private final double frozen;
    private int ticks;
    private int lastPassed;
    private boolean lockPlayed;
    private long openedAt;

    public AirdropRevealScreen(final ItemStack reward, final List<ItemStack> decoys, final double frozen)
    {
        super(Component.translatable("interregne.arena.airdrop.reveal"));
        this.reward = reward;
        final List<ItemStack> run = new ArrayList<>();
        for (int i = 0; i < AirdropReveal.SPIN_ITEMS; i++)
        {
            run.add(decoys.isEmpty() ? reward : decoys.get(i % decoys.size()));
        }
        run.add(reward);
        this.wheel = run;
        this.colour = colour(reward);
        this.frozen = frozen;
    }

    /** The rarity's colour, as GachaAddiction reads it without a rarity mod; grey for a plain item. */
    static int colour(final ItemStack stack)
    {
        final Integer rgb = stack.getRarity().color().getColor();
        return rgb == null ? GREY : 0xFF000000 | rgb;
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
        // The arena stays seen behind, only darkened: drawn here, the screen's own background being blurred
        graphics.fill(0, 0, width, height, 0x70000000);
        super.render(graphics, mouseX, mouseY, partialTick);
        final double t = time();
        final double burst = AirdropReveal.burst(t);
        final int cx = width / 2;
        final int cy = height / 2;
        sounds(t);

        if (burst > 0)
        {
            flash(graphics, burst);
            rays(graphics, cx, cy, burst);
        }

        // The window of the wheel: three items high, the middle one framed
        final int half = SLOT / 2;
        final int top = cy - SLOT - half;
        final int bottom = cy + SLOT + half;
        graphics.fill(cx - half - 3, top - 3, cx + half + 3, bottom + 3, 0xE0101018);
        graphics.enableScissor(cx - half - 3, top, cx + half + 3, bottom);
        final double offset = AirdropReveal.offset(t);
        for (int i = 0; i < wheel.size(); i++)
        {
            // The wheel runs downwards: item i sits i slots above the middle at the start
            final double y = cy + (offset - i) * SLOT;
            if (Math.abs(y - cy) > SLOT * 1.6)
            {
                continue;
            }
            final boolean won = i == wheel.size() - 1;
            final float scale = ITEM_SCALE * (won ? (float) AirdropReveal.rewardScale(t) : 1F);
            item(graphics, wheel.get(i), cx, y, scale);
        }
        graphics.disableScissor();
        // The ends fade into the dark of the window
        graphics.fillGradient(cx - half - 3, top, cx + half + 3, top + half, 0xF0101018, 0x00101018);
        graphics.fillGradient(cx - half - 3, bottom - half, cx + half + 3, bottom, 0x00101018, 0xF0101018);

        final int frame = AirdropReveal.locked(t) ? colour : 0xFFFFFFFF;
        outline(graphics, cx - half - 1, cy - half - 1, SLOT + 2, SLOT + 2, frame, burst > 0 ? 2 : 1);
        if (burst > 0)
        {
            // Over the window: the won item grows out of its slot
            item(graphics, reward, cx, cy, ITEM_SCALE * (float) AirdropReveal.rewardScale(t));
            final Component name = reward.getHoverName().copy().withStyle(ChatFormatting.BOLD);
            // Fades in over the first quarter of the burst; never under 8, which the font draws fully opaque
            final int alpha = Math.max(8, (int) (255 * Math.min(1, burst * 4)));
            graphics.drawCenteredString(font, name, cx, bottom + 8, (colour & 0xFFFFFF) | (alpha << 24));
        }
    }

    private static void item(final GuiGraphics graphics, final ItemStack stack, final int cx, final double y, final float scale)
    {
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, y, 150);
        pose.scale(scale, scale, 1);
        graphics.renderFakeItem(stack, -8, -8);
        pose.popPose();
    }

    /** A flash of the rarity's colour over the whole screen, at the lock, gone in a quarter of the burst. */
    private void flash(final GuiGraphics graphics, final double burst)
    {
        final double strength = Math.max(0, 1 - burst * 4);
        if (strength > 0)
        {
            graphics.fill(0, 0, width, height, (colour & 0xFFFFFF) | ((int) (110 * strength) << 24));
        }
    }

    /** Rays turning slowly out of the slot, longer then fainter through the burst; a ring that runs out with them. */
    private void rays(final GuiGraphics graphics, final int cx, final int cy, final double burst)
    {
        final PoseStack pose = graphics.pose();
        final int alpha = (int) (220 * (1 - burst * 0.6));
        final int ray = (colour & 0xFFFFFF) | (alpha << 24);
        final int length = (int) (SLOT * (0.8 + 2.2 * Math.min(1, burst * 2)));
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(Axis.ZP.rotationDegrees((float) (burst * 30)));
        for (int i = 0; i < RAYS; i++)
        {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(360F / RAYS * i));
            final int wide = i % 2 == 0 ? 3 : 2;
            graphics.fillGradient(-wide, -length, wide, -SLOT / 2, (ray & 0xFFFFFF), ray);
            pose.popPose();
        }
        pose.popPose();
        final int ring = (int) (SLOT * (0.7 + 2.6 * burst));
        final int ringAlpha = (int) (255 * (1 - burst));
        if (ringAlpha > 8)
        {
            outline(graphics, cx - ring, cy - ring, ring * 2, ring * 2, (colour & 0xFFFFFF) | (ringAlpha << 24), 2);
        }
    }

    private static void outline(final GuiGraphics graphics, final int x, final int y, final int w, final int h, final int colour, final int thick)
    {
        graphics.fill(x, y, x + w, y + thick, colour);
        graphics.fill(x, y + h - thick, x + w, y + h, colour);
        graphics.fill(x, y + thick, x + thick, y + h - thick, colour);
        graphics.fill(x + w - thick, y + thick, x + w, y + h - thick, colour);
    }

    /** A tick each time an item passes the middle, a little higher as the wheel slows; the reward's sound at the lock. */
    private void sounds(final double t)
    {
        if (!Double.isNaN(frozen))
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final int passed = (int) Math.floor(AirdropReveal.offset(t));
        if (passed > lastPassed && !AirdropReveal.locked(t))
        {
            lastPassed = passed;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F + 0.06F * passed, 0.6F));
        }
        if (AirdropReveal.locked(t) && !lockPlayed)
        {
            lockPlayed = true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(rewardSound(reward), 1.0F, 2.0F));
        }
    }

    /** GachaAddiction's sound for this rarity (0 to 4 in its table), the level-up sound without the mod. */
    static SoundEvent rewardSound(final ItemStack stack)
    {
        final int level = Math.min(4, stack.getRarity().ordinal());
        final SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.fromNamespaceAndPath("gachaaddiction", "level" + level));
        return sound == null ? SoundEvents.PLAYER_LEVELUP : sound;
    }

    /** For the captures: the screen at this time of the reveal, without sound and without closing. */
    public static AirdropRevealScreen frozenAt(final ItemStack reward, final List<ItemStack> decoys, final double ticks)
    {
        return new AirdropRevealScreen(reward, decoys, ticks);
    }
}
