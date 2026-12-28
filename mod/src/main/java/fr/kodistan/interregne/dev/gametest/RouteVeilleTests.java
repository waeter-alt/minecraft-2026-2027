package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteMemoire;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.tutorial.RivaleData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Towns that grow over a standing road ({@code TerresVeille}), and the ground a road gives back when it goes
 * ({@code RouteMemoire}): the world is read block by block before and after.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteVeilleTests
{
    private static final int TICKS = 9000;
    /** From this height down (from the grass) to 30 above it, the ground is compared. */
    private static final int PROFOND = 23;

    private RouteVeilleTests()
    {
    }

    /** Steps run one after the other, each once its condition holds; the country is closed at the end or at the first failure. */
    private static final class Suite
    {
        private final BancRoutes banc;
        private final List<Etape> etapes;
        private int faites;
        private boolean finie;

        private record Etape(String attente, BooleanSupplier quand, Runnable corps)
        {
        }

        private Suite(final BancRoutes banc, final Etape... etapes)
        {
            this.banc = banc;
            this.etapes = List.of(etapes);
            banc.helper.onEachTick(this::tick);
        }

        private void tick()
        {
            if (finie)
            {
                return;
            }
            final Etape etape = etapes.get(faites);
            final boolean[] prete = {false};
            essayer(() -> prete[0] = etape.quand.getAsBoolean());
            if (!prete[0])
            {
                if (banc.helper.getTick() > TICKS - 100)
                {
                    essayer(() -> banc.helper.fail("toujours pas : " + etape.attente));
                }
                return;
            }
            essayer(etape.corps);
            if (++faites == etapes.size())
            {
                finie = true;
                banc.fermer();
                banc.helper.succeed();
            }
        }

        private void essayer(final Runnable corps)
        {
            try
            {
                corps.run();
            }
            catch (final RuntimeException e)
            {
                finie = true;
                banc.fermer();
                throw e;
            }
        }
    }

    private static Suite.Etape quand(final String attente, final BooleanSupplier quand, final Runnable corps)
    {
        return new Suite.Etape(attente, quand, corps);
    }

    private static RouteRegistry registre(final BancRoutes banc)
    {
        return RouteRegistry.get(banc.level.getServer());
    }

    /** No cell in the open on this town's land. */
    private static boolean horsDe(final BancRoutes banc, final int route, final IColony ville)
    {
        final int[][] cells = registre(banc).cells(route);
        for (int i = 0; i < cells[0].length; i++)
        {
            if (banc.ville(new BlockPos(cells[0][i], 0, cells[1][i])) == ville.getID())
            {
                return false;
            }
        }
        return true;
    }

    private static boolean rendu(final BancRoutes banc, final int[] memoires)
    {
        final RouteMemoire memoire = RouteMemoire.get(banc.level.getServer());
        return Arrays.stream(memoires).noneMatch(memoire::attend);
    }

    /** Where the ground of a town differs from what it was, outside the blocks its founding changed. */
    private static List<BlockPos> traces(final BancRoutes banc, final Map<Long, BlockState> avant, final IColony ville, final List<BlockPos> sauf)
    {
        final java.util.Set<BlockPos> permis = new java.util.HashSet<>(sauf);
        return BancRoutes.ecarts(avant, banc.releve(PROFOND)).stream().filter(pos -> (ville == null || banc.ville(pos) == ville.getID()) && !permis.contains(pos)).toList();
    }

    private static void vide(final BancRoutes banc, final List<BlockPos> traces, final String quoi)
    {
        banc.helper.assertTrue(traces.isEmpty(), quoi + " : " + traces.size() + " blocs, dont " + traces.stream().sorted().limit(6)
          .map(pos -> pos.subtract(banc.at(0, 0, 0)).toShortString() + " " + banc.level.getBlockState(pos)).toList());
    }

    private static void continu(final BancRoutes banc, final BlockPos[] route, final String quoi)
    {
        for (int i = 1; i < route.length; i++)
        {
            banc.helper.assertTrue(Math.max(Math.abs(route[i].getX() - route[i - 1].getX()), Math.abs(route[i].getZ() - route[i - 1].getZ())) <= 1
              && Math.abs(route[i].getY() - route[i - 1].getY()) <= 1, quoi + " coupée entre " + route[i - 1].toShortString() + " et " + route[i].toShortString());
        }
    }

    // --- At an end ---

    @GameTest(template = "empty", batch = "route_veille_1", timeoutTicks = TICKS)
    public static void uneVilleQuiGranditFaitReculerLaRoute(final GameTestHelper helper)
    {
        reculer(helper, false);
    }

    @GameTest(template = "empty", batch = "route_veille_2", timeoutTicks = TICKS)
    public static void uneVilleQuiGranditAvecUnePorteLaRelie(final GameTestHelper helper)
    {
        reculer(helper, true);
    }

    private static void reculer(final GameTestHelper helper, final boolean porte)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 6);
        final IColony[] villes = new IColony[2];
        final Object[] releve = new Object[1];
        final int[] route = {-1};
        banc.etape(() -> {
            villes[0] = banc.ville("Recul A", 72, 72, 2);
            villes[1] = banc.ville("Recul B", 312, 72, 1);
            releve[0] = banc.releve(PROFOND);
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        @SuppressWarnings("unchecked") final Map<Long, BlockState> avant = (Map<Long, BlockState>) releve[0];
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            banc.terres(villes[1], 3);
            helper.assertTrue(!horsDe(banc, route[0], villes[1]), "mise en place : la ville n'a pas grandi sur la route");
            if (porte)
            {
                banc.muraille(villes[1], 16);
            }
        }), quand("la route a reculé", () -> registre(banc).hooks(villes[1].getID()).stream().anyMatch(hook -> porte ? hook.gate() >= 0 : banc.ville(hook.at()) == 0)
          && rendu(banc, memoires(banc, route[0])), () -> {
            helper.assertTrue(banc.route() == route[0], "une seconde route a été enregistrée au lieu de recoudre la première");
            final BlockPos[] cells = registre(banc).path(route[0]);
            continu(banc, cells, "la route");
            final BlockPos bout = registre(banc).hooks(villes[1].getID()).get(0).at();
            final int loin = Math.max(Math.abs(bout.getX() - villes[1].getCenter().getX()), Math.abs(bout.getZ() - villes[1].getCenter().getZ()));
            helper.assertTrue(porte ? loin > 16 && loin <= 24 : loin > 56 && loin <= 72, "la route s'arrête à " + loin + " blocs de l'hôtel de ville");
            if (porte)
            {
                boolean entree = false;
                for (final BlockPos cell : cells)
                {
                    final boolean dedans = banc.ville(cell) == villes[1].getID();
                    helper.assertTrue(dedans || !entree, "la route ressort de la ville en " + cell.toShortString());
                    entree |= dedans;
                }
            }
            else
            {
                vide(banc, traces(banc, avant, villes[1], List.of()), "il reste de la route dans la ville");
            }
        }));
    }

    private static int[] memoires(final BancRoutes banc, final int route)
    {
        return registre(banc).memoires(route);
    }

    // --- In the middle ---

    @GameTest(template = "empty", batch = "route_veille_3", timeoutTicks = TICKS)
    public static void uneVilleAuMilieuEstContournee(final GameTestHelper helper)
    {
        traverser(helper, Issue.DETOUR);
    }

    @GameTest(template = "empty", batch = "route_veille_4", timeoutTicks = TICKS)
    public static void sansDetourLaRoutePasseSousLaVille(final GameTestHelper helper)
    {
        traverser(helper, Issue.TUNNEL);
    }

    @GameTest(template = "empty", batch = "route_veille_5", timeoutTicks = TICKS)
    public static void sansDetourNiTunnelLaRouteEstFermee(final GameTestHelper helper)
    {
        traverser(helper, Issue.FERMETURE);
    }

    /** Something built all the way across, at every depth a tunnel could take. */
    private static void caves(final BancRoutes banc)
    {
        for (int z = 0; z < banc.h; z++)
        {
            for (int y = -20; y <= -5; y++)
            {
                banc.level.setBlock(banc.at(232, y, z), Blocks.BRICKS.defaultBlockState(), 2 | 16);
            }
        }
    }

    private enum Issue
    {
        DETOUR, TUNNEL, FERMETURE
    }

    private static void traverser(final GameTestHelper helper, final Issue issue)
    {
        // A strip as wide as the third town leaves no way round it; cellars under it no way under
        final BancRoutes banc = new BancRoutes(helper, 480, issue == Issue.DETOUR ? 256 : 80, issue == Issue.DETOUR ? 6 : 24);
        final int z = issue == Issue.DETOUR ? 120 : 40;
        final IColony[] villes = new IColony[3];
        final Object[] releve = new Object[1];
        final int[] route = {-1};
        final int[][] memoires = new int[1][];
        final Object[] fondation = new Object[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Milieu A", 40, z, 1);
            villes[1] = banc.ville("Milieu B", 440, z, 1);
            if (issue == Issue.FERMETURE)
            {
                caves(banc);
            }
            releve[0] = banc.releve(PROFOND);
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        @SuppressWarnings("unchecked") final Map<Long, BlockState> avant = (Map<Long, BlockState>) releve[0];
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            memoires[0] = memoires(banc, route[0]).clone();
            final Map<Long, BlockState> route0 = banc.releve(PROFOND);
            villes[2] = banc.ville("Milieu C", 232, z, 2);
            fondation[0] = BancRoutes.ecarts(route0, banc.releve(PROFOND));
            helper.assertTrue(!horsDe(banc, route[0], villes[2]), "mise en place : la ville n'est pas sur la route");
        }), quand("la route a quitté la ville", () -> (issue == Issue.FERMETURE ? !registre(banc).standing(route[0]) : horsDe(banc, route[0], villes[2]))
          && rendu(banc, memoires[0]), () -> {
            @SuppressWarnings("unchecked") final List<BlockPos> sauf = (List<BlockPos>) fondation[0];
            final RouteRegistry registry = registre(banc);
            if (issue == Issue.FERMETURE)
            {
                helper.assertTrue(registry.pathBetween(villes[0].getID(), villes[1].getID()) == null, "une route fermée mène encore quelque part");
                helper.assertTrue(!registry.areLinked(villes[0].getID(), villes[1].getID()), "les deux villes ne peuvent plus retracer de route");
                vide(banc, traces(banc, avant, null, sauf), "il reste de la route fermée");
                return;
            }
            helper.assertTrue(registry.standing(route[0]) && banc.route() == route[0], "la route n'est plus la même");
            final BlockPos[] cells = registry.pathBetween(villes[0].getID(), villes[1].getID());
            helper.assertTrue(cells != null, "la route ne mène plus d'une ville à l'autre");
            continu(banc, cells, "la route");
            final RoutePlan plan = registry.plan(route[0]);
            int dessous = 0;
            for (int i = 0; i < plan.length(); i++)
            {
                if (banc.ville(new BlockPos(plan.x[i], 0, plan.z[i])) == villes[2].getID())
                {
                    dessous++;
                    helper.assertTrue(plan.mode[i] == RoutePlan.TUNNEL && plan.y[i] <= BancRoutes.SOL - 8, "la route n'est pas sous la ville à la cellule " + i);
                }
                if (plan.mode[i] == RoutePlan.TUNNEL)
                {
                    final BlockPos sol = new BlockPos(plan.x[i], plan.y[i], plan.z[i]);
                    helper.assertTrue(!banc.level.getBlockState(sol).getCollisionShape(banc.level, sol).isEmpty()
                      && banc.level.getBlockState(sol.above()).getCollisionShape(banc.level, sol.above()).isEmpty()
                      && banc.level.getBlockState(sol.above(2)).getCollisionShape(banc.level, sol.above(2)).isEmpty(), "le tunnel ne se traverse pas en " + sol.toShortString());
                }
            }
            helper.assertTrue(issue == Issue.TUNNEL == dessous > 60, dessous + " cellules sous la ville");
            vide(banc, traces(banc, avant, villes[2], sauf).stream().filter(pos -> pos.getY() > BancRoutes.SOL - 3).toList(), "il reste de la route dans la ville");
        }));
    }

    // --- Travellers and restarts ---

    @GameTest(template = "empty", batch = "route_veille_6", timeoutTicks = TICKS)
    public static void uneCaravaneFinitSonTrajetAvantLEffacementMemeApresUnRedemarrage(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 480, 80, 24);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[3];
        final Object[] releve = new Object[1];
        final int[] route = {-1};
        final int[][] memoires = new int[1][];
        final Object[] apres = new Object[2];
        final Contract[] contrats = new Contract[1];
        final long[] tick = {0};
        banc.etape(() -> {
            villes[0] = banc.ville("Caravane A", 40, 40, 1);
            villes[1] = banc.ville("Caravane B", 440, 40, 1);
            caves(banc);
            releve[0] = banc.releve(PROFOND);
            AllianceRoad.start(server, villes[0], villes[1]);
        });
        @SuppressWarnings("unchecked") final Map<Long, BlockState> avant = (Map<Long, BlockState>) releve[0];
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            memoires[0] = memoires(banc, route[0]).clone();
            final Contract contrat = new Contract(987_654_321L, villes[0].getID(), villes[1].getID(), Crate.BOIS.id(), 64, 5);
            contrats[0] = contrat;
            Alliances.get(server).doPropose(villes[0].getID(), villes[1].getID());
            Alliances.get(server).doAccept(villes[1].getID(), villes[0].getID());
            contrat.state = Contract.TRANSIT;
            contrat.path = Arrays.stream(registre(banc).pathBetween(villes[0].getID(), villes[1].getID())).mapToLong(BlockPos::asLong).toArray();
            Contracts.get(server).all().add(contrat);
            final Map<Long, BlockState> route0 = banc.releve(PROFOND);
            villes[2] = banc.ville("Caravane C", 232, 40, 2);
            apres[0] = banc.releve(PROFOND);
            @SuppressWarnings("unchecked") final Map<Long, BlockState> maintenant = (Map<Long, BlockState>) apres[0];
            apres[1] = BancRoutes.ecarts(route0, maintenant);
        }), quand("route fermée", () -> {
            contrats[0].progress = 50;
            return !registre(banc).standing(route[0]);
        }, () -> tick[0] = helper.getTick()), quand("cent ticks de caravane en route", () -> {
            contrats[0].progress = 50;
            return helper.getTick() > tick[0] + 100;
        }, () -> {
            @SuppressWarnings("unchecked") final Map<Long, BlockState> pose = (Map<Long, BlockState>) apres[0];
            final List<BlockPos> partis = BancRoutes.ecarts(pose, banc.releve(PROFOND));
            helper.assertTrue(Contracts.get(server).all().contains(contrats[0]) && contrats[0].state == Contract.TRANSIT, "mise en place : la caravane n'est plus en route");
            helper.assertTrue(partis.isEmpty(), "la route s'efface sous la caravane : " + partis.size() + " blocs");
            helper.assertTrue(!rendu(banc, memoires[0]), "l'effacement en attente est perdu");
            // The server stops and starts again: what is on disk is all that is left
            final CompoundTag tag = RouteMemoire.get(server).save(new CompoundTag(), server.registryAccess());
            RouteMemoire.remplacer(server, RouteMemoire.load(tag, server.registryAccess()));
            helper.assertTrue(!rendu(banc, memoires[0]), "l'effacement en attente ne survit pas au redémarrage");
            Contracts.get(server).all().remove(contrats[0]);
        }), quand("terrain rendu", () -> rendu(banc, memoires[0]), () -> {
            @SuppressWarnings("unchecked") final List<BlockPos> sauf = (List<BlockPos>) apres[1];
            vide(banc, traces(banc, avant, null, sauf), "il reste de la route fermée");
        }));
    }

    // --- Branches ---

    @GameTest(template = "empty", batch = "route_veille_7", timeoutTicks = TICKS)
    public static void unEmbranchementDontLaJonctionDisparaitRejointLaRouteAutrement(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 480, 288, 6);
        final MinecraftServer server = banc.level.getServer();
        final BlockPos arrivee = banc.at(460, 1, 184);
        final IColony[] villes = new IColony[3];
        final int[] route = {-1, -1};
        final BlockPos[] jonction = new BlockPos[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Branche A", 40, 184, 1);
            villes[1] = banc.ville("Branche B", 200, 40, 1);
            ouvrir(banc, villes[0], arrivee);
        });
        new Suite(banc, quand("première route impériale", () -> ImperialRoutes.get(server).isOpen(villes[0].getID(), arrivee), () -> {
            route[0] = banc.route();
            ouvrir(banc, villes[1], arrivee);
        }), quand("seconde route impériale", () -> ImperialRoutes.get(server).isOpen(villes[1].getID(), arrivee), () -> {
            route[1] = banc.route();
            final BlockPos[] branche = registre(banc).path(route[1]);
            jonction[0] = branche[branche.length - 1];
            helper.assertTrue(!jonction[0].equals(arrivee.below()) && Arrays.asList(registre(banc).path(route[0])).contains(jonction[0]),
              "mise en place : la seconde route ne rejoint pas la première, elle finit en " + jonction[0].toShortString());
            villes[2] = banc.ville("Branche C", jonction[0].getX() - banc.x0, jonction[0].getZ() - banc.z0, 1);
            helper.assertTrue(!horsDe(banc, route[1], villes[2]), "mise en place : la jonction n'est pas dans la ville");
        }), quand("les deux routes contournent la ville", () -> {
            for (final int one : route)
            {
                if (!registre(banc).standing(one) || !horsDe(banc, one, villes[2]) || registre(banc).pathThrough(one) == null)
                {
                    return false;
                }
            }
            return true;
        }, () -> {
            for (int i = 0; i < 2; i++)
            {
                final long[] path = ImperialRoutes.get(server).pathOf(villes[i].getID(), arrivee);
                final BlockPos[] cells = Arrays.stream(path).mapToObj(BlockPos::of).toArray(BlockPos[]::new);
                continu(banc, cells, "le trajet des caravanes de " + villes[i].getName());
                final BlockPos fin = cells[cells.length - 1];
                helper.assertTrue(fin.getX() == arrivee.getX() && fin.getZ() == arrivee.getZ(), "les caravanes de " + villes[i].getName() + " finissent en " + fin.toShortString());
                for (final BlockPos cell : cells)
                {
                    helper.assertTrue(banc.ville(cell) != villes[2].getID(), "les caravanes de " + villes[i].getName() + " traversent la ville en " + cell.toShortString());
                }
            }
            ImperialRoutes.get(server).forget(villes[0].getID());
            ImperialRoutes.get(server).forget(villes[1].getID());
        }));
    }

    private static void ouvrir(final BancRoutes banc, final IColony ville, final BlockPos arrivee)
    {
        RegionalTreasury.get(banc.level.getServer()).credit(ville, Config.IMPERIAL_ROAD_COST.get());
        final String refus = ImperialRoutes.get(banc.level.getServer()).open(banc.level, null, ville, arrivee, RouteEnds.of(banc.level, ville, ville.getCenter(), arrivee),
          RouteEnds.empire(arrivee.below()));
        banc.helper.assertTrue(refus == null, "route impériale refusée : " + refus);
    }

    // --- The tutorial's war road ---

    @GameTest(template = "empty", batch = "route_veille_8", timeoutTicks = TICKS)
    public static void laRouteDeGuerreDuTutoRendLeTerrainAuRetourDesCombattants(final GameTestHelper helper)
    {
        guerre(helper, true);
    }

    @GameTest(template = "empty", batch = "route_veille_9", timeoutTicks = TICKS)
    public static void laRouteDeGuerreEntreJoueursReste(final GameTestHelper helper)
    {
        guerre(helper, false);
    }

    private static void guerre(final GameTestHelper helper, final boolean tuto)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final int[] route = {-1};
        final int[][] memoires = new int[1][];
        final BlockPos[] pose = new BlockPos[2];
        final long[] tick = {0};
        banc.etape(() -> {
            villes[0] = banc.ville("Guerre A", 40, 40, 1);
            villes[1] = banc.ville("Guerre B", 344, 40, 1);
            // A wood, a hill and a pond across the way
            for (int x = 100; x < 180; x += 7)
            {
                for (int z = 8; z < 90; z += 7)
                {
                    arbre(banc, x + z % 3, z);
                }
            }
            for (int x = 200; x < 260; x++)
            {
                for (int z = 0; z < 96; z++)
                {
                    final int haut = Math.min(4, Math.min(x - 200, 259 - x) / 3);
                    for (int y = 0; y <= haut; y++)
                    {
                        banc.level.setBlock(banc.at(x, y, z), (y == haut ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                    }
                    if (x % 5 == 0 && z % 4 == 0)
                    {
                        banc.level.setBlock(banc.at(x, haut + 1, z), Blocks.SHORT_GRASS.defaultBlockState(), 2 | 16);
                    }
                }
            }
            if (tuto)
            {
                final RivaleData.Entree e = RivaleData.get(server).entree(villes[0].getID());
                e.rivale = villes[1].getID();
                e.centre = villes[1].getCenter();
                e.phase = RivaleData.VENGEANCE;
                e.batie = true;
            }
        });
        final ServerPlayer combattant = banc.joueurs.get(0);
        // The leaves settle their distance to the trunk first
        new Suite(banc, quand("les arbres posés", () -> helper.getTick() > 60, () -> {
            avant.putAll(banc.releve(7));
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime());
            WarRoad.start(banc.level, villes[0], villes[1], null);
        }), quand("route de guerre construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            memoires[0] = memoires(banc, route[0]).clone();
            final BlockPos[] cells = registre(banc).path(route[0]);
            final int changes = BancRoutes.ecarts(avant, banc.releve(7)).size();
            helper.assertTrue(changes > 1500, "la route n'a changé que " + changes + " blocs");
            pose[0] = cells[cells.length / 2].above();
            // And one in the place of a slab of the road, which the road's memory knows
            final java.util.Set<BlockPos> changees = new java.util.HashSet<>(BancRoutes.ecarts(avant, banc.releve(7)));
            pose[1] = java.util.Arrays.stream(cells).filter(cell -> changees.contains(cell) && !changees.contains(cell.above()) && cell.distManhattan(pose[0]) > 8).findFirst().orElseThrow();
            for (final BlockPos pos : pose)
            {
                banc.level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            }
            banc.placer(combattant, 300, 40);
            tick[0] = helper.getTick();
        }), quand("le combattant est vu devant la rivale", () -> helper.getTick() > tick[0] + 60, () -> {
            banc.placer(combattant, 180, 90);
            Wars.get(server).end(villes[0].getID(), villes[1].getID());
            tick[0] = helper.getTick();
        }), quand("guerre finie, combattant loin de chez lui", () -> helper.getTick() > tick[0] + 200, () -> {
            helper.assertTrue(registre(banc).standing(route[0]), "la route s'efface avant le retour du combattant");
            banc.placer(combattant, 40, 44);
            tick[0] = helper.getTick();
        }), quand("retour du combattant", () -> tuto ? !registre(banc).standing(route[0]) && rendu(banc, memoires[0]) : helper.getTick() > tick[0] + 400, () -> {
            if (!tuto)
            {
                helper.assertTrue(registre(banc).standing(route[0]), "la route de guerre entre deux joueurs a disparu");
                helper.assertTrue(BancRoutes.ecarts(avant, banc.releve(7)).size() > 1500, "la route de guerre entre deux joueurs a été rendue au terrain");
            }
            tick[0] = helper.getTick();
        }), quand("les feuilles posées", () -> helper.getTick() > tick[0] + 60, () -> {
            if (!tuto)
            {
                return;
            }
            for (final BlockPos pos : pose)
            {
                helper.assertTrue(banc.level.getBlockState(pos).is(Blocks.GOLD_BLOCK), "le bloc du joueur a disparu en " + pos.toShortString());
            }
            vide(banc, traces(banc, avant, null, List.of(pose)), "le terrain n'est pas revenu");
        }));
    }

    private static void arbre(final BancRoutes banc, final int x, final int z)
    {
        banc.level.setBlock(banc.at(x, 0, z), Blocks.DIRT.defaultBlockState(), 2 | 16);
        for (int dy = 3; dy <= 6; dy++)
        {
            final int r = dy < 5 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    banc.level.setBlock(banc.at(x + dx, dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState()
                      .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, Math.max(1, Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - 5))), 2 | 16);
                }
            }
        }
        for (int y = 1; y <= 5; y++)
        {
            banc.level.setBlock(banc.at(x, y, z), Blocks.OAK_LOG.defaultBlockState(), 2 | 16);
        }
    }
}
