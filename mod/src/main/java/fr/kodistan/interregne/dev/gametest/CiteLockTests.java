package fr.kodistan.interregne.dev.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteLock;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

/** A locked world is generated over by neither of the two city commands. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CiteLockTests
{
    private CiteLockTests()
    {
    }

    @GameTest(template = "empty", batch = "cite_verrou")
    public static void aLockedWorldRefusesGeneration(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        try
        {
            Files.writeString(CiteLock.marker(server), "test");
            try
            {
                for (final String command : new String[] {"interregne cite generer terrain 0 -60 0", "interregne citadelle generer"})
                {
                    final int result = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
                    helper.assertTrue(result == 0, "monde verrouillé, mais « " + command + " » a démarré");
                }
            }
            finally
            {
                Files.delete(CiteLock.marker(server));
            }
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
        catch (final CommandSyntaxException e)
        {
            throw new IllegalStateException(e);
        }
        helper.succeed();
    }
}
