package fr.kodistan.interregne.client.arena.builds;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.kodistan.interregne.client.rpg.classes.Effets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL33;

/**
 * Takes the colours out of a part of the screen already drawn, characters included: what a locked build looks like
 * (the mock-up's {@code terne}). No shader of ours: the part is copied to a texture, blackened, then added back three
 * times, each time reading one channel alone (texture swizzle) with its weight in the luminance.
 */
final class Terne
{
    private static final int[] CANAUX = {GL11.GL_RED, GL11.GL_GREEN, GL11.GL_BLUE};
    private static final float[] POIDS = {0.3F, 0.59F, 0.11F};

    private static int texture = -1;
    private static int large;
    private static int haute;

    private Terne()
    {
    }

    /**
     * In GUI coordinates, without regard to the pose.
     *
     * @param gris 0..1, how much of the colour goes
     * @param noir 0..1, how much darker on top of it
     */
    static void terne(final GuiGraphics g, final int x, final int y, final int w, final int h, final double gris, final double noir)
    {
        g.flush();
        final RenderTarget ecran = Minecraft.getInstance().getMainRenderTarget();
        final double echelle = Minecraft.getInstance().getWindow().getGuiScale();
        final int x0 = Math.max(0, (int) Math.round(x * echelle));
        final int x1 = Math.min(ecran.width, (int) Math.round((x + w) * echelle));
        final int y0 = Math.max(0, ecran.height - (int) Math.round((y + h) * echelle));
        final int y1 = Math.min(ecran.height, ecran.height - (int) Math.round(y * echelle));
        if (x1 <= x0 || y1 <= y0)
        {
            return;
        }
        if (texture < 0)
        {
            texture = TextureUtil.generateTextureId();
        }
        if (large != ecran.width || haute != ecran.height)
        {
            large = ecran.width;
            haute = ecran.height;
            TextureUtil.prepareImage(texture, large, haute);
        }
        GlStateManager._bindTexture(texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL33.GL_TEXTURE_SWIZZLE_A, GL11.GL_ONE);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x0, y0, x1 - x0, y1 - y0);

        g.fill(x, y, x + w, y + h, Effets.alpha(0xFF000000, gris));
        g.flush();

        final float u = (x1 - x0) / (float) large;
        final float v = (y1 - y0) / (float) haute;
        final Matrix4f pose = g.pose().last().pose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ZERO,
          GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        for (int i = 0; i < CANAUX.length; i++)
        {
            GlStateManager._bindTexture(texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL33.GL_TEXTURE_SWIZZLE_R, CANAUX[i]);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL33.GL_TEXTURE_SWIZZLE_G, CANAUX[i]);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL33.GL_TEXTURE_SWIZZLE_B, CANAUX[i]);
            final float c = (float) gris * POIDS[i];
            final BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            b.addVertex(pose, x, y, 0).setUv(0, v).setColor(c, c, c, 1);
            b.addVertex(pose, x, y + h, 0).setUv(0, 0).setColor(c, c, c, 1);
            b.addVertex(pose, x + w, y + h, 0).setUv(u, 0).setColor(c, c, c, 1);
            b.addVertex(pose, x + w, y, 0).setUv(u, v).setColor(c, c, c, 1);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        g.fill(x, y, x + w, y + h, Effets.alpha(0xFF17110D, noir));
        g.flush();
    }
}
