package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.CampsPayload;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RoadUpgrade;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteMemoire;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.TerresVeille;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.CampsSync;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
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
        final List<BlockPos> anciens = new java.util.ArrayList<>();
        final Map<BlockPos, BlockState> poses = new java.util.HashMap<>();
        banc.etape(() -> {
            villes[0] = banc.ville("Recul A", 72, 72, 2);
            villes[1] = banc.ville("Recul B", 312, 72, 1);
            anciens.addAll(anciens(banc, banc.at(264, 0, 72)));
            poser(banc, banc.joueurs.get(0), poses, banc.at(280, 0, 72), net.minecraft.world.item.Items.COARSE_DIRT);
            releve[0] = banc.releve(PROFOND);
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        @SuppressWarnings("unchecked") final Map<Long, BlockState> avant = (Map<Long, BlockState>) releve[0];
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            helper.assertTrue(anciens.stream().anyMatch(pos -> banc.level.getBlockState(pos) != avant.get(pos.asLong())), "mise en place : la route ne passe pas sur les anciens blocs");
            poses.forEach((pos, state) -> helper.assertTrue(banc.level.getBlockState(pos) == state, "la route a pris le bloc du joueur en " + pos.toShortString()));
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
                horsDuTroncon(banc, traces(banc, avant, villes[1], List.of()), cells, villes[1], 16);
            }
            else
            {
                vide(banc, traces(banc, avant, villes[1], List.of()), "il reste de la route dans la ville");
            }
        }));
    }

    /** Of what the road changed on a town's land, nothing is left but along its stretch from the border to the gate, outside the wall. */
    private static void horsDuTroncon(final BancRoutes banc, final List<BlockPos> traces, final BlockPos[] cells, final IColony ville, final int mur)
    {
        final List<BlockPos> chezLui = Arrays.stream(cells).filter(cell -> banc.ville(cell) == ville.getID()).toList();
        final BlockPos centre = ville.getCenter();
        banc.helper.assertTrue(!chezLui.isEmpty() && !traces.isEmpty(), "mise en place : la route n'entre pas dans la ville");
        vide(banc, traces.stream().filter(pos -> Math.max(Math.abs(pos.getX() - centre.getX()), Math.abs(pos.getZ() - centre.getZ())) <= mur
          || chezLui.stream().noneMatch(cell -> Math.max(Math.abs(cell.getX() - pos.getX()), Math.abs(cell.getZ() - pos.getZ())) <= 7)).toList(),
          "il reste de l'ancienne route dans la ville");
    }

    private static int[] memoires(final BancRoutes banc, final int route)
    {
        return registre(banc).memoires(route);
    }

    // --- A real wall on the road ---

    /** The wall's gate opens where the road cut through a wooded bank: neither the earth nor the trees come back in the way. */
    @GameTest(template = "empty", batch = "route_veille_10", timeoutTicks = TICKS)
    public static void uneVraieMurailleSurLaRouteGardeSonPassage(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 8);
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final int[] route = {-1};
        banc.etape(() -> {
            villes[0] = banc.ville("Colline A", 40, 72, 1);
            villes[1] = banc.ville("Colline B", 312, 72, 1);
            for (int x = 275; x <= 278; x++)
            {
                for (int z = 0; z < banc.h; z++)
                {
                    for (int y = 0; y <= 4; y++)
                    {
                        banc.level.setBlock(banc.at(x, y, z), (y == 4 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                    }
                }
            }
            for (int z = 48; z <= 96; z += 6)
            {
                arbre(banc, 266, 0, z);
                arbre(banc, 277, 4, z);
                arbre(banc, 283, 0, z);
            }
            avant.putAll(banc.releve(7));
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        final ServerPlayer maire = banc.joueurs.get(1);
        final java.util.function.Consumer<String> debout = quand -> {
            final int[][] cells = registre(banc).cells(route[0]);
            for (int i = 0; i < cells[0].length; i++)
            {
                helper.assertTrue(!dansLAnneau(villes[1], cells[0][i], cells[1][i], 40), quand + " : la route est dans la muraille");
            }
            passage(banc, villes[1], quand);
            helper.assertTrue(Walls.manque(banc.level, villes[1]) == 0, quand + " : il manque " + Walls.manque(banc.level, villes[1]) + " blocs à la muraille");
        };
        final List<Suite.Etape> etapes = new java.util.ArrayList<>();
        etapes.add(quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            banc.terres(villes[1], 3);
            batir(banc, maire, villes[1], 40);
            final Herses.Herse herse = passage(banc, villes[1], "muraille bâtie");
            final List<BlockPos> creuse = BancRoutes.ecarts(avant, banc.releve(7)).stream().filter(pos -> pos.getY() >= herse.pied().getY()
              && Math.abs(pos.getZ() - herse.pied().getZ()) <= 1 && pos.getX() > herse.milieu().getX() + 3 && pos.getX() <= herse.milieu().getX() + 8
              && banc.level.getBlockState(pos).isAir()).toList();
            helper.assertTrue(creuse.stream().anyMatch(pos -> avant.get(pos.asLong()).is(Blocks.DIRT)) && creuse.stream().anyMatch(pos -> avant.get(pos.asLong()).is(Blocks.OAK_LOG)),
              "mise en place : la route n'a coupé ni terre ni tronc derrière la porte en " + herse.pied().subtract(banc.at(0, 0, 0)).toShortString());
        }));
        etapes.add(quand("la route a reculé jusqu'à la porte", () -> registre(banc).hooks(villes[1].getID()).stream().anyMatch(hook -> hook.gate() >= 0
          && !dansLAnneau(villes[1], hook.at().getX(), hook.at().getZ(), 40)) && rendu(banc, memoires(banc, route[0])), () -> {
            debout.accept("route reculée");
            vide(banc, traces(banc, avant, villes[1], List.of()).stream().filter(pos -> dansLAnneau(villes[1], pos.getX(), pos.getZ(), 22)).toList(), "il reste de la route dans la ville");
            helper.assertTrue(RoadUpgrade.start(banc.level, route[0]), "la route ne s'améliore pas");
        }));
        for (int n = 2; n <= 3; n++)
        {
            final int niveau = n;
            etapes.add(quand("route au niveau " + n, () -> !RoadUpgrade.underWay(route[0]) && registre(banc).level(route[0]) == niveau, () -> {
                debout.accept("route au niveau " + niveau);
                helper.assertTrue(niveau == 3 || RoadUpgrade.start(banc.level, route[0]), "la route ne s'améliore pas");
            }));
        }
        new Suite(banc, etapes.toArray(Suite.Etape[]::new));
    }

    private static boolean dansLAnneau(final IColony ville, final int x, final int z, final int demi)
    {
        return Math.max(Math.abs(x - ville.getCenter().getX()), Math.abs(z - ville.getCenter().getZ())) <= demi;
    }

    /** A real wall, this far from the town hall each way; the roads it meets get their gates besides these. */
    private static void batir(final BancRoutes banc, final ServerPlayer maire, final IColony ville, final int demi, final WallTrace.Point... portes)
    {
        ville.getBuildingManager().getTownHall().setBuildingLevel(3);
        maire.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        final int x = ville.getCenter().getX();
        final int z = ville.getCenter().getZ();
        Walls.build(maire, new WallBuildPayload(ville.getID(), WallTrace.flat(List.of(new WallTrace.Point(x - demi, z - demi), new WallTrace.Point(x + demi, z - demi),
          new WallTrace.Point(x + demi, z + demi), new WallTrace.Point(x - demi, z + demi))), WallTrace.flat(List.of(portes)), true, 1));
        final ConstructionManager.SiteView site = ConstructionManager.sitesOf(ville).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
        banc.helper.assertTrue(site != null, "aucun chantier de muraille : " + Walls.dernierRefus());
        banc.helper.assertTrue(ConstructionManager.finishNow(ville, site.anchor()), "le chantier de muraille n'a pas fini");
    }

    /** The town's one gate: whole, and walked through from ten blocks inside to sixteen outside without a jump of two. */
    private static Herses.Herse passage(final BancRoutes banc, final IColony ville, final String quand)
    {
        final List<Herses.Herse> toutes = Herses.toutes(banc.level.getServer(), ville);
        banc.helper.assertTrue(toutes.size() == 1, quand + " : " + toutes.size() + " herses, 1 attendue");
        final Herses.Herse herse = toutes.getFirst();
        for (final BlockPos pos : herse.blocs())
        {
            banc.helper.assertTrue(banc.level.getBlockState(pos).getBlock() instanceof AbstractBlockGate, quand + " : herse trouée en " + pos.subtract(herse.pied()).toShortString()
              + " par " + banc.level.getBlockState(pos));
        }
        for (final int[] cote : new int[][] {{herse.interieur(), 10}, {-herse.interieur(), 16}})
        {
            int loin = 0;
            final java.util.Set<BlockPos> vus = new java.util.HashSet<>(List.of(herse.milieu()));
            final java.util.Deque<BlockPos> file = new java.util.ArrayDeque<>(vus);
            while (!file.isEmpty() && loin < cote[1])
            {
                final BlockPos ici = file.poll();
                for (final net.minecraft.core.Direction pas : net.minecraft.core.Direction.Plane.HORIZONTAL)
                {
                    for (int dy = -1; dy <= 1; dy++)
                    {
                        final BlockPos la = ici.relative(pas).above(dy);
                        final BlockPos ecart = la.subtract(herse.milieu());
                        final int along = herse.selonX() ? ecart.getX() : ecart.getZ();
                        final int across = (herse.selonX() ? ecart.getZ() : ecart.getX()) * cote[0];
                        if (Math.abs(along) <= 1 && across >= 0 && libre(banc, la) && libre(banc, la.above()) && !libre(banc, la.below()) && vus.add(la))
                        {
                            loin = Math.max(loin, across);
                            file.add(la);
                        }
                    }
                }
            }
            banc.helper.assertTrue(loin >= cote[1], quand + " : " + (cote[0] == herse.interieur() ? "derrière" : "devant") + " la porte, on est arrêté après " + loin + " blocs");
        }
        return herse;
    }

    private static boolean libre(final BancRoutes banc, final BlockPos pos)
    {
        final BlockState state = banc.level.getBlockState(pos);
        return state.getBlock() instanceof AbstractBlockGate || state.getCollisionShape(banc.level, pos).isEmpty();
    }

    /** Two roads end at the gate the first one had opened: it stays, alone, whichever of them goes. */
    @GameTest(template = "empty", batch = "route_veille_14", timeoutTicks = TICKS)
    public static void laPorteDUneRouteResteAuxAutres(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 208, 6);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[3];
        final int[] route = {-1, -1};
        final BlockPos[] pied = new BlockPos[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Partage A", 40, 40, 1);
            villes[1] = banc.ville("Partage B", 312, 104, 1);
            villes[2] = banc.ville("Partage C", 40, 168, 1);
            // A war road: the second one may not end on it, it goes to the gate itself
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime());
            WarRoad.start(banc.level, villes[0], villes[1], null);
        });
        final ServerPlayer maire = banc.joueurs.get(1);
        final java.util.function.Consumer<String> debout = quand -> {
            helper.assertTrue(Walls.manque(banc.level, villes[1]) == 0, quand + " : il manque " + Walls.manque(banc.level, villes[1]) + " blocs à la muraille");
            helper.assertTrue(passage(banc, villes[1], quand).pied().equals(pied[0]), quand + " : la porte a changé de place");
            final BlockPos trou = Arrays.stream(WallRegistry.get(server).of(villes[1]).placed()).mapToObj(BlockPos::of)
              .filter(pos -> pos.getX() == villes[1].getCenter().getX() + 40 && banc.level.getBlockState(pos).isCollisionShapeFullBlock(banc.level, pos)).findFirst().orElseThrow();
            banc.level.setBlock(trou, Blocks.AIR.defaultBlockState(), 2 | 16);
            helper.assertTrue(Walls.manque(banc.level, villes[1]) > 0, "mise en place : le trou ne compte pas");
            batir(banc, maire, villes[1], 40);
            helper.assertTrue(Walls.manque(banc.level, villes[1]) == 0, quand + ", réparée : il manque " + Walls.manque(banc.level, villes[1]) + " blocs à la muraille");
            helper.assertTrue(passage(banc, villes[1], quand + ", réparée").pied().equals(pied[0]), quand + " : « Réparer » a déplacé la porte");
        };
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            banc.terres(villes[1], 3);
            batir(banc, maire, villes[1], 40);
            pied[0] = passage(banc, villes[1], "muraille bâtie").pied();
        }), quand("la route a reculé jusqu'à la porte", () -> registre(banc).hooks(villes[1].getID()).stream().anyMatch(hook -> hook.gate() >= 0
          && !dansLAnneau(villes[1], hook.at().getX(), hook.at().getZ(), 40)) && rendu(banc, memoires(banc, route[0])), () -> AllianceRoad.start(server, villes[2], villes[1])),
          quand("seconde route construite", () -> banc.route() != route[0], () -> {
            route[1] = banc.route();
            final List<RouteRegistry.Hook> bouts = registre(banc).hooks(villes[1].getID());
            helper.assertTrue(bouts.size() == 2 && bouts.get(0).gate() >= 0 && bouts.get(0).gate() == bouts.get(1).gate(), "mise en place : les deux routes ne finissent pas à la porte : " + bouts);
            debout.accept("deux routes");
            TerresVeille.effacer(banc.level, route[0]);
            debout.accept("première route fermée");
            // Retouched on the far side, the wall still owes the second road its gate
            final java.util.List<WallTrace.Point> trace = new java.util.ArrayList<>(WallRegistry.get(server).of(villes[1]).trace());
            trace.set(1, new WallTrace.Point(trace.get(1).x() + 2, trace.get(1).z()));
            trace.set(2, new WallTrace.Point(trace.get(2).x() + 2, trace.get(2).z()));
            final List<WallTrace.Point> portes = Walls.accommoder(server, trace, true, List.of()).gates();
            helper.assertTrue(portes.equals(WallRegistry.get(server).of(villes[1]).gates()), "muraille retouchée : portes " + portes);
            TerresVeille.effacer(banc.level, route[1]);
            debout.accept("seconde route fermée");
        }));
    }

    /** The wall goes up while the road is being raised a level, then the study of the way to its gate is lost: it is taken up again. */
    @GameTest(template = "empty", batch = "route_veille_11", timeoutTicks = TICKS)
    public static void leRaccordALaPorteEstRepris(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 6);
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final int[] route = {-1};
        banc.etape(() -> {
            villes[0] = banc.ville("Raccord A", 40, 72, 1);
            villes[1] = banc.ville("Raccord B", 312, 72, 3);
            avant.putAll(banc.releve(5));
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        final ServerPlayer maire = banc.joueurs.get(1);
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            helper.assertTrue(horsDe(banc, route[0], villes[1]), "mise en place : la route entre déjà dans la ville");
            helper.assertTrue(RoadUpgrade.start(banc.level, route[0]), "la route ne s'améliore pas");
            batir(banc, maire, villes[1], 24, new WallTrace.Point(villes[1].getCenter().getX() - 24, villes[1].getCenter().getZ()));
            helper.assertTrue(!TerresVeille.coud(route[0]), "le raccord commence sous le chantier de la route");
        }), quand("le raccord à l'étude", () -> TerresVeille.coud(route[0]), () -> {
            helper.assertTrue(!RoadUpgrade.underWay(route[0]) && registre(banc).level(route[0]) == 2, "le raccord n'a pas attendu la fin des travaux");
            RoutesEnCours.abandonner(banc.level.getServer());
        }), quand("la route rejoint la porte", () -> registre(banc).hooks(villes[1].getID()).stream().anyMatch(hook -> hook.gate() >= 0 && dansLAnneau(villes[1], hook.at().getX(), hook.at().getZ(), 32)),
          () -> {
            final BlockPos[] cells = registre(banc).path(route[0]);
            continu(banc, cells, "la route");
            passage(banc, villes[1], "route raccordée");
          }));
    }

    // --- Along a border ---

    /** The border comes up beside the road, the centre line still outside: its edge and its banks go from the town's land. */
    @GameTest(template = "empty", batch = "route_veille_12", timeoutTicks = TICKS)
    public static void lesBordsDeLaRouteQuittentLaTerreDUneVille(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 128, 8);
        final IColony[] villes = new IColony[3];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final int[] route = {-1};
        final Object[] sauf = new Object[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Bord A", 40, 66, 1);
            villes[1] = banc.ville("Bord B", 360, 66, 1);
            // A bank along the way, and trees on it: the shoulders cut into both
            for (int x = 120; x < 280; x++)
            {
                for (int z = 40; z <= 63; z++)
                {
                    for (int y = 0; y <= Math.min(5, 64 - z); y++)
                    {
                        banc.level.setBlock(banc.at(x, y, z), (y == Math.min(5, 64 - z) ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2 | 16);
                    }
                }
            }
            avant.putAll(banc.releve(7));
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        new Suite(banc, quand("route construite", () -> banc.route() >= 0, () -> {
            route[0] = banc.route();
            final Map<Long, BlockState> route0 = banc.releve(7);
            villes[2] = banc.ville("Bord C", 200, 40, 1);
            sauf[0] = BancRoutes.ecarts(route0, banc.releve(7));
            @SuppressWarnings("unchecked") final List<BlockPos> fondation = (List<BlockPos>) sauf[0];
            helper.assertTrue(horsDe(banc, route[0], villes[2]), "mise en place : la ligne de la route est dans la ville");
            helper.assertTrue(traces(banc, avant, villes[2], fondation).size() > 30, "mise en place : la route n'a changé que "
              + traces(banc, avant, villes[2], fondation).size() + " blocs sur la terre de la ville");
        }), quand("les bords rendus", () -> {
            @SuppressWarnings("unchecked") final List<BlockPos> fondation = (List<BlockPos>) sauf[0];
            return helper.getTick() % 40 == 0 && traces(banc, avant, villes[2], fondation).isEmpty();
        }, () -> {
            helper.assertTrue(registre(banc).standing(route[0]) && banc.route() == route[0], "la route n'est plus la même");
            continu(banc, registre(banc).path(route[0]), "la route");
            for (final BlockPos cell : registre(banc).path(route[0]))
            {
                helper.assertTrue(!banc.level.getBlockState(cell).getCollisionShape(banc.level, cell).isEmpty() && banc.level.getBlockState(cell.above()).getCollisionShape(banc.level, cell.above()).isEmpty(),
                  "la route ne se marche plus en " + cell.toShortString());
            }
            helper.assertTrue(RoadUpgrade.start(banc.level, route[0]), "la route ne s'améliore pas");
        }), quand("route améliorée", () -> !RoadUpgrade.underWay(route[0]), () -> {
            @SuppressWarnings("unchecked") final List<BlockPos> fondation = (List<BlockPos>) sauf[0];
            vide(banc, traces(banc, avant, villes[2], fondation), "l'amélioration empiète sur la ville");
        }));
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

    /** The server goes down in the middle of a site: what it had laid belongs to no road, and goes at the next start. */
    @GameTest(template = "empty", batch = "route_veille_13", timeoutTicks = TICKS)
    public static void unChantierPerduRendSonTerrain(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 200, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[4];
        final int[] connue = new int[1];
        final int[][] route = new int[1][];
        final Object[] bande = new Object[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Perdu A", 40, 40, 1);
            villes[1] = banc.ville("Perdu B", 344, 40, 1);
            villes[2] = banc.ville("Perdu C", 40, 160, 1);
            villes[3] = banc.ville("Perdu D", 344, 160, 1);
            AllianceRoad.start(server, villes[0], villes[1]);
        });
        new Suite(banc, quand("une route construite", () -> banc.route() >= 0, () -> {
            connue[0] = banc.route();
            route[0] = memoires(banc, connue[0]).clone();
            bande[0] = banc.releve(7);
            AllianceRoad.start(server, villes[2], villes[3]);
        }), quand("la seconde route à moitié posée", () -> {
            @SuppressWarnings("unchecked") final Map<Long, BlockState> premiere = (Map<Long, BlockState>) bande[0];
            return helper.getTick() % 20 == 0 && BancRoutes.ecarts(premiere, banc.releve(7)).size() > 150;
        }, () -> {
            helper.assertTrue(banc.route() == connue[0], "mise en place : la seconde route est déjà finie");
            RoutesEnCours.abandonner(server);
            final CompoundTag tag = RouteMemoire.get(server).save(new CompoundTag(), server.registryAccess());
            RouteMemoire.remplacer(server, RouteMemoire.load(tag, server.registryAccess()));
            RouteMemoire.get(server).orphelines(server);
            helper.assertTrue(rendu(banc, route[0]), "la route finie s'efface aussi");
        }), quand("le terrain du chantier rendu", () -> {
            @SuppressWarnings("unchecked") final Map<Long, BlockState> premiere = (Map<Long, BlockState>) bande[0];
            return helper.getTick() % 20 == 0 && BancRoutes.ecarts(premiere, banc.releve(7)).isEmpty();
        }, () -> helper.assertTrue(registre(banc).standing(connue[0]), "la route finie n'est plus là")));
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
        guerre(helper, true, false);
    }

    @GameTest(template = "empty", batch = "route_veille_9", timeoutTicks = TICKS)
    public static void laRouteDeGuerreEntreJoueursReste(final GameTestHelper helper)
    {
        guerre(helper, false, false);
    }

    /** A fighter who stays on the town's land without coming in does not keep the road for good. */
    @GameTest(template = "empty", batch = "route_veille_15", timeoutTicks = TICKS)
    public static void laRouteDeGuerreDuTutoNAttendPasPourToujours(final GameTestHelper helper)
    {
        guerre(helper, true, true);
    }

    private static boolean annoncee(final ServerPlayer player)
    {
        return ((io.netty.channel.embedded.EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().stream()
          .anyMatch(p -> p instanceof final net.minecraft.network.protocol.game.ClientboundSystemChatPacket chat && chat.content().getString().contains("les troupes peuvent marcher"));
    }

    /** What players put on the track is there during the war and after it, the road laid around it. */
    @GameTest(template = "empty", batch = "route_veille_16", timeoutTicks = TICKS)
    public static void laRouteDeGuerreLaisseLesBlocsDesJoueurs(final GameTestHelper helper)
    {
        blocsDesJoueurs(helper, true);
    }

    @GameTest(template = "empty", batch = "route_veille_20", timeoutTicks = TICKS)
    public static void laRouteCommercialeLaisseLesBlocsDesJoueurs(final GameTestHelper helper)
    {
        blocsDesJoueurs(helper, false);
    }

    private static void ouvrir(final BancRoutes banc, final IColony a, final IColony b, final boolean guerre)
    {
        if (guerre)
        {
            WarRoad.start(banc.level, a, b, null);
        }
        else
        {
            AllianceRoad.start(banc.level.getServer(), a, b);
        }
    }

    private static void blocsDesJoueurs(final GameTestHelper helper, final boolean guerre)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final Map<BlockPos, BlockState> poses = new java.util.LinkedHashMap<>();
        final BlockPos[][] cells = new BlockPos[1][];
        final int[][] memoires = new int[1][];
        final int[] route = {-1};
        final long[] tick = new long[1];
        final BlockPos[] perchoir = new BlockPos[1];
        final List<BlockPos> anciens = new java.util.ArrayList<>();
        banc.etape(() -> {
            villes[0] = banc.ville("Blocs A", 40, 40, 1);
            villes[1] = banc.ville("Blocs B", 344, 40, 1);
        });
        final ServerPlayer joueur = banc.joueurs.get(0);
        new Suite(banc, quand("le terrain posé", () -> helper.getTick() > 40, () -> ouvrir(banc, villes[0], villes[1], guerre)),
          quand("première route", () -> banc.route() >= 0, () -> {
              cells[0] = registre(banc).path(banc.route());
              memoires[0] = memoires(banc, banc.route()).clone();
              TerresVeille.effacer(banc.level, banc.route());
          }), quand("terrain rendu", () -> rendu(banc, memoires[0]), () -> {
              final int milieu = cells[0].length / 2;
              // Earth on the ground, a flower, a hole filled, and a hut of earth five blocks wide
              final BlockPos motte = cells[0][milieu - 60].atY(BancRoutes.SOL);
              poser(banc, joueur, poses, motte, net.minecraft.world.item.Items.COARSE_DIRT);
              poser(banc, joueur, poses, cells[0][milieu - 45].atY(BancRoutes.SOL), net.minecraft.world.item.Items.DANDELION);
              final BlockPos trou = cells[0][milieu - 30].atY(BancRoutes.SOL);
              banc.level.setBlock(trou, Blocks.AIR.defaultBlockState(), 3);
              poser(banc, joueur, poses, trou.below(), net.minecraft.world.item.Items.GRAVEL);
              final BlockPos cabane = cells[0][milieu].atY(BancRoutes.SOL);
              for (int y = 0; y < 4; y++)
              {
                  for (int dx = -2; dx <= 2; dx++)
                  {
                      for (int dz = -2; dz <= 2; dz++)
                      {
                          poser(banc, joueur, poses, cabane.offset(dx, y, dz), net.minecraft.world.item.Items.COARSE_DIRT);
                      }
                  }
              }
              // Read back as the chunk is saved, the survey off the server's thread reads it so
              final CompoundTag sauve = net.minecraft.world.level.chunk.storage.ChunkSerializer.write(banc.level, banc.level.getChunk(motte));
              helper.assertTrue(sauve.getCompound(net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY).contains("interregne:blocs_poses"),
                "les blocs posés ne sont pas sauvés avec leur chunk");
              // Sand dropped from a perch
              perchoir[0] = cells[0][milieu + 25].atY(BancRoutes.SOL + 4);
              banc.level.setBlock(perchoir[0], Blocks.STONE.defaultBlockState(), 3);
              poser(banc, joueur, new java.util.HashMap<>(), perchoir[0], net.minecraft.world.item.Items.SAND);
              // A pond of nine blocks filled from its corners, and a ditch fed at one end
              final BlockPos mare = cells[0][milieu + 45].atY(BancRoutes.SOL);
              for (int dx = -1; dx <= 1; dx++)
              {
                  for (int dz = -1; dz <= 1; dz++)
                  {
                      banc.level.setBlock(mare.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 3);
                  }
              }
              for (int coin = 0; coin < 4; coin++)
              {
                  verser(banc, joueur, mare.offset(coin % 2 * 2 - 1, 0, coin / 2 * 2 - 1));
              }
              final BlockPos rigole = cells[0][milieu + 60].atY(BancRoutes.SOL);
              for (int dz = -3; dz <= 2; dz++)
              {
                  banc.level.setBlock(rigole.offset(0, 0, dz), Blocks.AIR.defaultBlockState(), 3);
              }
              verser(banc, joueur, rigole.offset(0, 0, -3));
              // A tree from a sapling
              final BlockPos arbre = cells[0][milieu + 80].atY(BancRoutes.SOL);
              poser(banc, joueur, new java.util.HashMap<>(), arbre, net.minecraft.world.item.Items.OAK_SAPLING);
              final BlockPos pousse = arbre.above();
              boolean grand = false;
              for (int essai = 0; essai < 20 && !grand; essai++)
              {
                  grand = net.minecraft.world.level.block.grower.TreeGrower.OAK.growTree(banc.level, banc.level.getChunkSource().getGenerator(), pousse, banc.level.getBlockState(pousse),
                    banc.level.random);
              }
              helper.assertTrue(grand, "l'arbre n'a pas poussé");
              // All across the plain: the road no longer runs where the first one did
              for (int z = 6; z < banc.h - 6; z += 6)
              {
                  anciens.addAll(anciens(banc, new BlockPos(cells[0][milieu - 75].getX(), BancRoutes.SOL, banc.z0 + z)));
              }
              tick[0] = helper.getTick();
          }), quand("sable posé sur son perchoir", () -> helper.getTick() > tick[0] + 10, () -> {
              banc.level.setBlock(perchoir[0], Blocks.AIR.defaultBlockState(), 3);
              tick[0] = helper.getTick();
          }), quand("sable tombé, mare et rigole pleines", () -> helper.getTick() > tick[0] + 100, () -> {
              final int milieu = cells[0].length / 2;
              final BlockPos tombe = perchoir[0].atY(BancRoutes.SOL + 1);
              helper.assertTrue(banc.level.getBlockState(tombe).is(Blocks.SAND), "mise en place : le sable n'est pas tombé");
              poses.put(tombe, banc.level.getBlockState(tombe));
              final BlockPos mare = cells[0][milieu + 45].atY(BancRoutes.SOL);
              for (final BlockPos pos : BlockPos.betweenClosed(mare.offset(-1, 0, -1), mare.offset(1, 0, 1)))
              {
                  helper.assertTrue(banc.level.getFluidState(pos).isSource(), "mise en place : la mare n'est pas pleine");
                  poses.put(pos.immutable(), banc.level.getBlockState(pos));
              }
              final BlockPos rigole = cells[0][milieu + 60].atY(BancRoutes.SOL);
              for (int dz = -3; dz <= 2; dz++)
              {
                  helper.assertTrue(!banc.level.getFluidState(rigole.offset(0, 0, dz)).isEmpty(), "mise en place : la rigole est à sec");
                  poses.put(rigole.offset(0, 0, dz), banc.level.getBlockState(rigole.offset(0, 0, dz)));
              }
              final BlockPos arbre = cells[0][milieu + 80].atY(BancRoutes.SOL);
              int bois = 0;
              for (final BlockPos pos : BlockPos.betweenClosed(arbre.offset(-4, 1, -4), arbre.offset(4, 12, 4)))
              {
                  final BlockState state = banc.level.getBlockState(pos);
                  if (state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES))
                  {
                      bois++;
                      poses.put(pos.immutable(), state);
                  }
              }
              helper.assertTrue(bois > 20, "mise en place : l'arbre n'a que " + bois + " blocs");
              avant.putAll(banc.releve(7));
              ouvrir(banc, villes[0], villes[1], guerre);
          }), quand("seconde route", () -> banc.route() >= 0, () -> {
              route[0] = banc.route();
              memoires[0] = memoires(banc, route[0]).clone();
              final int changes = BancRoutes.ecarts(avant, banc.releve(7)).size();
              helper.assertTrue(changes > (guerre ? 1200 : 600), "la route n'a changé que " + changes + " blocs");
              poses.forEach((pos, state) -> {
                  helper.assertTrue(banc.level.getBlockState(pos) == state, "la route a pris le bloc du joueur en " + pos.toShortString() + " : " + banc.level.getBlockState(pos));
                  helper.assertTrue(banc.level.getBlockState(pos.above()) == avant.getOrDefault(pos.above().asLong(), Blocks.AIR.defaultBlockState()), "le bloc du joueur en " + pos.toShortString() + " est recouvert");
              });
              final BlockPos cabane = cells[0][cells[0].length / 2].atY(BancRoutes.SOL);
              for (int dx = -3; dx <= 3; dx += 6)
              {
                  helper.assertTrue(banc.level.getBlockState(cabane.offset(dx, 3, 0)).isAir(), "la cabane du joueur est enterrée");
              }
              helper.assertTrue(anciens.stream().anyMatch(pos -> banc.level.getBlockState(pos) != avant.get(pos.asLong())), "mise en place : la route évite aussi les blocs d'avant le registre");
              for (final BlockPos cell : registre(banc).path(route[0]))
              {
                  helper.assertTrue(poses.keySet().stream().noneMatch(pos -> pos.getX() == cell.getX() && pos.getZ() == cell.getZ() && pos.getY() <= BancRoutes.SOL + 3),
                    "un bloc du joueur est au milieu de la route en " + cell.toShortString());
              }
              TerresVeille.effacer(banc.level, route[0]);
          }), quand("terrain rendu après la seconde", () -> rendu(banc, memoires[0]), () -> {
              final List<BlockPos> traces = traces(banc, avant, null, List.of());
              vide(banc, traces, "le terrain n'est pas revenu");
          }));
    }

    /** Sand, earth, water and a tree nobody is written to have put there: what players built before their blocks were noted. */
    private static List<BlockPos> anciens(final BancRoutes banc, final BlockPos sol)
    {
        final Map<BlockPos, BlockState> out = new java.util.LinkedHashMap<>();
        for (int dz = -1; dz <= 1; dz++)
        {
            out.put(sol.offset(0, 0, dz), Blocks.SAND.defaultBlockState());
            out.put(sol.offset(0, 1, dz), Blocks.SAND.defaultBlockState());
            out.put(sol.offset(1, 1, dz), Blocks.COARSE_DIRT.defaultBlockState());
        }
        out.put(sol.offset(4, 0, 3), Blocks.WATER.defaultBlockState());
        final BlockPos tronc = sol.offset(8, 1, 1);
        for (int y = 0; y < 4; y++)
        {
            out.put(tronc.above(y), Blocks.OAK_LOG.defaultBlockState());
        }
        final BlockState feuilles = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1);
        for (final net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL)
        {
            out.put(tronc.above(3).relative(side), feuilles);
        }
        out.put(tronc.above(4), feuilles);
        out.forEach((pos, state) -> banc.level.setBlock(pos, state, 2 | 16));
        return List.copyOf(out.keySet());
    }

    private static void verser(final BancRoutes banc, final ServerPlayer joueur, final BlockPos pos)
    {
        final net.minecraft.world.item.ItemStack seau = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET);
        banc.helper.assertTrue(((net.minecraft.world.item.BucketItem) seau.getItem()).emptyContents(joueur, banc.level, pos, null, seau), "le seau ne s'est pas vidé en " + pos.toShortString());
    }

    /** The player clicks on the top of {@code sur} with this block. */
    private static void poser(final BancRoutes banc, final ServerPlayer joueur, final Map<BlockPos, BlockState> poses, final BlockPos sur, final net.minecraft.world.item.Item item)
    {
        joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(item));
        joueur.gameMode.useItemOn(joueur, banc.level, joueur.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
          new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(sur).add(0, 0.5, 0), net.minecraft.core.Direction.UP, sur, false));
        final BlockState state = banc.level.getBlockState(sur.above());
        banc.helper.assertTrue(!state.isAir(), "le joueur n'a rien posé en " + sur.above().toShortString());
        poses.put(sur.above(), state);
    }

    private static void guerre(final GameTestHelper helper, final boolean tuto, final boolean repli)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final int[] route = {-1};
        final int[][] memoires = new int[1][];
        final BlockPos[] pose = new BlockPos[2];
        final BlockPos[] abri = new BlockPos[1];
        final BlockPos[] hutte = new BlockPos[1];
        final long[] tick = {0};
        banc.etape(() -> {
            villes[0] = banc.ville("Guerre A", 40, 40, 3);
            villes[1] = banc.ville("Guerre B", 344, 40, 1);
            // A wood, a hill and a pond across the way
            for (int x = 100; x < 180; x += 7)
            {
                for (int z = 8; z < 90; z += 7)
                {
                    arbre(banc, x + z % 3, 0, z);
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
                // Its country is loaded already
                e.forces.add(new long[] {e.centre.getX() >> 4, e.centre.getZ() >> 4});
            }
        });
        final ServerPlayer combattant = banc.joueurs.get(0);
        // The leaves settle their distance to the trunk first
        new Suite(banc, quand("les arbres posés", () -> helper.getTick() > 60, () -> {
            avant.putAll(banc.releve(7));
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime() - fr.kodistan.interregne.politics.Diplomacy.noticeTicks());
            WarRoad.start(banc.level, villes[0], villes[1], null);
            if (tuto)
            {
                final String refus = fr.kodistan.interregne.war.WarMarches.start(server, villes[0], villes[1], 0, 0);
                helper.assertTrue(refus == null, "départ refusé : " + refus);
            }
            if (repli)
            {
                // Before the rival only while the road is being built
                banc.placer(combattant, 300, 40);
            }
        }), quand("route de guerre construite", () -> banc.route() >= 0, () -> {
            helper.assertTrue(annoncee(combattant) != tuto, tuto ? "« les troupes peuvent marcher », et elles attendent déjà devant la rivale" : "la fin du chantier n'est pas dite");
            if (tuto)
            {
                fr.kodistan.interregne.war.WarMarches.recall(server, villes[0], villes[1].getID());
            }
            if (repli)
            {
                // His troops stormed the rival as soon as he stood before it
                helper.assertTrue(fr.kodistan.interregne.war.WarAssaults.hasAssault(villes[1]), "pas d'assaut avec le joueur devant la rivale");
                fr.kodistan.interregne.war.WarAssaults.recall(villes[0], villes[1].getID());
            }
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
            // And a roof where a trunk stood
            abri[0] = changees.stream().filter(pos -> pos.getY() == BancRoutes.SOL + 1 && avant.getOrDefault(pos.asLong(), Blocks.AIR.defaultBlockState()).is(Blocks.OAK_LOG)
              && banc.level.getBlockState(pos).isAir()).findFirst().orElseThrow();
            banc.level.setBlock(abri[0].above(6), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            if (tuto)
            {
                // And a building of the town where another one stood
                hutte[0] = changees.stream().filter(pos -> pos.getY() == BancRoutes.SOL + 1 && Math.max(Math.abs(pos.getX() - abri[0].getX()), Math.abs(pos.getZ() - abri[0].getZ())) > 6
                  && avant.getOrDefault(pos.asLong(), Blocks.AIR.defaultBlockState()).is(Blocks.OAK_LOG) && banc.level.getBlockState(pos).isAir()).findFirst().orElseThrow();
                final com.minecolonies.api.colony.buildings.IBuilding batiment = villes[0].getBuildingManager().getTownHall();
                batiment.setBuildingLevel(1);
                batiment.setCorners(hutte[0].offset(-3, 0, -3), hutte[0].offset(3, 8, 3));
            }
            banc.placer(combattant, repli ? 180 : 300, repli ? 90 : 40);
            tick[0] = helper.getTick();
        }), quand("le combattant est vu devant la rivale", () -> helper.getTick() > tick[0] + 60, () -> {
            banc.placer(combattant, 180, 90);
            Wars.get(server).end(villes[0].getID(), villes[1].getID());
            tick[0] = helper.getTick();
        }), quand("guerre finie, combattant loin de chez lui", () -> helper.getTick() > tick[0] + 200, () -> {
            helper.assertTrue(registre(banc).standing(route[0]), "la route s'efface avant le retour du combattant");
            banc.placer(combattant, 92, 40);
            helper.assertTrue(banc.ville(combattant.blockPosition()) == villes[0].getID(), "le combattant n'est pas sur ses terres");
            tick[0] = helper.getTick();
        }), quand("combattant sur ses terres, loin de l'hôtel de ville", () -> helper.getTick() > tick[0] + 200, () -> {
            helper.assertTrue(registre(banc).standing(route[0]), "la route s'efface dès l'entrée sur les terres");
            if (repli)
            {
                fr.kodistan.interregne.routes.RouteTuto.get(server).debugPatienceEcoulee(villes[0].getID());
            }
            else
            {
                banc.placer(combattant, 40, 44);
            }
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
            helper.assertTrue(banc.level.getBlockState(abri[0].above(6)).is(Blocks.OAK_PLANKS), "le toit du joueur a disparu");
            for (int y = 0; y < 5; y++)
            {
                helper.assertTrue(banc.level.getBlockState(abri[0].above(y)).isAir(), "un tronc est revenu sous le toit du joueur");
            }
            for (int y = 0; y < 5; y++)
            {
                helper.assertTrue(banc.level.getBlockState(hutte[0].above(y)).isAir(), "un tronc est revenu dans un bâtiment de la ville");
            }
            // The tree without its trunk loses its leaves
            vide(banc, traces(banc, avant, null, List.of(pose)).stream().filter(pos -> Math.max(Math.abs(pos.getX() - hutte[0].getX()), Math.abs(pos.getZ() - hutte[0].getZ())) > 3 && Math.max(Math.abs(pos.getX() - abri[0].getX()), Math.abs(pos.getZ() - abri[0].getZ())) > 2).toList(),
              "le terrain n'est pas revenu");
        }));
    }

    // --- What an assault leaves of a wall ---

    /** The gate breached at the end of the war road: its floor and the road stay, or its passage would be a trench. */
    @GameTest(template = "empty", batch = "route_veille_17", timeoutTicks = TICKS)
    public static void unePortePerceeGardeSonPlancher(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final Herses.Herse[] herse = new Herses.Herse[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Assiège", 40, 40, 1);
            villes[1] = banc.ville("Percée", 344, 40, 3);
        });
        new Suite(banc, quand("le terrain posé", () -> helper.getTick() > 40, () -> {
            final BlockPos centre = villes[1].getCenter();
            batir(banc, banc.joueurs.get(1), villes[1], 24, new WallTrace.Point(centre.getX() - 24, centre.getZ()));
            herse[0] = passage(banc, villes[1], "muraille bâtie");
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime() - fr.kodistan.interregne.politics.Diplomacy.noticeTicks() - 1);
            WarRoad.start(banc.level, villes[0], villes[1], null);
        }), quand("route de guerre construite", () -> banc.route() >= 0, () -> {
            avant.putAll(banc.releve(7));
            final String refus = fr.kodistan.interregne.war.WarAssaults.launch(banc.level, villes[0], villes[1], null, java.util.Collections.nCopies(8, 2),
              java.util.Collections.nCopies(3, 2), herse[0].pied().offset(-12, 0, 0), false);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            fr.kodistan.interregne.war.WarAssaults.troopsOf(villes[1]).forEach(t -> helper.assertTrue(banc.level.noCollision(t), "troupe enterrée en " + t.blockPosition().toShortString()));
        }), quand("la porte percée", () -> percee(banc, herse[0].blocs()), () -> {
            fr.kodistan.interregne.war.WarAssaults.recall(villes[0], villes[1].getID());
            helper.assertTrue(banc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(herse[0].pied()).inflate(16),
              i -> i.getItem().getItem() instanceof net.minecraft.world.item.BannerItem).isEmpty(), "les bannières de la porte sont tombées par terre");
            vide(banc, BancRoutes.ecarts(avant, banc.releve(7)).stream().filter(pos -> pos.getY() < herse[0].pied().getY()).toList(), "la brèche a creusé le sol");
        }));
    }

    /** A wall without a gate there, on a slope: the breach gives the ground back as it was before the wall. Troops rallied over deep water still come. */
    @GameTest(template = "empty", batch = "route_veille_18", timeoutTicks = TICKS)
    public static void unMurPerceEnPenteRendLeTerrain(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[2];
        final Map<Long, BlockState> avant = new java.util.HashMap<>();
        final List<BlockPos> mur = new java.util.ArrayList<>();
        banc.etape(() -> {
            villes[0] = banc.ville("Assiège", 40, 40, 1);
            villes[1] = banc.ville("Pente", 344, 40, 3);
            for (int x = 312; x <= 328; x++)
            {
                for (int z = 28; z <= 52; z++)
                {
                    for (int y = 1; y <= Math.min(4, (z - 28) / 4); y++)
                    {
                        banc.level.setBlock(banc.at(x, y, z), Blocks.DIRT.defaultBlockState(), 2 | 16);
                    }
                }
            }
            for (int x = 270; x <= 294; x++)
            {
                for (int z = 28; z <= 52; z++)
                {
                    for (int y = -5; y <= 0; y++)
                    {
                        banc.level.setBlock(banc.at(x, y, z), Blocks.WATER.defaultBlockState(), 2 | 16);
                    }
                }
            }
        });
        new Suite(banc, quand("le terrain posé", () -> helper.getTick() > 40, () -> {
            avant.putAll(banc.releve(7));
            final BlockPos centre = villes[1].getCenter();
            batir(banc, banc.joueurs.get(1), villes[1], 24, new WallTrace.Point(centre.getX() + 24, centre.getZ()));
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime() - fr.kodistan.interregne.politics.Diplomacy.noticeTicks() - 1);
            final String surLEau = fr.kodistan.interregne.war.WarAssaults.launch(banc.level, villes[0], villes[1], null, List.of(2, 2), List.of(2), banc.at(282, 1, 40), false);
            helper.assertTrue(surLEau == null && fr.kodistan.interregne.war.WarAssaults.troopsOf(villes[1]).size() == 3, "ralliement au milieu de l'eau : " + surLEau);
            fr.kodistan.interregne.war.WarAssaults.recall(villes[0], villes[1].getID());
            for (int y = 6; y <= 7; y++)
            {
                mur.add(banc.at(320, y, 40));
            }
            helper.assertTrue(mur.stream().noneMatch(pos -> banc.level.getBlockState(pos).isAir()), "pas de mur en travers de la pente");
            final String refus = fr.kodistan.interregne.war.WarAssaults.launch(banc.level, villes[0], villes[1], null, java.util.Collections.nCopies(8, 2),
              java.util.Collections.nCopies(3, 2), banc.at(306, 1, 40), false);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
        }), quand("le mur percé", () -> percee(banc, mur), () -> {
            fr.kodistan.interregne.war.WarAssaults.recall(villes[0], villes[1].getID());
            vide(banc, BancRoutes.ecarts(avant, banc.releve(7)).stream().filter(pos -> Math.abs(pos.getX() - banc.at(320, 0, 0).getX()) <= 8
              && Math.abs(pos.getZ() - banc.at(0, 0, 40).getZ()) <= 3).toList(), "le terrain sous le mur n'est pas celui d'avant");
        }));
    }

    private static boolean percee(final BancRoutes banc, final List<BlockPos> blocs)
    {
        return blocs.stream().allMatch(pos -> banc.level.getBlockState(pos).isAir()) && !fr.kodistan.interregne.war.WarAssaults.sweeping();
    }

    // --- Troops on the march ---

    /** On the war road, the soldiers are blue to the town that sends them and red to the one they march on, before any assault. */
    @GameTest(template = "empty", batch = "route_veille_19", timeoutTicks = TICKS)
    public static void lesTroupesEnMarcheSontBleuesOuRouges(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 96, 8);
        final MinecraftServer server = banc.level.getServer();
        final IColony[] villes = new IColony[2];
        final ServerPlayer[] neutre = new ServerPlayer[1];
        banc.etape(() -> {
            villes[0] = banc.ville("En marche", 40, 40, 1);
            villes[1] = banc.ville("Visée", 344, 40, 1);
            neutre[0] = banc.joueur("neutre_", 60, 44);
        });
        new Suite(banc, quand("le terrain posé", () -> helper.getTick() > 40, () -> {
            Wars.get(server).declare(villes[0].getID(), villes[1].getID(), banc.level.getGameTime() - fr.kodistan.interregne.politics.Diplomacy.noticeTicks() - 1);
            WarRoad.start(banc.level, villes[0], villes[1], null);
        }), quand("route de guerre construite", () -> banc.route() >= 0, () -> {
            banc.placer(banc.joueurs.get(0), 60, 44);
            banc.placer(banc.joueurs.get(1), 62, 44);
            helper.assertTrue(CampsSync.vue(banc.joueurs.get(0)).vide(), "des camps avant la marche");
            WarMarches.lancerEssai(villes[0], villes[1], List.of(2, 2), List.of(2));
        }), quand("les troupes sur la route", () -> soldats(banc).size() == 3 && !CampsSync.envoye(banc.joueurs.get(0)).vide(), () -> {
            final CampsPayload envoi = CampsSync.envoye(banc.joueurs.get(0));
            final CampsPayload cible = CampsSync.envoye(banc.joueurs.get(1));
            for (final AssaultTroop soldat : soldats(banc))
            {
                helper.assertTrue(soldat.isCurrentlyGlowing(), "un soldat en marche n'a pas de contour");
                helper.assertTrue(envoi.allies().contains(soldat.getId()) && !envoi.ennemis().contains(soldat.getId()), "la ville qui l'envoie ne voit pas son soldat en bleu");
                helper.assertTrue(cible.ennemis().contains(soldat.getId()) && !cible.allies().contains(soldat.getId()), "la ville visée ne voit pas le soldat en rouge");
            }
            helper.assertTrue(envoi.etendards().isEmpty() && cible.etendards().isEmpty(), "un étendard avant l'assaut");
            helper.assertTrue(!envoi.ennemis().contains(banc.joueurs.get(1).getId()) && !cible.ennemis().contains(banc.joueurs.get(0).getId()), "un joueur a un contour avant l'assaut");
            helper.assertTrue(CampsSync.vue(neutre[0]).vide(), "un neutre a un camp");
            helper.assertTrue(WarMarches.recall(server, villes[0], villes[1].getID()) == null, "rappel refusé");
            helper.assertTrue(CampsSync.vue(banc.joueurs.get(0)).vide() && CampsSync.vue(banc.joueurs.get(1)).vide(), "des camps après le rappel");
        }));
    }

    private static List<AssaultTroop> soldats(final BancRoutes banc)
    {
        return banc.level.getEntitiesOfClass(AssaultTroop.class, new net.minecraft.world.phys.AABB(banc.x0, BancRoutes.SOL - 10, banc.z0, banc.x0 + banc.w, BancRoutes.SOL + 20, banc.z0 + banc.h),
          WarMarches::isPuppet);
    }

    /** An oak on the grass at this height. */
    private static void arbre(final BancRoutes banc, final int x, final int sol, final int z)
    {
        banc.level.setBlock(banc.at(x, sol, z), Blocks.DIRT.defaultBlockState(), 2 | 16);
        for (int dy = 3; dy <= 6; dy++)
        {
            final int r = dy < 5 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    banc.level.setBlock(banc.at(x + dx, sol + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState()
                      .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, Math.max(1, Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - 5))), 2 | 16);
                }
            }
        }
        for (int y = 1; y <= 5; y++)
        {
            banc.level.setBlock(banc.at(x, sol + y, z), Blocks.OAK_LOG.defaultBlockState(), 2 | 16);
        }
    }
}
