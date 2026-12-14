package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.arena.gimmick.AbyssesSwimBoost;
import net.minecraft.world.phys.Vec3;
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
        private static double vx = 0.2;
        private static double vy = -0.1;
        private static double vz = 0.4;
    }

    @Test
    void scalesOnlyWhileTheCapeSwimsAndNeverPilesUp() throws Exception
    {
        final AbyssesSwimBoost.Swim swim = AbyssesSwimBoost.Swim.of(FakeSwim.class);
        FakeSwim.active = false;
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
