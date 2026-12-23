package fr.kodistan.interregne.client.build;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.function.IntBinaryOperator;

/**
 * The front of the ghost (retour 5 de Duncan, conception 2.7) : a light blue band along the whole front wall, just outside the
 * footprint and laid on the ground to be, three white chevrons bordered in light blue that slide out of the door and grow
 * with the camera's distance, and the word « Entrée » over their tip. Drawn twice, normally and faintly through the ground,
 * so a slope or a tree never hides it. Neither green nor amber: it must not be read as the ground's colour or a warning.
 */
final class FaceAvant
{
    private static final float[] BLANC = {1f, 1f, 1f};
    private static final float[] BLEU = {0.25f, 0.75f, 1f};
    /** Width of the band, outward from the footprint. */
    private static final float BANDE = 1.5f;
    private static final long PERIODE_MS = 1200;
    /** The chevrons' size is the camera's distance divided by this, between 1 and {@link #ECHELLE_MAX}. */
    private static final double DISTANCE_UNITE = 30;
    private static final double ECHELLE_MAX = 3;
    /** Share of the normal alpha the drawing through the ground keeps. */
    private static final float TRAVERS = 0.35f;
    /** The chip is shown only while the front was drawn this recently. */
    private static final long PUCE_MS = 250;

    @Nullable
    private static Vec3 pointe;
    private static long pointeA;

    private FaceAvant()
    {
    }

    /**
     * @param box   the ghost's footprint
     * @param side  the side its entrance faces
     * @param porte the X (side north or south) or Z (east or west) of the door's column along that side, or null for the middle
     * @param sol   the Y of the ground block (to be) of a column
     * @param pose  the ghost is set down: stronger
     */
    static void dessiner(final RenderLevelStageEvent event, final BoundingBox box, final Direction side, @Nullable final Integer porte,
      final IntBinaryOperator sol, final boolean pose)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Repere r = new Repere(box, side);
        final double a0 = porte == null ? (r.debut + r.fin + 1) / 2.0 : Mth.clamp(porte, r.debut, r.fin) + 0.5;
        final Vec3 camera = event.getCamera().getPosition();
        final double[] base = r.monde(0, a0);
        final double distance = camera.distanceTo(new Vec3(base[0], sol.applyAsInt((int) Math.floor(base[0]), (int) Math.floor(base[1])), base[1]));
        final float s = (float) Mth.clamp(distance / DISTANCE_UNITE, 1, ECHELLE_MAX);

        // Chevrons: tip at u, arms back to u − long at a0 ± large, thickness epais; three of them, one spacing apart, sliding out
        final float large = 1.1f * s;
        final float longueur = 1.0f * s;
        final float epais = 0.5f * s;
        final float pas = 1.4f * s;
        final float depart = BANDE + longueur + 0.2f;
        final float bout = depart + 3 * pas;
        // One flat plane over the highest ground under the chevrons: a slope does not bury them
        int haut = Integer.MIN_VALUE;
        for (float u = 0; u <= bout + 0.5f; u += 1)
        {
            for (double a = a0 - large; a <= a0 + large + 0.5; a += 1)
            {
                final double[] p = r.monde(u + 0.5, a);
                haut = Math.max(haut, sol.applyAsInt((int) Math.floor(p[0]), (int) Math.floor(p[1])));
            }
        }
        if (haut == Integer.MIN_VALUE)
        {
            return;
        }
        final float yChevrons = haut + 1.12f;
        final float phase = (Util.getMillis() % PERIODE_MS) / (float) PERIODE_MS;
        final float alpha = pose ? 0.95f : 0.8f;

        final PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = stack.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        for (final boolean travers : new boolean[] {true, false})
        {
            final RenderType type = travers ? Types.travers() : Types.normal();
            final VertexConsumer out = buffers.getBuffer(type);
            final float f = travers ? TRAVERS : 1f;
            // The band, column by column on the ground to be
            for (int a = r.debut; a <= r.fin; a++)
            {
                for (int k = 0; k < 2; k++)
                {
                    final double[] p = r.monde(k + 0.5, a + 0.5);
                    final float y = sol.applyAsInt((int) Math.floor(p[0]), (int) Math.floor(p[1])) + 1.06f;
                    final float u1 = Math.min(k + 1, BANDE);
                    plat(out, matrix, r, y, k, a, u1, a + 1, BLEU, 0.5f * alpha * f);
                }
            }
            for (int i = 0; i < 3; i++)
            {
                final float position = i + phase;
                final float fondu = Mth.clamp(Math.min(position / 0.6f, (3 - position) / 0.6f), 0, 1);
                final float tip = depart + position * pas;
                // The light blue border, a little larger, under the white
                chevron(out, matrix, r, yChevrons, tip + 0.25f * s, a0, longueur + 0.3f * s, large + 0.3f * s, epais + 0.4f * s, BLEU, alpha * fondu * f);
                chevron(out, matrix, r, yChevrons + 0.02f, tip, a0, longueur, large, epais, BLANC, alpha * fondu * f);
            }
            buffers.endBatch(type);
        }
        stack.popPose();
        final double[] p = r.monde(bout + 0.6 * s, a0);
        pointe = new Vec3(p[0], yChevrons, p[1]);
        pointeA = Util.getMillis();
    }

    /** One chevron pointing out: two arms meeting at the tip. */
    private static void chevron(final VertexConsumer out, final Matrix4f matrix, final Repere r, final float y, final float tip, final double a0,
      final float longueur, final float large, final float epais, final float[] rgb, final float alpha)
    {
        if (alpha <= 0.01f)
        {
            return;
        }
        for (final int cote : new int[] {-1, 1})
        {
            quad(out, matrix, r, y, rgb, alpha, tip - longueur, a0 + cote * large, tip - longueur + epais, a0 + cote * large, tip + epais, a0, tip, a0);
        }
    }

    /** A rectangle of the (u, a) frame, flat at this height. */
    private static void plat(final VertexConsumer out, final Matrix4f matrix, final Repere r, final float y, final double u0, final double a0,
      final double u1, final double a1, final float[] rgb, final float alpha)
    {
        quad(out, matrix, r, y, rgb, alpha, u0, a0, u1, a0, u1, a1, u0, a1);
    }

    /** Four (u, a) corners, both faces (the camera may be anywhere above). */
    private static void quad(final VertexConsumer out, final Matrix4f matrix, final Repere r, final float y, final float[] rgb, final float alpha,
      final double... ua)
    {
        final float[] xs = new float[4];
        final float[] zs = new float[4];
        for (int i = 0; i < 4; i++)
        {
            final double[] p = r.monde(ua[i * 2], ua[i * 2 + 1]);
            xs[i] = (float) p[0];
            zs[i] = (float) p[1];
        }
        for (int i = 0; i < 4; i++)
        {
            out.addVertex(matrix, xs[i], y, zs[i]).setColor(rgb[0], rgb[1], rgb[2], alpha);
        }
    }

    /**
     * The word « Entrée » on the screen where the chevrons point, while the front is drawn. One call from the build mode's
     * screen, after the world and under its cards.
     */
    static void puce(final GuiGraphics graphics, final Font font, final int width, final int height)
    {
        final Vec3 p = pointe;
        if (p == null || Util.getMillis() - pointeA > PUCE_MS || !BuildMode.active())
        {
            return;
        }
        final double[] f = AerialCamera.ecran(p);
        if (f == null)
        {
            return;
        }
        final String texte = "Entrée";
        final int w = font.width(texte) + 8;
        final int x = Mth.clamp((int) Math.round(f[0] * width) - w / 2, 2, width - w - 2);
        final int y = Mth.clamp((int) Math.round(f[1] * height) - 5, 2, height - 13);
        Ui.chip(graphics, font, x, y, texte, 0xFFFFFFFF, 0xFF1C6EA4, true, false);
    }

    static void vider()
    {
        pointe = null;
    }

    /**
     * The front's frame: {@code u} goes out of the footprint from its edge on that side, {@code a} runs along the side (X for
     * north and south, Z for east and west), {@code debut..fin} the footprint's columns along it.
     */
    private static final class Repere
    {
        final Direction side;
        final BoundingBox box;
        final int debut;
        final int fin;

        Repere(final BoundingBox box, final Direction side)
        {
            this.box = box;
            this.side = side;
            final boolean leLongDeX = side.getAxis() == Direction.Axis.Z;
            debut = leLongDeX ? box.minX() : box.minZ();
            fin = leLongDeX ? box.maxX() : box.maxZ();
        }

        /** World X and Z of the frame point (u, a). */
        double[] monde(final double u, final double a)
        {
            return switch (side)
            {
                case EAST -> new double[] {box.maxX() + 1 + u, a};
                case WEST -> new double[] {box.minX() - u, a};
                case SOUTH -> new double[] {a, box.maxZ() + 1 + u};
                default -> new double[] {a, box.minZ() - u};
            };
        }
    }

    /** Coloured quads seen from both sides, blended: hidden by the world as usual, or drawn through it. */
    private static final class Types extends RenderType
    {
        @Nullable
        private static RenderType normal;
        @Nullable
        private static RenderType travers;

        private Types()
        {
            super("", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 0, false,
              false, () -> {}, () -> {});
        }

        static RenderType normal()
        {
            if (normal == null)
            {
                normal = type("interregne_face_avant", LEQUAL_DEPTH_TEST);
            }
            return normal;
        }

        static RenderType travers()
        {
            if (travers == null)
            {
                travers = type("interregne_face_avant_travers", NO_DEPTH_TEST);
            }
            return travers;
        }

        private static RenderType type(final String nom, final DepthTestStateShard profondeur)
        {
            return create(nom, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
              1024, false, true, CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setDepthTestState(profondeur)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false));
        }
    }
}
