package fr.kodistan.interregne.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * /arene verifier: checks every position of an arena file against the placed arena (mod/docs/mode-pvp.md, 3.9).
 */
public final class ArenaVerifier
{
    /** A pedestal this close to a portal entry or a kept command block would set it off when picked up. */
    public static final double PEDESTAL_CLEARANCE = 3;

    private ArenaVerifier()
    {
    }

    /** The faulty positions, in French, or an empty list. */
    public static List<String> check(final ServerLevel level, final ArenaDefinition arena)
    {
        final List<String> problems = new ArrayList<>();
        if (!arena.openable())
        {
            problems.add(arena.active() ? "il faut 4 apparitions, une par côté (est, ouest, nord, sud)" : "arène inactive (\"active\": false)");
        }
        for (final ArenaDefinition.Placement spawn : arena.spawns())
        {
            standing(level, spawn.pos(), "apparition " + spawn.side(), problems);
        }
        final Set<String> counterSides = new HashSet<>();
        for (final ArenaDefinition.Placement counter : arena.counters())
        {
            standing(level, counter.pos(), "guichet " + counter.side(), problems);
            counterSides.add(counter.side());
        }
        if (arena.active() && counterSides.size() < 4)
        {
            problems.add("il faut 4 guichets, un par côté");
        }

        final List<AABB> keep = new ArrayList<>();
        for (final ArenaImporter.CommandLine line : ArenaImporter.commands(level.getServer(), arena))
        {
            if (line.verdict().kept())
            {
                keep.add(new AABB(line.pos()));
                if (line.verdict().teleport())
                {
                    keep.addAll(line.verdict().triggers());
                }
            }
        }
        for (final ArenaDefinition.Pedestal pedestal : arena.pedestals())
        {
            final BlockPos pos = pedestal.pos();
            final String what = "socle " + pedestal.type() + " " + format(pos);
            if (!level.getBlockState(pos).isAir())
            {
                problems.add(what + " : pas un bloc d'air (" + level.getBlockState(pos).getBlock().getName().getString() + ")");
            }
            if (!sturdy(level, pos.below()))
            {
                problems.add(what + " : rien de plein dessous");
            }
            final Vec3 centre = Vec3.atCenterOf(pos);
            for (final AABB zone : keep)
            {
                final double distance = distance(zone, centre);
                if (distance < PEDESTAL_CLEARANCE)
                {
                    problems.add(String.format("%s : à %.1f bloc(s) d'un portail ou d'un bloc de commande (%d %d %d)", what, distance,
                      (int) Math.floor(zone.minX), (int) Math.floor(zone.minY), (int) Math.floor(zone.minZ)));
                    break;
                }
            }
        }
        for (final BlockPos drop : arena.dropZones())
        {
            for (int y = drop.getY(); y < level.getMaxBuildHeight(); y++)
            {
                final BlockPos above = new BlockPos(drop.getX(), y, drop.getZ());
                if (!free(level, above))
                {
                    problems.add("zone de largage " + format(drop) + " : ciel bouché en Y" + y);
                    break;
                }
            }
        }
        if (arena.box().isInside(arena.deathViewOrDefault()))
        {
            problems.add("point de vue des morts " + format(arena.deathViewOrDefault()) + " dans la boîte : les tirs y toucheraient les morts");
        }
        checkTraps(level, arena, ArenaLayouts.get(arena), problems);
        return problems;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Traps (mod/docs/arenes-gameplay.md, 4.4)

    /**
     * The traps of a layout: a faulty {@code gimmick.pieges} (which leaves the arena with no trap at all, said only in the
     * log), then for each trap a console block at each of its consoles and its consoles and volume in the arena's box.
     */
    public static void checkTraps(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<String> problems)
    {
        final List<ArenaTraps.Trap> traps;
        try
        {
            traps = ArenaTraps.parse(layout);
        }
        catch (final IllegalArgumentException e)
        {
            problems.add("pièges : " + e.getMessage() + " (aucun piège ne serait actif)");
            return;
        }
        for (final ArenaTraps.Trap trap : traps)
        {
            final String what = "piège « " + trap.id() + " »";
            for (final BlockPos console : trap.consoles())
            {
                if (!arena.box().isInside(console))
                {
                    problems.add(what + " : la console " + format(console) + " est hors de la boîte de l'arène");
                }
                final BlockState state = level.getBlockState(console);
                if (!state.is(ArenaTrapParts.CONSOLE.get()))
                {
                    problems.add(what + " : pas de console en " + format(console) + " (" + state.getBlock().getName().getString() + ")");
                }
            }
            if (!arena.box().isInside(trap.volume().minX(), trap.volume().minY(), trap.volume().minZ())
              || !arena.box().isInside(trap.volume().maxX(), trap.volume().maxY(), trap.volume().maxZ()))
            {
                problems.add(what + " : le volume " + trap.volume() + " déborde de la boîte de l'arène");
            }
        }
    }

    private static void standing(final ServerLevel level, final BlockPos pos, final String what, final List<String> problems)
    {
        if (!sturdy(level, pos.below()))
        {
            problems.add(what + " " + format(pos) + " : pas de bloc plein dessous");
        }
        if (!free(level, pos) || !free(level, pos.above()))
        {
            problems.add(what + " " + format(pos) + " : pas 2 blocs libres au-dessus du sol");
        }
    }

    private static boolean sturdy(final ServerLevel level, final BlockPos pos)
    {
        return level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean free(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static double distance(final AABB box, final Vec3 point)
    {
        final double dx = Math.max(Math.max(box.minX - point.x, 0), point.x - box.maxX);
        final double dy = Math.max(Math.max(box.minY - point.y, 0), point.y - box.maxY);
        final double dz = Math.max(Math.max(box.minZ - point.z, 0), point.z - box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static String format(final BlockPos pos)
    {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
