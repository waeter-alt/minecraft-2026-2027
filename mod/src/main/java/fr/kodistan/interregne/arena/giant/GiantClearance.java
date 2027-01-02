package fr.kodistan.interregne.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.RageScale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Where the giant still goes ({@code /arene dev gabarit <arène|tout>}, Duncan 2026-12-14: "le géant doit être 1,5 fois
 * plus grand"): on the arena as placed, with the real collision shapes, the ground a player box of a given size can walk,
 * step (0.6) or jump (1.25) to, from the spawns and pedestals, on a half-block grid. Done for the giant's old size (1.5)
 * and its new one (2.2); what the first reaches and the second does not is grouped into places, each with its size, its
 * height and why (too narrow, too low). Measured, not guessed. A few thousand nodes a tick, so the server never stalls.
 * <p>
 * The report goes to {@code <server>/interregne/gabarit-geant.txt}, one CSV per arena next to it (every node: x, z,
 * feet, reached at 1.5, reached at the new size) for a map. Dev only.
 */
public final class GiantClearance
{
    public static final double OLD_SIZE = 1.5;
    public static final double BASE_WIDTH = 0.6;
    public static final double BASE_HEIGHT = 1.8;
    private static final double STEP = 0.6;
    private static final double JUMP = 1.25;
    /** A fall further than this is left out: it would hurt, and it hides nothing a giant could not reach otherwise. */
    private static final double MAX_FALL = 12;
    private static final double GRID = 0.5;
    /** Nodes searched a tick, all floods together: a few milliseconds. */
    private static final int BUDGET = 4000;
    /** A lost place smaller than this many half-block nodes (1 block²) is a corner, not a passage. */
    private static final int MIN_PLACE = 4;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Node(int ix, int iz, double feet)
    {
        long key()
        {
            return ((long) (ix + 2048) << 40) | ((long) (iz + 2048) << 20) | (Math.round(feet * 16) & 0xFFFFF);
        }

        double x()
        {
            return ix * GRID;
        }

        double z()
        {
            return iz * GRID;
        }
    }

    /** One walk of the arena by a box of that size. */
    private static final class Flood
    {
        final double width;
        final double height;
        final Map<Long, Node> seen = new HashMap<>();
        final ArrayDeque<Node> queue = new ArrayDeque<>();

        Flood(final double size)
        {
            this.width = BASE_WIDTH * size;
            this.height = BASE_HEIGHT * size;
        }
    }

    private static final class Survey
    {
        final List<ArenaDefinition> arenas;
        final Consumer<String> say;
        final StringBuilder report = new StringBuilder();
        final double newSize;
        int index;
        @Nullable
        ArenaImporter.Job importing;
        @Nullable
        Flood old;
        @Nullable
        Flood bigger;
        @Nullable
        ServerLevel level;
        boolean forced;

        Survey(final List<ArenaDefinition> arenas, final double newSize, final Consumer<String> say)
        {
            this.arenas = arenas;
            this.newSize = newSize;
            this.say = say;
        }
    }

    @Nullable
    private static Survey running;

    private GiantClearance()
    {
    }

    /** @return false when a survey is already running */
    public static boolean start(final MinecraftServer server, final String which, final Consumer<String> say)
    {
        if (running != null)
        {
            return false;
        }
        final List<ArenaDefinition> arenas = new ArrayList<>();
        for (final ArenaDefinition arena : Arenas.all())
        {
            if (which.equals("tout") ? arena.active() : arena.id().equals(which))
            {
                arenas.add(arena);
            }
        }
        arenas.sort(Comparator.comparing(ArenaDefinition::id));
        if (arenas.isEmpty())
        {
            say.accept("Aucune arène « " + which + " »");
            return true;
        }
        final double size = ArenaGiant.rageScale();
        running = new Survey(arenas, size, say);
        running.report.append(String.format(Locale.ROOT, "Gabarit du géant : taille %.2f (boîte %.2f x %.2f) contre %.2f (%.2f x %.2f)%n",
          size, BASE_WIDTH * size, BASE_HEIGHT * size, OLD_SIZE, BASE_WIDTH * OLD_SIZE, BASE_HEIGHT * OLD_SIZE));
        running.report.append("Départs : apparitions et socles de chaque arène. Pas 0,6, saut 1,25, chute de 12 au plus, grille d'un demi-bloc.\n\n");
        say.accept("Gabarit du géant : " + arenas.size() + " arène(s) à mesurer");
        return true;
    }

    /** Each server tick, from {@link ArenaGiant#tick}. */
    public static void tick(final MinecraftServer server)
    {
        final Survey survey = running;
        if (survey == null)
        {
            return;
        }
        try
        {
            step(server, survey);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Gabarit du géant : mesure impossible", e);
            survey.say.accept("Gabarit du géant : erreur, voir le journal");
            running = null;
        }
    }

    private static void step(final MinecraftServer server, final Survey survey)
    {
        if (survey.index >= survey.arenas.size())
        {
            finish(server, survey);
            return;
        }
        final ArenaDefinition arena = survey.arenas.get(survey.index);
        if (survey.old == null)
        {
            if (survey.importing == null)
            {
                // Measured on the open arena too: it closes for the time of the placing, then opens again
                survey.importing = ArenaRuntime.reimport(server, arena, result -> {
                });
            }
            if (!survey.importing.done())
            {
                return;
            }
            survey.level = ArenaImporter.level(server, arena);
            // Kept loaded for the whole walk: an arena with no player in it unloads, and an unloaded chunk has no floor
            if (!survey.forced)
            {
                forceChunks(survey.level, arena.box(), true);
                survey.forced = true;
            }
            if (!allLoaded(survey.level, arena.box()))
            {
                return;
            }
            survey.old = new Flood(OLD_SIZE);
            survey.bigger = new Flood(survey.newSize);
            seed(survey.level, arena, survey.old);
            seed(survey.level, arena, survey.bigger);
        }
        int budget = BUDGET;
        budget -= run(survey.level, arena, survey.old, budget);
        if (budget > 0)
        {
            run(survey.level, arena, survey.bigger, budget);
        }
        if (survey.old.queue.isEmpty() && survey.bigger.queue.isEmpty())
        {
            compare(server, survey, arena);
            forceChunks(survey.level, arena.box(), false);
            survey.forced = false;
            survey.old = null;
            survey.bigger = null;
            survey.importing = null;
            survey.index++;
        }
    }

    private static void forceChunks(final ServerLevel level, final BoundingBox box, final boolean force)
    {
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
        {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
            {
                level.setChunkForced(x, z, force);
            }
        }
    }

    private static boolean allLoaded(final ServerLevel level, final BoundingBox box)
    {
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
        {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
            {
                if (!level.hasChunk(x, z))
                {
                    return false;
                }
            }
        }
        return true;
    }

    /** The spawns and the pedestals, each on the ground under it, where the box fits. */
    private static void seed(final ServerLevel level, final ArenaDefinition arena, final Flood flood)
    {
        final List<BlockPos> starts = new ArrayList<>();
        arena.spawns().forEach(spawn -> starts.add(spawn.pos()));
        arena.pedestals().forEach(pedestal -> starts.add(pedestal.pos().above()));
        for (final BlockPos start : starts)
        {
            final int ix = (int) Math.round((start.getX() + 0.5) / GRID);
            final int iz = (int) Math.round((start.getZ() + 0.5) / GRID);
            final Double feet = support(level, ix * GRID, iz * GRID, start.getY() + 1.5, flood.width, arena.box());
            if (feet != null && fits(level, ix * GRID, feet, iz * GRID, flood))
            {
                visit(flood, new Node(ix, iz, feet));
            }
        }
    }

    private static void visit(final Flood flood, final Node node)
    {
        if (flood.seen.putIfAbsent(node.key(), node) == null)
        {
            flood.queue.add(node);
        }
    }

    /** @return the nodes searched */
    private static int run(final ServerLevel level, final ArenaDefinition arena, final Flood flood, final int budget)
    {
        int done = 0;
        final BoundingBox box = arena.box();
        while (done < budget && !flood.queue.isEmpty())
        {
            final Node node = flood.queue.poll();
            done++;
            for (final int[] dir : DIRS)
            {
                final int nx = node.ix() + dir[0];
                final int nz = node.iz() + dir[1];
                final double x = nx * GRID;
                final double z = nz * GRID;
                if (x < box.minX() || x > box.maxX() + 1 || z < box.minZ() || z > box.maxZ() + 1)
                {
                    continue;
                }
                for (final double up : new double[] {0, STEP, JUMP})
                {
                    final double h = node.feet() + up;
                    if (!fits(level, node.x(), h, node.z(), flood) || !fits(level, x, h, z, flood))
                    {
                        continue;
                    }
                    final Double feet = support(level, x, z, h, flood.width, box);
                    if (feet != null && h - feet <= MAX_FALL && fits(level, x, feet, z, flood) && !inLava(level, x, feet, z))
                    {
                        visit(flood, new Node(nx, nz, feet));
                    }
                    break;
                }
            }
        }
        return done;
    }

    private static boolean fits(final ServerLevel level, final double x, final double feet, final double z, final Flood flood)
    {
        final double w = flood.width / 2;
        return level.noBlockCollision(null, new AABB(x - w, feet + 1.0e-3, z - w, x + w, feet + flood.height, z + w));
    }

    /** The highest collision top under {@code top} in the box's footprint, or null over the void (or out of the arena). */
    @Nullable
    private static Double support(final ServerLevel level, final double x, final double z, final double top, final double width, final BoundingBox box)
    {
        final double w = width / 2;
        final double bottom = Math.max(box.minY(), top - MAX_FALL - 1);
        double best = Double.NEGATIVE_INFINITY;
        for (final VoxelShape shape : level.getBlockCollisions(null, new AABB(x - w, bottom, z - w, x + w, top, z + w)))
        {
            for (final AABB part : shape.toAabbs())
            {
                if (part.maxY <= top + 1.0e-6 && part.maxY > best)
                {
                    best = part.maxY;
                }
            }
        }
        return best == Double.NEGATIVE_INFINITY ? null : best;
    }

    private static boolean inLava(final ServerLevel level, final double x, final double feet, final double z)
    {
        return level.getFluidState(BlockPos.containing(x, feet + 0.1, z)).is(FluidTags.LAVA);
    }

    /** What the old size reaches and the new one does not, in places; the Rage pedestals; the CSV. */
    private static void compare(final MinecraftServer server, final Survey survey, final ArenaDefinition arena)
    {
        final Flood old = survey.old;
        final Flood big = survey.bigger;
        final ServerLevel level = survey.level;
        final StringBuilder out = survey.report;
        final Set<Long> lost = new HashSet<>();
        for (final Map.Entry<Long, Node> entry : old.seen.entrySet())
        {
            if (!reachedNear(big, entry.getValue()))
            {
                lost.add(entry.getKey());
            }
        }
        out.append(String.format(Locale.ROOT, "== %s (%s) : sol atteint %.0f blocs² à 1,5, %.0f blocs² à %.2f ; perdu %.0f blocs²%n", arena.name(), arena.id(),
          old.seen.size() * GRID * GRID, big.seen.size() * GRID * GRID, survey.newSize, lost.size() * GRID * GRID));
        // Lost nodes grouped into places: neighbours on the grid, within a jump of height
        final Map<Long, List<Node>> byColumn = new HashMap<>();
        for (final Long key : lost)
        {
            final Node node = old.seen.get(key);
            byColumn.computeIfAbsent(column(node.ix(), node.iz()), k -> new ArrayList<>()).add(node);
        }
        final List<List<Node>> places = new ArrayList<>();
        final Set<Long> placed = new HashSet<>();
        for (final Long key : lost)
        {
            if (!placed.add(key))
            {
                continue;
            }
            final List<Node> place = new ArrayList<>();
            final ArrayDeque<Node> queue = new ArrayDeque<>();
            queue.add(old.seen.get(key));
            while (!queue.isEmpty())
            {
                final Node node = queue.poll();
                place.add(node);
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        for (final Node n : byColumn.getOrDefault(column(node.ix() + dx, node.iz() + dz), List.of()))
                        {
                            if (Math.abs(n.feet() - node.feet()) <= JUMP + 0.01 && placed.add(n.key()))
                            {
                                queue.add(n);
                            }
                        }
                    }
                }
            }
            if (place.size() >= MIN_PLACE)
            {
                places.add(place);
            }
        }
        places.sort(Comparator.comparingInt((List<Node> p) -> p.size()).reversed());
        final double bigWidth = big.width;
        final double bigHeight = big.height;
        for (final List<Node> place : places)
        {
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE, minY = Double.MAX_VALUE,
              maxY = -Double.MAX_VALUE;
            int lowCeiling = 0;
            int narrow = 0;
            for (final Node node : place)
            {
                minX = Math.min(minX, node.x());
                maxX = Math.max(maxX, node.x());
                minZ = Math.min(minZ, node.z());
                maxZ = Math.max(maxZ, node.z());
                minY = Math.min(minY, node.feet());
                maxY = Math.max(maxY, node.feet());
                // Why the bigger box is not there: its height with the old width, its width with the old height
                final double ow = old.width / 2;
                if (!level.noBlockCollision(null, new AABB(node.x() - ow, node.feet() + 1.0e-3, node.z() - ow, node.x() + ow, node.feet() + bigHeight,
                  node.z() + ow)))
                {
                    lowCeiling++;
                }
                final double bw = bigWidth / 2;
                if (!level.noBlockCollision(null, new AABB(node.x() - bw, node.feet() + 1.0e-3, node.z() - bw, node.x() + bw, node.feet() + old.height,
                  node.z() + bw)))
                {
                    narrow++;
                }
            }
            final String why = lowCeiling * 2 >= place.size() && narrow * 2 >= place.size() ? "plafond trop bas et passage trop étroit"
              : lowCeiling * 2 >= place.size() ? "plafond trop bas (moins de " + fmt(bigHeight) + " blocs)"
              : narrow * 2 >= place.size() ? "passage trop étroit (moins de " + fmt(bigWidth) + " blocs)"
              : "seul accès trop bas ou trop étroit (l'endroit lui-même a la place)";
            out.append(String.format(Locale.ROOT, "  - %.0f blocs², x %.1f à %.1f, z %.1f à %.1f, pieds y %.1f à %.1f : %s%n", place.size() * GRID * GRID,
              minX, maxX, minZ, maxZ, minY, maxY, why));
        }
        if (places.isEmpty())
        {
            out.append("  rien de perdu\n");
        }
        // The doorways: lost spots of a real place (4 blocks² and more) within a block of where the giant goes
        final List<Node> doors = new ArrayList<>();
        for (final List<Node> place : places)
        {
            if (place.size() >= 16)
            {
                place.stream().filter(node -> atTheDoor(big, node)).forEach(doors::add);
            }
        }
        final Set<Long> doorKeys = new HashSet<>();
        doors.forEach(node -> doorKeys.add(node.key()));
        final List<List<Node>> doorways = new ArrayList<>();
        final Set<Long> taken = new HashSet<>();
        for (final Node start : doors)
        {
            if (!taken.add(start.key()))
            {
                continue;
            }
            final List<Node> doorway = new ArrayList<>();
            final ArrayDeque<Node> queue = new ArrayDeque<>(List.of(start));
            while (!queue.isEmpty())
            {
                final Node node = queue.poll();
                doorway.add(node);
                for (final Node other : doors)
                {
                    if (!taken.contains(other.key()) && Math.abs(other.ix() - node.ix()) <= 2 && Math.abs(other.iz() - node.iz()) <= 2
                      && Math.abs(other.feet() - node.feet()) <= JUMP + 0.01)
                    {
                        taken.add(other.key());
                        queue.add(other);
                    }
                }
            }
            doorways.add(doorway);
        }
        doorways.sort(Comparator.comparingInt((List<Node> d) -> d.size()).reversed());
        if (!doorways.isEmpty())
        {
            out.append("  passages où le géant s'arrête (l'endroit où il ne passe plus, à moins d'un bloc d'où il va) :\n");
        }
        for (final List<Node> doorway : doorways)
        {
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE, y = Double.MAX_VALUE;
            double lowest = Double.MAX_VALUE;
            int narrow = 0;
            for (final Node node : doorway)
            {
                minX = Math.min(minX, node.x());
                maxX = Math.max(maxX, node.x());
                minZ = Math.min(minZ, node.z());
                maxZ = Math.max(maxZ, node.z());
                y = Math.min(y, node.feet());
                lowest = Math.min(lowest, freeHeight(level, node.x(), node.feet(), node.z(), old.width, big.height));
                final double bw = big.width / 2;
                if (!level.noBlockCollision(null, new AABB(node.x() - bw, node.feet() + 1.0e-3, node.z() - bw, node.x() + bw, node.feet() + old.height,
                  node.z() + bw)))
                {
                    narrow++;
                }
            }
            final boolean low = lowest < big.height - 1.0e-3;
            final String why = low && narrow > 0 ? String.format(Locale.ROOT, "plafond à %.2f et trop étroit", lowest)
              : low ? String.format(Locale.ROOT, "plafond à %.2f blocs", lowest) : narrow > 0 ? String.format(Locale.ROOT, "moins de %.2f bloc de large", big.width) : "marche ou saut trop haut pour sa boîte";
            out.append(String.format(Locale.ROOT, "    · x %.1f à %.1f, z %.1f à %.1f, pieds y %.1f : %s%n", minX, maxX, minZ, maxZ, y, why));
        }
        // The Rage's pedestals: the size the giant reaches there
        for (final ArenaDefinition.Pedestal pedestal : arena.pedestals())
        {
            if (!pedestal.type().equals("bonus_gros"))
            {
                continue;
            }
            final BlockPos at = pedestal.pos().above();
            final double free = freeHeight(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, BASE_WIDTH * survey.newSize, BASE_HEIGHT * survey.newSize);
            final double size = RageScale.target(survey.newSize, free, BASE_HEIGHT);
            out.append(String.format(Locale.ROOT, "  socle de gros bonus %s : taille %.2f au ramassage (%.1f blocs libres au-dessus)%n", at.toShortString(), size,
              free));
        }
        out.append('\n');
        writeCsv(server, arena, old, big);
        survey.say.accept(String.format(Locale.ROOT, "Gabarit %s : %.0f blocs² perdus, %d endroit(s)", arena.id(), lost.size() * GRID * GRID, places.size()));
    }

    private static long column(final int ix, final int iz)
    {
        return ((long) ix << 32) ^ (iz & 0xFFFFFFFFL);
    }

    /** The bigger box reached this spot, at about the same height (its feet may settle a little differently). */
    /**
     * The bigger box reached this spot: the same column or the next one (half a block: a wider box keeps its centre a
     * little further from the walls, 0.21 block more at 2.2), at about the same height (its feet may settle differently).
     */
    private static boolean reachedNear(final Flood big, final Node node)
    {
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                for (int d = -8; d <= 8; d++)
                {
                    if (big.seen.containsKey(new Node(node.ix() + dx, node.iz() + dz, node.feet() + d / 16.0).key()))
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A lost spot right next to (within a block of) where the bigger box goes: the doorway it cannot take. */
    private static boolean atTheDoor(final Flood big, final Node node)
    {
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int d = -20; d <= 20; d++)
                {
                    if (big.seen.containsKey(new Node(node.ix() + dx, node.iz() + dz, node.feet() + d / 16.0).key()))
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** As {@code ArenaBonuses.freeHeight}, from a position rather than a player. */
    private static double freeHeight(final ServerLevel level, final double x, final double feet, final double z, final double width, final double height)
    {
        final AABB column = new AABB(x - width / 2, feet, z - width / 2, x + width / 2, feet + height + RageScale.MARGIN + 0.1, z + width / 2);
        double free = height + RageScale.MARGIN + 0.1;
        for (final VoxelShape shape : level.getBlockCollisions(null, column))
        {
            for (final AABB part : shape.toAabbs())
            {
                if (part.maxY > feet + 1.0e-4)
                {
                    free = Math.min(free, Math.max(0, part.minY - feet));
                }
            }
        }
        return free;
    }

    private static void writeCsv(final MinecraftServer server, final ArenaDefinition arena, final Flood old, final Flood big)
    {
        final StringBuilder csv = new StringBuilder("x;z;pieds;ancien;nouveau\n");
        final Set<Long> keys = new HashSet<>(old.seen.keySet());
        keys.addAll(big.seen.keySet());
        for (final Long key : keys)
        {
            final Node node = old.seen.containsKey(key) ? old.seen.get(key) : big.seen.get(key);
            csv.append(String.format(Locale.ROOT, "%.1f;%.1f;%.2f;%d;%d%n", node.x(), node.z(), node.feet(), old.seen.containsKey(key) ? 1 : 0,
              reachedNear(big, node) ? 1 : 0));
        }
        write(server, "gabarit-geant-" + arena.id() + ".csv", csv.toString());
    }

    private static void finish(final MinecraftServer server, final Survey survey)
    {
        running = null;
        final Path path = write(server, "gabarit-geant.txt", survey.report.toString());
        InterregneMod.LOGGER.info("Gabarit du géant :\n{}", survey.report);
        survey.say.accept("Gabarit du géant fini : " + path);
    }

    private static Path write(final MinecraftServer server, final String name, final String text)
    {
        final Path path = server.getServerDirectory().resolve("interregne").resolve(name);
        try
        {
            Files.createDirectories(path.getParent());
            Files.writeString(path, text, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Gabarit du géant : {} impossible à écrire", path, e);
        }
        return path;
    }

    private static String fmt(final double value)
    {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
