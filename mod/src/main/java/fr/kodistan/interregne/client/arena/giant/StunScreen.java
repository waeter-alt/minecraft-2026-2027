package fr.kodistan.interregne.client.arena.giant;

import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * What a stunned victim sees (docs/oneshot/arenes-geant-conception.md 4.6): dull colours, a black halo closing in and
 * a blur, fading in over 3 ticks and out over the stun's last 10.
 * <p>
 * It is a GUI layer below all the others, so the post chain runs on the finished frame, after Iris and its shader pack
 * wrote their last pass into the main target, at the same moment as the menus' blur: the shader pipeline is never
 * touched and the HUD drawn next stays sharp.
 */
public final class StunScreen
{
    private static final ResourceLocation CHAIN = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "shaders/post/etourdi.json");
    private static final int RISE_TICKS = 3;
    private static final int FADE_TICKS = 10;
    /** Blur radius at full intensity, in pixels of a 1080-pixel-high frame. */
    private static final float BLUR_RADIUS_1080 = 6F;

    @Nullable
    private static PostChain chain;
    /** A load failed: not retried before the next resource reload, rather than every frame. */
    private static boolean broken;
    private static int width = -1;
    private static int height = -1;
    /** Forced intensity for the UiShot captures, negative when off. */
    private static float demo = -1;

    private StunScreen()
    {
    }

    /** From {@link StunClient#register}. */
    static void register(final IEventBus modBus)
    {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerBelowAll(
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_stun_screen"), StunScreen::render));
        modBus.addListener(RegisterClientReloadListenersEvent.class,
          event -> event.registerReloadListener((ResourceManagerReloadListener) manager -> close()));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event ->
        {
            demo = -1;
            close();
        });
    }

    /** UiShot: shows the effect at this intensity (0 to 1) without a stun, or stops when negative. */
    public static void demo(final float intensity)
    {
        demo = intensity;
    }

    /** The effect's strength for the local player now, 0 when not stunned. */
    public static float intensity(final float partialTick)
    {
        if (demo >= 0)
        {
            return Math.min(1F, demo);
        }
        final StunClient.Stun stun = StunClient.local();
        final Minecraft mc = Minecraft.getInstance();
        if (stun == null || mc.player == null)
        {
            return 0F;
        }
        final float left = Math.max(0F, StunClient.ticksLeft(mc.player.getId()) - partialTick);
        final float elapsed = stun.total() - left;
        return Mth.clamp(elapsed / RISE_TICKS, 0F, 1F) * Mth.clamp(left / FADE_TICKS, 0F, 1F);
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
        {
            return;
        }
        final float intensity = intensity(delta.getGameTimeDeltaPartialTick(false));
        if (intensity <= 0F)
        {
            return;
        }
        final PostChain effect = chain();
        if (effect == null)
        {
            return;
        }
        final RenderTarget main = mc.getMainRenderTarget();
        if (main.width != width || main.height != height)
        {
            width = main.width;
            height = main.height;
            effect.resize(width, height);
        }
        graphics.flush();
        effect.setUniform("Intensity", intensity);
        effect.setUniform("Radius", intensity * BLUR_RADIUS_1080 * height / 1080F);
        // As Screen.renderBlurredBackground: the passes' quads must not write depth, or the HUD would end up behind them.
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        effect.process(delta.getGameTimeDeltaTicks());
        main.bindWrite(false);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    @Nullable
    private static PostChain chain()
    {
        if (chain != null || broken)
        {
            return chain;
        }
        final Minecraft mc = Minecraft.getInstance();
        try
        {
            chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), CHAIN);
            width = mc.getMainRenderTarget().width;
            height = mc.getMainRenderTarget().height;
            chain.resize(width, height);
        }
        catch (final IOException | JsonSyntaxException e)
        {
            InterregneMod.LOGGER.warn("Écran d'étourdissement : effet {} impossible à charger", CHAIN, e);
            broken = true;
            chain = null;
        }
        return chain;
    }

    /** Resources reloaded or world left: the chain is dropped, made again when next needed. */
    private static void close()
    {
        if (!RenderSystem.isOnRenderThread())
        {
            RenderSystem.recordRenderCall(StunScreen::close);
            return;
        }
        if (chain != null)
        {
            chain.close();
            chain = null;
        }
        broken = false;
        width = -1;
        height = -1;
    }
}
