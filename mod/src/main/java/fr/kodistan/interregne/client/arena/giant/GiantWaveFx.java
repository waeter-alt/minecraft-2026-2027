package fr.kodistan.interregne.client.arena.giant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.ArenaGiant;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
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
 * the wedge (up to 20 blocks ahead) are drawn again lifted and tilted, column after column ({@link GiantWave}), each with a spray of its own
 * block's particles, and a burst of dust where the fists hit. Visual only: the world is never changed, and the copies
 * are gone when the wave is over. If a shader pack draws these copies badly, the particles alone still show the wave.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GiantWaveFx
{
    /** Slightly smaller than a block, so the lifted copy never flickers against the real block under it. */
    private static final float SHRINK = 0.98F;
    /** A 20-block wave has about 120 columns, each sprayed twice: kept low so the particles stay cheap. */
    private static final int PARTICLES_PER_COLUMN = 5;
    /** At its top a column leans this much (degrees, red; less for a lighter hammer), one way or the other: torn up, not lifted. */
    private static final float TILT_RED_DEG = 22F;

    /** A ground block of the wave, and when (ticks after the slam) it starts to rise. */
    private record Lifted(BlockPos pos, BlockState state, double delay)
    {
    }

    private record Wave(ClientLevel level, long start, GiantNumbers.Tier tier, float yaw, List<Lifted> blocks, double duration)
    {
    }

    private static final List<Wave> WAVES = new CopyOnWriteArrayList<>();

    /** A sweep's arc of slashes, drawn when the arm of the animation goes through (its strike, 0.38 s in). */
    private record Arc(ClientLevel level, int entityId, long at, int side, float yaw)
    {
    }

    private static final List<Arc> ARCS = new CopyOnWriteArrayList<>();
    private static final int ARC_DELAY_TICKS = 7;
    /** Slashes from the right of the giant to its left (or back), spread over its arc, out to the sweep's reach. */
    private static final int ARC_SLASHES = 9;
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
        ARCS.clear();
    }

    private static void onGiant(final ArenaGiantPayload payload)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return;
        }
        if (payload.kind() == ArenaGiantPayload.SWEEP)
        {
            ARCS.add(new Arc(level, payload.entityId(), level.getGameTime() + ARC_DELAY_TICKS, payload.side(), payload.yaw()));
            return;
        }
        if (payload.kind() != ArenaGiantPayload.SLAM)
        {
            return;
        }
        final GiantNumbers.Tier[] tiers = GiantNumbers.Tier.values();
        final GiantNumbers.Tier tier = tiers[Math.max(0, Math.min(tiers.length - 1, payload.tier()))];
        final int feet = (int) Math.floor(payload.y() + 1.0e-3);
        final List<Lifted> blocks = new ArrayList<>();
        for (final GiantWave.Column column : GiantWave.columns(payload.x(), payload.z(), payload.yaw(), ArenaGiant.slamRange()))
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
        // Where the fists of a giant at the Rage's size meet the ground
        final double hx = x - Math.sin(yaw) * 2.0;
        final double hz = z + Math.cos(yaw) * 2.0;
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

    /**
     * The ground of the column: the highest block, from the giant's feet level down to two blocks under it, that has
     * something to stand on, if it is drawn as a model. Not "solid render": the arena's tiled floor is not, and the search went on to the
     * block UNDER it, whose lifted copy stayed hidden inside the floor (only its dark particles showed).
     */
    private static BlockPos ground(final ClientLevel level, final int x, final int z, final int feet)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = feet; y >= feet - 2; y--)
        {
            pos.set(x, y, z);
            final BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty() && state.getCollisionShape(level, pos).max(Direction.Axis.Y) >= 0.5)
            {
                // A floor drawn otherwise (a Create belt...) stays still rather than lift what lies under it
                return state.getRenderShape() == RenderShape.MODEL ? pos.immutable() : null;
            }
        }
        return null;
    }

    /** Drops finished waves, and sprays each column's particles on the tick it starts to rise. */
    /**
     * The sweep's slashes, in an arc at the reach of the arm (from 60 % of the reach to all of it), from the side of the
     * arm to the other, so the eye sees how far the blow goes. Vanilla's sweep particle, at the giant's chest height.
     */
    private static void slashes(final ClientLevel level, final Arc arc)
    {
        final net.minecraft.world.entity.Entity giant = level.getEntity(arc.entityId());
        if (giant == null)
        {
            return;
        }
        final double reach = ArenaGiant.sweepReach();
        final double y = giant.getY() + giant.getBbHeight() * 0.45;
        // Right arm: from the giant's right (its yaw + 70: a point at yaw + 90 is on its right hand)
        // to its left (yaw - 70); the left arm the other way
        final double from = arc.side() == GiantNumbers.SIDE_LEFT ? -GiantNumbers.SWEEP_HALF_ANGLE_DEG : GiantNumbers.SWEEP_HALF_ANGLE_DEG;
        for (int i = 0; i < ARC_SLASHES; i++)
        {
            final double share = i / (double) (ARC_SLASHES - 1);
            final double angle = Math.toRadians(arc.yaw() + from - 2 * from * share);
            for (final double r : new double[] {reach * 0.6, reach * 0.85})
            {
                level.addParticle(ParticleTypes.SWEEP_ATTACK, giant.getX() - Math.sin(angle) * r, y, giant.getZ() + Math.cos(angle) * r, 0, 0, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (!ARCS.isEmpty())
        {
            final ClientLevel arcLevel = Minecraft.getInstance().level;
            for (final Arc arc : ARCS)
            {
                if (arcLevel == null || arc.level() != arcLevel)
                {
                    ARCS.remove(arc);
                }
                else if (arcLevel.getGameTime() >= arc.at())
                {
                    ARCS.remove(arc);
                    slashes(arcLevel, arc);
                }
            }
        }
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
                drawBlock(dispatcher, level, block, pose, buffers, LevelRenderer.getLightColor(level, pos.above()));
                pose.popPose();
                drawn = true;
            }
        }
        if (drawn)
        {
            buffers.endBatch();
        }
    }

    /**
     * The block's own model, with the model data of its place (a connected-texture floor may draw nothing without it),
     * or, if it still has no quad, a plain cube of its particle texture: the wave must show whatever the floor is made of.
     */
    private static void drawBlock(final BlockRenderDispatcher dispatcher, final ClientLevel level, final Lifted block, final PoseStack pose,
      final MultiBufferSource buffers, final int light)
    {
        final BlockState state = block.state();
        final BakedModel model = dispatcher.getBlockModel(state);
        final ModelData data = model.getModelData(level, block.pos(), state, level.getModelData(block.pos()));
        if (hasQuads(model, state, data))
        {
            dispatcher.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY, data, null);
            return;
        }
        final TextureAtlasSprite sprite = model.getParticleIcon(data);
        final VertexConsumer consumer = buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        final PoseStack.Pose last = pose.last();
        for (final Direction face : Direction.values())
        {
            cubeFace(consumer, last, face, sprite, light);
        }
    }

    private static boolean hasQuads(final BakedModel model, final BlockState state, final ModelData data)
    {
        final RandomSource random = RandomSource.create(42L);
        for (final RenderType type : model.getRenderTypes(state, random, data))
        {
            if (!model.getQuads(state, null, random, data, type).isEmpty())
            {
                return true;
            }
            for (final Direction face : Direction.values())
            {
                if (!model.getQuads(state, face, random, data, type).isEmpty())
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** One face of the unit cube, counter-clockwise seen from outside. */
    private static void cubeFace(final VertexConsumer consumer, final PoseStack.Pose pose, final Direction face, final TextureAtlasSprite sprite,
      final int light)
    {
        final float[][] corners = switch (face)
        {
            case DOWN -> new float[][] {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}};
            case UP -> new float[][] {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}};
            case NORTH -> new float[][] {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}};
            case SOUTH -> new float[][] {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}};
            case WEST -> new float[][] {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}};
            case EAST -> new float[][] {{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}};
        };
        final float[][] uv = {{sprite.getU0(), sprite.getV1()}, {sprite.getU1(), sprite.getV1()}, {sprite.getU1(), sprite.getV0()}, {sprite.getU0(), sprite.getV0()}};
        for (int i = 0; i < 4; i++)
        {
            consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2])
              .setColor(255, 255, 255, 255)
              .setUv(uv[i][0], uv[i][1])
              .setOverlay(OverlayTexture.NO_OVERLAY)
              .setLight(light)
              .setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
        }
    }
}
