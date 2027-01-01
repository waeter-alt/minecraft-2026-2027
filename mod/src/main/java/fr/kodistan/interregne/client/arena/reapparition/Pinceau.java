package fr.kodistan.interregne.client.arena.reapparition;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Draws the respawn screen in real pixels, from measures given for a 1280 by 720 window: the same picture at every GUI
 * scale, letters and icons always a whole number of pixels thick.
 */
final class Pinceau
{
    final GuiGraphics graphics;
    final Font font;
    final int largeur;
    final int hauteur;
    /** Real pixels for one of the 1280 by 720 picture. */
    final double f;
    /** Over everything drawn. */
    double alpha = 1;

    Pinceau(final GuiGraphics graphics, final Font font)
    {
        final Window window = Minecraft.getInstance().getWindow();
        this.graphics = graphics;
        this.font = font;
        this.largeur = window.getWidth();
        this.hauteur = window.getHeight();
        this.f = Math.min(largeur / 1280.0, hauteur / 720.0);
        final float echelle = (float) (1 / window.getGuiScale());
        graphics.pose().pushPose();
        graphics.pose().scale(echelle, echelle, 1);
    }

    void fin()
    {
        graphics.pose().popPose();
    }

    /** From the picture's x to the window's, kept at the same distance from the middle. */
    double x(final double x)
    {
        return largeur / 2.0 + (x - 640) * f;
    }

    /** From the picture's y, kept at the same distance from the bottom. */
    double bas(final double y)
    {
        return hauteur - (720 - y) * f;
    }

    int taille(final double z)
    {
        return Math.max(1, (int) Math.round(z * f));
    }

    private int teinte(final int argb)
    {
        return (int) Math.round((argb >>> 24) * Trajet.borne(alpha)) << 24 | argb & 0xFFFFFF;
    }

    static int avec(final int rgb, final double alpha)
    {
        return (int) Math.round(255 * Trajet.borne(alpha)) << 24 | rgb & 0xFFFFFF;
    }

    void rect(final double x0, final double y0, final double x1, final double y1, final int argb)
    {
        graphics.fill(Mth.floor(x0), Mth.floor(y0), Mth.floor(x1), Mth.floor(y1), teinte(argb));
    }

    void degrade(final double y0, final double y1, final int haut, final int bas)
    {
        graphics.fillGradient(0, Mth.floor(y0), largeur, Mth.floor(y1), teinte(haut), teinte(bas));
    }

    int large(final String texte, final int taille)
    {
        return font.width(gras(texte)) * taille;
    }

    private static Component gras(final String texte)
    {
        return Component.literal(texte).withStyle(ChatFormatting.BOLD);
    }

    /** Centred on {@code cx}, its capitals starting at {@code y}. */
    void texte(final String texte, final double cx, final double y, final int taille, final int rgb)
    {
        // Under this the font takes a colour for an opaque one
        if (alpha < 0.03)
        {
            return;
        }
        final int gauche = (int) Math.round(cx - (large(texte, taille) - taille) / 2.0);
        ecrire(texte, gauche + taille, Mth.floor(y) + taille, taille, 0xBF000000);
        ecrire(texte, gauche, Mth.floor(y), taille, 0xFF000000 | rgb);
    }

    private void ecrire(final String texte, final int x, final int y, final int taille, final int argb)
    {
        final int teinte = teinte(argb);
        if (teinte >>> 24 < 4)
        {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(taille, taille, 1);
        graphics.drawString(font, gras(texte), 0, 0, teinte, false);
        graphics.pose().popPose();
    }

    void icone(final Icone icone, final double cx, final double cy, final int taille, final int argb, final boolean miroir)
    {
        final int ombre = taille > 2 ? 2 : 1;
        traits(icone, cx + ombre, cy + ombre, taille, 0x8C000000, miroir);
        traits(icone, cx, cy, taille, argb, miroir);
    }

    private void traits(final Icone icone, final double cx, final double cy, final int taille, final int argb, final boolean miroir)
    {
        final int x0 = (int) Math.round(cx) - Icone.COTE / 2 * taille;
        final int y0 = (int) Math.round(cy) - Icone.COTE / 2 * taille;
        for (final Icone.Trait trait : icone.traits())
        {
            final int x = miroir ? Icone.COTE - trait.x() - trait.longueur() : trait.x();
            rect(x0 + x * taille, y0 + trait.y() * taille, x0 + (x + trait.longueur()) * taille, y0 + (trait.y() + 1) * taille, argb);
        }
    }

    /** A square standing on its corner; {@code r} is half its side. */
    void losange(final double cx, final double cy, final double r, final double bord, final int fond, final int argb)
    {
        final double dehors = (r + bord / 2) * Math.sqrt(2);
        final double dedans = (r - bord / 2) * Math.sqrt(2);
        pointe(cx, cy, dedans, fond);
        couronne(cx, cy, dedans, dehors, 4, 0, 1, argb, argb);
    }

    private void pointe(final double cx, final double cy, final double r, final int argb)
    {
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        point(out, cx, cy - r, argb);
        point(out, cx - r, cy, argb);
        point(out, cx, cy + r, argb);
        point(out, cx + r, cy, argb);
        graphics.flush();
    }

    void disque(final double cx, final double cy, final double r, final int argb)
    {
        couronne(cx, cy, 0, r, 48, 0, 1, argb, argb);
    }

    /** A ring, or part of it, clockwise from the top; its colour goes from {@code dedans} to {@code dehors}. */
    void couronne(final double cx, final double cy, final double r0, final double r1, final int cotes, final double de, final double a, final int dedans,
      final int dehors)
    {
        ellipse(cx, cy, r0, r0, r1, r1, cotes, de, a, dedans, dehors);
    }

    private void ellipse(final double cx, final double cy, final double rx0, final double ry0, final double rx1, final double ry1, final int cotes,
      final double de, final double a, final int dedans, final int dehors)
    {
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        final int n = Math.max(1, (int) Math.ceil(cotes * (a - de)));
        for (int i = 0; i < n; i++)
        {
            final double u = 2 * Math.PI * Math.min(a, de + (double) i / cotes);
            final double v = 2 * Math.PI * Math.min(a, de + (double) (i + 1) / cotes);
            point(out, cx + Math.sin(u) * rx1, cy - Math.cos(u) * ry1, dehors);
            point(out, cx + Math.sin(u) * rx0, cy - Math.cos(u) * ry0, dedans);
            point(out, cx + Math.sin(v) * rx0, cy - Math.cos(v) * ry0, dedans);
            point(out, cx + Math.sin(v) * rx1, cy - Math.cos(v) * ry1, dehors);
        }
        graphics.flush();
    }

    /** Clear in the middle, {@code argb} towards the edges and past them. */
    void voile(final int argb)
    {
        final double sx = largeur / 1280.0;
        final double sy = hauteur / 720.0;
        final int clair = argb & 0xFFFFFF;
        ellipse(largeur / 2.0, hauteur / 2.0, 200 * sx, 200 * sy, 760 * sx, 760 * sy, 48, 0, 1, clair, argb);
    }

    /** A dark band fading out on both sides, behind a title. */
    void bande(final double cx, final double y0, final double y1, final double large, final int argb)
    {
        final int clair = argb & 0xFFFFFF;
        final double fondu = large * 0.18;
        final double x0 = cx - large / 2;
        final double x1 = cx + large / 2;
        final VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        pan(out, x0, x0 + fondu, y0, y1, clair, argb);
        pan(out, x0 + fondu, x1 - fondu, y0, y1, argb, argb);
        pan(out, x1 - fondu, x1, y0, y1, argb, clair);
        graphics.flush();
    }

    private void pan(final VertexConsumer out, final double x0, final double x1, final double y0, final double y1, final int gauche, final int droite)
    {
        point(out, x0, y0, gauche);
        point(out, x0, y1, gauche);
        point(out, x1, y1, droite);
        point(out, x1, y0, droite);
    }

    private void point(final VertexConsumer out, final double x, final double y, final int argb)
    {
        final Matrix4f pose = graphics.pose().last().pose();
        out.addVertex(pose, (float) x, (float) y, 0).setColor(teinte(argb));
    }
}
