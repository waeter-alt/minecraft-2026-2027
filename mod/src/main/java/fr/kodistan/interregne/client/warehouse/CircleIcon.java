package fr.kodistan.interregne.client.warehouse;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import fr.kodistan.interregne.colony.ColonyColors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * A magic circle drawn flat on the interface, as the player sees it over his town: its picture, its color, its two rings
 * turning against each other.
 */
public final class CircleIcon
{
    /** Degrees a second. */
    private static final float SPIN = 14;

    private CircleIcon()
    {
    }

    /**
     * @param size    side of the square it fits in
     * @param seconds the clock it turns by
     */
    public static void draw(final GuiGraphics g, final float cx, final float cy, final int size, final float seconds, final float alpha)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ResourceLocation picture = MagicCircleRenderer.picture(minecraft);
        minecraft.getTextureManager().getTexture(picture).setFilter(true, true);
        final CircleTint tint = CircleTint.of(minecraft.player == null ? null : ColonyColors.of(minecraft.player));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // The dark disc first: the strokes are pale light, lost on parchment
        part(g, picture, MagicCircleRenderer.SHADE, cx, cy, size + 2, 0, CircleTint.mix(tint.shade(), 0x000000, 0.35f), alpha);
        part(g, picture, MagicCircleRenderer.OUTER_LIGHT, cx, cy, size, seconds * SPIN, tint.vivid(), alpha);
        part(g, picture, MagicCircleRenderer.INNER_LIGHT, cx, cy, size * 0.74f, -seconds * SPIN, tint.vivid(), alpha);
        part(g, picture, MagicCircleRenderer.OUTER, cx, cy, size, seconds * SPIN, tint.pale(), alpha);
        part(g, picture, MagicCircleRenderer.INNER, cx, cy, size * 0.74f, -seconds * SPIN, tint.pale(), alpha);
        g.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static void part(final GuiGraphics g, final ResourceLocation picture, final float[] uv, final float cx, final float cy, final float size, final float degrees,
      final int rgb, final float alpha)
    {
        final int w = Math.round(uv[2] - uv[0]);
        final int h = Math.round(uv[3] - uv[1]);
        g.setColor((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, alpha);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        g.pose().scale(size / w, size / h, 1);
        g.pose().translate(-w / 2f, -h / 2f, 0);
        g.blit(picture, 0, 0, 0, uv[0], uv[1], w, h, 1024, 1024);
        g.pose().popPose();
    }
}
