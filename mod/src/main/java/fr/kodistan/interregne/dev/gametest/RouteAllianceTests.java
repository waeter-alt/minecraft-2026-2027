package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;

/** Two towns that made war then peace: their war road is laid again as a trade road, blocks included (retour S18 de Duncan). */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteAllianceTests
{
    private static final Set<Block> GUERRE = Set.of(Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.SOUL_SOIL, Blocks.SOUL_LANTERN);

    private RouteAllianceTests()
    {
    }

    @GameTest(template = "empty", batch = "route_alliance", timeoutTicks = 12000)
    public static void lAllianceRefaitLaRouteDeGuerre(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 6);
        final IColony[] villes = new IColony[2];
        banc.etape(() -> {
            villes[0] = banc.ville("Guerre A", 72, 72, 3);
            villes[1] = banc.ville("Guerre B", 312, 72, 1);
            WarRoad.start(banc.level, villes[0], villes[1], null);
        });
        final RouteRegistry routes = RouteRegistry.get(banc.level.getServer());
        final int[] etat = new int[2];
        final long[] pire = new long[3];
        final boolean[] fini = new boolean[1];
        helper.onEachTick(() -> {
            if (fini[0])
            {
                return;
            }
            try
            {
                final int route = banc.route();
                if (etat[0] == 0)
                {
                    if (route < 0 || WarRoad.building(villes[0].getID(), villes[1].getID()))
                    {
                        return;
                    }
                    etat[1] = guerre(banc);
                    helper.assertTrue(routes.war(route) && etat[1] > 200, "pas de route de guerre à refaire : " + etat[1] + " blocs");
                    AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
                    AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
                    helper.assertTrue(AllianceRoad.building(villes[0].getID(), villes[1].getID()), "l'alliance n'ouvre pas de chantier");
                    helper.assertTrue(guerre(banc) > etat[1] * 9 / 10, "la route est refaite d'un seul coup");
                    etat[0] = 1;
                }
                else if (AllianceRoad.building(villes[0].getID(), villes[1].getID()))
                {
                    final long tick = banc.level.getServer().getAverageTickTimeNanos();
                    pire[0] = Math.max(pire[0], tick);
                }
                else
                {
                    final int reste = guerre(banc);
                    InterregneMod.LOGGER.info("[route alliance] {} blocs de guerre avant, {} après, tick moyen au pire {} ms", etat[1], reste, pire[0] / 1_000_000D);
                    helper.assertTrue(!routes.war(route) && routes.level(route) == 1, "la route n'est pas devenue commerciale");
                    helper.assertTrue(routes.roadBetween(villes[0].getID(), villes[1].getID()) == route, "une seconde route est née");
                    helper.assertTrue(reste == 0, reste + " blocs de la route de guerre restent sur " + etat[1]);
                    final var tombes = banc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, helper.getBounds().inflate(400, 60, 400),
                      item -> item.getItem().getItem() instanceof net.minecraft.world.item.BlockItem bloc && GUERRE.contains(bloc.getBlock()));
                    helper.assertTrue(tombes.isEmpty(), tombes.size() + " objets de la route de guerre sont tombés au sol");
                    fini[0] = true;
                    banc.fermer();
                    helper.succeed();
                }
            }
            catch (final RuntimeException e)
            {
                fini[0] = true;
                banc.fermer();
                throw e;
            }
        });
    }

    private static int guerre(final BancRoutes banc)
    {
        return (int) banc.releve(5).values().stream().filter(state -> GUERRE.contains(state.getBlock())).count();
    }
}
