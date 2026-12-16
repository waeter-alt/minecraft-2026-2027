package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Tithe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The time skips of /admin. The next morning moves only the day time: no deadline of the mod reads it (they run on game
 * time or the real clock), and the arena of the day follows the real calendar.
 */
public final class AdminTime
{
    private AdminTime()
    {
    }

    /** The day time the next morning starts at. */
    public static long nextMorning(final long dayTime)
    {
        return (dayTime / 24000L + 1) * 24000L + 1000L;
    }

    public static void nextMorning(final MinecraftServer server)
    {
        final ServerLevel overworld = server.overworld();
        overworld.setDayTime(nextMorning(overworld.getDayTime()));
    }

    /**
     * The tithe now: none running, one starts; one running, it is settled now (towns that did not deliver lose their
     * Influence, as at its deadline) and the next one starts.
     *
     * @return what happened, for the admin
     */
    public static String titheNow(final MinecraftServer server)
    {
        final Empire empire = Empire.get(server);
        if (!empire.titheActive())
        {
            Tithe.launch(server);
            return "Dîme lancée.";
        }
        empire.startTithe(System.currentTimeMillis());
        Tithe.tick(server);
        return "Dîme réglée, la suivante est lancée.";
    }
}
