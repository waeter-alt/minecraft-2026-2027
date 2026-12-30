package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.HandPath;
import fr.kodistan.interregne.routes.PathWork;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/**
 * No road enters a town but on the stretch from its border to its gate, whatever its kind: laid as the game lays it between
 * two towns, a third one standing right between them, then every block it changed on a town's land is judged.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteTerresTests
{
    private static final int TICKS = 6000;
    /** Half side of the walls. */
    private static final int MUR = 16;
    /** Across the road: its half width, its shoulders. */
    private static final int LARGEUR = 7;

    private enum Genre
    {
        ALLIANCE, GUERRE, IMPERIALE
    }

    private RouteTerresTests()
    {
    }

    @GameTest(template = "empty", batch = "route_terres_1", timeoutTicks = TICKS)
    public static void laRouteDAllianceVaDePorteEnPorte(final GameTestHelper helper)
    {
        relier(helper, Genre.ALLIANCE, true);
    }

    @GameTest(template = "empty", batch = "route_terres_2", timeoutTicks = TICKS)
    public static void laRouteDAllianceSArreteAuxFrontieres(final GameTestHelper helper)
    {
        relier(helper, Genre.ALLIANCE, false);
    }

    @GameTest(template = "empty", batch = "route_terres_3", timeoutTicks = TICKS)
    public static void laRouteDeGuerreVaDePorteEnPorte(final GameTestHelper helper)
    {
        relier(helper, Genre.GUERRE, true);
    }

    @GameTest(template = "empty", batch = "route_terres_4", timeoutTicks = TICKS)
    public static void laRouteDeGuerreSArreteAuxFrontieres(final GameTestHelper helper)
    {
        relier(helper, Genre.GUERRE, false);
    }

    @GameTest(template = "empty", batch = "route_terres_5", timeoutTicks = TICKS)
    public static void laRouteImperialePartDeLaPorte(final GameTestHelper helper)
    {
        relier(helper, Genre.IMPERIALE, true);
    }

    @GameTest(template = "empty", batch = "route_terres_6", timeoutTicks = TICKS)
    public static void laRouteImperialePartDeLaFrontiere(final GameTestHelper helper)
    {
        relier(helper, Genre.IMPERIALE, false);
    }

    private static void relier(final GameTestHelper helper, final Genre genre, final boolean murs)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 192, 6);
        banc.etape(() -> {
            final IColony a = banc.ville("Terres A", 72, 88, 3);
            final IColony milieu = banc.ville("Terres C", 200, 88, 2);
            final IColony b = banc.ville("Terres B", 328, 88, 3);
            if (murs)
            {
                banc.muraille(a, MUR);
                banc.muraille(b, MUR);
            }
            final Map<Long, BlockState> avant = banc.releve(5);
            final BlockPos arrivee = banc.at(390, 1, 88);
            final IColony but = genre == Genre.IMPERIALE ? null : b;
            switch (genre)
            {
                case ALLIANCE -> AllianceRoad.start(banc.level.getServer(), a, b);
                case GUERRE -> WarRoad.start(banc.level, a, b, null);
                case IMPERIALE ->
                {
                    RegionalTreasury.get(banc.level.getServer()).credit(a, Config.IMPERIAL_ROAD_COST.get());
                    final String refus = ImperialRoutes.get(banc.level.getServer()).open(banc.level, null, a, arrivee, RouteEnds.of(banc.level, a, a.getCenter(), arrivee),
                      RouteEnds.empire(arrivee.below()));
                    helper.assertTrue(refus == null, "route impériale refusée : " + refus);
                }
            }
            final boolean[] fini = {false};
            helper.onEachTick(() -> {
                if (fini[0])
                {
                    return;
                }
                if (banc.route() < 0)
                {
                    if (helper.getTick() > TICKS - 100 || genre == Genre.GUERRE && WarRoad.impossible(a.getID(), b.getID())
                          || genre == Genre.ALLIANCE && AllianceRoad.impossible(a.getID(), b.getID()) != AllianceRoad.WHY_NONE
                          || genre == Genre.IMPERIALE && ImperialRoutes.failed(a.getID(), arrivee))
                    {
                        fini[0] = true;
                        banc.fermer();
                        helper.fail("aucune route construite");
                    }
                    return;
                }
                fini[0] = true;
                banc.etape(() -> juger(banc, avant, a, but, milieu, murs));
                banc.fermer();
                ImperialRoutes.get(banc.level.getServer()).forget(a.getID());
                helper.succeed();
            });
        });
    }

    /** Judges the world against the rule, on its own: only the towns' lands, the square of their walls and the road's cells are read. */
    private static void juger(final BancRoutes banc, final Map<Long, BlockState> avant, final IColony a, final IColony b, final IColony milieu, final boolean murs)
    {
        final GameTestHelper helper = banc.helper;
        final RouteRegistry registry = RouteRegistry.get(banc.level.getServer());
        final BlockPos[] route = registry.path(banc.route());
        helper.assertTrue(route.length > 150, "route trop courte : " + route.length);
        // How many cells from each end stay on that end's town: the stretch from the gate to the border
        int finA = 0;
        while (finA < route.length && banc.ville(route[finA]) == a.getID())
        {
            finA++;
        }
        int debutB = route.length;
        while (b != null && debutB > 0 && banc.ville(route[debutB - 1]) == b.getID())
        {
            debutB--;
        }
        helper.assertTrue(murs ? finA > 10 && (b == null || route.length - debutB > 10) : finA == 0 && debutB == route.length,
          "tronçons en ville : " + finA + " et " + (route.length - debutB) + " cellules" + (murs ? ", une porte devait être rejointe" : ", sans porte la route s'arrête à la frontière"));
        for (int i = finA; i < debutB; i++)
        {
            helper.assertTrue(banc.ville(route[i]) == 0, "la cellule " + i + " (" + route[i].toShortString() + ") est dans la ville " + banc.ville(route[i]));
        }
        final List<BlockPos> changes = BancRoutes.ecarts(avant, banc.releve(5));
        helper.assertTrue(changes.size() > 600, "la route n'a changé que " + changes.size() + " blocs");
        int enVille = 0;
        for (final BlockPos pos : changes)
        {
            final int ville = banc.ville(pos);
            if (ville == 0)
            {
                continue;
            }
            enVille++;
            helper.assertTrue(ville != milieu.getID(), "un bloc de route dans la ville du milieu : " + pos.toShortString());
            final boolean chezA = ville == a.getID();
            final IColony hote = chezA ? a : b;
            helper.assertTrue(murs && hote != null && ville == hote.getID(), "un bloc de route dans une ville sans porte pour elle : " + pos.toShortString());
            final BlockPos centre = hote.getCenter();
            helper.assertTrue(Math.max(Math.abs(pos.getX() - centre.getX()), Math.abs(pos.getZ() - centre.getZ())) > MUR, "un bloc de route dans la muraille : " + pos.toShortString());
            boolean pres = false;
            for (int i = chezA ? 0 : debutB; i < (chezA ? finA : route.length) && !pres; i++)
            {
                pres = Math.max(Math.abs(route[i].getX() - pos.getX()), Math.abs(route[i].getZ() - pos.getZ())) <= LARGEUR;
            }
            helper.assertTrue(pres, "un bloc de route en ville loin du tronçon frontière-porte : " + pos.toShortString());
        }
        helper.assertTrue(murs == enVille > 0, enVille + " blocs de route en ville");
        InterregneMod.LOGGER.info("RouteTerresTests : {} cellules, {} et {} en ville, {} blocs changés dont {} en ville", route.length, finA, route.length - debutB,
          changes.size(), enVille);
    }

    /** A path traced by hand along the border and across it: refused past the land, and none of its blocks goes over. */
    @GameTest(template = "empty", batch = "route_terres_7", timeoutTicks = 200)
    public static void leCheminTraceALaMainResteDansSaVille(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 160, 64, 4);
        banc.etape(() -> {
            final IColony a = banc.ville("Main A", 40, 24, 1);
            final IColony b = banc.ville("Main B", 88, 24, 1);
            final HandPath.Claim terres = (x, z) -> a.isCoordInColony(banc.level, new BlockPos(x, 64, z));
            final HandPath.Ground sol = (x, z) -> Terrain.probe(banc.level, x, z);
            int limite = a.getCenter().getX();
            while (banc.ville(new BlockPos(limite, 0, a.getCenter().getZ())) == a.getID())
            {
                limite++;
            }
            helper.assertTrue(banc.ville(new BlockPos(limite, 0, a.getCenter().getZ())) == b.getID(), "les deux villes doivent se toucher");
            final int z = a.getCenter().getZ() + 8;
            final HandPath.Plan dehors = HandPath.analyse(List.of(new int[] {limite - 10, z}, new int[] {limite + 10, z}), sol, terres);
            helper.assertTrue(HandPath.refusal(dehors) != null, "un chemin qui entre dans la ville voisine est accepté");
            // Right along the border: its last column would lie across it
            final HandPath.Plan bord = HandPath.analyse(List.of(new int[] {limite - 1, z - 6}, new int[] {limite - 1, z + 6}), sol, terres);
            final PathWork work = new PathWork(banc.level, bord.cells(), terres, sol);
            int poses = 0;
            for (int i = 0; i < work.cells(); i++)
            {
                for (final RouteStep step : work.slice(i))
                {
                    poses++;
                    helper.assertTrue(banc.ville(step.pos()) == a.getID(), "un bloc du chemin sort de la ville : " + step.pos().toShortString());
                }
            }
            helper.assertTrue(poses > 10, "le chemin n'a posé que " + poses + " blocs");
        });
        banc.fermer();
        helper.succeed();
    }
}
