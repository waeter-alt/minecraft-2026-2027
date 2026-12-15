package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.client.arena.parts.ItemClientParts;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Something picked up in an arena (retours 3, critère 10; channel {@link ArenaPickups#FX}): the edges of the screen
 * flash in its family's colour, and its icon and name jump out under the crosshair, gone in a second. The flash is drawn
 * under the whole HUD; the plate keeps out of the other parts and never comes nearer the crosshair than
 * {@value #CLEAR} pixels. A heart also sends its orbs ({@link HeartOrbs}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PickupFlashHud implements HudPart
{
    static final long FLASH_MS = 300;
    static final long SHOWN_MS = 1000;
    private static final long FADE_MS = 300;
    /** The plate's top, this far under the crosshair when nothing is there. */
    private static final int BELOW = 30;
    /** The plate and its sparks never go nearer the crosshair than this. */
    private static final int CLEAR = 16;
    private static final int ICON = 16;
    private static final int HEIGHT = 20;
    private static final float FLASH_ALPHA = 0.6F;

    private static String kind = "";
    private static int color;
    private static long pickedAt;
    /** UiShot: the age held still, in milliseconds; negative while the clock runs. */
    private static long held = -1;

    private PickupFlashHud()
    {
    }

    @SubscribeEvent
    public static void onSetup(final FMLClientSetupEvent event)
    {
        event.enqueueWork(() -> {
            GimmickHudLayer.add(new PickupFlashHud());
            GimmickFx.register(ArenaPickups.FX, PickupFlashHud::onFx);
        });
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_pickup_flash"),
          PickupFlashHud::flash);
    }

    private static void onFx(final ArenaFxPayload payload)
    {
        kind = payload.kind();
        color = payload.color();
        pickedAt = System.currentTimeMillis();
        if (ArenaPedestalDraw.family(kind) == ArenaPedestalDraw.Family.COEUR && !payload.points().isEmpty())
        {
            HeartOrbs.start(payload.points().getFirst(), color);
        }
    }

    /** UiShot: the flash and the plate held at this age, until {@link #clear}. */
    public static void hold(final long ageMillis)
    {
        held = ageMillis;
    }

    public static void clear()
    {
        kind = "";
        held = -1;
    }

    private static long age()
    {
        return held >= 0 ? held : System.currentTimeMillis() - pickedAt;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Timing, pure

    /** The flash: full at once, gone after {@value #FLASH_MS} ms. */
    static float flashAlpha(final long age)
    {
        return age >= FLASH_MS ? 0F : FLASH_ALPHA * (1F - (float) Math.max(0, age) / FLASH_MS);
    }

    /** The plate jumps out too big, settles, and shrinks a little as it leaves. */
    static float popSize(final long age)
    {
        if (age < 90)
        {
            return 0.4F + 0.95F * age / 90F;
        }
        if (age < 200)
        {
            return 1.35F - 0.35F * (age - 90) / 110F;
        }
        return 0.8F + 0.2F * fade(age);
    }

    static float fade(final long age)
    {
        return Math.clamp((SHOWN_MS - age) / (float) FADE_MS, 0F, 1F);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The edges

    private static void flash(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (kind.isEmpty() || !ClientArena.inArena() || mc.options.hideGui)
        {
            return;
        }
        final float alpha = flashAlpha(age());
        if (alpha <= 0F)
        {
            return;
        }
        final int w = graphics.guiWidth();
        final int h = graphics.guiHeight();
        final int depth = Math.round(Math.min(w, h) * 0.22F);
        final int outer = (int) (255 * alpha) << 24 | color;
        final Matrix4f pose = graphics.pose().last().pose();
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        // Four trapezoids meeting on the diagonals: no corner is coloured twice
        side(out, pose, 0, 0, outer, depth, depth, color, w - depth, depth, color, w, 0, outer);
        side(out, pose, depth, h - depth, color, 0, h, outer, w, h, outer, w - depth, h - depth, color);
        side(out, pose, 0, 0, outer, 0, h, outer, depth, h - depth, color, depth, depth, color);
        side(out, pose, w - depth, depth, color, w - depth, h - depth, color, w, h, outer, w, 0, outer);
        graphics.flush();
    }

    private static void side(final VertexConsumer out, final Matrix4f pose, final int x0, final int y0, final int c0, final int x1, final int y1,
      final int c1, final int x2, final int y2, final int c2, final int x3, final int y3, final int c3)
    {
        out.addVertex(pose, x0, y0, 0).setColor(c0);
        out.addVertex(pose, x1, y1, 0).setColor(c1);
        out.addVertex(pose, x2, y2, 0).setColor(c2);
        out.addVertex(pose, x3, y3, 0).setColor(c3);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The icon and the name

    private record Shown(Component name, ItemStack item, @Nullable TextureAtlasSprite sprite)
    {
    }

    private static Shown shown(final Minecraft mc, final String what)
    {
        if (ArenaPedestalDraw.HEART.equals(what) || ArenaPedestalDraw.GOLDEN_HEART.equals(what))
        {
            final boolean golden = ArenaPedestalDraw.GOLDEN_HEART.equals(what);
            return new Shown(Component.translatableWithFallback("interregne.arena.pedestal." + what, golden ? "Cœur doré" : "Cœur"),
              new ItemStack(golden ? ArenaCommonParts.GOLDEN_HEART_ITEM.get() : ArenaCommonParts.HEART_ITEM.get()), null);
        }
        if (what.startsWith(ArenaPickups.GOLD_KIND) || what.startsWith(ArenaPickups.RELIC_KIND))
        {
            final ResourceLocation id = ResourceLocation.tryParse(what.substring(what.indexOf(':') + 1));
            final Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            final ItemStack stack = new ItemStack(item);
            return new Shown(stack.getHoverName(), stack, null);
        }
        if (what.startsWith(ArenaPickups.ITEM_PREFIX))
        {
            final Item item = ArenaItemParts.item(what);
            final ItemStack stack = new ItemStack(item == null ? Items.AIR : item);
            return new Shown(stack.getHoverName(), stack, null);
        }
        return new Shown(Component.translatableWithFallback("interregne.arena.bonus." + what, what), ItemStack.EMPTY,
          mc.getMobEffectTextures().get(ItemClientParts.bonusEffect(what)));
    }

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final long age = age();
        if (kind.isEmpty() || age >= SHOWN_MS)
        {
            return 0;
        }
        final Minecraft mc = Minecraft.getInstance();
        final Font font = mc.font;
        final Shown shown = shown(mc, kind);
        final float scale = HitMarkerHud.scale(mc);
        final int width = 3 + ICON + 4 + font.width(shown.name()) + 6;
        final float w = width * scale;
        final float h = HEIGHT * scale;
        final float[] crosshair = ArenaHudLayer.crosshairPos(graphics);
        final float wantedX = crosshair[0] - w / 2;
        final float wantedY = crosshair[1] + BELOW;
        final int[] placed = GimmickHudLayer.place(wantedX, wantedY, w, h, crosshair[1] + CLEAR, graphics.guiHeight() - 46);
        final float left = placed == null ? wantedX : placed[0];
        final float top = placed == null ? wantedY : placed[1];

        // Never so big that it reaches the crosshair while it pops
        final float size = scale * Math.min(popSize(age), (top + h / 2 - crosshair[1] - 12) * 2 / h);
        final float fade = fade(age);
        final int text = (int) (255 * fade) << 24 | bright(color);
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(left + w / 2, top + h / 2, 0);
        pose.scale(size, size, 1);
        pose.translate(-width / 2F, -HEIGHT / 2F, 0);
        InterregneHud.roundedPlate(graphics, 0, 0, width, HEIGHT, (int) (0xD0 * fade) << 24 | 0x14100E, (int) (255 * fade) << 24,
          (int) (255 * fade) << 24 | color);
        sparks(graphics, 3 + ICON / 2, HEIGHT / 2, age);
        if (shown.sprite() != null)
        {
            graphics.setColor(1F, 1F, 1F, fade);
            graphics.blit(3, 2, 0, ICON, ICON, shown.sprite());
            graphics.setColor(1F, 1F, 1F, 1F);
        }
        else
        {
            graphics.renderItem(shown.item(), 3, 2);
        }
        if (fade > 0.05F)
        {
            graphics.drawString(font, shown.name(), 3 + ICON + 4, 6, text, true);
        }
        pose.popPose();
        return 0;
    }

    /** Eight short strokes flying out of the icon as it appears. */
    private static void sparks(final GuiGraphics graphics, final int x, final int y, final long age)
    {
        if (age >= FLASH_MS)
        {
            return;
        }
        final float out = (float) age / FLASH_MS;
        final int argb = (int) (255 * (1F - out)) << 24 | bright(color);
        for (int ray = 0; ray < 8; ray++)
        {
            final PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x, y, 0);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45 * ray + 22.5F));
            final int from = 9 + Math.round(10 * out);
            graphics.fill(from, -1, from + 5, 1, argb);
            pose.popPose();
        }
    }

    /** The colour, a third of the way to white: readable on the dark plate. */
    private static int bright(final int rgb)
    {
        final int r = rgb >> 16 & 0xFF;
        final int g = rgb >> 8 & 0xFF;
        final int b = rgb & 0xFF;
        return (r + (255 - r) / 3) << 16 | (g + (255 - g) / 3) << 8 | (b + (255 - b) / 3);
    }
}
