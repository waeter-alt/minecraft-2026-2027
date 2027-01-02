package fr.kodistan.interregne.client.arena.gimmick;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The look of Les Ténèbres, all from what the server sends (nothing to put back when the player leaves):
 * <ul>
 *   <li>a noise's wave: rings that spread from where the noise was made and fade, drawn without the depth test so that
 *   they show through the walls, and a spark on the listening point that heard it;</li>
 *   <li>the blackout's warning: the light flickers (a black veil under the HUD, on and off, faster and longer to the
 *   end), with the crackle of a dying torch;</li>
 *   <li>the blackout: nearly blind beyond 3 blocks, by our own pass over the finished frame ({@link TenebresDarkness},
 *   seen with and without a shader pack); near the Flame's carrier, or for one who took the Flame (its bonus line in the
 *   HUD), sight opens to 16 blocks and turns warm; the Flame shows in a bubble of light, carried or resting; the waves
 *   are drawn over the dark, and the carrier sheds flames.</li>
 * </ul>
 */
final class TenebresFx
{
    /** The veil of a flicker's « off ». */
    static final float VEIL_FLICKER = 0.82F;
    private static final int RING_SEGMENTS = 40;

    private record Wave(Vec3 at, @Nullable Vec3 heard, float red, float green, float blue, int ticks, float strength, long start)
    {
    }

    private static final List<Wave> WAVES = new ArrayList<>();
    private static boolean flickerOff;

    private TenebresFx()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What the server sends

    static void onFx(final ArenaFxPayload payload)
    {
        if (!TenebresGimmick.FX_WAVE.equals(payload.kind()) || payload.points().isEmpty())
        {
            return;
        }
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            return;
        }
        final int color = payload.color();
        synchronized (WAVES)
        {
            WAVES.add(new Wave(payload.points().get(0), payload.points().size() > 1 ? payload.points().get(1) : null, (color >> 16 & 0xFF) / 255F,
              (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F, Math.max(1, payload.ticks()), Math.max(0.5F, payload.strength()), level.getGameTime()));
            if (WAVES.size() > 64)
            {
                WAVES.remove(0);
            }
        }
    }

    /** The state of this arena, null out of Les Ténèbres. */
    @Nullable
    private static ArenaGimmickPayload state()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        return state != null && TenebresGimmick.FX_CHANNEL.equals(state.arena()) ? state : null;
    }

    private static boolean blackout(@Nullable final ArenaGimmickPayload state)
    {
        return state != null && TenebresGimmick.BLACKOUT.equals(state.event()) && state.phase() == ArenaGimmickPayload.ACTIVE;
    }

    private static boolean warning(@Nullable final ArenaGimmickPayload state)
    {
        return state != null && TenebresGimmick.BLACKOUT.equals(state.event()) && state.phase() == ArenaGimmickPayload.WARNING;
    }

    @Nullable
    private static Player carrier(@Nullable final ArenaGimmickPayload state)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (state == null || level == null || !state.extra().hasUUID(TenebresGimmick.EXTRA_CARRIER))
        {
            return null;
        }
        final UUID id = state.extra().getUUID(TenebresGimmick.EXTRA_CARRIER);
        return level.getPlayerByUUID(id);
    }

    /**
     * Whether the local player sees in the blackout now: in the Flame's light, or under the sight its capture gives
     * (the server's Night Vision alone would be drowned by this black fog).
     */
    private static boolean lit(@Nullable final ArenaGimmickPayload state)
    {
        if (flameSight())
        {
            return true;
        }
        final Player carrier = carrier(state);
        final Player self = Minecraft.getInstance().player;
        return carrier != null && self != null
          && carrier.position().distanceToSqr(self.position()) <= TenebresGimmick.FLAME_RADIUS * TenebresGimmick.FLAME_RADIUS;
    }

    /** The Flame's bonus line in the local player's HUD, still running. */
    private static boolean flameSight()
    {
        final ArenaStatePayload arena = ClientArena.inArena() ? ClientArena.state() : null;
        if (arena == null)
        {
            return false;
        }
        for (final ArenaStatePayload.Bonus bonus : arena.bonuses())
        {
            if (ArenaZoneBonuses.FLAME.equals(bonus.type()) && ClientArena.ticksLeft(bonus.ticks()) > 0)
            {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick: waves out of date, the flicker, the Flame's flames

    static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        final ArenaGimmickPayload state = level == null ? null : state();
        TenebresDarkness.tick(blackout(state), blackout(state) && lit(state));
        if (state == null)
        {
            synchronized (WAVES)
            {
                WAVES.clear();
            }
            flickerOff = false;
            return;
        }
        final long now = level.getGameTime();
        synchronized (WAVES)
        {
            WAVES.removeIf(wave -> now - wave.start() > wave.ticks());
        }
        final boolean wasOff = flickerOff;
        flickerOff = warning(state) && flickerOff(state, now);
        if (flickerOff && !wasOff && mc.player != null)
        {
            mc.player.level().playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), ArenaSounds.BLACKOUT_FLICKER,
              SoundSource.AMBIENT, 0.35F, 0.7F + mc.player.level().random.nextFloat() * 0.5F, false);
        }
        final Player carrier = carrier(state);
        if (carrier != null && now % 2 == 0)
        {
            final Vec3 at = carrier.position().add(0, carrier.getBbHeight() + 0.35, 0);
            level.addParticle(blackout(state) ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME, at.x + (level.random.nextDouble() - 0.5) * 0.4,
              at.y, at.z + (level.random.nextDouble() - 0.5) * 0.4, 0, 0.03, 0);
        }
    }

    private static final int FLICKER_TICKS = 60;

    /**
     * The flicker of the warning, over its last {@value #FLICKER_TICKS} ticks only (it lasts 10 s): dark more and more often as the blackout comes (a quarter of the time at first, all
     * of the last half-second), in bursts of 2 ticks so that it reads as a failing light, not a strobe.
     */
    static boolean flickerOff(final ArenaGimmickPayload state, final long now)
    {
        final int left = GimmickHudLayer.ticksLeft(state.ticksLeft());
        if (left > FLICKER_TICKS)
        {
            return false;
        }
        if (left <= 10)
        {
            return true;
        }
        final float progress = 1F - (float) left / FLICKER_TICKS;
        final long burst = now / 2;
        final float roll = (float) ((burst * 2654435761L >>> 8) & 0xFFFF) / 0xFFFF;
        return roll < 0.25F + 0.5F * progress;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The flicker's veil, under the HUD

    static void renderVeil(final GuiGraphics graphics, final DeltaTracker delta)
    {
        if (flickerOff && state() != null)
        {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (int) (VEIL_FLICKER * 255) << 24);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The dark over the world, then the waves, through the walls (and, in the dark, over it)

    /** Where the Flame burns: above its carrier, or where it rests; null when it is nowhere. */
    @Nullable
    private static Vec3 flame(@Nullable final ArenaGimmickPayload state, final float partial)
    {
        final Player carrier = carrier(state);
        if (carrier != null)
        {
            return carrier.getPosition(partial).add(0, carrier.getBbHeight() / 2, 0);
        }
        if (state != null)
        {
            for (final ArenaGimmickPayload.Objective objective : state.objectives())
            {
                if (ArenaObjectives.CARRIER.equals(objective.type()) && TenebresGimmick.FLAME.equals(objective.id())
                      && objective.holderName().isEmpty())
                {
                    return objective.pos();
                }
            }
        }
        return null;
    }

    static void onRender(final RenderLevelStageEvent event)
    {
        final RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES && stage != RenderLevelStageEvent.Stage.AFTER_LEVEL)
        {
            return;
        }
        final ArenaGimmickPayload state = state();
        final boolean dark = blackout(state);
        final boolean afterLevel = stage == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        // The dark closes around the player's eyes: a film seen from afar would be all black
        if (dark && afterLevel && !CameraArene.active())
        {
            TenebresDarkness.render(event, flame(state, event.getPartialTick().getGameTimeDeltaPartialTick(false)));
        }
        // In the dark the waves wait for it to be drawn, or it would swallow them
        if (dark != afterLevel)
        {
            return;
        }
        final List<Wave> waves;
        synchronized (WAVES)
        {
            if (WAVES.isEmpty())
            {
                return;
            }
            waves = new ArrayList<>(WAVES);
        }
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            return;
        }
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final double now = level.getGameTime() + partial;
        final Vec3 cam = event.getCamera().getPosition();
        final Matrix4f m = event.getPoseStack().last().pose();

        // After the level its matrices are gone: put back for the waves
        final Matrix4fStack view = RenderSystem.getModelViewStack();
        if (afterLevel)
        {
            view.pushMatrix();
            view.identity().mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        final BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (final Iterator<Wave> it = waves.iterator(); it.hasNext(); )
        {
            final Wave wave = it.next();
            final float t = (float) Mth.clamp((now - wave.start()) / wave.ticks(), 0, 1);
            final float fade = (1 - t) * (1 - t);
            final float x = (float) (wave.at().x - cam.x);
            final float y = (float) (wave.at().y - cam.y);
            final float z = (float) (wave.at().z - cam.z);
            final float reach = 3F * wave.strength();
            // Two rings that spread, one at the feet and one at the chest, the second a little behind
            ring(out, m, x, y + 0.1F, z, 0.4F + reach * t, 0.22F * wave.strength(), wave, 0.9F * fade);
            final float late = Math.max(0, t - 0.15F) / 0.85F;
            ring(out, m, x, y + 1.1F, z, 0.3F + reach * 0.8F * late, 0.16F * wave.strength(), wave, 0.7F * fade);
            // A short column on the spot for the first third: it reads from afar
            if (t < 0.35F)
            {
                column(out, m, x, y, z, 0.18F * wave.strength(), 2.4F * wave.strength(), wave, 0.8F * (1 - t / 0.35F));
            }
            if (wave.heard() != null)
            {
                final float hx = (float) (wave.heard().x - cam.x);
                final float hy = (float) (wave.heard().y - cam.y);
                final float hz = (float) (wave.heard().z - cam.z);
                ring(out, m, hx, hy, hz, 0.3F + 0.5F * t, 0.12F, wave, 0.8F * fade);
            }
        }
        final MeshData mesh = out.build();
        if (mesh != null)
        {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        if (afterLevel)
        {
            RenderSystem.restoreProjectionMatrix();
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** A flat ring of {@code width} at {@code radius} around (x, y, z), camera-relative. */
    private static void ring(final BufferBuilder out, final Matrix4f m, final float x, final float y, final float z, final float radius,
      final float width, final Wave wave, final float alpha)
    {
        if (alpha <= 0.01F)
        {
            return;
        }
        final float inner = Math.max(0, radius - width / 2);
        final float outer = radius + width / 2;
        for (int i = 0; i < RING_SEGMENTS; i++)
        {
            final float a0 = Mth.TWO_PI * i / RING_SEGMENTS;
            final float a1 = Mth.TWO_PI * (i + 1) / RING_SEGMENTS;
            final float c0 = Mth.cos(a0);
            final float s0 = Mth.sin(a0);
            final float c1 = Mth.cos(a1);
            final float s1 = Mth.sin(a1);
            out.addVertex(m, x + c0 * inner, y, z + s0 * inner).setColor(wave.red(), wave.green(), wave.blue(), alpha * 0.4F);
            out.addVertex(m, x + c0 * outer, y, z + s0 * outer).setColor(wave.red(), wave.green(), wave.blue(), alpha);
            out.addVertex(m, x + c1 * outer, y, z + s1 * outer).setColor(wave.red(), wave.green(), wave.blue(), alpha);
            out.addVertex(m, x + c1 * inner, y, z + s1 * inner).setColor(wave.red(), wave.green(), wave.blue(), alpha * 0.4F);
        }
    }

    private static void column(final BufferBuilder out, final Matrix4f m, final float x, final float y, final float z, final float half,
      final float height, final Wave wave, final float alpha)
    {
        for (int side = 0; side < 4; side++)
        {
            final float a0 = side * Mth.HALF_PI + Mth.PI / 4;
            final float a1 = a0 + Mth.HALF_PI;
            final float x0 = x + Mth.cos(a0) * half;
            final float z0 = z + Mth.sin(a0) * half;
            final float x1 = x + Mth.cos(a1) * half;
            final float z1 = z + Mth.sin(a1) * half;
            out.addVertex(m, x0, y, z0).setColor(wave.red(), wave.green(), wave.blue(), alpha);
            out.addVertex(m, x1, y, z1).setColor(wave.red(), wave.green(), wave.blue(), alpha);
            out.addVertex(m, x1, y + height, z1).setColor(wave.red(), wave.green(), wave.blue(), 0);
            out.addVertex(m, x0, y + height, z0).setColor(wave.red(), wave.green(), wave.blue(), 0);
        }
    }
}
