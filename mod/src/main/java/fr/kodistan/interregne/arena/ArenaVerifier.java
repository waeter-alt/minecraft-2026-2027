package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.gimmick.PiegePresses;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
        checkDropZones(level, arena, ArenaLayouts.get(arena), problems);
        if (arena.box().isInside(arena.deathViewOrDefault()))
        {
            problems.add("point de vue des morts " + format(arena.deathViewOrDefault()) + " dans la boîte : les tirs y toucheraient les morts");
        }
        checkTraps(level, arena, ArenaLayouts.get(arena), problems);
        checkSafeZones(level, arena, ArenaLayouts.get(arena), problems);
        return problems;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Airdrop zones

    /**
     * The zones of {@code zonesLargage}. In an open arena the crate comes from the sky: nothing above. In a closed one
     * the chest rises from the floor (retours 3), and nothing is asked of the sky: something full underneath, two cells
     * free (water counts as free, the chest has no weight), and no trap there.
     */
    public static void checkDropZones(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout,
      final List<String> problems)
    {
        for (final BlockPos drop : arena.dropZones())
        {
            final String what = "zone de largage " + format(drop);
            if (arena.kind() == ArenaDefinition.Kind.OUVERTE)
            {
                for (int y = drop.getY(); y < level.getMaxBuildHeight(); y++)
                {
                    if (!free(level, new BlockPos(drop.getX(), y, drop.getZ())))
                    {
                        problems.add(what + " : ciel bouché en Y" + y);
                        break;
                    }
                }
                continue;
            }
            if (!sturdy(level, drop.below()))
            {
                problems.add(what + " : pas de bloc plein dessous");
            }
            if (!roomForChest(level, drop) || !roomForChest(level, drop.above()))
            {
                problems.add(what + " : pas 2 cases libres au-dessus du sol");
            }
            final String trap = trapAt(layout, drop);
            if (trap != null)
            {
                problems.add(what + " : sur " + trap);
            }
        }
    }

    private static boolean roomForChest(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty()
          && (state.getFluidState().isEmpty() || state.getFluidState().is(FluidTags.WATER));
    }

    /** The trap, press or arc slab of the layout a chest at {@code pos} would sit on or in, null without one. */
    private static String trapAt(final ArenaLayout layout, final BlockPos pos)
    {
        try
        {
            for (final ArenaTraps.Trap trap : ArenaTraps.parse(layout))
            {
                if (trap.volume().isInside(pos) || (trap.floor() != null && trap.floor().isInside(pos.below())))
                {
                    return "le piège « " + trap.id() + " »";
                }
            }
            final ArenaLayout.Gimmick gimmick = layout.gimmick();
            if (gimmick == null)
            {
                return null;
            }
            for (final PiegePresses.Press press : PiegePresses.parse(gimmick))
            {
                if (pos.getX() >= press.minX() && pos.getX() <= press.maxX() && pos.getZ() >= press.minZ() && pos.getZ() <= press.maxZ()
                  && pos.getY() >= press.low() - 1 && pos.getY() <= press.rest())
                {
                    return "la presse « " + press.id() + " »";
                }
            }
            if (gimmick.has("dallesArc"))
            {
                for (final BlockPos slab : gimmick.positions("dallesArc"))
                {
                    if (slab.getX() == pos.getX() && slab.getZ() == pos.getZ() && Math.abs(slab.getY() - pos.getY()) <= 1)
                    {
                        return "la dalle à arc " + format(slab);
                    }
                }
            }
        }
        catch (final IllegalArgumentException e)
        {
            // checkTraps and the gimmick say what is wrong with the file
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Safe zones and launchpads (mod/docs/arenes-gameplay.md, 3.6)

    /**
     * The safe zones and launchpads of a layout: one zone a side, spawn and counter inside their side's zone, the way
     * out outside, each pad's landing in the arena on something to stand on (or in water 3 deep), a free sky along each
     * arc (a free column for a drop), and nothing to climb or hook onto within {@link #ZONE_CLEARANCE} blocks of a zone.
     * An arena whose file has no safe zones is not asked for them (the lots 1 to 4 arenas, until rebuilt).
     */
    public static void checkSafeZones(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<String> problems)
    {
        final List<ArenaLayout.SafeZone> zones = layout.safeZones();
        if (!zones.isEmpty() && zones.size() != ArenaDefinition.SIDES.size())
        {
            problems.add("il faut 4 zones sûres, une par côté (" + zones.size() + " déclarée(s))");
        }
        for (final ArenaLayout.SafeZone zone : zones)
        {
            final String what = "zone sûre " + zone.side();
            for (final ArenaDefinition.Placement spawn : arena.spawns())
            {
                if (spawn.side().equals(zone.side()) && !zone.contains(spawn.pos()))
                {
                    problems.add(what + " : l'apparition " + format(spawn.pos()) + " n'est pas dedans");
                }
            }
            for (final ArenaDefinition.Placement counter : arena.counters())
            {
                if (counter.side().equals(zone.side()) && !zone.contains(counter.pos()))
                {
                    problems.add(what + " : le guichet " + format(counter.pos()) + " n'est pas dedans");
                }
            }
            if (layout.zoneAt(Vec3.atBottomCenterOf(zone.exit())) != null)
            {
                problems.add(what + " : la sortie " + format(zone.exit()) + " est dans une zone sûre");
            }
            if (!arena.box().isInside(zone.exit()))
            {
                problems.add(what + " : la sortie " + format(zone.exit()) + " est hors de la boîte de l'arène");
            }
            if (!zone.contains(zone.pad()))
            {
                problems.add(what + " : le tremplin " + format(zone.pad()) + " n'est pas dedans");
            }
            checkPad(level, arena, layout, new ArenaLaunch.Pad(zone.pad(), zone.type(), zone.landing(), zone.apex(), zone), what, problems);
            checkClearance(level, layout, zone, what, problems);
        }
        for (final ArenaLayout.Launchpad pad : layout.launchpads())
        {
            checkPad(level, arena, layout, new ArenaLaunch.Pad(pad.pos(), pad.type(), pad.landing(), pad.apex(), null), "tremplin " + format(pad.pos()),
              problems);
        }
    }

    /** Nothing to climb or hook onto this close to a zone: one would get onto the balcony from the arena. */
    public static final int ZONE_CLEARANCE = 6;

    private static final TagKey<Block> ANCHORS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("donjon", "ancrages"));

    private static void checkPad(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final ArenaLaunch.Pad pad,
      final String what, final List<String> problems)
    {
        final BlockPos landing = pad.landing();
        if (!arena.box().isInside(landing))
        {
            problems.add(what + " : l'atterrissage " + format(landing) + " est hors de la boîte de l'arène");
        }
        if (layout.zoneAt(Vec3.atBottomCenterOf(landing)) != null)
        {
            problems.add(what + " : l'atterrissage " + format(landing) + " est dans une zone sûre");
        }
        final boolean water = deepWater(level, landing);
        if (!water)
        {
            if (!sturdy(level, landing.below()))
            {
                problems.add(what + " : l'atterrissage " + format(landing) + " n'a ni bloc plein dessous ni 3 blocs d'eau");
            }
            if (!free(level, landing) || !free(level, landing.above()))
            {
                problems.add(what + " : l'atterrissage " + format(landing) + " n'a pas 2 blocs libres");
            }
        }
        if (pad.type() == ArenaLayout.Exit.DROP)
        {
            for (int y = pad.pos().getY(); y > landing.getY(); y--)
            {
                final BlockPos column = new BlockPos(pad.pos().getX(), y, pad.pos().getZ());
                if (!free(level, column))
                {
                    problems.add(what + " : la chute est bouchée en " + format(column));
                    break;
                }
            }
            return;
        }
        if (!level.getBlockState(pad.pos()).is(ArenaSafeZoneParts.LAUNCHPAD.get()))
        {
            problems.add(what + " : pas de bloc de tremplin en " + format(pad.pos()) + " (" + level.getBlockState(pad.pos()).getBlock().getName().getString() + ")");
        }
        final Vec3 from = ArenaLaunch.standOn(level, pad.pos());
        final LaunchArc.Solution arc = ArenaLaunch.arc(level, from, landing, pad.apex());
        if (arc.capped())
        {
            problems.add(what + " : atterrissage " + format(landing) + " trop loin, le saut tomberait court");
        }
        final double[][] path = LaunchArc.path(from.x, from.y, from.z, arc);
        // Out of the box is a death (ArenaBounds): a pad must never throw anyone there
        for (final double[] p : path)
        {
            if (ArenaBounds.out(arena, p[0], p[1], p[2]))
            {
                problems.add(String.format(java.util.Locale.ROOT, "%s : l'arc vers %s sort de l'arène vers %.1f %.1f %.1f, ce qui tue", what,
                  format(landing), p[0], p[1], p[2]));
                break;
            }
        }
        // The first point stands on the pad, the last ones come down onto the landing: in between, the player's box is free
        for (int i = 1; i < path.length - 1; i++)
        {
            final double[] p = path[i];
            final AABB body = new AABB(p[0] - 0.3, p[1] + 0.01, p[2] - 0.3, p[0] + 0.3, p[1] + 1.8, p[2] + 0.3);
            if (!level.noCollision(body))
            {
                problems.add(String.format(java.util.Locale.ROOT, "%s : l'arc vers %s heurte un bloc vers %.1f %.1f %.1f (tick %d)", what, format(landing),
                  p[0], p[1], p[2], i));
                break;
            }
        }
    }

    private static boolean deepWater(final ServerLevel level, final BlockPos pos)
    {
        for (int down = 0; down < 3; down++)
        {
            if (!level.getFluidState(pos.below(down)).is(FluidTags.WATER))
            {
                return false;
            }
        }
        return true;
    }

    private static void checkClearance(final ServerLevel level, final ArenaLayout layout, final ArenaLayout.SafeZone zone, final String what,
      final List<String> problems)
    {
        final BoundingBox box = zone.box();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = box.minX() - ZONE_CLEARANCE; x <= box.maxX() + ZONE_CLEARANCE; x++)
        {
            for (int y = box.minY() - ZONE_CLEARANCE; y <= box.maxY() + ZONE_CLEARANCE; y++)
            {
                for (int z = box.minZ() - ZONE_CLEARANCE; z <= box.maxZ() + ZONE_CLEARANCE; z++)
                {
                    pos.set(x, y, z);
                    if (box.isInside(pos))
                    {
                        continue;
                    }
                    final BlockState state = level.getBlockState(pos);
                    if (state.is(BlockTags.CLIMBABLE) || state.is(ANCHORS))
                    {
                        problems.add(what + " : " + state.getBlock().getName().getString() + " en " + format(pos) + ", à moins de "
                          + ZONE_CLEARANCE + " blocs : on y monterait depuis l'arène");
                        return;
                    }
                }
            }
        }
        for (final BlockPos anchor : layout.anchors())
        {
            if (distance(new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1), Vec3.atCenterOf(anchor))
              < ZONE_CLEARANCE)
            {
                problems.add(what + " : l'ancrage " + format(anchor) + " est à moins de " + ZONE_CLEARANCE + " blocs");
            }
        }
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
