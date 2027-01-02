package fr.kodistan.interregne.client.hut.guerre;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.joml.Matrix4f;

/** A town's banner drawn flat in a window: small in the towns' list, large and waving on the war's screens. */
public final class Drapeau
{
    private static final int COLONNES = 6;
    private static final int RANGS = 16;
    /** The front of the cloth in a banner's 64 x 64 texture. */
    private static final float U0 = 1 / 64F;
    private static final float V0 = 1 / 64F;
    private static final float U = 20 / 64F;
    private static final float V = 40 / 64F;

    private Drapeau()
    {
    }

    /** Flat in its frame, {@code w} wide and twice as high. */
    public static void petit(final GuiGraphics graphics, final BannerPatternLayers motifs, final int x, final int y, final int w)
    {
        graphics.fill(x - 1, y - 1, x + w + 1, y + 2 * w + 1, Palette.EDGE);
        tissu(graphics, motifs, x, y, w, 2 * w, 0);
    }

    /** Hung from its pole, waving, {@code w} wide and twice as high. */
    static void grand(final GuiGraphics graphics, final BannerPatternLayers motifs, final int cx, final int y, final int w)
    {
        final int barre = w / 2 + 3;
        tissu(graphics, motifs, cx - w / 2F, y + 1, w, 2 * w, 1);
        graphics.fill(cx - barre, y - 1, cx + barre, y + 1, 0xFF6B4524);
        graphics.fill(cx - barre - 2, y - 2, cx - barre, y + 2, 0xFFE0AD35);
        graphics.fill(cx + barre, y - 2, cx + barre + 2, y + 2, 0xFFE0AD35);
    }

    private static void tissu(final GuiGraphics graphics, final BannerPatternLayers motifs, final float x, final float y, final float w, final float h, final float vent)
    {
        graphics.flush();
        RenderSystem.setShaderTexture(0, Sheets.BANNER_SHEET);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        final BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        final Matrix4f pose = graphics.pose().last().pose();
        final float t = Util.getMillis() % 1_000_000 / 1000F;
        couche(buffer, pose, Sheets.BANNER_BASE.sprite(), DyeColor.WHITE, x, y, w, h, vent, t);
        for (final BannerPatternLayers.Layer motif : motifs.layers())
        {
            couche(buffer, pose, Sheets.getBannerMaterial(motif.pattern()).sprite(), motif.color(), x, y, w, h, vent, t);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private static void couche(final BufferBuilder buffer, final Matrix4f pose, final TextureAtlasSprite sprite, final DyeColor couleur, final float x, final float y,
      final float w, final float h, final float vent, final float t)
    {
        final int colonnes = vent == 0 ? 1 : COLONNES;
        final int rangs = vent == 0 ? 1 : RANGS;
        for (int r = 0; r < rangs; r++)
        {
            for (int c = 0; c < colonnes; c++)
            {
                final float u = c / (float) colonnes;
                final float v = r / (float) rangs;
                final float u2 = (c + 1) / (float) colonnes;
                final float v2 = (r + 1) / (float) rangs;
                point(buffer, pose, sprite, couleur, x, y, w, h, vent, t, u, v);
                point(buffer, pose, sprite, couleur, x, y, w, h, vent, t, u, v2);
                point(buffer, pose, sprite, couleur, x, y, w, h, vent, t, u2, v2);
                point(buffer, pose, sprite, couleur, x, y, w, h, vent, t, u2, v);
            }
        }
    }

    private static void point(final BufferBuilder buffer, final Matrix4f pose, final TextureAtlasSprite sprite, final DyeColor couleur, final float x, final float y,
      final float w, final float h, final float vent, final float t, final float u, final float v)
    {
        final double onde = t * 1.7 + v * 3.2;
        final float dx = (float) (Math.sin(onde) * v * w * 0.06) * vent;
        final float dy = (float) (Math.sin(t * 1.3 + u * 4) * v * h * 0.015) * vent;
        final float ombre = 1 - vent * 0.22F * (float) (0.5 + 0.5 * Math.sin(onde + u * 5));
        final int rgb = couleur.getTextureDiffuseColor();
        buffer.addVertex(pose, x + u * w + dx, y + v * h + dy, 0).setUv(sprite.getU(U0 + u * U), sprite.getV(V0 + v * V))
          .setColor((int) ((rgb >> 16 & 255) * ombre), (int) ((rgb >> 8 & 255) * ombre), (int) ((rgb & 255) * ombre), 255);
    }
}
