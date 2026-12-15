package fr.kodistan.interregne.cite;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Keeps a hand-built world from being generated over. A file at the root of the world is the lock: it travels with the
 * published zip, so it holds on every machine. Removing the file by hand is the only way to force a generation.
 */
public final class CiteLock
{
    /** Also named by {@code publishSave} in env.gradle. */
    public static final String MARKER = "cite_verrouillee.txt";

    private CiteLock()
    {
    }

    public static Path marker(final MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve(MARKER);
    }

    /** True, with the refusal told to the source, when this world must not be generated over. */
    public static boolean refuses(final CommandSourceStack source)
    {
        if (!Files.exists(marker(source.getServer())))
        {
            return false;
        }
        source.sendFailure(Component.literal("Monde verrouillé : la cité y a été retouchée à la main, la génération l'écraserait. "
                                               + "Pour forcer, supprimer " + MARKER + " dans le dossier du monde."));
        return true;
    }
}
