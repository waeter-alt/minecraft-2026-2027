package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

import java.util.List;

/**
 * The look of Les Portes on the client (channel {@code portes}):
 * <ul>
 *   <li>{@code flash}, to the one who went through: the fog flashes in the colour of the way out and the view widens,
 *   stronger the faster one comes out;</li>
 *   <li>{@code passage}, to everyone: a streak of the colour from the portal taken to the way out;</li>
 *   <li>{@code brouillage}: sparks crackle in every portal while the Scrambling lasts ({@code ticks} 0 stops them);</li>
 *   <li>{@code gerbe}: a golden fountain where the Porte dorée was taken, seen from anywhere in the arena.</li>
 * </ul>
 * Everything wears off by itself: nothing to put back when the player leaves.
 */
final class PortesFx
{
    private static final RandomSource RANDOM = RandomSource.create();

    private static int flash;
    private static int flashTicks;
    private static int flashColour;
    private static float flashStrength;
    private static List<Vec3> crackle = List.of();
    private static int crackleTicks;
    private static Vec3 fountain;
    private static int fountainTicks;

    private PortesFx()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        switch (payload.kind())
        {
            case "flash" ->
            {
                flashTicks = Math.max(1, payload.ticks());
                flash = flashTicks;
                flashColour = payload.color();
                flashStrength = Math.min(1F, payload.strength() / 1.6F);
            }
            case "passage" ->
            {
                if (level != null && payload.points().size() >= 2)
                {
                    streak(level, payload.points().get(0), payload.points().get(1), payload.color());
                }
            }
            case "brouillage" ->
            {
                crackle = List.copyOf(payload.points());
                crackleTicks = payload.ticks();
            }
            case "gerbe" ->
            {
                if (!payload.points().isEmpty())
                {
                    fountain = payload.points().get(0);
                    fountainTicks = payload.ticks();
                }
            }
            default ->
            {
            }
        }
    }

    /** A line of coloured dust from one portal to the other: everyone sees where the one who went through came out. */
    private static void streak(final ClientLevel level, final Vec3 from, final Vec3 to, final int rgb)
    {
        final DustParticleOptions dust = dust(rgb, 2F);
        final int steps = (int) Math.min(80, Math.max(8, from.distanceTo(to) * 1.5));
        for (int i = 0; i <= steps; i++)
        {
            final Vec3 p = from.lerp(to, i / (double) steps);
            level.addParticle(dust, p.x, p.y + Math.sin(i / (double) steps * Math.PI) * 3, p.z, 0, 0, 0);
        }
        for (int i = 0; i < 20; i++)
        {
            level.addParticle(ParticleTypes.END_ROD, to.x, to.y, to.z, (RANDOM.nextDouble() - 0.5) * 0.4, RANDOM.nextDouble() * 0.3,
              (RANDOM.nextDouble() - 0.5) * 0.4);
        }
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            flash = 0;
            crackleTicks = 0;
            fountainTicks = 0;
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        if (crackleTicks > 0)
        {
            crackleTicks--;
            for (final Vec3 c : crackle)
            {
                if (RANDOM.nextInt(3) == 0)
                {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK, c.x + (RANDOM.nextDouble() - 0.5) * 2, c.y + (RANDOM.nextDouble() - 0.5) * 3,
                      c.z + (RANDOM.nextDouble() - 0.5) * 2, 0, 0, 0);
                    level.addParticle(ParticleTypes.WITCH, c.x, c.y, c.z, 0, 0.1, 0);
                }
            }
        }
        if (fountainTicks > 0 && fountain != null)
        {
            fountainTicks--;
            final DustParticleOptions gold = dust(0xFFC830, 2.5F);
            for (int i = 0; i < 6; i++)
            {
                level.addAlwaysVisibleParticle(ParticleTypes.FIREWORK, true, fountain.x, fountain.y + 1, fountain.z, (RANDOM.nextDouble() - 0.5) * 0.5,
                  0.6 + RANDOM.nextDouble() * 0.5, (RANDOM.nextDouble() - 0.5) * 0.5);
                level.addAlwaysVisibleParticle(gold, true, fountain.x + (RANDOM.nextDouble() - 0.5), fountain.y + RANDOM.nextDouble() * 12,
                  fountain.z + (RANDOM.nextDouble() - 0.5), 0, 0, 0);
            }
        }
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (flash <= 0)
        {
            return;
        }
        final float k = 0.7F * flash / flashTicks;
        event.setRed(event.getRed() + (((flashColour >> 16) & 0xFF) / 255F - event.getRed()) * k);
        event.setGreen(event.getGreen() + (((flashColour >> 8) & 0xFF) / 255F - event.getGreen()) * k);
        event.setBlue(event.getBlue() + ((flashColour & 0xFF) / 255F - event.getBlue()) * k);
    }

    /** The rush out of a portal: the view widens for a moment, more the faster. */
    static void onFov(final ComputeFovModifierEvent event)
    {
        if (flash <= 0)
        {
            return;
        }
        event.setNewFovModifier(event.getNewFovModifier() * (1F + 0.25F * flashStrength * flash / flashTicks));
    }

    private static DustParticleOptions dust(final int rgb, final float scale)
    {
        return new DustParticleOptions(new Vector3f(((rgb >> 16) & 0xFF) / 255F, ((rgb >> 8) & 0xFF) / 255F, (rgb & 0xFF) / 255F), scale);
    }
}
