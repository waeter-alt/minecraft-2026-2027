package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Scenario {@code tuto-monde}, for {@code tools/tuto_world.sh}: on the fresh flat world, the spawn is set at the
 * centre of a free 64 x 64 ground (checked), exactly (spawn radius 0), so the new player arrives next to room for his
 * colony. Nothing else is touched: no colony, no player.
 */
final class TutoMonde implements ScenarioRunner.WithoutColony
{
    static final int SIDE = 64;

    private final List<String> lines = new ArrayList<>();

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), "gamerule spawnRadius 0");
        final BlockPos shared = level.getSharedSpawnPos();
        final int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, shared.getX(), shared.getZ());
        // A new world gets its first Marché impérial just east of the spawn (ImperialMarketSeed): the free ground is
        // looked for around it, the nearest first
        final int[][] offsets = {{0, 0}, {-48, 0}, {0, -48}, {0, 48}, {-48, -48}, {-48, 48}, {-96, 0}};
        BlockPos spawn = null;
        String last = "";
        for (final int[] offset : offsets)
        {
            final int cx = (shared.getX() + offset[0] >> 4 << 4) + 8;
            final int cz = (shared.getZ() + offset[1] >> 4 << 4) + 8;
            final String obstacle = obstacle(level, cx, cz, ground);
            if (obstacle == null)
            {
                spawn = new BlockPos(cx, ground, cz);
                break;
            }
            last = obstacle;
        }
        if (spawn == null)
        {
            lines.add("FAIL aucun terrain libre de " + SIDE + "x" + SIDE + " près de " + shared.toShortString() + " : " + last);
            return lines;
        }
        level.setDefaultSpawnPos(spawn, 0.0F);
        lines.add("PASS terrain libre " + SIDE + "x" + SIDE + " autour de " + spawn.toShortString() + " : sol plat d'herbe en Y " + (ground - 1)
                    + ", rien de posé (apparition d'origine " + shared.toShortString() + ")");
        final boolean ok = level.getSharedSpawnPos().equals(spawn) && IColonyManager.getInstance().getAllColonies().isEmpty();
        lines.add((ok ? "PASS " : "FAIL ") + "point d'apparition fixé en " + level.getSharedSpawnPos().toShortString() + " (rayon 0), "
                    + IColonyManager.getInstance().getAllColonies().size() + " colonie(s), " + server.getPlayerList().getPlayerCount() + " joueur(s)");
        return lines;
    }

    /**
     * What spoils the square of this centre (a column off the ground level, or not grass), null when it is free.
     */
    @Nullable
    private static String obstacle(final ServerLevel level, final int cx, final int cz, final int ground)
    {
        final int x0 = cx - SIDE / 2;
        final int z0 = cz - SIDE / 2;
        for (int x = x0; x < x0 + SIDE; x++)
        {
            for (int z = z0; z < z0 + SIDE; z++)
            {
                level.getChunk(x >> 4, z >> 4);
                final int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                final BlockPos below = new BlockPos(x, ground - 1, z);
                if (top != ground)
                {
                    return "en " + x + ", " + z + " : " + level.getBlockState(new BlockPos(x, top - 1, z)).getBlock().getName().getString();
                }
                if (!level.getBlockState(below).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))
                {
                    return "en " + x + ", " + z + " : pas d'herbe";
                }
            }
        }
        return null;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return true;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "apparition " + level.getSharedSpawnPos().toShortString();
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        return List.of();
    }
}
