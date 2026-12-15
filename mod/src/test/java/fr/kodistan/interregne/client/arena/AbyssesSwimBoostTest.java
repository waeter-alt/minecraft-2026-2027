package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.arena.gimmick.AbyssesSwimBoost;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssesSwimBoostTest
{
    @SuppressWarnings("unused")
    private static final class FakeSwim
    {
        private static boolean active;
        private static double vx;
        private static double vy;
        private static double vz;
    }

    @BeforeEach
    void stillCape()
    {
        FakeSwim.active = false;
        FakeSwim.vx = 0.2;
        FakeSwim.vy = -0.1;
        FakeSwim.vz = 0.4;
    }

    @Test
    void scalesOnlyWhileTheCapeSwims() throws Exception
    {
        final AbyssesSwimBoost.Swim swim = AbyssesSwimBoost.Swim.of(FakeSwim.class);
        assertNull(swim.boosted(1.5));
        FakeSwim.active = true;
        final Vec3 first = swim.boosted(1.5);
        assertNotNull(first);
        assertEquals(0.3, first.x, 1e-9);
        assertEquals(-0.15, first.y, 1e-9);
        assertEquals(0.6, first.z, 1e-9);
        assertEquals(first, swim.boosted(1.5));
    }

    @Test
    void theBoostComesOffOnceWhenTheCapeLetsGoInTheWater() throws Exception
    {
        final AbyssesSwimBoost.Boost boost = new AbyssesSwimBoost.Boost(AbyssesSwimBoost.Swim.of(FakeSwim.class));
        final Vec3 moving = new Vec3(0.6, -0.3, 0.9);
        FakeSwim.active = true;
        assertEquals(new Vec3(0.2 * 1.5, -0.1 * 1.5, 0.4 * 1.5), boost.after(1.5, moving, true));
        FakeSwim.active = false;
        final Vec3 released = boost.after(1.5, moving, true);
        assertNotNull(released);
        assertEquals(0.4, released.x, 1e-9);
        assertEquals(-0.2, released.y, 1e-9);
        assertEquals(0.6, released.z, 1e-9);
        assertNull(boost.after(1.5, moving, true));
        FakeSwim.active = true;
        assertNotNull(boost.after(1.5, moving, true));
        // The Favour ends on the tick the cape lets go
        FakeSwim.active = false;
        assertNotNull(boost.after(1, moving, true));
        // Never boosted: nothing to take off
        FakeSwim.active = true;
        assertNull(boost.after(1, moving, true));
        FakeSwim.active = false;
        assertNull(boost.after(1, moving, true));
    }

    /** The hop out of the water is the cape's: not weakened, and nothing is taken off once back in. */
    @Test
    void nothingComesOffOutOfTheWater() throws Exception
    {
        final AbyssesSwimBoost.Boost boost = new AbyssesSwimBoost.Boost(AbyssesSwimBoost.Swim.of(FakeSwim.class));
        FakeSwim.active = true;
        assertNotNull(boost.after(1.5, Vec3.ZERO, true));
        FakeSwim.active = false;
        assertNull(boost.after(1.5, new Vec3(0, 0.4, 0), false));
        assertNull(boost.after(1.5, new Vec3(0, 0.4, 0), true));
    }

    /**
     * Forward tapped, the cape played as it behaves: it starts again from the player's velocity, then closes 12 % of the
     * gap to its target each tick, and the water keeps 96 % of the velocity. Boosted, the swim is 1.5 times the plain one
     * while the cape drives and the plain one once released: nothing is carried from one press to the next.
     */
    @Test
    void tappingForwardDoesNotPileUp() throws Exception
    {
        for (final int[] taps : new int[][] {{1, 1}, {2, 2}, {3, 1}, {40, 1}})
        {
            final double[] plain = tapped(1, taps[0], taps[1]);
            final double[] boosted = tapped(1.5, taps[0], taps[1]);
            for (int tick = 0; tick < plain.length; tick++)
            {
                final double expected = tick % (taps[0] + taps[1]) < taps[0] ? 1.5 * plain[tick] : plain[tick];
                assertEquals(expected, boosted[tick], 1e-9, taps[0] + "/" + taps[1] + " tick " + tick);
            }
        }
    }

    private static double[] tapped(final double factor, final int held, final int released) throws Exception
    {
        final AbyssesSwimBoost.Boost boost = new AbyssesSwimBoost.Boost(AbyssesSwimBoost.Swim.of(FakeSwim.class));
        final double[] speeds = new double[200];
        double player = 0;
        FakeSwim.active = false;
        for (int tick = 0; tick < speeds.length; tick++)
        {
            final boolean was = FakeSwim.active;
            FakeSwim.active = tick % (held + released) < held;
            if (FakeSwim.active)
            {
                if (!was)
                {
                    FakeSwim.vx = player;
                }
                FakeSwim.vx += (0.455 - FakeSwim.vx) * 0.12;
                player = FakeSwim.vx;
            }
            final Vec3 ours = boost.after(factor, new Vec3(player, 0, 0), true);
            player = ours == null ? player : ours.x;
            speeds[tick] = player;
            player *= 0.96;
        }
        return speeds;
    }

    @Test
    void aClassWithoutTheCapesFieldsIsRefused()
    {
        assertThrows(NoSuchFieldException.class, () -> AbyssesSwimBoost.Swim.of(Object.class));
    }

    /** The donjon jar the repository installs (env/mods.txt) still has the fields read by name. */
    @Test
    void theShippedDonjonJarStillHasThem() throws Exception
    {
        // The tests do not run from mod/: walk up to it
        Path mod = Path.of("").toAbsolutePath();
        while (mod != null && !Files.isRegularFile(mod.resolve("env/mods.txt")))
        {
            mod = mod.getParent();
        }
        assertNotNull(mod, "mod/ not found");
        final String entry = Files.readAllLines(mod.resolve("env/mods.txt"), StandardCharsets.UTF_8).stream()
                               .filter(line -> line.startsWith("both local:") && line.contains("/donjon-"))
                               .findFirst().orElseThrow();
        final Path jar = mod.getParent().resolve(entry.substring(entry.indexOf(':') + 1).trim());
        assertTrue(Files.isRegularFile(jar), jar + " est absent");
        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, getClass().getClassLoader()))
        {
            final AbyssesSwimBoost.Swim swim = AbyssesSwimBoost.Swim.of(Class.forName("fr.atelier.grappin.CapeClient$Nage", false, loader));
            swim.active().setBoolean(null, true);
            swim.vx().setDouble(null, 0.455);
            final Vec3 boosted = swim.boosted(1.5);
            assertNotNull(boosted);
            assertEquals(0.6825, boosted.x, 1e-9);
        }
    }
}
