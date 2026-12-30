package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.commerce.ChantierRoute;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.commerce.RelaisDesk;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.RouteWork;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/** The figures of an imperial road's works, as the Relais receives them, from the study to the open road. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ChantierRouteTests
{
    private static final int LONGUEUR = 40;

    private ChantierRouteTests()
    {
    }

    /** A straight road southward on the ground. */
    static RoutePlan droite(final BlockPos from, final int n)
    {
        final int[] xs = new int[n];
        final int[] ys = new int[n];
        final int[] zs = new int[n];
        for (int i = 0; i < n; i++)
        {
            xs[i] = from.getX();
            ys[i] = from.getY();
            zs[i] = from.getZ() + i;
        }
        final byte[] mode = new byte[n];
        Arrays.fill(mode, RoutePlan.SURFACE);
        final byte[] half = new byte[n];
        Arrays.fill(half, (byte) 3);
        return RoutePlan.restore(xs, zs, ys, mode, new boolean[n], half);
    }

    @GameTest(template = "empty", batch = "chantierRoute", timeoutTicks = 2000)
    public static void lesPosesCroissentJusquAuTotal(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        for (int x = 8; x <= 24; x++)
        {
            for (int z = -4; z <= LONGUEUR + 4; z++)
            {
                for (int y = 1; y <= 8; y++)
                {
                    if (helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.BARRIER))
                    {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final ServerPlayer owner = ArenaSessionTests.player(helper);
        final IColony town = AdminTests.town(helper, owner, "Chantier", new BlockPos(2, 2, 2));
        // No land: a road across a town's is taken away within 5 s (TerresVeille), some runs before the check below
        com.minecolonies.core.util.ChunkDataHelper.staticClaimInRange((com.minecolonies.core.colony.Colony) town, false, town.getCenter(), 14, level, true);
        final int id = town.getID();
        final MarketSites docks = MarketSites.get(server);
        final List<BlockPos> sites = docks.all();
        sites.forEach(docks::remove);
        final BlockPos from = helper.absolutePos(new BlockPos(16, 0, 0));
        final BlockPos market = from.south(LONGUEUR - 1).above();
        level.setBlockAndUpdate(market, dock());
        docks.add(market);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        treasury.credit(town, Config.IMPERIAL_ROAD_COST.get());
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final int secondes = Config.IMPERIAL_ROAD_SECONDS.get();
        final String refus = routes.pay(server, null, town, market);
        helper.assertTrue(refus == null, "la route est payée : " + refus);
        final RelaisStatePayload.Dock etude = vu(owner, town, market);
        helper.assertTrue(etude.state() == RelaisStatePayload.Dock.BUILDING && etude.total() == 0 && etude.poses() == 0, "pendant l'étude, rien à compter : " + etude);
        Tutorial.onRouteImpossible(town, true);

        final RouteEnds.End a = new RouteEnds.End(from, null, id, -1, false);
        final RouteEnds.End b = new RouteEnds.End(market.below(), null, RouteRegistry.EMPIRE, -1, false);
        ImperialRoutes.etudiee(level, town, market, a, b, droite(from, LONGUEUR));
        final RelaisStatePayload.Dock debut = vu(owner, town, market);
        helper.assertTrue(debut.total() == LONGUEUR && debut.poses() == 0 && debut.secondesRestantes() == secondes, "au premier coup de pioche : " + debut);

        final int[] last = {0, secondes, 0};
        final String[] faux = {null};
        helper.onEachTick(() -> {
            final ChantierRoute.Etat etat = ChantierRoute.etat(id, market);
            if (etat == null)
            {
                return;
            }
            last[2] += etat.poses() > last[0] ? 1 : 0;
            if (etat.poses() < last[0] || etat.poses() > etat.total() || etat.total() != LONGUEUR || etat.secondesRestantes() > last[1]
                  || (etat.poses() == etat.total()) != (etat.secondesRestantes() == 0))
            {
                faux[0] = etat + " après " + last[0] + " poses, " + last[1] + " s";
            }
            last[0] = etat.poses();
            last[1] = etat.secondesRestantes();
        });
        // Checked and cleaned at a fixed time: a town left behind by a failure would spoil the tests placed near it
        helper.runAfterDelay(secondes * 20L + 60, () -> {
            try
            {
                helper.assertTrue(faux[0] == null, "chiffres incohérents : " + faux[0]);
                helper.assertTrue(routes.isOpen(id, market), "la route n'est pas ouverte à la fin du temps annoncé");
                // The road opens on the tick of its last cell when nothing flies any more: leDernierCoupDonneLeTotal sees that one
                helper.assertTrue(last[0] >= LONGUEUR - 1 && last[2] > 10, "les poses vont peu à peu au total : " + last[0] + " en " + last[2] + " fois");
                helper.assertTrue(ChantierRoute.etat(id, market) == null, "plus de chantier une fois la route ouverte");
                final RelaisStatePayload.Dock fin = vu(owner, town, market);
                helper.assertTrue(fin.state() == RelaisStatePayload.Dock.OPEN && fin.total() == 0, "route ouverte : " + fin);
                final var actions = Tutorial.entry(server, town).actions();
                helper.assertTrue(actions.contains(Parcours.ROUTE) && !actions.contains(Parcours.ROUTE_IMPOSSIBLE), "l'étape de la route est faite : " + actions);
                helper.succeed();
            }
            finally
            {
                final RouteRegistry registry = RouteRegistry.get(server);
                for (int i = registry.roadCount() - 1; i >= 0; i--)
                {
                    if (registry.colonies(i)[0] == id)
                    {
                        registry.erase(i);
                    }
                }
                docks.remove(market);
                sites.forEach(docks::add);
                IColonyManager.getInstance().deleteColonyByWorld(id, false, level);
                ArenaSessionTests.leave(owner);
            }
        });
    }

    /** A real site, read at the very moment it says it is done: every cell counted, one of them failing, no second left. */
    @GameTest(template = "empty", batch = "chantierRoute", timeoutTicks = 200)
    public static void leDernierCoupDonneLeTotal(final GameTestHelper helper)
    {
        final BlockPos from = helper.absolutePos(new BlockPos(1, 1, 1));
        final int id = 9_833;
        final ChantierRoute.Etat[] fin = {null};
        RouteSite.launch(helper.getLevel(), ChantierRoute.ouvrir(id, from, travaux(from, 7, 3), 2), 2, Component.literal("essai"), () -> {
            fin[0] = ChantierRoute.etat(id, from);
            ImperialRoutes.get(helper.getLevel().getServer()).forget(id);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(fin[0] != null, "chantier en cours");
            helper.assertTrue(fin[0].equals(new ChantierRoute.Etat(7, 7, 0)), "au dernier coup : " + fin[0]);
        });
    }

    /** Works that lay nothing; the cell {@code panne} throws when its turn comes. */
    private static RouteWork travaux(final BlockPos from, final int cells, final int panne)
    {
        return new RouteWork()
        {
            @Override
            public int cells()
            {
                return cells;
            }

            @Override
            public BlockPos cell(final int i)
            {
                return from.east(i);
            }

            @Override
            public List<RouteStep> slice(final int i)
            {
                if (i == panne)
                {
                    throw new IllegalStateException("tranche en panne, exprès");
                }
                return List.of();
            }
        };
    }

    private static net.minecraft.world.level.block.state.BlockState dock()
    {
        return fr.kodistan.interregne.region.Crates.MARCHE.get().defaultBlockState();
    }

    private static RelaisStatePayload.Dock vu(final ServerPlayer player, final IColony town, final BlockPos market)
    {
        return RelaisDesk.etat(player, town, null).imperial().docks().stream().filter(dock -> dock.pos() == market.asLong()).findFirst().orElseThrow();
    }

    /** Given up, the server stopping, the town gone: no figure is left behind. */
    @GameTest(template = "empty", batch = "chantierRouteArret")
    public static void rienNeResteDUnChantierInterrompu(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final BlockPos market = new BlockPos(7000, 64, 7000);
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final int id = 9_831;
        final RouteWork travaux = travaux(market, 4, 1);
        final Runnable[] fins = {() -> routes.abandon(server, id, market), () -> ImperialRoutes.refundUnbuilt(server), () -> routes.forget(id)};
        for (int f = 0; f < fins.length; f++)
        {
            final ChantierRoute chantier = ChantierRoute.ouvrir(id, market, travaux, 60);
            chantier.slice(0);
            try
            {
                chantier.slice(1);
                helper.fail("la tranche 1 doit échouer");
            }
            catch (final IllegalStateException e)
            {
                // The site skips it and goes on: the count must still reach the total
            }
            final ChantierRoute.Etat etat = ChantierRoute.etat(id, market);
            helper.assertTrue(etat != null && etat.poses() == 2 && etat.total() == 4 && etat.secondesRestantes() == 30, "à mi-chantier : " + etat);
            fins[f].run();
            helper.assertTrue(ChantierRoute.etat(id, market) == null, "fin " + f + " : le chantier est resté");
        }
        routes.forget(id);
        helper.succeed();
    }

    /** The town disappears during the works: the road ends, but the next town of this id does not find it open. */
    @GameTest(template = "empty", batch = "chantierRoute", timeoutTicks = 2000)
    public static void laRouteDUneVilleDisparueNEstPasEnregistree(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final int id = 9_832;
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        EcoTests.drain(treasury, town);
        treasury.credit(town, Config.IMPERIAL_ROAD_COST.get());
        final BlockPos from = helper.absolutePos(new BlockPos(3, 1, 0));
        final BlockPos market = from.south(5).above();
        final ImperialRoutes routes = ImperialRoutes.get(server);
        helper.assertTrue(routes.pay(server, null, town, market) == null, "la route est payée");
        ImperialRoutes.etudiee(level, town, market, new RouteEnds.End(from, null, id, -1, false),
          new RouteEnds.End(market.below(), null, RouteRegistry.EMPIRE, -1, false), droite(from, 6));
        routes.forget(id);
        helper.runAfterDelay(Config.IMPERIAL_ROAD_SECONDS.get() * 20L + 60, () -> {
            helper.assertFalse(routes.isOpen(id, market), "la route de la ville disparue est ouverte");
            final RouteRegistry registry = RouteRegistry.get(server);
            for (int i = 0; i < registry.roadCount(); i++)
            {
                helper.assertTrue(registry.colonies(i)[0] != id, "la route de la ville disparue est au registre");
            }
            helper.succeed();
        });
    }
}
