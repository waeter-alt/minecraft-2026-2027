package fr.kodistan.interregne.cite.build;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Checks on the kit pieces Duncan criticised (conception B2b §5.2 to §5.4), run on the whole city in memory
 * ({@link CiteScene}): awnings that combine the sloped and the flat model, big banners with room around them, spouts with
 * or without their basin depending on what they pour into. Each check looks at the parts {@code parts} accepts (by job
 * name), so a test can hold one task's structures to the rule while the others are still being rebuilt.
 */
final class CiteKitChecks
{
    private CiteKitChecks()
    {
    }

    static boolean awning(final BlockState s)
    {
        return CiteChecks.blockId(s).startsWith("auvent_raye_");
    }

    static boolean flatAwning(final BlockState s)
    {
        return awning(s) && CiteChecks.blockId(s).endsWith("_droit");
    }

    /**
     * Every sloped awning has a flat one of the same height in one of the three cells in front of it (toward its
     * {@code facing}, the street) or the three behind it (the other side of a stall's ridge): no awning is all slope any
     * more (Duncan's point 17), and no sloped awning stands right behind another one facing the same way. Returns the faults, and counts the sloped awnings seen in {@code seen[0]}.
     */
    static List<String> auventsCombines(final CiteScene scene, final Predicate<String> parts, final int[] seen)
    {
        final List<String> problems = new ArrayList<>();
        for (final CiteScene.Part part : scene.parts)
        {
            if (!parts.test(part.job().name()))
            {
                continue;
            }
            part.canvas().forEach((x, y, z, s) -> {
                if (!awning(s) || flatAwning(s) || !s.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
                {
                    return;
                }
                seen[0]++;
                final Direction f = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
                final Direction side = f.getClockWise();
                boolean flat = false;
                for (final int along : new int[] {1, -1})
                {
                    for (int dl = -1; dl <= 1 && !flat; dl++)
                    {
                        final BlockState n = scene.drawnState(x + along * f.getStepX() + dl * side.getStepX(), y, z + along * f.getStepZ() + dl * side.getStepZ());
                        flat = n != null && flatAwning(n);
                    }
                }
                if (!flat && problems.size() < 40)
                {
                    problems.add(part.job().name() + ": sloped awning " + CiteChecks.blockId(s) + " at " + x + " " + y + " " + z + " facing " + f
                                   + " with no flat awning in front of it or behind it");
                }
                // A slope right behind another one facing the same way is a staircase of slopes, not one roof
                final BlockState ahead = scene.drawnState(x + f.getStepX(), y, z + f.getStepZ());
                if (ahead != null && awning(ahead) && !flatAwning(ahead) && ahead.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    && ahead.getValue(BlockStateProperties.HORIZONTAL_FACING) == f && problems.size() < 40)
                {
                    problems.add(part.job().name() + ": sloped awning " + CiteChecks.blockId(s) + " at " + x + " " + y + " " + z + " facing " + f
                                   + " with another sloped awning right in front of it");
                }
            });
        }
        return problems;
    }

    static boolean bigBanner(final BlockState s)
    {
        return "banniere_imperiale_grande".equals(CiteChecks.blockId(s));
    }

    /** Thin things laid flat on a wall that a banner may hang over: shutters, window boxes. */
    private static boolean flatOnTheWall(final BlockState s)
    {
        final String id = CiteChecks.blockId(s);
        return id.startsWith("volet") || id.startsWith("jardiniere") || s.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock;
    }

    /**
     * Every big imperial banner ({@code banniere_imperiale_grande}, 2 blocks wide and 3 high, anchored on its middle cell)
     * has a full wall behind its three rows, and the cells its model covers (the row above, the row below, the column on
     * each side) hold nothing but air, a shutter or a window box: the same rule as the front signs. Counts the banners in
     * {@code seen[0]}.
     */
    static List<String> bannieresDegagees(final CiteScene scene, final Predicate<String> parts, final int[] seen)
    {
        final List<String> problems = new ArrayList<>();
        for (final CiteScene.Part part : scene.parts)
        {
            if (!parts.test(part.job().name()))
            {
                continue;
            }
            part.canvas().forEach((x, y, z, s) -> {
                if (!bigBanner(s))
                {
                    return;
                }
                seen[0]++;
                final Direction out = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
                final Direction side = out.getClockWise();
                final List<String> wrong = new ArrayList<>();
                for (int dy = -1; dy <= 1; dy++)
                {
                    if (!scene.solid(x - out.getStepX(), y + dy, z - out.getStepZ()))
                    {
                        wrong.add("no wall behind row " + dy);
                    }
                    for (int dl = -1; dl <= 1; dl++)
                    {
                        if (dy == 0 && dl == 0)
                        {
                            continue;
                        }
                        final int cx = x + dl * side.getStepX();
                        final int cz = z + dl * side.getStepZ();
                        final BlockState n = scene.drawnState(cx, y + dy, cz);
                        final boolean empty = n == null ? !scene.solid(cx, y + dy, cz) : CiteChecks.countsAsAir(n) || flatOnTheWall(n);
                        if (!empty)
                        {
                            wrong.add((n == null ? "ground" : CiteChecks.blockId(n)) + " at " + cx + " " + (y + dy) + " " + cz);
                        }
                    }
                }
                if (!wrong.isEmpty() && problems.size() < 40)
                {
                    problems.add(part.job().name() + ": big banner at " + x + " " + y + " " + z + " facing " + out + ": " + String.join(", ", wrong));
                }
            });
        }
        return problems;
    }

    /**
     * Spouts: a {@code fontaine_bec_seul} pours into water (the cell under it), a {@code fontaine_bec} does not, its own
     * basin catching what it pours (Duncan's point 18). Counts the spouts without a basin in {@code seen[0]}, those with
     * one in {@code seen[1]}.
     */
    static List<String> becs(final CiteScene scene, final int[] seen)
    {
        final List<String> problems = new ArrayList<>();
        for (final CiteScene.Part part : scene.parts)
        {
            part.canvas().forEach((x, y, z, s) -> {
                final String id = CiteChecks.blockId(s);
                final boolean seul = "fontaine_bec_seul".equals(id);
                if (!seul && !"fontaine_bec".equals(id))
                {
                    return;
                }
                seen[seul ? 0 : 1]++;
                final boolean water = scene.fluid(x, y - 1, z);
                if (seul != water)
                {
                    problems.add(part.job().name() + ": " + id + " at " + x + " " + y + " " + z + (seul ? " pours into no water" : " pours into water: it needs no basin"));
                }
            });
        }
        return problems;
    }
}
