package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Properties;

/**
 * Scenario {@code monde-pregen}: generates every chunk of a square of the overworld up to the full status (features
 * included), batch after batch, then saves, so a fresh world can be worked on offline. No player is needed. Each chunk
 * holds a ticket of its own until it is full, then lets go and unloads, so the memory stays flat however big the square.
 * <p>
 * Keys: {@code cx}, {@code cz} (centre, blocks), {@code rayon} (half side, blocks), {@code lot} (chunks in flight, default 192).
 */
final class MondePregen implements ScenarioRunner.WithoutColony
{
    /** Distance 0 = ticket level 33, exactly what a full (non ticking) chunk needs. */
    static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_monde", Comparator.comparingLong(ChunkPos::toLong));

    private final Deque<ChunkPos> todo = new ArrayDeque<>();
    private final List<ChunkPos> flying = new ArrayList<>();
    private int total;
    private int finished;
    private int savedAt;
    private long startedAt;
    private boolean sprintStopped;
    private String area = "";

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final Properties props = ScenarioRunner.request();
        final int cx = Integer.parseInt(props.getProperty("cx", "0").trim());
        final int cz = Integer.parseInt(props.getProperty("cz", "0").trim());
        final int radius = Integer.parseInt(props.getProperty("rayon", "1024").trim());
        final int x0 = cx - radius >> 4;
        final int x1 = cx + radius >> 4;
        final int z0 = cz - radius >> 4;
        final int z1 = cz + radius >> 4;
        // Tiles of 8 x 8 chunks, row by row: the chunks in flight stay neighbours, and share their half-generated borders
        for (int tz = z0; tz <= z1; tz += 8)
        {
            for (int tx = x0; tx <= x1; tx += 8)
            {
                for (int z = tz; z < Math.min(tz + 8, z1 + 1); z++)
                {
                    for (int x = tx; x < Math.min(tx + 8, x1 + 1); x++)
                    {
                        todo.add(new ChunkPos(x, z));
                    }
                }
            }
        }
        total = todo.size();
        startedAt = System.currentTimeMillis();
        area = "chunks " + x0 + ".." + x1 + " x " + z0 + ".." + z1 + " (blocs " + (x0 << 4) + ".." + ((x1 << 4) + 15) + ", " + (z0 << 4) + ".." + ((z1 << 4) + 15) + ")";
        return List.of(total + " chunks à générer jusqu'au statut full : " + area);
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        if (!sprintStopped)
        {
            // Sprinting would only make the server tick its few loaded chunks faster: generation runs on its own threads
            sprintStopped = true;
            level.getServer().tickRateManager().stopSprinting();
        }
        final ServerChunkCache cache = level.getChunkSource();
        final int lot = Integer.parseInt(ScenarioRunner.request().getProperty("lot", "192").trim());
        flying.removeIf(pos -> {
            if (cache.getChunkNow(pos.x, pos.z) == null)
            {
                return false;
            }
            cache.removeRegionTicket(TICKET, pos, 0, pos);
            finished++;
            return true;
        });
        while (flying.size() < lot && !todo.isEmpty())
        {
            final ChunkPos pos = todo.poll();
            cache.addRegionTicket(TICKET, pos, 0, pos);
            flying.add(pos);
        }
        if (finished - savedAt >= 2048)
        {
            savedAt = finished;
            cache.save(false);
            InterregneMod.LOGGER.info("Pregen : {}/{} chunks ({} s)", finished, total, (System.currentTimeMillis() - startedAt) / 1000);
        }
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return todo.isEmpty() && flying.isEmpty() && total > 0;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return finished + "/" + total + " chunks, " + (System.currentTimeMillis() - startedAt) / 1000 + " s";
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        level.getServer().saveEverything(true, true, true);
        final List<String> lines = new ArrayList<>();
        lines.add((finished == total ? "PASS " : "FAIL ") + finished + "/" + total + " chunks générés jusqu'au statut full et sauvegardés, " + area + ", en "
                    + (System.currentTimeMillis() - startedAt) / 1000 + " s");
        return lines;
    }
}
