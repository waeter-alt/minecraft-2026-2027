package fr.kodistan.interregne.client.warehouse;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.warehouse.MagicCircles.Circle;
import fr.kodistan.interregne.client.warehouse.MagicCircles.Detail;
import fr.kodistan.interregne.client.warehouse.MagicCircles.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30C;

import java.io.IOException;
import java.util.List;

/**
 * Draws the magic circles: all of them in one batch of textured quads from a single picture
 * ({@code textures/misc/cercle_magique.png}, made by tools/gen_cercle_magique.py), no particle. The quads go through the
 * game's beacon beam shader, so they shine by night, fade in the fog and are known to shaderpacks; the goods are drawn
 * as items are, from the models kept with their transfer.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class MagicCircleRenderer
{
    static final int RIPPLE_TICKS = 16;
    /** Items drawn in one frame, all circles together, the nearest first. */
    private static final int MAX_ITEMS = 72;
    /** Within this distance an item is drawn as the game does it; beyond, by its {@link Stream#faces} alone, all in one batch. */
    private static final double EDGES = 20;
    private static final int SKIRT_SIDES = 20;
    private static final int SPARKS = 12;

    // Places in the picture (1024 x 1024), in pixels
    private static final float[] OUTER = {0, 0, 512, 512};
    private static final float[] INNER = {512, 0, 1024, 512};
    private static final float[] BOLD = {0, 512, 256, 768};
    private static final float[] GLOW = {256, 512, 512, 768};
    private static final float[] RING = {512, 512, 768, 768};
    private static final float[] SPARK = {768, 512, 896, 640};
    private static final float[] SKIRT = {16, 784, 112, 1008};
    private static final float[] COLUMN = {128, 768, 256, 1024};
    private static final float[] SHADE = {260, 772, 508, 1020};

    /** Under the strokes by day, when the sky is too bright for light alone to show. */
    private static final int SHADE_TINT = 0x3A0C8C;
    private static final int WHITE = 0xFFFFFF;

    private static Matrix4f matrix;
    private static VertexConsumer out;
    private static int color;
    /** 0 by night, 1 in full daylight. */
    private static float day;

    private MagicCircleRenderer()
    {
    }

    static float columnHeight(final boolean heart)
    {
        return heart ? 34 : 16;
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        // The goods with the other solid things. The light only after the translucent world: before it, a shaderpack
        // (Solas) paints its sky and its fog over whatever left no depth, and the circles vanished
        final boolean goods = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (!goods && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || MagicCircles.circles().isEmpty())
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.level != MagicCircles.level())
        {
            return;
        }
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final Vec3 eye = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final List<Circle> circles = MagicCircles.circles();

        if (goods)
        {
            goods(minecraft, event, partial, eye, pose, buffers, circles);
            return;
        }

        out = null;
        matrix = pose.last().pose();
        day = CircleMotion.smooth((minecraft.level.getSkyDarken(partial) - 0.3f) / 0.5f);
        final ParticleStatus particles = minecraft.options.particles().get();
        final int sparks = particles == ParticleStatus.ALL ? SPARKS : particles == ParticleStatus.DECREASED ? SPARKS / 3 : 0;
        // Farthest first: a near circle goes over those behind it
        for (int i = circles.size() - 1; i >= 0; i--)
        {
            final Circle circle = circles.get(i);
            if ((circle.open > 0 || circle.openBefore > 0) && event.getFrustum().isVisible(circle.box))
            {
                if (out == null)
                {
                    out = buffers.getBuffer(Type.get(minecraft));
                }
                circle(circle, partial, eye, sparks);
            }
        }
        if (out != null)
        {
            // The fog would paint the far ones the color of the sky: they show through it, up to twice as far as the ground
            final float fogStart = RenderSystem.getShaderFogStart();
            final float fogEnd = RenderSystem.getShaderFogEnd();
            RenderSystem.setShaderFogStart(fogEnd * 1.2f);
            RenderSystem.setShaderFogEnd(fogEnd * 2.2f);
            buffers.endBatch(Type.get(minecraft));
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            out = null;
        }
    }

    private static void goods(final Minecraft minecraft, final RenderLevelStageEvent event, final float partial, final Vec3 eye, final PoseStack pose,
      final MultiBufferSource.BufferSource buffers, final List<Circle> circles)
    {
        int items = 0;
        for (int i = 0; i < circles.size() && items < MAX_ITEMS; i++)
        {
            final Circle circle = circles.get(i);
            if (circle.detail != Detail.FAR && circle.open > 0 && event.getFrustum().isVisible(circle.box))
            {
                items += items(minecraft, circle, partial, eye, pose, buffers, MAX_ITEMS - items);
            }
        }
        if (items > 0)
        {
            buffers.endBatch();
        }
    }

    private static int items(final Minecraft minecraft, final Circle circle, final float partial, final Vec3 eye, final PoseStack pose,
      final MultiBufferSource buffers, final int budget)
    {
        int drawn = 0;
        final float fine = Mth.lerp(partial, circle.fineBefore, circle.fine);
        for (int s = 0; s < circle.streams.size(); s++)
        {
            final Stream stream = circle.streams.get(s);
            for (int i = 0; i < stream.items.length; i++)
            {
                final float t = (MagicCircles.now() - stream.start - i * CircleMotion.GAP_TICKS + partial) / stream.itemTicks();
                // Away from the player, two items say it all
                final float size = CircleMotion.scale(t, stream.up) * (i < 2 ? 1 : fine);
                if (t <= 0 || t >= 1 || size <= 0.01f)
                {
                    continue;
                }
                if (drawn >= budget)
                {
                    return drawn;
                }
                final double angle = Math.PI * 2 * (stream.phase + i * 0.381966 + CircleMotion.turns(t, stream.up));
                final double spread = CircleMotion.spread(t, stream.up) * circle.radius * 0.4;
                final boolean solid = stream.models[i].isGui3d();
                final float scale = size * (solid ? 1.5f : 0.95f) * (circle.heart ? 1.35f : 1);
                pose.pushPose();
                pose.translate(circle.x + Math.cos(angle) * spread - eye.x, circle.y - circle.drop * (1 - CircleMotion.height(t, stream.up)) - eye.y,
                  circle.z + Math.sin(angle) * spread - eye.z);
                pose.mulPose(Axis.YP.rotation((float) (-angle * 1.6)));
                pose.scale(scale, scale, scale);
                if (stream.faces[i] != null && circle.distance2 > EDGES * EDGES)
                {
                    stream.models[i].applyTransform(ItemDisplayContext.FIXED, pose, false);
                    pose.translate(-0.5f, -0.5f, -0.5f);
                    minecraft.getItemRenderer().renderQuadList(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), stream.faces[i], stream.items[i],
                      LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
                else
                {
                    minecraft.getItemRenderer().render(stream.items[i], ItemDisplayContext.FIXED, false, pose, buffers, LightTexture.FULL_BRIGHT,
                      OverlayTexture.NO_OVERLAY, stream.models[i]);
                }
                pose.popPose();
                drawn++;
            }
        }
        return drawn;
    }

    private static void circle(final Circle circle, final float partial, final Vec3 eye, final int sparks)
    {
        final float open = Mth.lerp(partial, circle.openBefore, circle.open);
        final float alpha = CircleMotion.smooth(open * 1.4f);
        if (alpha <= 0.004f)
        {
            return;
        }
        final float x = (float) (circle.x - eye.x);
        final float y = (float) (circle.y - eye.y);
        final float z = (float) (circle.z - eye.z);
        final float flat = Math.max(0.01f, Mth.sqrt(x * x + z * z));
        final float distance = Mth.sqrt(flat * flat + y * y);
        final float far = CircleMotion.smooth((distance - 50) / 90);
        final float glow = Mth.lerp(partial, circle.glowBefore, circle.glow);
        final float spin = Mth.lerp(partial, circle.spinBefore, circle.spin);
        final float time = MagicCircles.now() + partial;
        // Far away a circle is drawn larger, and stands up toward the eye: flat, it would be a mere line above the roofs
        final float radius = circle.radius * CircleMotion.size(open) * (1 + (circle.heart ? 0.8f : 1.5f) * far + 0.04f * glow);
        final float seen = (float) Math.asin(Math.min(1, Math.abs(y) / distance));
        // From below it shows its underside, from above its top
        final float lean = far * Mth.clamp(1.3f - seen, 0, 0.95f) * Mth.clamp(1 + 50 * y / distance, -1, 1);
        // Toward the eye on the ground, and across
        final float cx = -x / flat;
        final float cz = -z / flat;
        final float cos = Mth.cos(lean);
        final float sin = Mth.sin(lean);

        if (day > 0)
        {
            color(alpha * day * (0.62f + 0.16f * far), SHADE_TINT);
            disc(SHADE, x, y - 0.08f, z, radius * 1.04f, 0, cx, cz, cos, sin);
        }
        color(alpha * (0.55f + 0.35f * glow) * (1 - 0.4f * far));
        disc(GLOW, x, y - 0.06f, z, radius * 1.5f, 0, cx, cz, cos, sin);
        if (far < 1)
        {
            color(alpha * (1 - far));
            disc(OUTER, x, y, z, radius, spin, cx, cz, cos, sin);
            disc(INNER, x, y + 0.05f, z, radius * (0.74f - 0.05f * glow), -spin * 1.7f, cx, cz, cos, sin);
            skirt(circle, x, y, z, radius * 0.965f, alpha * (1 - far) * Math.min(1, 0.6f + 0.4f * glow + 0.3f * day), open);
        }
        if (far > 0)
        {
            // The fine strokes would melt away: a bolder drawing of the same circle takes over
            color(alpha * far);
            disc(BOLD, x, y, z, radius, spin, cx, cz, cos, sin);
            column(circle, x, y, z, radius, alpha * far * Math.min(1, 0.56f + 0.19f * glow + 0.44f * day), open);
        }
        final float ripple = (time - circle.rippleAt) / RIPPLE_TICKS;
        if (ripple > 0 && ripple < 1)
        {
            color(alpha * (1 - ripple) * (1 - ripple) * 0.8f);
            disc(RING, x, y + 0.02f, z, radius * (0.25f + 1.05f * (1 - (1 - ripple) * (1 - ripple))), 0, cx, cz, cos, sin);
        }
        final float fine = Mth.lerp(partial, circle.fineBefore, circle.fine);
        if (fine > 0 && sparks > 0)
        {
            sparks(circle, x, y, z, time, alpha * fine, circle.heart ? sparks * 2 : sparks);
        }
    }

    private static void color(final float alpha)
    {
        color(alpha, WHITE);
    }

    private static void color(final float alpha, final int tint)
    {
        color = Mth.clamp((int) (alpha * 255), 0, 255) << 24 | tint;
    }

    /** White by night, a deeper violet by day: the pale heart of the light would melt into the sky. */
    private static int deep()
    {
        return Mth.lerpInt(day, 255, 190) << 16 | Mth.lerpInt(day, 255, 110) << 8 | 255;
    }

    private static void vertex(final float x, final float y, final float z, final float u, final float v)
    {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(u / 1024, v / 1024).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    /** A square of the picture laid flat, turned by {@code angle}, leaning toward the eye. */
    private static void disc(final float[] part, final float x, final float y, final float z, final float radius, final float angle,
      final float cx, final float cz, final float cos, final float sin)
    {
        // The corners are at 45 degrees from the sides: sqrt(2) times as far
        final float a = Mth.cos(angle) * radius;
        final float b = Mth.sin(angle) * radius;
        corner(x, y, z, a - b, b + a, cx, cz, cos, sin, part[2], part[3]);
        corner(x, y, z, -a - b, -b + a, cx, cz, cos, sin, part[0], part[3]);
        corner(x, y, z, -a + b, -b - a, cx, cz, cos, sin, part[0], part[1]);
        corner(x, y, z, a + b, b - a, cx, cz, cos, sin, part[2], part[1]);
    }

    private static void corner(final float x, final float y, final float z, final float across, final float toward, final float cx, final float cz,
      final float cos, final float sin, final float u, final float v)
    {
        vertex(x - cz * across + cx * cos * toward, y + sin * toward, z + cx * across + cz * cos * toward, u, v);
    }

    /** A low veil of light standing on the rim: seen from the ground, side on, it gives the circle its body. */
    private static void skirt(final Circle circle, final float x, final float y, final float z, final float radius, final float alpha, final float open)
    {
        color(alpha, deep());
        final float height = (circle.heart ? 1.9f : 0.95f) * CircleMotion.smooth(open * 1.6f - 0.6f);
        if (height <= 0.01f)
        {
            return;
        }
        float px = x + radius;
        float pz = z;
        for (int i = 1; i <= SKIRT_SIDES; i++)
        {
            final float angle = Mth.TWO_PI * i / SKIRT_SIDES;
            final float nx = x + Mth.cos(angle) * radius;
            final float nz = z + Mth.sin(angle) * radius;
            vertex(px, y, pz, SKIRT[0], SKIRT[3]);
            vertex(nx, y, nz, SKIRT[2], SKIRT[3]);
            vertex(nx, y + height, nz, SKIRT[2], SKIRT[1]);
            vertex(px, y + height, pz, SKIRT[0], SKIRT[1]);
            px = nx;
            pz = nz;
        }
    }

    /** A soft column of light from the roof up through the circle, always facing the eye. */
    private static void column(final Circle circle, final float x, final float y, final float z, final float radius, final float alpha, final float open)
    {
        color(alpha, deep());
        final float flat = Math.max(0.01f, Mth.sqrt(x * x + z * z));
        final float rx = -z / flat * radius * 0.5f;
        final float rz = x / flat * radius * 0.5f;
        final float bottom = y - circle.drop;
        final float top = bottom + (columnHeight(circle.heart) + circle.drop) * CircleMotion.smooth(open);
        vertex(x - rx, bottom, z - rz, COLUMN[0], COLUMN[3]);
        vertex(x + rx, bottom, z + rz, COLUMN[2], COLUMN[3]);
        vertex(x + rx, top, z + rz, COLUMN[2], COLUMN[1]);
        vertex(x - rx, top, z - rz, COLUMN[0], COLUMN[1]);
    }

    /** A few sparks drawn along with the goods; where each one is only depends on the time, so nothing is kept for them. */
    private static void sparks(final Circle circle, final float x, final float y, final float z, final float time, final float alpha, final int count)
    {
        for (int k = 0; k < count; k++)
        {
            final float h1 = Mth.frac(k * 0.618034f + 0.13f);
            final float h2 = Mth.frac(k * 0.754878f + 0.57f);
            final float t = Mth.frac(time / (44 + 30 * h2) + h1);
            final boolean up = circle.heart ? (k & 1) == 0 : circle.up;
            final float angle = Mth.TWO_PI * (h2 + (up ? 0.5f : 0.3f) * t);
            final float spread = circle.radius * (0.3f + 0.6f * h1) * (up ? 1 - 0.55f * t * t : 0.45f + 0.55f * t);
            final float sy = y - circle.drop * 0.85f * (up ? 1 - t : t);
            final float sx = x + Mth.cos(angle) * spread;
            final float sz = z + Mth.sin(angle) * spread;
            final float size = (0.09f + 0.07f * h2) * (circle.heart ? 1.4f : 1);
            color(alpha * Mth.sin(Mth.PI * t));
            // Facing the eye: across is level, up is square to the line of sight
            final float flat = Math.max(0.01f, Mth.sqrt(sx * sx + sz * sz));
            final float length = Mth.sqrt(flat * flat + sy * sy);
            final float ax = -sz / flat * size;
            final float az = sx / flat * size;
            final float ux = -sx / flat * sy / length * size;
            final float uy = flat / length * size;
            final float uz = -sz / flat * sy / length * size;
            vertex(sx - ax - ux, sy - uy, sz - az - uz, SPARK[0], SPARK[3]);
            vertex(sx + ax - ux, sy - uy, sz + az - uz, SPARK[2], SPARK[3]);
            vertex(sx + ax + ux, sy + uy, sz + az + uz, SPARK[2], SPARK[1]);
            vertex(sx - ax + ux, sy + uy, sz - az + uz, SPARK[0], SPARK[1]);
        }
    }

    /** The beacon beam's own settings with our picture, seen from both sides. */
    private static final class Type extends RenderType
    {
        private static final ResourceLocation PICTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/misc/cercle_magique.png");
        private static RenderType type;

        private Type()
        {
            super("", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType get(final Minecraft minecraft)
        {
            if (type == null)
            {
                minecraft.getTextureManager().register(PICTURE, new Picture());
                type = create("interregne_cercles_magiques", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 32768, false, false,
                  CompositeState.builder()
                    .setShaderState(RENDERTYPE_BEACON_BEAM_SHADER)
                    .setTextureState(new TextureStateShard(PICTURE, true, true))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
            }
            return type;
        }
    }

    /** The picture with its smaller copies (mipmaps), which the game only makes for blocks: without them a far circle sparkles. */
    private static final class Picture extends AbstractTexture
    {
        private static final int LEVELS = 4;

        @Override
        public void load(final ResourceManager manager) throws IOException
        {
            final NativeImage image;
            try (var in = manager.open(Type.PICTURE))
            {
                image = NativeImage.read(in);
            }
            TextureUtil.prepareImage(getId(), LEVELS, image.getWidth(), image.getHeight());
            image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, true, true);
            GL30C.glGenerateMipmap(GL30C.GL_TEXTURE_2D);
        }
    }
}
