package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.ArenaPlumeOptions;
import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The white smoke that pours out of the chimneys' mouths all the time (their places come with the gimmick's state): thick
 * and fast, it says from across the arena that whoever steps in is thrown up.
 * <p>
 * The look of the Feu's Eruption: the camera shakes while it is announced (harder as the end of the warning nears) and
 * a little while it lasts, the fog turns red, and each bomb's landing spot shows a dark ring with an orange one that
 * closes on it as the bomb comes down: you look up, you read the ground, you step aside. A bomb's burst close by jolts
 * the camera. Everything follows what the server sends: nothing to put back when the Eruption ends or the player leaves.
 * <p>
 * The Forge ardente (effect {@code forge_ardente}, synced to its player only): embers rise around one's own legs, low
 * enough to be seen in first person, and the lava hisses under one's feet. The others see the server's forced embers.
 */
final class FeuFx
{
    private static final DustParticleOptions RING = new DustParticleOptions(new Vector3f(0.12F, 0.04F, 0.02F), 1.6F);
    private static final DustParticleOptions CLOSING = new DustParticleOptions(new Vector3f(1F, 0.45F, 0.05F), 1.3F);
    private static final float WARNING_SHAKE = 0.9F;
    /** The ground shakes only this long before the eruption. */
    private static final int SHAKE_TICKS = 60;
    private static final float ACTIVE_SHAKE = 0.3F;
    private static final float RED = 0.35F;
    private static final double IMPACT_FELT = 9;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1F, 0.55F, 0.12F), 0.7F);
    private static final double PLUME_RANGE = 80;
    private static final int[] WHITES = {0xFFFFFF, 0xF4F4F4, 0xE6E6E9};

    private record Shadow(Vec3 at, int total, float radius, int[] left)
    {
    }

    private static final List<Shadow> SHADOWS = new ArrayList<>();
    private static float shake;
    private static float jolt;
    private static float red;
    private static int time;

    private FeuFx()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        if (payload.points().isEmpty())
        {
            return;
        }
        final Vec3 at = payload.points().get(0);
        if (FeuGimmick.FX_SHADOW.equals(payload.kind()))
        {
            SHADOWS.add(new Shadow(at, Math.max(1, payload.ticks()), Math.max(0.5F, payload.strength()), new int[] {Math.max(1, payload.ticks())}));
        }
        else if (FeuGimmick.FX_IMPACT.equals(payload.kind()))
        {
            final var player = Minecraft.getInstance().player;
            if (player != null)
            {
                final double distance = player.position().distanceTo(at);
                if (distance < IMPACT_FELT)
                {
                    jolt = Math.max(jolt, (float) (1.6 * (1 - distance / IMPACT_FELT)));
                }
            }
        }
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null || Minecraft.getInstance().isPaused())
        {
            if (level == null)
            {
                SHADOWS.clear();
                shake = 0;
                jolt = 0;
                red = 0;
            }
            return;
        }
        time++;
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        float shakeTarget = 0;
        float redTarget = 0;
        if (state != null && FeuGimmick.ERUPTION.equals(state.event()))
        {
            if (state.phase() == ArenaGimmickPayload.WARNING)
            {
                final int left = GimmickHudLayer.ticksLeft(state.ticksLeft());
                final float done = state.phaseTicks() <= 0 ? 1 : 1 - Mth.clamp(left / (float) state.phaseTicks(), 0, 1);
                // The notice lasts 10 s: shaken all along, one could not fight any more
                shakeTarget = left > SHAKE_TICKS ? 0 : WARNING_SHAKE * (0.3F + 0.7F * (1 - left / (float) SHAKE_TICKS));
                redTarget = RED * 0.4F * done;
            }
            else if (state.phase() == ArenaGimmickPayload.ACTIVE)
            {
                shakeTarget = ACTIVE_SHAKE;
                redTarget = RED;
            }
        }
        shake += (shakeTarget - shake) * 0.08F;
        red += (redTarget - red) * 0.05F;
        jolt *= 0.8F;
        if (jolt < 0.01F)
        {
            jolt = 0;
        }

        embers(level);
        plumes(level, state);

        final Iterator<Shadow> it = SHADOWS.iterator();
        while (it.hasNext())
        {
            final Shadow shadow = it.next();
            final int left = --shadow.left()[0];
            if (left < 0)
            {
                it.remove();
                continue;
            }
            if (left % 2 != 0)
            {
                continue;
            }
            final double y = shadow.at().y + 0.08;
            final int points = 18;
            final double closing = 0.4 + (shadow.radius() - 0.4) * left / (double) shadow.total();
            for (int i = 0; i < points; i++)
            {
                final double angle = Math.PI * 2 * i / points + time * 0.05;
                level.addParticle(RING, shadow.at().x + Math.cos(angle) * shadow.radius(), y, shadow.at().z + Math.sin(angle) * shadow.radius(), 0, 0, 0);
                if (i % 2 == 0)
                {
                    level.addParticle(CLOSING, shadow.at().x + Math.cos(-angle) * closing, y + 0.05, shadow.at().z + Math.sin(-angle) * closing, 0, 0, 0);
                }
            }
            level.addParticle(ParticleTypes.SMOKE, shadow.at().x, y, shadow.at().z, 0, 0.01, 0);
        }
    }

    /**
     * Each tick, over each mouth near enough: a handful of white puffs shot straight up, and one now and then inside the
     * shaft. Riding a chimney, only a thread of it: the smoke must not blind.
     */
    private static void plumes(final ClientLevel level, final ArenaGimmickPayload state)
    {
        if (state == null || !state.extra().contains(FeuGimmick.EXTRA_CHIMNEYS, Tag.TAG_LIST))
        {
            return;
        }
        final Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        final ListTag chimneys = state.extra().getList(FeuGimmick.EXTRA_CHIMNEYS, Tag.TAG_COMPOUND);
        final var random = level.getRandom();
        for (int i = 0; i < chimneys.size(); i++)
        {
            final CompoundTag chimney = chimneys.getCompound(i);
            final double x = chimney.getDouble("x");
            final double y = chimney.getDouble("y");
            final double z = chimney.getDouble("z");
            final double dx = camera.x - x;
            final double dz = camera.z - z;
            if (dx * dx + dz * dz > PLUME_RANGE * PLUME_RANGE)
            {
                continue;
            }
            final boolean riding = Math.abs(dx) < 1.3 && Math.abs(dz) < 1.3 && camera.y < y + 4;
            final int puffs = riding ? 1 : 7 + random.nextInt(3);
            for (int p = 0; p < puffs; p++)
            {
                level.addParticle(new ArenaPlumeOptions(38 + random.nextInt(13), 1.6F + random.nextFloat() * 0.8F,
                    WHITES[random.nextInt(WHITES.length)]), true,
                  x + (random.nextDouble() - 0.5) * 1.3, y - 0.6 + random.nextDouble() * 0.5, z + (random.nextDouble() - 0.5) * 1.3,
                  (random.nextDouble() - 0.5) * 0.03, 0.3 + random.nextDouble() * 0.15, (random.nextDouble() - 0.5) * 0.03);
            }
            final double depth = y - chimney.getDouble("bas");
            if (!riding && depth > 2 && random.nextInt(2) == 0)
            {
                level.addParticle(new ArenaPlumeOptions(14, 0.6F, WHITES[2]), true, x + (random.nextDouble() - 0.5) * 0.9,
                  y - 1 - random.nextDouble() * (depth - 1), z + (random.nextDouble() - 0.5) * 0.9, 0, 0.35, 0);
            }
        }
    }

    /** The Forge ardente on one's own player: embers around the legs, smoke and a spark at each step on the lava. */
    private static void embers(final ClientLevel level)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.hasEffect(FeuParts.forgeArdente()))
        {
            return;
        }
        final var random = level.getRandom();
        for (int i = 0; i < 2; i++)
        {
            final double angle = random.nextDouble() * Math.PI * 2;
            final double radius = 0.5 + random.nextDouble() * 0.3;
            level.addParticle(EMBER, player.getX() + Math.cos(angle) * radius, player.getY() + random.nextDouble() * 0.9,
              player.getZ() + Math.sin(angle) * radius, 0, 0.04, 0);
        }
        if (player.isInLava() && time % 3 == 0)
        {
            level.addParticle(ParticleTypes.SMOKE, player.getX() + (random.nextDouble() - 0.5) * 0.6, player.getY() + 0.05,
              player.getZ() + (random.nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
            if (time % 9 == 0)
            {
                level.addParticle(ParticleTypes.LAVA, player.getX(), player.getY() + 0.1, player.getZ(), 0, 0, 0);
            }
        }
    }

    static void onCamera(final ViewportEvent.ComputeCameraAngles event)
    {
        final float amount = shake + jolt;
        if (amount <= 0.001F)
        {
            return;
        }
        final float t = time + (float) event.getPartialTick();
        event.setYaw(event.getYaw() + Mth.sin(t * 1.7F) * amount * 0.6F);
        event.setPitch(event.getPitch() + Mth.cos(t * 2.3F) * amount * 0.5F);
        event.setRoll(event.getRoll() + Mth.sin(t * 3.1F) * amount * 0.4F);
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (red <= 0.001F)
        {
            return;
        }
        event.setRed(event.getRed() + (0.95F - event.getRed()) * red);
        event.setGreen(event.getGreen() + (0.28F - event.getGreen()) * red);
        event.setBlue(event.getBlue() + (0.06F - event.getBlue()) * red);
    }
}
