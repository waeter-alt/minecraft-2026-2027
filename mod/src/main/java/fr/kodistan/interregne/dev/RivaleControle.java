package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Whether the tutorial's rival town stands right: its four buildings on level ground joined to what is around, none touching
 * another, a whole wall with its gate, and every hut within a walk from outside ({@link RivaleSites}, GameTests).
 */
public final class RivaleControle
{
    private RivaleControle()
    {
    }

    static int[] cote(final BlockPos c, final WallTrace.Point p)
    {
        final int dx = p.x() - c.getX();
        final int dz = p.z() - c.getZ();
        return Math.abs(dx) > Math.abs(dz) ? new int[] {Integer.signum(dx), 0} : new int[] {0, Integer.signum(dz)};
    }

    /** Everything wrong with a rival town just built; empty when it is right. */
    public static List<String> defauts(final ServerLevel level, final IColony rival)
    {
        final List<String> out = new ArrayList<>();
        final List<IBuilding> batiments = new ArrayList<>(rival.getBuildingManager().getBuildings().values());
        if (batiments.size() != 4)
        {
            out.add(batiments.size() + " bâtiments au lieu de 4");
        }
        final IBuilding hotel = rival.getBuildingManager().getTownHall();
        final BlockPos c = rival.getCenter();
        // The ground wished for: where most columns inside the town stand
        final Map<Integer, Integer> compte = new java.util.HashMap<>();
        for (int dx = -40; dx <= 40; dx += 2)
        {
            for (int dz = -40; dz <= 40; dz += 2)
            {
                compte.merge(sol(level, c.getX() + dx, c.getZ() + dz), 1, Integer::sum);
            }
        }
        final int sol = compte.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        for (int i = 0; i < batiments.size(); i++)
        {
            final IBuilding b = batiments.get(i);
            final String nom = b.getSchematicName();
            if (b.getBuildingLevel() < (b == hotel ? 2 : 1))
            {
                out.add(nom + " au niveau " + b.getBuildingLevel());
            }
            final BlockPos p = b.getCorners().getA();
            final BlockPos q = b.getCorners().getB();
            int bas = 0;
            int haut = 0;
            for (int x = p.getX() - 3; x <= q.getX() + 3; x++)
            {
                for (int z = p.getZ() - 3; z <= q.getZ() + 3; z++)
                {
                    if (x >= p.getX() && x <= q.getX() && z >= p.getZ() && z <= q.getZ())
                    {
                        continue;
                    }
                    final int ecart = sol(level, x, z) - (p.getY() + plancher(b));
                    bas += ecart < -1 ? 1 : 0;
                    haut += ecart > 1 ? 1 : 0;
                }
            }
            if (bas > 0 || haut > 0)
            {
                out.add(nom + " : autour, " + bas + " colonnes plus basses et " + haut + " plus hautes que son sol");
            }
            for (int j = i + 1; j < batiments.size(); j++)
            {
                final BlockPos r = batiments.get(j).getCorners().getA();
                final BlockPos s = batiments.get(j).getCorners().getB();
                if (p.getX() - 1 <= s.getX() && r.getX() - 1 <= q.getX() && p.getZ() - 1 <= s.getZ() && r.getZ() - 1 <= q.getZ())
                {
                    out.add(nom + " touche " + batiments.get(j).getSchematicName());
                }
            }
        }
        final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(rival);
        if (mur == null || mur.gates().isEmpty())
        {
            out.add(mur == null ? "pas de muraille" : "muraille sans porte");
            return out;
        }
        int trous = 0;
        final Set<Long> sousLeMur = new HashSet<>();
        for (final long serre : mur.placed())
        {
            sousLeMur.add(WallRegistry.cell(BlockPos.getX(serre), BlockPos.getZ(serre)));
            trous += level.getBlockState(BlockPos.of(serre)).isAir() ? 1 : 0;
        }
        if (trous * 50 > mur.placed().length)
        {
            out.add("muraille trouée : " + trous + " blocs absents sur " + mur.placed().length);
        }
        final WallTrace.Point g = mur.gates().getFirst();
        final int[] f = cote(c, g);
        int accidents = 0;
        final Map<Integer, String> exemples = new java.util.TreeMap<>();
        final int mx = (int) Math.round(mur.points().stream().mapToInt(WallTrace.Point::x).average().orElse(c.getX()));
        final int mz = (int) Math.round(mur.points().stream().mapToInt(WallTrace.Point::z).average().orElse(c.getZ()));
        final int r = mur.points().stream().mapToInt(p -> Math.abs(p.x() - mx)).max().orElse(0) - 4;
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int x = mx + dx;
                final int z = mz + dz;
                if (Math.abs(dx) + Math.abs(dz) <= r * 3 / 2 - 4 && !sousLeMur.contains(WallRegistry.cell(x, z)) && batiments.stream().noneMatch(b -> dedans(b, x, z))
                      && Math.abs(sol(level, x, z) - sol) > 1)
                {
                    accidents++;
                    exemples.put(sol(level, x, z), x + " " + z);
                }
            }
        }
        if (accidents > 0)
        {
            out.add(accidents + " colonnes en trou ou en butte dans l'enceinte (sol " + sol + ", hauteurs " + exemples + ")");
        }
        // From the first free place outside: a tree may stand on the one just in front
        Set<BlockPos> vus = Set.of();
        for (int k = 0; k <= 12 && vus.size() < 50; k++)
        {
            final int cote = (k + 1) / 2 * (k % 2 == 0 ? -1 : 1);
            final int x = g.x() + f[0] * 12 + f[1] * cote;
            final int z = g.z() + f[1] * 12 + f[0] * cote;
            vus = marche(level, new BlockPos(x, sol(level, x, z) + 1, z), c, r + 20);
        }
        final Set<BlockPos> atteintes = vus;
        for (final IBuilding b : batiments)
        {
            if (atteintes.stream().noneMatch(v -> v.distSqr(b.getPosition()) <= 9))
            {
                out.add(b.getSchematicName() + " inaccessible à pied depuis la porte (" + atteintes.size() + " places atteintes)");
            }
        }
        return out;
    }

    private static boolean dedans(final IBuilding b, final int x, final int z)
    {
        return x >= b.getCorners().getA().getX() && x <= b.getCorners().getB().getX() && z >= b.getCorners().getA().getZ() && z <= b.getCorners().getB().getZ();
    }

    /** From the bottom of its box to the ground it stands on. */
    private static int plancher(final IBuilding b)
    {
        final var plan = com.ldtteam.structurize.storage.StructurePacks.getBlueprint(b.getStructurePack(), b.getBlueprintPath().replaceAll("\\d*\\.blueprint$", "")
          + Math.max(1, b.getBuildingLevel()) + ".blueprint", true, b.getColony().getWorld().registryAccess());
        return plan == null ? 0 : b.getPosition().getY() - fr.kodistan.interregne.terrain.AncreSol.decalage(plan) - b.getCorners().getA().getY();
    }

    public static int sol(final ServerLevel level, final int x, final int z)
    {
        return Terrain.probe(level, x, z).ground();
    }

    /** Every place a player reaches on foot from here, a block up or down at a time, doors open. */
    private static Set<BlockPos> marche(final ServerLevel level, final BlockPos depart, final BlockPos centre, final int rayon)
    {
        final Set<BlockPos> vus = new HashSet<>();
        final Deque<BlockPos> file = new ArrayDeque<>();
        file.add(depart);
        vus.add(depart);
        while (!file.isEmpty())
        {
            final BlockPos p = file.poll();
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                for (int dy = 1; dy >= -1; dy--)
                {
                    final BlockPos q = p.relative(d).above(dy);
                    if (Math.abs(q.getX() - centre.getX()) <= rayon && Math.abs(q.getZ() - centre.getZ()) <= rayon && libre(level, q) && libre(level, q.above())
                          && !libre(level, q.below()) && (dy < 1 || libre(level, p.above(2))) && (dy > -1 || libre(level, q.above(2))) && vus.add(q))
                    {
                        file.add(q);
                    }
                }
            }
        }
        return vus;
    }

    private static boolean libre(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock || state.getCollisionShape(level, pos).isEmpty()
                 || state.getCollisionShape(level, pos).max(Direction.Axis.Y) < 0.2;
    }
}
