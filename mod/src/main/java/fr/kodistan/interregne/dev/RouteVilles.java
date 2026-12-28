package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.TerresRoutes;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Scenario {@code routes-villes}: on natural ground, three trade roads, then a town that grows over each of them, so that
 * the road pulls back, goes round and goes under. The world as it stands before the towns grow is copied to
 * {@code scenario/routes_avant}; the same poses, at a player's height, are written for both states.
 * Launched by {@code tools/routes_villes.sh}.
 */
final class RouteVilles implements ScenarioRunner.WithoutColony
{
    private static final String PACK = "Medieval Spruce";
    private static final String[] CAS = {"recul", "detour", "tunnel"};
    private static final int LONG = 400;
    private static final int TIMEOUT = 9000;

    private final List<String> lines = new ArrayList<>();
    private final List<String> avant = new ArrayList<>();
    private final List<String> apres = new ArrayList<>();
    private final IColony[][] villes = new IColony[3][3];
    private final BlockPos[] origines = new BlockPos[3];
    private final int[] routes = {-1, -1, -1};
    private final RoutePlan[] plans = new RoutePlan[3];
    private final List<IColony> voisines = new ArrayList<>();
    private int cas;
    private boolean grandies;
    private boolean lancee;
    private long depuis;
    /** When the road was first seen off the town. */
    private long partie = -1;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear",
          "gamerule doMobSpawning false", "gamerule doPatrolSpawning false", "gamerule doTraderSpawning false"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        TerritoireLisse.forcer(false);
        StructurePacks.waitUntilFinishedLoading();
        final var generateur = level.getChunkSource().getGenerator();
        final var hasard = level.getChunkSource().randomState();
        for (int i = 0; i < 3; i++)
        {
            // The gentlest and driest strip of this band, dry where the three towns stand
            double meilleur = Double.MAX_VALUE;
            for (int essai = 0; essai < 240 || essai < 1200 && origines[i] == null; essai++)
            {
                final int x = 600 + essai % 12 * 450;
                final int z = i * 5000 + essai % 240 / 12 * 200 + essai / 240 * 15000;
                int min = 999;
                int max = -999;
                int eau = 0;
                boolean villes = true;
                for (int dx = -64; dx <= LONG + 64 && villes; dx += 32)
                {
                    for (int dz = -32; dz <= 32; dz += 32)
                    {
                        final int h = generateur.getBaseHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, hasard);
                        min = Math.min(min, h);
                        max = Math.max(max, h);
                        final boolean mouille = h <= level.getSeaLevel();
                        eau += mouille ? 1 : 0;
                        villes &= !mouille || dx > 32 && dx < LONG / 2 - 48 || dx > LONG / 2 + 48 && dx < LONG - 80;
                    }
                }
                final double note = max - min + eau;
                if (villes && note < meilleur)
                {
                    meilleur = note;
                    origines[i] = new BlockPos(x, 0, z);
                }
            }
            if (origines[i] == null)
            {
                lines.add("FAIL aucun terrain sec pour " + CAS[i]);
                done = true;
            }
        }
        return lines;
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (done || tick % 20 != 0)
        {
            return;
        }
        if (cas >= 3)
        {
            if (!grandies)
            {
                copier(level);
                grandies = true;
                cas = 0;
                lancee = false;
                return;
            }
            done = true;
            return;
        }
        if (!lancee)
        {
            lancee = true;
            depuis = tick;
            if (grandies)
            {
                grandir(level);
            }
            else
            {
                tracer(level);
            }
            return;
        }
        if (tick - depuis > TIMEOUT)
        {
            lines.add("FAIL " + CAS[cas] + (grandies ? " : la route n'a pas quitté la ville" : " : route pas construite"));
            done = true;
            return;
        }
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        if (!grandies)
        {
            if (registry.roadCount() > cas && registry.standing(cas))
            {
                routes[cas] = cas;
                plans[cas] = registry.plan(cas);
                lines.add("PASS " + CAS[cas] + " : route de " + plans[cas].length() + " cellules en " + origines[cas].getX() + " " + origines[cas].getZ());
                cas++;
                lancee = false;
            }
            return;
        }
        final int ville = villes[cas][cas == 0 ? 1 : 2].getID();
        final int[][] cells = registry.cells(routes[cas]);
        for (int i = 0; i < cells[0].length; i++)
        {
            if (TerresRoutes.terres(level).de(cells[0][i], cells[1][i]) == ville)
            {
                return;
            }
        }
        // The ground is given back over the ticks that follow
        if (partie < depuis)
        {
            partie = tick;
        }
        if (tick - partie < 600)
        {
            return;
        }
        final RoutePlan plan = registry.plan(routes[cas]);
        final boolean tunnel = Stream.iterate(0, i -> i < plan.length(), i -> i + 1).anyMatch(i -> plan.mode[i] == RoutePlan.TUNNEL && TerresRoutes.terres(level).de(plan.x[i], plan.z[i]) == ville);
        lines.add((registry.standing(routes[cas]) && tunnel == (cas == 2) ? "PASS " : "FAIL ") + CAS[cas] + " : " + plan.length() + " cellules" + (tunnel ? ", sous la ville" : ""));
        cadrer(level, plan, ville);
        cas++;
        lancee = false;
    }

    private void tracer(final ServerLevel level)
    {
        final BlockPos o = origines[cas];
        forcer(level, o, 64);
        villes[cas][0] = fonder(level, CAS[cas] + " A", o, 1);
        villes[cas][1] = fonder(level, CAS[cas] + " B", o.offset(LONG, 0, 0), 1);
        AllianceRoad.start(level.getServer(), villes[cas][0], villes[cas][1]);
    }

    private void grandir(final ServerLevel level)
    {
        final BlockPos o = origines[cas];
        if (cas == 0)
        {
            terres(level, villes[0][1], 5);
            maisons(level, plans[0], plans[0].length() - 32);
            return;
        }
        final BlockPos m = o.offset(LONG / 2, 0, 0);
        if (cas == 2)
        {
            // Neighbours side by side north and south: no way round
            forcer(level, o.offset(LONG / 2, 0, 0), 420);
            for (int k = -2; k <= 2; k++)
            {
                if (k != 0)
                {
                    voisines.add(fonder(level, "Voisine " + (k + 3), m.offset(0, 0, 24 + k * 144), 4));
                }
            }
        }
        villes[cas][2] = fonder(level, CAS[cas] + " C", m.offset(0, 0, 24), cas == 2 ? 4 : 2);
        maisons(level, plans[cas], plans[cas].length() / 2);
    }

    /** Some houses either side of where the road ran, so the pictures show a town. */
    private static void maisons(final ServerLevel level, final RoutePlan route, final int cellule)
    {
        final BlockPos m = new BlockPos(route.x[cellule], 0, route.z[cellule]);
        final MinecraftServer server = level.getServer();
        int n = 1;
        for (final int[] d : new int[][] {{-20, -26}, {0, -28}, {18, -24}, {-22, 18}, {18, 18}})
        {
            final BlockPos p = sol(level, m.getX() + d[0], m.getZ() + d[1]);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
              "place template minecraft:village/plains/houses/plains_small_house_" + n++ + " " + p.getX() + " " + p.getY() + " " + p.getZ());
        }
    }

    private static void forcer(final ServerLevel level, final BlockPos o, final int demi)
    {
        final int x1 = demi > 64 ? o.getX() - 130 : o.getX() - 64;
        final int x2 = demi > 64 ? o.getX() + 130 : o.getX() + LONG + 64;
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++)
        {
            for (int cz = o.getZ() - demi >> 4; cz <= o.getZ() + demi >> 4; cz++)
            {
                level.setChunkForced(cx, cz, true);
            }
        }
    }

    private static BlockPos sol(final ServerLevel level, final int x, final int z)
    {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
    }

    private static IColony fonder(final ServerLevel level, final String nom, final BlockPos ou, final int rayon)
    {
        final BlockPos hall = sol(level, ou.getX(), ou.getZ());
        level.setBlock(hall.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(hall, ModBlocks.blockHutTownHall.defaultBlockState(), Block.UPDATE_ALL);
        final ServerPlayer owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "rv" + Math.abs(nom.hashCode() % 10000)));
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, level.getBlockState(hall), null, ItemStack.EMPTY);
        final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(hall);
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, owner, nom, PACK);
        ville.getBuildingManager().addNewBuilding(hut, level);
        terres(level, ville, rayon);
        return ville;
    }

    private static void terres(final ServerLevel level, final IColony ville, final int rayon)
    {
        ChunkDataHelper.staticClaimInRange((Colony) ville, false, ville.getCenter(), 14, level, true);
        ChunkDataHelper.staticClaimInRange((Colony) ville, true, ville.getCenter(), rayon, level, true);
    }

    /** The world as the server has it now, for the "before" pictures. */
    private void copier(final ServerLevel level)
    {
        level.getServer().saveEverything(true, true, true);
        final Path monde = level.getServer().getWorldPath(LevelResource.ROOT).normalize();
        final Path copie = Path.of("scenario", "routes_avant");
        try (Stream<Path> files = Files.walk(monde))
        {
            for (final Path file : (Iterable<Path>) files::iterator)
            {
                final Path vers = copie.resolve(monde.relativize(file).toString());
                if (Files.isDirectory(file))
                {
                    Files.createDirectories(vers);
                }
                else if (!file.endsWith("session.lock"))
                {
                    Files.copy(file, vers);
                }
            }
            lines.add("PASS monde d'avant copié");
        }
        catch (final IOException e)
        {
            lines.add("FAIL monde d'avant non copié : " + e);
        }
    }

    // --- Poses ---

    private void cadrer(final ServerLevel level, final RoutePlan plan, final int ville)
    {
        final RoutePlan vieux = plans[cas];
        int entree = -1;
        int sortie = -1;
        for (int i = 0; i < vieux.length(); i++)
        {
            if (TerresRoutes.terres(level).de(vieux.x[i], vieux.z[i]) == ville)
            {
                entree = entree < 0 ? i : entree;
                sortie = i;
            }
        }
        final String nom = CAS[cas];
        // Where the road met the town's border, from outside, then from inside, at the height of a player on the old road
        deux(nom + "-1-frontiere", oeil(vieux, entree - 14), oeil(vieux, entree + 10));
        deux(nom + "-2-dedans", oeil(vieux, entree + 22), oeil(vieux, entree - 4));
        deux(nom + "-3-coeur", oeil(vieux, (entree + sortie) / 2), oeil(vieux, (entree + sortie) / 2 + 12));
        final double[] haut = oeil(vieux, (entree + sortie) / 2);
        deux(nom + "-9-ciel", new double[] {haut[0], haut[1] + (cas == 0 ? 60 : 120), haut[2] + 40}, haut);
        int quitte = -1;
        int premier = -1;
        int milieu = -1;
        for (int i = 0; i < plan.length(); i++)
        {
            if (quitte < 0 && i < vieux.length() && (plan.x[i] != vieux.x[i] || plan.z[i] != vieux.z[i] || plan.y[i] != vieux.y[i]))
            {
                quitte = i;
            }
            if (plan.mode[i] == RoutePlan.TUNNEL && TerresRoutes.terres(level).de(plan.x[i], plan.z[i]) == ville)
            {
                premier = premier < 0 ? i : premier;
                milieu = i;
            }
        }
        if (cas > 0 && quitte >= 0)
        {
            apres.add(pose(nom + "-4-depart", oeil(plan, quitte - 10), oeil(plan, quitte + 10)));
        }
        if (cas == 2 && premier >= 0)
        {
            int bouche = premier;
            while (bouche > 0 && plan.mode[bouche - 1] == RoutePlan.TUNNEL)
            {
                bouche--;
            }
            apres.add(pose(nom + "-5-bouche", oeil(plan, bouche - 12), oeil(plan, bouche + 6)));
            apres.add(pose(nom + "-6-interieur", oeil(plan, (premier + milieu) / 2), oeil(plan, (premier + milieu) / 2 + 12)));
        }
        else if (cas == 1)
        {
            final int m = plan.length() / 2;
            apres.add(pose(nom + "-5-detour", oeil(plan, m), oeil(plan, m + 12)));
        }
    }

    private void deux(final String nom, final double[] oeil, final double[] vise)
    {
        avant.add(pose(nom, oeil, vise));
        apres.add(pose(nom, oeil, vise));
    }

    private static double[] oeil(final RoutePlan plan, final int cellule)
    {
        final int i = Math.clamp(cellule, 0, plan.length() - 1);
        return new double[] {plan.x[i] + 0.5, plan.y[i] + 2.62, plan.z[i] + 0.5};
    }

    private static String pose(final String nom, final double[] oeil, final double[] vise)
    {
        final double dx = vise[0] - oeil[0];
        final double dy = vise[1] - oeil[1];
        final double dz = vise[2] - oeil[2];
        return String.format(Locale.ROOT, "rv-%s %.1f %.2f %.1f %.1f %.1f 6000", nom, oeil[0], oeil[1], oeil[2], Math.toDegrees(Math.atan2(-dx, dz)),
          Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz))));
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return (grandies ? "après " : "avant ") + (cas < 3 ? CAS[cas] : "");
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        try
        {
            Files.write(Path.of("scenario", "routes-avant-shots.txt"), avant);
            Files.write(Path.of("scenario", "routes-apres-shots.txt"), apres);
        }
        catch (final IOException e)
        {
            lines.add("FAIL poses non écrites : " + e);
        }
        lines.add((done && grandies && cas == 3 ? "PASS" : "FAIL") + " les trois routes sont passées");
        level.getServer().saveEverything(true, true, true);
        return lines;
    }
}
