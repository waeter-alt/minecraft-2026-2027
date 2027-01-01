package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteBuilder;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.PlayerWalls;
import fr.kodistan.interregne.war.PointDeDepart;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarRuinsData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * An assault that starts on our own road (R36, seen by Duncan on 2026-12-26): the troops broke the parapets of the war road's
 * bridge instead of going for the town. The road is laid for real by {@link RouteBuilder}, over a hollow, up to the gate of a
 * walled town.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteAssautTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 7;
    /** Height of the ground, above the bottom of the hollow the bridge crosses. */
    private static final int SOL = 7;
    /** Half side of the town's square wall. */
    private static final int MUR = 24;
    /** From the town hall, along the road: its first cell past the wall, the hollow, its last cell. */
    private static final int DEBUT = MUR + 4;
    private static final int CREUX = MUR + 12;
    private static final int CREUX_FIN = MUR + 42;
    private static final int FIN = MUR + 60;

    /** How far the road slants across its bridge: the straight line to the wall then crosses a parapet, as at Grisemont. */
    private static final int BIAIS = 14;

    private RouteAssautTests()
    {
    }

    /** From the middle of the bridge, the way the tutorial's rally falls on the war road. */
    @GameTest(template = "empty", batch = "route_assaut_pont", timeoutTicks = 1400)
    public static void lAssautPartDuPontSansLeCasser(final GameTestHelper helper)
    {
        assaut(helper, "pont", CREUX_FIN - 8, null);
    }

    /** From the road between its bridge and the gate, right in front of the wall. */
    @GameTest(template = "empty", batch = "route_assaut_porte", timeoutTicks = 2600)
    public static void lAssautPartDeLaRouteDevantLaPorte(final GameTestHelper helper)
    {
        assaut(helper, "porte", CREUX - 3, null);
    }

    /** A player's wall across the road is still cut through, even built of what our roads are made of; the road is not. */
    @GameTest(template = "empty", batch = "route_assaut_mur", timeoutTicks = 2400)
    public static void unMurDeJoueurEnTraversDeLaRouteEstPerce(final GameTestHelper helper)
    {
        assaut(helper, "mur", FIN - 4, Blocks.COBBLED_DEEPSLATE);
    }

    /** Troops start from open ground, never at the bottom of a ravine they could not climb out of. */
    @GameTest(template = "empty", batch = "route_assaut_ravin", timeoutTicks = 200)
    public static void leRalliementEviteUnRavin(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        sol(helper, false);
        final ServerPlayer pa = joueur(helper, "ra_a_ravin", new BlockPos(-20, SOL + 1, FIN));
        final ServerPlayer pd = joueur(helper, "ra_d_ravin", new BlockPos(3, SOL + 1, 3));
        final IColony a = AdminTests.town(helper, pa, "Route ravin " + NEXT.incrementAndGet(), new BlockPos(0, SOL + 1, 140));
        final IColony d = AdminTests.town(helper, pd, "Route ravinée " + NEXT.incrementAndGet(), new BlockPos(0, SOL + 1, 0));
        final Runnable nettoyer = () -> {
            for (final IColony town : new IColony[] {a, d})
            {
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
            vider(helper);
        };
        etape(nettoyer, () -> {
            BancRoutes.terres(level, a, 1);
            BancRoutes.terres(level, d, 1);
            final BlockPos plat = PointDeDepart.immediat(level, a, d, 6, 3, null).etendard();
            helper.assertTrue(plat.getY() == d.getCenter().getY(), "ralliement attendu sur le plat : " + plat);
            for (final int demi : new int[] {1, 12})
            {
                for (final BlockPos pos : BlockPos.betweenClosed(plat.offset(-20, -6, -demi), plat.offset(20, -1, demi)))
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                final BlockPos choisi = PointDeDepart.immediat(level, a, d, 6, 3, null).etendard();
                helper.assertTrue(choisi.getY() >= plat.getY(),
                  "les troupes se rallient au fond d'un ravin large de " + (2 * demi + 1) + " : " + choisi + " au lieu de " + plat);
            }
            // The same spot in a valley a troop walks up on both sides is no ravine
            for (final BlockPos pos : BlockPos.betweenClosed(plat.offset(-20, -6, -14), plat.offset(20, 9, 14)))
            {
                final boolean plein = pos.getY() - plat.getY() < Math.min(9, Math.abs(pos.getX() - plat.getX()));
                level.setBlock(pos, (plein ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            final BlockPos vallon = PointDeDepart.immediat(level, a, d, 6, 3, null).etendard();
            helper.assertTrue(plat.getX() == vallon.getX() && plat.getZ() == vallon.getZ(), "un vallon praticable est écarté : " + vallon + " au lieu de " + plat);
        });
        nettoyer.run();
        helper.succeed();
    }

    /**
     * @param depart where the troops appear, in blocks from the town hall along the road
     * @param mur    a wall of this block right across the road and the whole plot, or null for none
     */
    private static void assaut(final GameTestHelper helper, final String tag, final int depart, final Block mur)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        sol(helper, true);
        final ServerPlayer pa = joueur(helper, "ra_a_" + tag, new BlockPos(-20, SOL + 1, FIN));
        final ServerPlayer pd = joueur(helper, "ra_d_" + tag, new BlockPos(3, SOL + 1, 3));
        final IColony a = AdminTests.town(helper, pa, "Route assaillante " + tag + NEXT.incrementAndGet(), new BlockPos(0, SOL + 1, 140));
        // Its land stays off the road, which would otherwise not be built there
        BancRoutes.terres(level, a, 1);
        final IColony d = AdminTests.town(helper, pd, "Route visée " + tag + NEXT.incrementAndGet(), new BlockPos(0, SOL + 1, 0));
        final BlockPos hall = d.getCenter();
        final int ccx = hall.getX() >> 4;
        final int ccz = hall.getZ() >> 4;
        final RouteRegistry routes = RouteRegistry.get(server);
        final int[] route = {-1};
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                level.setChunkForced(ccx + dx, ccz + dz, true);
            }
        }
        final Runnable nettoyer = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                if (pair[1] == d)
                {
                    WarAssaults.recall(pair[0], pair[1].getID());
                }
            }
            if (route[0] >= 0)
            {
                routes.erase(route[0]);
            }
            WallRegistry.get(server).remove(d);
            for (final IColony town : new IColony[] {a, d})
            {
                WarRuinsData.forget(server, RegionalTreasury.keyOf(town));
                Wars.get(server).removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
            vider(helper);
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    level.setChunkForced(ccx + dx, ccz + dz, false);
                }
            }
        };
        final Map<BlockPos, BlockState> pose = new HashMap<>();
        final List<BlockPos> obstacle = new ArrayList<>();
        final Map<Integer, Vec3> avant = new HashMap<>();
        final double[] saut = {0};
        final long[] lance = {-1};
        final Herses.Herse[] herse = {null};
        etape(nettoyer, () -> {
            d.getBuildingManager().getTownHall().setBuildingLevel(2);
            final List<WallTrace.Point> carre = List.of(new WallTrace.Point(hall.getX() - MUR, hall.getZ() - MUR), new WallTrace.Point(hall.getX() + MUR, hall.getZ() - MUR),
              new WallTrace.Point(hall.getX() + MUR, hall.getZ() + MUR), new WallTrace.Point(hall.getX() - MUR, hall.getZ() + MUR));
            pd.setGameMode(GameType.CREATIVE);
            Walls.build(pd, new WallBuildPayload(d.getID(), WallTrace.flat(carre), WallTrace.flat(List.of(new WallTrace.Point(hall.getX(), hall.getZ() + MUR))), true, 1));
            final ConstructionManager.SiteView site = ConstructionManager.sitesOf(d).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
            helper.assertTrue(site != null && ConstructionManager.finishNow(d, site.anchor()), "pas de muraille : " + Walls.dernierRefus());

            final RoutePlan plan = plan(hall);
            final RouteBuilder chantier = new RouteBuilder(level, plan, RouteEnds.of(level, d, hall, hall.south(FIN)), null, true);
            for (int i = 0; i < chantier.cells(); i++)
            {
                for (final RouteStep pas : chantier.slice(i))
                {
                    level.setBlock(pas.pos(), pas.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    pose.put(pas.pos(), pas.state());
                }
            }
            routes.record(plan, null, null, true);
            route[0] = routes.roadCount() - 1;
            pose.values().removeIf(state -> !WarAssaults.isDesignedBlock(state));
            // Whatever a later step of the road laid over an earlier one
            pose.replaceAll((pos, state) -> level.getBlockState(pos));
            helper.assertTrue(pose.values().stream().anyMatch(state -> state.is(Blocks.POLISHED_BLACKSTONE_BRICKS)), "la route n'a pas de pont à parapets");
            if (mur != null)
            {
                for (int x = -44; x <= 44; x++)
                {
                    for (int y = 1; y <= 4; y++)
                    {
                        final BlockPos pos = new BlockPos(hall.getX() + x, hall.getY() - 1 + y, hall.getZ() + FIN - 9);
                        if (level.getBlockState(pos).isAir())
                        {
                            level.setBlock(pos, mur.defaultBlockState(), Block.UPDATE_CLIENTS);
                            obstacle.add(pos);
                        }
                    }
                }
            }
        });
        Wars.get(server).declare(a.getID(), d.getID(), server.overworld().getGameTime() - Diplomacy.noticeTicks() - 1);
        helper.runAfterDelay(70, () -> etape(nettoyer, () -> {
            final BlockPos rally = new BlockPos(hall.getX() + ecart(depart), hall.getY(), hall.getZ() + depart);
            final String refus = WarAssaults.launch(level, a, d, null, Collections.nCopies(6, 2), Collections.nCopies(3, 2), rally, false);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            // Declared more than a second ago: the war has shut the gate the troops now come to
            herse[0] = Herses.toutes(server, d).getFirst();
            helper.assertTrue(Boolean.FALSE.equals(Herses.ouverte(level, herse[0])), "la guerre n'a pas fermé la porte");
            lance[0] = level.getGameTime();
        }));
        // In front of the gate, up to the breach itself: the road under it must outlive the rampart
        final boolean breche = tag.equals("porte");
        final int rempart = level.getHeight(Heightmap.Types.MOTION_BLOCKING, hall.getX(), hall.getZ() + MUR);
        helper.onEachTick(() -> {
            if (lance[0] < 0 || !WarAssaults.hasAssault(d))
            {
                return;
            }
            for (final AssaultTroop troop : WarAssaults.troopsOf(d))
            {
                final Vec3 hier = avant.put(troop.getId(), troop.position());
                if (hier != null)
                {
                    saut[0] = Math.max(saut[0], Math.hypot(troop.getX() - hier.x, troop.getZ() - hier.z));
                }
            }
            final double[] coups = WarAssaults.strikeDistances(d);
            final long duree = level.getGameTime() - lance[0];
            final boolean ouverte = level.getHeight(Heightmap.Types.MOTION_BLOCKING, hall.getX(), hall.getZ() + MUR) < rempart - 2
                                      && herse[0].blocs().stream().allMatch(pos -> level.getBlockState(pos).isAir());
            if ((coups == null || coups[1] < 6 || breche && !ouverte) && duree < (mur == null && !breche ? 500 : 2200))
            {
                return;
            }
            lance[0] = -1;
            etape(nettoyer, () -> {
                final StringBuilder casses = new StringBuilder();
                int manque = 0;
                for (final Map.Entry<BlockPos, BlockState> bloc : pose.entrySet())
                {
                    if (!level.getBlockState(bloc.getKey()).is(bloc.getValue().getBlock()) && manque++ < 6)
                    {
                        casses.append(' ').append(bloc.getValue().getBlock()).append('@').append(bloc.getKey().subtract(hall).toShortString());
                    }
                }
                final StringBuilder ou = new StringBuilder();
                WarAssaults.troopsOf(d).forEach(troop -> ou.append(" [").append(troop.blockPosition().subtract(hall).toShortString()).append(']'));
                final long perces = obstacle.stream().filter(pos -> level.getBlockState(pos).isAir()).count();
                final String bilan = tag + " : " + (coups == null ? 0 : (int) coups[1]) + " premiers coups en " + duree + " ticks, " + manque + " blocs de route cassés" + casses
                                       + ", mur percé de " + perces + ", ruines " + PlayerWalls.pierced(level, d) + ", chrono arrêté " + WarAssaults.wallDelay(d)
                                       + ", plus grand pas " + String.format(java.util.Locale.ROOT, "%.2f", saut[0]) + ", troupes" + ou;
                InterregneMod.LOGGER.info("RouteAssautTests {}", bilan);
                helper.assertTrue(manque == 0, bilan);
                helper.assertTrue(!breche || ouverte, "le rempart ou sa herse tient encore ; " + bilan);
                helper.assertTrue(coups != null && coups[1] >= 6, "la ville n'est pas attaquée ; " + bilan);
                helper.assertTrue(saut[0] < 2, "une troupe a été téléportée ; " + bilan);
                helper.assertTrue(PlayerWalls.pierced(level, d) == perces, "la route est dans les ruines ; " + bilan);
                helper.assertTrue(mur == null ? WarAssaults.wallDelay(d) == 0 : perces >= 2 && perces <= 6, bilan);
                nettoyer.run();
                helper.succeed();
            });
        });
    }

    /** How far aside of the gate the road runs at this distance from the town hall. */
    private static int ecart(final int z)
    {
        return -BIAIS * Math.clamp(z - CREUX, 0, CREUX_FIN - CREUX) / (CREUX_FIN - CREUX);
    }

    /** South from the gate, slanting across a bridge over the hollow; one step at a time, never diagonal, as the planner's. */
    private static RoutePlan plan(final BlockPos hall)
    {
        final List<int[]> cases = new ArrayList<>();
        int x = 0;
        for (int z = DEBUT; z <= FIN; z++)
        {
            cases.add(new int[] {x, z});
            while (x != ecart(z))
            {
                x--;
                cases.add(new int[] {x, z});
            }
        }
        final int n = cases.size();
        final int[] xs = new int[n];
        final int[] ys = new int[n];
        final int[] zs = new int[n];
        final byte[] mode = new byte[n];
        final byte[] half = new byte[n];
        for (int i = 0; i < n; i++)
        {
            final int z = cases.get(i)[1];
            xs[i] = hall.getX() + cases.get(i)[0];
            ys[i] = hall.getY() - 1;
            zs[i] = hall.getZ() + z;
            mode[i] = z >= CREUX && z <= CREUX_FIN ? RoutePlan.BRIDGE : RoutePlan.SURFACE;
            half[i] = 3;
        }
        return RoutePlan.restore(xs, zs, ys, mode, new boolean[n], half);
    }

    /** Grass at {@link #SOL}, with or without a hollow right across the plot under the bridge, nothing above. */
    private static void sol(final GameTestHelper helper, final boolean creux)
    {
        final ServerLevel level = helper.getLevel();
        for (int x = -44; x <= 44; x++)
        {
            for (int z = -44; z <= FIN + 40; z++)
            {
                final int haut = creux && z > CREUX && z < CREUX_FIN ? 1 : SOL;
                for (int y = 0; y <= SOL + 20; y++)
                {
                    final BlockState state = y > haut ? Blocks.AIR.defaultBlockState() : y == haut ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                    level.setBlock(helper.absolutePos(new BlockPos(x, y, z)), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    private static void vider(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-44, 2, -44)), helper.absolutePos(new BlockPos(44, SOL + 20, FIN + 40))))
        {
            if (!level.getBlockState(pos).isAir())
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(FIN + 20))
          .forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static ServerPlayer joueur(final GameTestHelper helper, final String nom, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void etape(final Runnable nettoyer, final Runnable corps)
    {
        try
        {
            corps.run();
        }
        catch (final RuntimeException e)
        {
            nettoyer.run();
            throw e;
        }
    }
}
