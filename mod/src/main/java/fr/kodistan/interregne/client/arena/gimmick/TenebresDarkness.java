package fr.kodistan.interregne.client.arena.gimmick;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The dark of the Blackout, as a pass of our own over the finished world: shader packs (Solas) ignore both the Darkness
 * effect and the vanilla fog. It copies the depth of the main target, finds back how far each pixel is from the eyes and
 * blackens what is beyond {@link #FAR} blocks. It runs after the level (and after the shader pack's last pass), so the
 * pack is never touched and the HUD drawn next stays readable.
 */
final class TenebresDarkness
{
    /** Seen up to here, black from {@link #FAR} on, in blocks from the eyes. */
    static final float NEAR = 2F;
    static final float FAR = 3.5F;
    /** The same for one who is in the Flame's light or has its sight. */
    static final float LIT_NEAR = 11F;
    static final float LIT_FAR = 16F;
    static final float STRENGTH = 0.97F;
    /** What is seen around the Flame itself, from any distance. */
    static final float FLAME_BUBBLE = 4F;
    /** The light opens and closes in 10 ticks: stepping in and out of the Flame's reach does not snap. */
    private static final float EASE = 0.1F;

    @Nullable
    private static ShaderInstance shader;
    /** The depth is read from a copy: the pass writes into the target that owns the original. */
    @Nullable
    private static RenderTarget depth;
    private static float light;
    private static float lightBefore;

    private TenebresDarkness()
    {
    }

    static void registerShaders(final RegisterShadersEvent event)
    {
        try
        {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
              ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_darkness"), DefaultVertexFormat.POSITION_TEX),
              loaded -> shader = loaded);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    static void tick(final boolean dark, final boolean lit)
    {
        lightBefore = dark ? light : 0;
        light = dark ? Mth.clamp(light + (lit ? EASE : -EASE), 0, 1) : 0;
    }

    /**
     * @param flame where the Flame burns (carried or resting), null when it is nowhere
     */
    static void render(final RenderLevelStageEvent event, @Nullable final Vec3 flame)
    {
        if (shader == null)
        {
            return;
        }
        final RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        final RenderTarget copy = depthCopy(main);
        copy.copyDepthFrom(main);
        main.bindWrite(true);

        final Vec3 camera = event.getCamera().getPosition();
        final Matrix4f inverse = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).invert();
        final float open = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), lightBefore, light);
        shader.setSampler("DepthSampler", copy.getDepthTextureId());
        shader.safeGetUniform("InvViewProj").set(inverse);
        shader.safeGetUniform("Reach").set(Mth.lerp(open, NEAR, LIT_NEAR), Mth.lerp(open, FAR, LIT_FAR));
        shader.safeGetUniform("Strength").set(STRENGTH);
        shader.safeGetUniform("Glow").set(open);
        if (flame == null)
        {
            shader.safeGetUniform("Flame").set(0F, 0F, 0F, 0F);
        }
        else
        {
            shader.safeGetUniform("Flame").set((float) (flame.x - camera.x), (float) (flame.y - camera.y), (float) (flame.z - camera.z), FLAME_BUBBLE);
        }

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        final ShaderInstance darkness = shader;
        RenderSystem.setShader(() -> darkness);
        final BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        out.addVertex(-1, -1, 0).setUv(0, 0);
        out.addVertex(1, -1, 0).setUv(1, 0);
        out.addVertex(1, 1, 0).setUv(1, 1);
        out.addVertex(-1, 1, 0).setUv(0, 1);
        BufferUploader.drawWithShader(out.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static RenderTarget depthCopy(final RenderTarget main)
    {
        if (depth == null)
        {
            depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        }
        else if (depth.width != main.width || depth.height != main.height)
        {
            depth.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        // A depth blit needs the same format on both sides
        if (main.isStencilEnabled() && !depth.isStencilEnabled())
        {
            depth.enableStencil();
        }
        return depth;
    }
}
