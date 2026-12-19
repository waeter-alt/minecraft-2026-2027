package fr.kodistan.interregne.client.rpg.classes;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * The class screen's effects, drawn like the validated mock-up ({@code lib.js}): halo, turning rays, rising embers,
 * burst of sparks, the dark « scene » behind a character, an item slot with its count, and the fade of a group. Every
 * effect takes its colour, centre and seed, so the same code serves the gallery, the card and the gift.
 * <p>
 * Random draws use the mock-up's Park–Miller generator: the same seed gives the same sparks as the mock-up.
 */
public final class Effets
{
    public static final int ETINCELLE = 0xFFFFF1B8;

    private Effets()
    {
    }

    /** The mock-up's {@code hasard(seed)}. */
    static final class Hasard
    {
        private long seed;

        Hasard(final long seed)
        {
            this.seed = seed;
        }

        double next()
        {
            seed = seed * 16807 % 2147483647L;
            return seed / 2147483647.0;
        }
    }

    public static int alpha(final int c, final double a)
    {
        final int v = (int) Math.round(Mth.clamp((c >>> 24) * a, 0, 255));
        return v << 24 | c & 0xFFFFFF;
    }

    public static int mix(final int a, final int b, final double t)
    {
        return Pinceau.lerpCouleur(a, b, t);
    }

    /** The mock-up's {@code doux}: ease-out cubic, clamped. */
    public static double doux(final double t)
    {
        final double k = Mth.clamp(t, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    /** The mock-up's {@code rebond}: overshoots a little, then settles at 1. */
    public static double rebond(final double t)
    {
        final double k = Mth.clamp(t, 0, 1) - 1;
        final double c = 1.9;
        return 1 + (c + 1) * k * k * k + c * k * k;
    }

    /** A radial glow, colour {@code c} at opacity {@code a} in the middle, nothing at radius {@code r}. */
    public static void halo(final GuiGraphics g, final double x, final double y, final double r, final int c, final double a)
    {
        if (r <= 0 || a <= 0)
        {
            return;
        }
        final Pinceau p = new Pinceau(g);
        p.debut(false);
        p.anneau(x, y, 0, 0, alpha(c, a), r, r, alpha(c, 0), 0, Math.PI * 2, 48);
        p.fin();
    }

    /** A filled ellipse. */
    public static void ellipse(final GuiGraphics g, final double x, final double y, final double rx, final double ry, final int c)
    {
        final Pinceau p = new Pinceau(g);
        p.debut(false);
        p.anneau(x, y, 0, 0, c, rx, ry, c, 0, Math.PI * 2, 40);
        p.fin();
    }

    /** Twelve rays turning a quarter radian a second, additive, fading out at radius {@code r}. */
    public static void rayons(final GuiGraphics g, final double x, final double y, final double r, final int c, final double t, final double a)
    {
        if (r <= 0 || a <= 0)
        {
            return;
        }
        final Pinceau p = new Pinceau(g);
        p.debut(true);
        final int plein = alpha(c, 0.5 * a);
        final int vide = alpha(c, 0);
        final double tour = t * 0.25;
        for (int i = 0; i < 12; i++)
        {
            final double b = tour + i * Math.PI / 6;
            p.tri(x, y, plein, x + Math.cos(b - 0.11) * r, y + Math.sin(b - 0.11) * r, vide, x + Math.cos(b + 0.11) * r, y + Math.sin(b + 0.11) * r, vide);
        }
        p.fin();
    }

    /**
     * Embers rising from {@code y1} between {@code x0} and {@code x1}, {@code haut} high, looping forever: each one
     * flickers in and out along its climb.
     */
    public static void braises(final GuiGraphics g, final double t, final int c, final double x0, final double x1, final double y1, final double haut, final int n,
      final long seed)
    {
        final Hasard r = new Hasard(seed);
        final Pinceau p = new Pinceau(g);
        p.debut(true);
        for (int i = 0; i < n; i++)
        {
            final double d = 2.2 + r.next() * 2.4;
            final double ph = r.next() * d;
            final double x = x0 + r.next() * (x1 - x0);
            final double z = 0.5 + r.next() * 0.8;
            final double u = (t + ph) % d / d;
            final double w = r.next() * 6;
            final double px = x + Math.sin(u * 5 + w) * 4;
            final double py = y1 - u * haut;
            p.rect(px - z, py - z, z * 2, z * 2, alpha(i % 4 != 0 ? c : ETINCELLE, Math.sin(u * Math.PI) * 0.8));
        }
        p.fin();
    }

    /** A burst of square sparks from (x, y), {@code t} seconds after it started (nothing past 1.6 s). */
    public static void gerbe(final GuiGraphics g, final double t, final double x, final double y, final int c, final int n, final long seed, final double force)
    {
        if (t < 0 || t > 1.6)
        {
            return;
        }
        final Hasard r = new Hasard(seed);
        final Pinceau p = new Pinceau(g);
        p.debut(true);
        for (int i = 0; i < n; i++)
        {
            final double a = r.next() * 6.283;
            final double v = (60 + r.next() * 150) * force;
            final double life = 0.6 + r.next() * 0.9;
            final double z = 0.6 + r.next() * 1.4;
            if (t > life)
            {
                continue;
            }
            final double d = (1 - Math.exp(-2.4 * t)) / 2.4;
            final double px = x + Math.cos(a) * v * d;
            final double py = y + Math.sin(a) * v * d * 0.9 + 34 * t * t;
            final double k = 1 - t / life;
            p.rect(px - z, py - z, z * 2, z * 2, alpha(i % 3 != 0 ? c : ETINCELLE, k));
            p.rect(px - z * 2, py - z * 2, z * 4, z * 4, alpha(c, k * 0.22));
        }
        p.fin();
    }

    /**
     * The dark stage behind a character: a gradient tinted by the class, a glow, three light beams and the ground's
     * ellipse with its shadow. {@code fort} 0..1 brightens it (hovered card, open card). Clipped to its box.
     */
    public static void scene(final GuiGraphics g, final int x, final int y, final int w, final int h, final int c, final double fort)
    {
        if (w <= 0 || h <= 0)
        {
            return;
        }
        g.enableScissor(x, y, x + w, y + h);
        final Pinceau p = new Pinceau(g);
        p.debut(false);
        p.degrade(x, y, w, h, 0xFF17110D, mix(0xFF2A1D14, c, 0.16 + fort * 0.16));
        p.anneau(x + w / 2.0, y + h * 0.55, 0, 0, alpha(c, 0.2 + fort * 0.3), h * 0.62, h * 0.62, alpha(c, 0), 0, Math.PI * 2, 48);
        final int faisceau = alpha(c, 0.05 + 0.05 * fort);
        for (int i = 0; i < 3; i++)
        {
            final double a = x + w * (0.2 + 0.3 * i);
            p.quad(a - 3, y, faisceau, a + 3, y, faisceau, a + 14, y + h, faisceau, a - 14, y + h, faisceau);
        }
        final int sol = alpha(c, 0.16 + fort * 0.2);
        p.anneau(x + w / 2.0, y + h - 10, 0, 0, sol, w * 0.36, 4.5, sol, 0, Math.PI * 2, 40);
        p.anneau(x + w / 2.0, y + h - 10, 0, 0, 0x73000000, w * 0.2, 2.6, 0x73000000, 0, Math.PI * 2, 32);
        p.fin();
        g.disableScissor();
    }

    /** An item drawn {@code size} wide (16 = normal), its model's own GUI scale kept (a claymore overflows its box). */
    public static void objet(final GuiGraphics g, final ItemStack stack, final double x, final double y, final double size)
    {
        if (stack.isEmpty())
        {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) (size / 16), (float) (size / 16), 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /**
     * A 20×20 paper slot with its item and, above 1, the count on a dark tag at the bottom right. Returns true when
     * the mouse is on it (the caller shows the tooltip).
     */
    public static boolean slot(final GuiGraphics g, final Font font, final int x, final int y, final ItemStack stack, final int quantite, final boolean survol)
    {
        Ui.plate(g, x, y, x + 20, y + 20, survol ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        objet(g, stack, x + 2, y + 2, 16);
        if (quantite > 1)
        {
            final String t = Integer.toString(quantite);
            g.pose().pushPose();
            // Over the item, whose model sits up to z 150
            g.pose().translate(0, 0, 200);
            g.fill(x + 17 - font.width(t), y + 10, x + 19, y + 19, 0xB0241A10);
            g.drawString(font, t, x + 19 - font.width(t), y + 11, Palette.WHITE, true);
            g.pose().popPose();
        }
        return survol;
    }

    /** Draws {@code dessin} at opacity {@code a} (0..1), text, plates and items alike. */
    public static void fondu(final GuiGraphics g, final double a, final Runnable dessin)
    {
        final float k = (float) Mth.clamp(a, 0, 1);
        if (k <= 0.01f)
        {
            return;
        }
        if (k >= 0.99f)
        {
            dessin.run();
            return;
        }
        g.flush();
        RenderSystem.setShaderColor(1, 1, 1, k);
        try
        {
            dessin.run();
            g.flush();
        }
        finally
        {
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    /**
     * Triangles straight to the GPU, under the current pose, with per-vertex colours and, when asked, additive
     * blending (the mock-up's {@code lighter}). Copied from MonteeNiveauHud, which keeps its own.
     */
    public static final class Pinceau
    {
        private final GuiGraphics graphics;
        @Nullable
        private BufferBuilder bb;
        private Matrix4f m = new Matrix4f();
        private boolean additif;
        private boolean vide = true;

        public Pinceau(final GuiGraphics graphics)
        {
            this.graphics = graphics;
        }

        public void debut(final boolean additive)
        {
            graphics.flush();
            bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            m = new Matrix4f(graphics.pose().last().pose());
            additif = additive;
            vide = true;
        }

        public void fin()
        {
            final BufferBuilder b = bb;
            bb = null;
            if (b == null || vide)
            {
                if (b != null)
                {
                    // Nothing was added: build() would return null, but the builder must still be closed
                    final MeshData mesh = b.build();
                    if (mesh != null)
                    {
                        mesh.close();
                    }
                }
                return;
            }
            final MeshData mesh = b.build();
            if (mesh == null)
            {
                return;
            }
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.enableBlend();
            if (additif)
            {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            }
            else
            {
                RenderSystem.defaultBlendFunc();
            }
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            BufferUploader.drawWithShader(mesh);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }

        private void v(final double x, final double y, final int c)
        {
            bb.addVertex(m, (float) x, (float) y, 0).setColor(c);
        }

        public void tri(final double ax, final double ay, final int ca, final double bx, final double by, final int cb, final double cx, final double cy, final int cc)
        {
            if ((ca | cb | cc) >>> 24 == 0)
            {
                return;
            }
            vide = false;
            v(ax, ay, ca);
            v(bx, by, cb);
            v(cx, cy, cc);
        }

        public void quad(final double ax, final double ay, final int ca, final double bx, final double by, final int cb, final double cx, final double cy,
          final int cc, final double dx, final double dy, final int cd)
        {
            tri(ax, ay, ca, bx, by, cb, cx, cy, cc);
            tri(ax, ay, ca, cx, cy, cc, dx, dy, cd);
        }

        public void rect(final double x, final double y, final double w, final double h, final int c)
        {
            if (w > 0 && h > 0)
            {
                quad(x, y, c, x + w, y, c, x + w, y + h, c, x, y + h, c);
            }
        }

        public void degrade(final double x, final double y, final double w, final double h, final int haut, final int bas)
        {
            if (w > 0 && h > 0)
            {
                quad(x, y, haut, x + w, y, haut, x + w, y + h, bas, x, y + h, bas);
            }
        }

        /** The band between two ellipses around (cx, cy), from angle a0 to a1, inner colour to outer colour. */
        public void anneau(final double cx, final double cy, final double rx0, final double ry0, final int c0, final double rx1, final double ry1, final int c1,
          final double a0, final double a1, final int segments)
        {
            for (int i = 0; i < segments; i++)
            {
                final double u0 = a0 + (a1 - a0) * i / segments;
                final double u1 = a0 + (a1 - a0) * (i + 1) / segments;
                final double c0x = Math.cos(u0);
                final double s0 = Math.sin(u0);
                final double c1x = Math.cos(u1);
                final double s1 = Math.sin(u1);
                quad(cx + c0x * rx0, cy + s0 * ry0, c0, cx + c1x * rx0, cy + s1 * ry0, c0, cx + c1x * rx1, cy + s1 * ry1, c1, cx + c0x * rx1, cy + s0 * ry1, c1);
            }
        }

        static int lerpCouleur(final int a, final int b, final double u)
        {
            final double v = Mth.clamp(u, 0, 1);
            int out = 0;
            for (int shift = 0; shift <= 24; shift += 8)
            {
                final int ca = a >>> shift & 0xFF;
                final int cb = b >>> shift & 0xFF;
                out |= (int) Math.round(Mth.lerp(v, ca, cb)) << shift;
            }
            return out;
        }
    }
}
