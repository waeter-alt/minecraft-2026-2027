package fr.kodistan.interregne.client.arena.giant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The hammer's block wave on the client (docs/oneshot/arenes-geant-conception.md, 4.5): on a SLAM, the ground blocks of
 * the cone are drawn again lifted and tilted, column after column ({@link GiantWave}), each with a spray of its own
 * block's particles, and a burst of dust where the fists hit. Visual only: the world is never changed, and the copies are gone when the wave is over. If a shader pack
 * draws these copies badly, the particles alone still show the wave.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GiantWaveFx
{
    /** Slightly smaller than a block, so the lifted copy never flickers against the real block under it. */
    private static final float SHRINK = 0.98F;
    private static final int PARTICLES_PER_COLUMN = 8;
    /** At its top a column leans this much (degrees, red; less for a lighter hammer), one way or the other: a slab torn up, not a lift. */
    private static final float TILT_RED_DEG = 22F;

    /** A ground block of the wave, and when (ticks after the slam) it starts to rise. */
    private record Lifted(BlockPos pos, BlockState state, double delay)
    {
    }

    private record Wave(ClientLevel level, long start, GiantNumbers.Tier tier, float yaw, List<Lifted> blocks, double duration)
    {
    }

    private static final List<Wave> WAVES = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private GiantWaveFx()
    {
    }

    /** Hooks the wave to the giant's payloads; harmless to call twice. Done on login when nothing called it before. */
    public static synchronized void register()
    {
        if (!listening)
        {
            listening = true;
            GiantClientParts.addListener(GiantWaveFx::onGiant);
        }
    }

    @SubscribeEvent
    public static void onLoggingIn(final ClientPlayerNetworkEvent.LoggingIn event)
    {
        register();
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        WAVES.clear();
    }

    private static void onGiant(final ArenaGiantPayload payload)
    {
        if (payload.kind() != ArenaGiantPayload.SLAM)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return;
        }
        final GiantNumbers.Tier[] tiers = GiantNumbers.Tier.values();
        final GiantNumbers.Tier tier = tiers[Math.max(0, Math.min(tiers.length - 1, payload.tier()))];
        final int feet = (int) Math.floor(payload.y() + 1.0e-3);
        final List<Lifted> blocks = new ArrayList<>();
        for (final GiantWave.Column column : GiantWave.columns(payload.x(), payload.z(), payload.yaw()))
        {
            final BlockPos ground = ground(level, column.x(), column.z(), feet);
            if (ground != null)
            {
                blocks.add(new Lifted(ground, level.getBlockState(ground), column.delay()));
            }
        }
        if (!blocks.isEmpty())
        {
            final double duration = blocks.get(blocks.size() - 1).delay() + GiantWave.WAVE_RISE_TICKS;
            WAVES.add(new Wave(level, level.getGameTime(), tier, payload.yaw(), blocks, duration));
        }
        impact(level, payload.x(), payload.y(), payload.z(), payload.yaw(), tier);
    }

    /** Dust where the fists hit, just in front of the giant: the wave's start. */
    private static void impact(final ClientLevel level, final double x, final double y, final double z, final float yawDeg, final GiantNumbers.Tier tier)
    {
        final RandomSource random = level.getRandom();
        final double yaw = Math.toRadians(yawDeg);
        final double hx = x - Math.sin(yaw) * 1.3;
        final double hz = z + Math.cos(yaw) * 1.3;
        final int puffs = 6 + 4 * tier.ordinal();
        for (int i = 0; i < puffs; i++)
        {
            final double a = random.nextDouble() * Math.PI * 2;
            final double speed = 0.12 + random.nextDouble() * 0.1;
            level.addParticle(ParticleTypes.POOF, hx, y + 0.1, hz, Math.cos(a) * speed, 0.02 + random.nextDouble() * 0.05, Math.sin(a) * speed);
        }
        if (tier == GiantNumbers.Tier.RED)
        {
            level.addParticle(ParticleTypes.EXPLOSION, hx, y + 0.3, hz, 0, 0, 0);
        }
    }

    /** The highest full block of the column from the giant's feet level down to two blocks under it, or null. */
    private static BlockPos ground(final ClientLevel level, final int x, final int z, final int feet)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = feet; y >= feet - 2; y--)
        {
            pos.set(x, y, z);
            final BlockState state = level.getBlockState(pos);
            if (state.getRenderShape() == RenderShape.MODEL && state.isSolidRender(level, pos))
            {
                return pos.immutable();
            }
        }
        return null;
    }

    /** Drops finished waves, and sprays each column's particles on the tick it starts to rise. */
    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (WAVES.isEmpty())
        {
            return;
        }
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            WAVES.clear();
            return;
        }
        final long now = level.getGameTime();
        WAVES.removeIf(wave -> wave.level() != level || now - wave.start() > wave.duration() || now < wave.start());
        final RandomSource random = level.getRandom();
        for (final Wave wave : WAVES)
        {
            final long elapsed = now - wave.start();
            for (final Lifted block : wave.blocks())
            {
                // As it tears loose, and again at the top of its arch
                final double peak = block.delay() + GiantWave.WAVE_RISE_TICKS / 2.0;
                if (block.delay() <= elapsed && block.delay() > elapsed - 1 || peak <= elapsed && peak > elapsed - 1)
                {
                    spray(level, block, random, GiantNumbers.waveHeight(wave.tier()));
                }
            }
        }
    }

    private static void spray(final ClientLevel level, final Lifted block, final RandomSource random, final double height)
    {
        final BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, block.state());
        final double top = block.pos().getY() + 1.0 + height * 0.5;
        for (int i = 0; i < PARTICLES_PER_COLUMN; i++)
        {
            final double x = block.pos().getX() + random.nextDouble();
            final double z = block.pos().getZ() + random.nextDouble();
            final double up = 0.15 + random.nextDouble() * 0.15 * (height / GiantNumbers.WAVE_HEIGHT_WHITE);
            level.addParticle(particle, x, top + 0.05, z, (random.nextDouble() - 0.5) * 0.15, up, (random.nextDouble() - 0.5) * 0.15);
        }
    }

    /** The lifted copies, after the translucent blocks so they sit over the real ground. */
    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || WAVES.isEmpty())
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return;
        }
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final double now = level.getGameTime() + partial;
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final BlockRenderDispatcher dispatcher = minecraft.getBlockRenderer();
        boolean drawn = false;
        for (final Wave wave : WAVES)
        {
            if (wave.level() != level)
            {
                continue;
            }
            final double elapsed = now - wave.start();
            for (final Lifted block : wave.blocks())
            {
                final double lift = GiantWave.height(elapsed, block.delay(), wave.tier());
                if (lift <= 0)
                {
                    continue;
                }
                final BlockPos pos = block.pos();
                // Tilted about the axis across the wave, alternately back and forth from one column to the next
                final float tilt = (float) (lift / GiantNumbers.WAVE_HEIGHT_RED) * TILT_RED_DEG * (((pos.getX() + pos.getZ()) & 1) == 0 ? 1 : -1);
                pose.pushPose();
                pose.translate(pos.getX() + 0.5 - camera.x, pos.getY() + 0.5 + lift - camera.y, pos.getZ() + 0.5 - camera.z);
                pose.mulPose(Axis.YP.rotationDegrees(-wave.yaw()));
                pose.mulPose(Axis.XP.rotationDegrees(tilt));
                pose.mulPose(Axis.YP.rotationDegrees(wave.yaw()));
                pose.scale(SHRINK, SHRINK, SHRINK);
                pose.translate(-0.5, -0.5, -0.5);
                final int light = LevelRenderer.getLightColor(level, pos.above());
                dispatcher.renderSingleBlock(block.state(), pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                pose.popPose();
                drawn = true;
            }
        }
        if (drawn)
        {
            buffers.endBatch();
        }
    }
}
