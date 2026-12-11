package fr.kodistan.interregne.client.hut.recolte;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Draws like the mock-up's HTML canvas, in its units: translate, rotate, scale, then rectangles, triangles and fans at
 * float coordinates. {@link GuiGraphics#fill} only takes whole GUI pixels, which would round a 0.35-wide wheat barb to
 * nothing or to a whole pixel; here the quads go straight into {@link RenderType#gui()} (the path {@code fill} takes),
 * so they land on real screen pixels at every GUI scale. Shapes share one batch; the global alpha multiplies every
 * colour, like the canvas's {@code globalAlpha}.
 * <p>
 * Every triangle is wound like {@code fill}'s quads, so the GUI type's face culling never drops one, whatever order
 * its points come in (the transforms used never mirror).
 */
final class Canvas
{
    private final GuiGraphics graphics;
    private double alpha = 1;
    private float z;

    Canvas(final GuiGraphics graphics)
    {
        this.graphics = graphics;
    }

    GuiGraphics graphics()
    {
        return graphics;
    }

    PoseStack pose()
    {
        return graphics.pose();
    }

    void push()
    {
        graphics.pose().pushPose();
    }

    void pop()
    {
        graphics.pose().popPose();
    }

    void translate(final double x, final double y)
    {
        graphics.pose().translate(x, y, 0);
    }

    void scale(final double sx, final double sy)
    {
        graphics.pose().scale((float) sx, (float) sy, 1f);
    }

    void rotate(final double radians)
    {
        graphics.pose().mulPose(Axis.ZP.rotation((float) radians));
    }

    double alpha()
    {
        return alpha;
    }

    void alpha(final double a)
    {
        alpha = Math.max(0, Math.min(1, a));
    }

    /**
     * The depth of what is drawn next. Text writes its depth slightly nearer than its z (polygon offset), so a shape
     * meant to cover text must be drawn on a higher layer.
     */
    float z()
    {
        return z;
    }

    void layer()
    {
        z += 1;
    }

    /**
     * Draws what is batched so far (before text, a scissor change, or handing back to the window).
     */
    void flush()
    {
        graphics.flush();
    }

    void rect(final double x, final double y, final double w, final double h, final int argb)
    {
        if (w <= 0 || h <= 0)
        {
            return;
        }
        final int c = tint(argb);
        if (c >>> 24 == 0)
        {
            return;
        }
        final Matrix4f m = graphics.pose().last().pose();
        final VertexConsumer v = graphics.bufferSource().getBuffer(RenderType.gui());
        final float x0 = (float) x;
        final float y0 = (float) y;
        final float x1 = (float) (x + w);
        final float y1 = (float) (y + h);
        v.addVertex(m, x0, y0, z).setColor(c);
        v.addVertex(m, x0, y1, z).setColor(c);
        v.addVertex(m, x1, y1, z).setColor(c);
        v.addVertex(m, x1, y0, z).setColor(c);
    }

    /**
     * A rectangle shading from {@code top} to {@code bottom}, like a vertical linear gradient.
     */
    void gradient(final double x, final double y, final double w, final double h, final int top, final int bottom)
    {
        final Matrix4f m = graphics.pose().last().pose();
        final VertexConsumer v = graphics.bufferSource().getBuffer(RenderType.gui());
        final int a = tint(top);
        final int b = tint(bottom);
        final float x0 = (float) x;
        final float y0 = (float) y;
        final float x1 = (float) (x + w);
        final float y1 = (float) (y + h);
        v.addVertex(m, x0, y0, z).setColor(a);
        v.addVertex(m, x0, y1, z).setColor(b);
        v.addVertex(m, x1, y1, z).setColor(b);
        v.addVertex(m, x1, y0, z).setColor(a);
    }

    void tri(double ax, double ay, double bx, double by, double cx, double cy, final int argb)
    {
        final int c = tint(argb);
        if (c >>> 24 == 0)
        {
            return;
        }
        // fill's winding: negative cross product in the y-down frame
        if ((bx - ax) * (cy - ay) - (by - ay) * (cx - ax) > 0)
        {
            final double tx = bx;
            final double ty = by;
            bx = cx;
            by = cy;
            cx = tx;
            cy = ty;
        }
        final Matrix4f m = graphics.pose().last().pose();
        final VertexConsumer v = graphics.bufferSource().getBuffer(RenderType.gui());
        v.addVertex(m, (float) ax, (float) ay, z).setColor(c);
        v.addVertex(m, (float) bx, (float) by, z).setColor(c);
        v.addVertex(m, (float) cx, (float) cy, z).setColor(c);
        v.addVertex(m, (float) cx, (float) cy, z).setColor(c);
    }

    /**
     * Any four-sided shape, as two triangles (so it needs not be convex nor wound one way).
     */
    void quad(final double ax, final double ay, final double bx, final double by, final double cx, final double cy, final double dx, final double dy, final int argb)
    {
        tri(ax, ay, bx, by, cx, cy, argb);
        tri(ax, ay, cx, cy, dx, dy, argb);
    }

    /**
     * A closed outline {@code xy} (x0, y0, x1, y1…) filled as a fan from (cx, cy): right for any shape every edge of
     * which that point sees, like a star from its centre or a hill from inside its base.
     */
    void fan(final double cx, final double cy, final double[] xy, final int argb)
    {
        final int n = xy.length / 2;
        for (int i = 0; i < n; i++)
        {
            final int j = (i + 1) % n;
            tri(cx, cy, xy[2 * i], xy[2 * i + 1], xy[2 * j], xy[2 * j + 1], argb);
        }
    }

    /**
     * The area between a curve (points with growing x) and the horizontal line {@code base}.
     */
    void under(final double[] xy, final double base, final int argb)
    {
        for (int i = 0; i + 3 < xy.length; i += 2)
        {
            quad(xy[i], base, xy[i], xy[i + 1], xy[i + 2], xy[i + 3], xy[i + 2], base, argb);
        }
    }

    /**
     * The band between two curves sampled at the same count of points (a pennant: its top edge and its bottom edge).
     */
    void band(final double[] top, final double[] bottom, final int argb)
    {
        for (int i = 0; i + 3 < top.length && i + 3 < bottom.length; i += 2)
        {
            quad(top[i], top[i + 1], top[i + 2], top[i + 3], bottom[i + 2], bottom[i + 3], bottom[i], bottom[i + 1], argb);
        }
    }

    /**
     * A stroke of this width from one point to another, like the canvas's {@code lineTo} + {@code stroke}.
     */
    void line(final double x1, final double y1, final double x2, final double y2, final double width, final int argb)
    {
        final double dx = x2 - x1;
        final double dy = y2 - y1;
        final double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6)
        {
            return;
        }
        final double nx = -dy / len * width / 2;
        final double ny = dx / len * width / 2;
        quad(x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny, argb);
    }

    /**
     * A cubic Bézier from (x0, y0) to (x3, y3), sampled in {@code segments} steps; the start point included.
     */
    static double[] bezier(final double x0, final double y0, final double x1, final double y1, final double x2, final double y2, final double x3, final double y3,
      final int segments)
    {
        final double[] out = new double[(segments + 1) * 2];
        for (int i = 0; i <= segments; i++)
        {
            final double u = i / (double) segments;
            final double a = (1 - u) * (1 - u) * (1 - u);
            final double b = 3 * (1 - u) * (1 - u) * u;
            final double c = 3 * (1 - u) * u * u;
            final double d = u * u * u;
            out[2 * i] = a * x0 + b * x1 + c * x2 + d * x3;
            out[2 * i + 1] = a * y0 + b * y1 + c * y2 + d * y3;
        }
        return out;
    }

    /**
     * Two point lists one after the other (the second's first point dropped, it is the first's last).
     */
    static double[] join(final double[] a, final double[] b)
    {
        final double[] out = new double[a.length + b.length - 2];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 2, out, a.length, b.length - 2);
        return out;
    }

    /**
     * The colour with the global alpha applied.
     */
    int tint(final int argb)
    {
        if (alpha >= 1)
        {
            return argb;
        }
        final int a = (int) Math.round((argb >>> 24) * alpha);
        return a << 24 | argb & 0xFFFFFF;
    }

    /**
     * An HTML colour ("#rrggbb") with this opacity, as ARGB.
     */
    static int rgba(final int rgb, final double opacity)
    {
        return (int) Math.round(Math.max(0, Math.min(1, opacity)) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
