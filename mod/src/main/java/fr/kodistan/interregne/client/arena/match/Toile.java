package fr.kodistan.interregne.client.arena.match;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ObjectiveHud;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Drawing in the mock-up's own pixels (1280 by 720 at GUI scale 2, so two of them in a GUI pixel): its measures are
 * copied as they are. {@link #unite} is one of them in GUI pixels, smaller above GUI scale 2 as for the whole arena HUD.
 */
public final class Toile
{
    static final int FOND = 0xD60C0907;
    static final int NEUTRE = 0xFF6B6255;
    static final int BLANC = 0xFFFFFFFF;
    static final int GRIS = 0xFFCFC6B4;
    static final int VIOLET = 0xFFE7B6FF;
    private static final ResourceLocation ETOILE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");

    private Toile()
    {
    }

    static float unite()
    {
        return ObjectiveHud.scale() / 2F;
    }

    /** From here to {@link #fermer}, coordinates are mock-up pixels from (x, y). */
    static void ouvrir(final GuiGraphics graphics, final float x, final float y, final float unite)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(unite, unite, 1);
    }

    static void fermer(final GuiGraphics graphics)
    {
        graphics.pose().popPose();
    }

    static void plaque(final GuiGraphics graphics, final int x, final int y, final int w, final int h, final int bord)
    {
        graphics.drawManaged(() -> {
            graphics.fill(x + 3, y + 3, x + w - 3, y + h - 3, FOND);
            graphics.fill(x, y, x + w, y + 3, bord);
            graphics.fill(x, y + h - 3, x + w, y + h, bord);
            graphics.fill(x, y + 3, x + 3, y + h - 3, bord);
            graphics.fill(x + w - 3, y + 3, x + w, y + h - 3, bord);
        });
    }

    static Component gras(final Component texte)
    {
        return texte.copy().withStyle(ChatFormatting.BOLD);
    }

    static float largeur(final Font font, final Component texte, final float taille)
    {
        return font.width(texte) * taille;
    }

    /** @param taille mock-up pixels to a pixel of the font */
    static void texte(final GuiGraphics graphics, final Font font, final Component texte, final float x, final float y, final float taille, final int argb)
    {
        // Minecraft draws a text with almost no alpha fully opaque
        if (argb >>> 24 < 8)
        {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(taille, taille, 1);
        graphics.drawString(font, texte, 0, 0, argb, true);
        graphics.pose().popPose();
    }

    static void centre(final GuiGraphics graphics, final Font font, final Component texte, final float x, final float y, final float taille, final int argb)
    {
        texte(graphics, font, texte, x - largeur(font, texte, taille) / 2, y, taille, argb);
    }

    /** The Influence's star. */
    static void etoile(final GuiGraphics graphics, final float x, final float y, final int cote, final float alpha)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.setColor(1F, 1F, 1F, alpha);
        graphics.blit(ETOILE, 0, 0, cote, cote, 0, 0, 16, 16, 16, 16);
        graphics.setColor(1F, 1F, 1F, 1F);
        graphics.pose().popPose();
    }

    static int alpha(final int argb, final float part)
    {
        return Math.round((argb >>> 24) * Math.clamp(part, 0F, 1F)) << 24 | argb & 0xFFFFFF;
    }

    /** From one colour at the left to another at the right. */
    static void degrade(final GuiGraphics graphics, final float x0, final float y0, final float x1, final float y1, final int gauche, final int droite)
    {
        final Matrix4f pose = graphics.pose().last().pose();
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        out.addVertex(pose, x0, y0, 0).setColor(gauche);
        out.addVertex(pose, x0, y1, 0).setColor(gauche);
        out.addVertex(pose, x1, y1, 0).setColor(droite);
        out.addVertex(pose, x1, y0, 0).setColor(droite);
        graphics.flush();
    }

    /** The edges of the screen in a colour, fading inwards over {@code part} of its smaller side. */
    public static void bords(final GuiGraphics graphics, final int rgb, final float alpha, final float part)
    {
        final int w = graphics.guiWidth();
        final int h = graphics.guiHeight();
        final int d = Math.round(Math.min(w, h) * part);
        final int dedans = rgb & 0xFFFFFF;
        final int dehors = (int) (255 * Math.clamp(alpha, 0F, 1F)) << 24 | dedans;
        final Matrix4f pose = graphics.pose().last().pose();
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        // Four trapezoids meeting on the diagonals: no corner is coloured twice
        cote(out, pose, 0, 0, dehors, d, d, dedans, w - d, d, dedans, w, 0, dehors);
        cote(out, pose, d, h - d, dedans, 0, h, dehors, w, h, dehors, w - d, h - d, dedans);
        cote(out, pose, 0, 0, dehors, 0, h, dehors, d, h - d, dedans, d, d, dedans);
        cote(out, pose, w - d, d, dedans, w - d, h - d, dedans, w, h, dehors, w, 0, dehors);
        graphics.flush();
    }

    private static void cote(final VertexConsumer out, final Matrix4f pose, final int x0, final int y0, final int c0, final int x1, final int y1,
      final int c1, final int x2, final int y2, final int c2, final int x3, final int y3, final int c3)
    {
        out.addVertex(pose, x0, y0, 0).setColor(c0);
        out.addVertex(pose, x1, y1, 0).setColor(c1);
        out.addVertex(pose, x2, y2, 0).setColor(c2);
        out.addVertex(pose, x3, y3, 0).setColor(c3);
    }
}
