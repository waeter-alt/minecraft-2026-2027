package fr.kodistan.interregne.client.carte;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Slanted lines and arrows on a screen, which {@link GuiGraphics} cannot draw.
 */
public final class Pinceau
{
    private Pinceau()
    {
    }

    /**
     * A broken line of this width through the points (x, y, x, y…), its bends filled.
     */
    public static void ligne(final GuiGraphics graphics, final double[] points, final double largeur, final int couleur)
    {
        final VertexConsumer pinceau = graphics.bufferSource().getBuffer(RenderType.gui());
        final Matrix4f pose = graphics.pose().last().pose();
        final double demi = largeur / 2;
        for (int i = 0; i + 3 < points.length; i += 2)
        {
            final double dx = points[i + 2] - points[i];
            final double dy = points[i + 3] - points[i + 1];
            final double longueur = Math.hypot(dx, dy);
            if (longueur < 0.01)
            {
                continue;
            }
            final double ux = dx / longueur * demi;
            final double uy = dy / longueur * demi;
            // Each stretch goes half a width past its ends, which closes the bends
            quad(pinceau, pose, points[i] - ux * 0.8, points[i + 1] - uy * 0.8, points[i + 2] + ux * 0.8, points[i + 3] + uy * 0.8, -uy, ux, couleur);
        }
    }

    private static void quad(final VertexConsumer pinceau, final Matrix4f pose, final double ax, final double ay, final double bx, final double by, final double nx, final double ny,
      final int couleur)
    {
        sommet(pinceau, pose, ax - nx, ay - ny, couleur);
        sommet(pinceau, pose, ax + nx, ay + ny, couleur);
        sommet(pinceau, pose, bx + nx, by + ny, couleur);
        sommet(pinceau, pose, bx - nx, by - ny, couleur);
    }

    /**
     * An arrowhead pointing along {@code angle} (radians, 0 up the screen, clockwise).
     */
    public static void fleche(final GuiGraphics graphics, final double x, final double y, final double taille, final double angle, final int couleur)
    {
        final VertexConsumer pinceau = graphics.bufferSource().getBuffer(RenderType.gui());
        final Matrix4f pose = graphics.pose().last().pose();
        final double c = Math.cos(angle) * taille;
        final double s = Math.sin(angle) * taille;
        // The tip, the left wing, the notch, the right wing, as one quad
        for (final double[] p : new double[][] {{0, -1}, {-0.75, 0.85}, {0, 0.4}, {0.75, 0.85}})
        {
            sommet(pinceau, pose, x + p[0] * c - p[1] * s, y + p[0] * s + p[1] * c, couleur);
        }
    }

    private static void sommet(final VertexConsumer pinceau, final Matrix4f pose, final double x, final double y, final int couleur)
    {
        pinceau.addVertex(pose, (float) x, (float) y, 0).setColor(couleur);
    }
}
