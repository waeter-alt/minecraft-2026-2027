package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.network.ArenaBuildsPayload;
import net.minecraft.server.MinecraftServer;

import java.util.List;

/**
 * The figures of every build's sheet, read in the spell engine, never copied by hand
 * (docs/oneshot/arenes-combat-conception.md, 4). The same for every player: worked out once, at the first need and after
 * each reload of the data.
 * <p>
 * Not written yet: signatures only, no sheet.
 */
public final class ArenaBuildFiches
{
    private ArenaBuildFiches()
    {
    }

    /** The sixteen builds with the value of each token of their texts at both levels, in the order of {@link ArenaBuilds#all()}. */
    public static List<ArenaBuildsPayload.Build> fiches(final MinecraftServer server)
    {
        return List.of();
    }

    /** The data was reloaded: worked out again at the next need. */
    public static void oublier()
    {
    }
}
