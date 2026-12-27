package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What a town pays for its walls ({@code Walls.build} and {@code demolish}, the packets' handlers once the town is
 * known): the first one is a gift whatever its length, with its towers and its first gate (the further gates keep their
 * price), nothing comes back when it is torn down, the next one is paid and refunded, a refusal leaves the gift whole,
 * and the course's « murailles » step is still ticked. And what stops a wall: a building of the town, nothing else a
 * player left on the ground; an open wall needs no gate.
 * <p>
 * Each test lays its own ground far from the test grid (a wall is much larger than a test's cell) and keeps those chunks
 * loaded while it runs.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class WallOfferTests
{
    private static final WallLevels.Level LEVEL = WallLevels.of(1);
    private static final int Y = 64;

    private WallOfferTests()
    {
    }

    // --- Set-up ---

    /**
     * A stand-in town centred here, whose town hall is at level 2 (walls unlock there) and whose land has no limit.
     */
    private static IColony town(final ServerLevel level, final int id, final BlockPos center)
    {
        return (IColony) Proxy.newProxyInstance(WallOfferTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getCenter" -> center;
            case "getWorld" -> level;
            case "isCoordInColony" -> true;
            case "getBuildingManager" -> manager(method.getReturnType(), id);
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString", "getName" -> "ville-muraille-" + id;
            default -> nothing(method.getReturnType());
        });
    }

    /** The stand-in towns' buildings, by town: a box each, at its highest level. */
    private static final Map<Integer, Map<BlockPos, com.minecolonies.api.colony.buildings.IBuilding>> BUILDINGS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Object manager(final Class<?> type, final int id)
    {
        return Proxy.newProxyInstance(WallOfferTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName())
        {
            case "getBuildings" -> BUILDINGS.getOrDefault(id, Map.of());
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "batiments-" + id;
            default -> nothing(method.getReturnType());
        });
    }

    /** A building of the stand-in town standing in this box. */
    private static void building(final int id, final BlockPos from, final BlockPos to)
    {
        final Object building = Proxy.newProxyInstance(WallOfferTests.class.getClassLoader(), new Class<?>[] {com.minecolonies.api.colony.buildings.IBuilding.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getCorners" -> new net.minecraft.util.Tuple<>(from, to);
              case "getPosition", "getID" -> from;
              case "getBuildingLevel", "getMaxBuildingLevel" -> 1;
              // The course counts the town's buildings by kind once the site starts
              case "getBuildingType" -> com.minecolonies.api.colony.buildings.ModBuildings.home.get();
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString" -> "batiment-" + from.toShortString();
              default -> nothing(method.getReturnType());
          });
        BUILDINGS.computeIfAbsent(id, k -> new java.util.concurrent.ConcurrentHashMap<>()).put(from, (com.minecolonies.api.colony.buildings.IBuilding) building);
    }

    private static Object stub(final Class<?> type)
    {
        return Proxy.newProxyInstance(WallOfferTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName())
        {
            case "getBuildingLevel" -> 2;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "stub-" + type.getSimpleName();
            default -> nothing(method.getReturnType());
        });
    }

    private static Object nothing(final Class<?> returned)
    {
        if (returned == boolean.class)
        {
            return false;
        }
        if (returned == int.class)
        {
            return 0;
        }
        if (returned == long.class)
        {
            return 0L;
        }
        if (returned == double.class)
        {
            return 0.0;
        }
        if (returned == float.class)
        {
            return 0f;
        }
        if (returned == List.class || returned == Collection.class)
        {
            return List.of();
        }
        if (returned == Set.class)
        {
            return Set.of();
        }
        if (returned == Map.class)
        {
            return Map.of();
        }
        if (returned == Optional.class)
        {
            return Optional.empty();
        }
        return returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned) : null;
    }

    /** Natural ground under this rectangle, its chunks kept loaded until {@link #release}. */
    private static void ground(final ServerLevel level, final List<long[]> forced, final int minX, final int minZ, final int maxX, final int maxZ)
    {
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
        {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
            {
                if (level.setChunkForced(cx, cz, true))
                {
                    forced.add(new long[] {cx, cz});
                }
                level.getChunk(cx, cz);
            }
        }
        for (int x = minX; x <= maxX; x++)
        {
            for (int z = minZ; z <= maxZ; z++)
            {
                level.setBlock(new BlockPos(x, Y, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
        }
    }

    /** Ground under a square trace's four sides only, wide enough for the wall, its towers and its gates. */
    private static void ring(final ServerLevel level, final List<long[]> forced, final int x, final int z, final int side)
    {
        final int m = 12;
        ground(level, forced, x - m, z - m, x + side + m, z + m);
        ground(level, forced, x - m, z + side - m, x + side + m, z + side + m);
        ground(level, forced, x - m, z - m, x + m, z + side + m);
        ground(level, forced, x + side - m, z - m, x + side + m, z + side + m);
    }

    private static void release(final GameTestHelper helper, final List<long[]> forced, final IColony colony)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final String key = RegionalTreasury.keyOf(colony);
        WallRegistry.get(server).forget(key);
        BUILDINGS.remove(colony.getID());
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        treasury.spend(colony, treasury.balance(colony));
        treasury.forget(key);
        TutorialData.get(server).forget(key);
        for (final long[] chunk : forced)
        {
            helper.getLevel().setChunkForced((int) chunk[0], (int) chunk[1], false);
        }
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name)
    {
        return EcoTests.survivor(helper, UUID.randomUUID(), name);
    }

    private static List<WallTrace.Point> square(final int x, final int z, final int side)
    {
        return List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + side, z), new WallTrace.Point(x + side, z + side), new WallTrace.Point(x, z + side));
    }

    private static WallLayout layout(final ServerLevel level, final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> gates)
    {
        return WallLayout.of(points, closed, gates, LEVEL, (x, z) -> Terrain.probe(level, x, z), (x, z) -> true);
    }

    /** Gates where the planner would put them for a mouse on each of these cells. */
    private static List<WallTrace.Point> gates(final GameTestHelper helper, final List<WallTrace.Point> points, final boolean closed, final WallTrace.Point... hovers)
    {
        final List<WallTrace.Point> gates = new ArrayList<>();
        for (final WallTrace.Point hover : hovers)
        {
            final WallTrace.Point spot = layout(helper.getLevel(), points, closed, gates).gateSpot(hover, gates);
            if (spot == null)
            {
                helper.fail("aucune porte possible près de " + hover);
            }
            gates.add(spot);
        }
        EcoTests.expect(helper, 0, layout(helper.getLevel(), points, closed, gates).blocked(), "tracé de test sans rouge");
        return gates;
    }

    private static WallBuildPayload payload(final IColony colony, final List<WallTrace.Point> points, final List<WallTrace.Point> gates, final boolean closed)
    {
        return new WallBuildPayload(colony.getID(), WallTrace.flat(points), WallTrace.flat(gates), closed, 1);
    }

    private static long balance(final GameTestHelper helper, final IColony colony)
    {
        return RegionalTreasury.get(helper.getLevel().getServer()).balance(colony);
    }

    private static WallRegistry registry(final GameTestHelper helper)
    {
        return WallRegistry.get(helper.getLevel().getServer());
    }

    // --- Tests ---

    /**
     * The shortest wall that takes a gate: free the first time, the course's step ticked, nothing back when torn down;
     * the same wall again is paid in full and refunded in full.
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void premiereOffertePuisPayante(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final List<long[]> forced = new ArrayList<>();
        final int x = 40_000;
        final int z = 40_000;
        ground(level, forced, x - 16, z - 16, x + 48, z + 16);
        final IColony colony = town(level, 9871, new BlockPos(x + 10, Y, z));
        final String key = RegionalTreasury.keyOf(colony);
        final ServerPlayer player = player(helper, "muraille-9871");
        Tutorial.entry(server, colony);
        RegionalTreasury.get(server).credit(colony, 5_000);

        final List<WallTrace.Point> points = List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + 24, z));
        final List<WallTrace.Point> gates = gates(helper, points, false, new WallTrace.Point(x + 12, z));
        final long price = layout(level, points, false, gates).cost(LEVEL);
        EcoTests.check(helper, price > 0, "ce tracé a un prix : " + price);
        EcoTests.check(helper, registry(helper).firstWallOffered(key), "une ville neuve a sa première muraille offerte");

        final long before = balance(helper, colony);
        Walls.build(player, colony, payload(colony, points, gates, false));
        EcoTests.check(helper, Walls.building(colony), "le premier chantier démarre");
        EcoTests.check(helper, balance(helper, colony) >= before, "première muraille : rien de débité (" + before + " → " + balance(helper, colony) + ")");
        EcoTests.expect(helper, 0, registry(helper).of(colony).spent(), "rien de dépensé pour la muraille offerte");
        EcoTests.check(helper, !registry(helper).firstWallOffered(key), "l'offre est consommée au lancement du chantier");
        EcoTests.check(helper, Tutorial.entry(server, colony).actions().contains(Parcours.MURAILLE), "l'action « muraille » du tuto est cochée");
        EcoTests.check(helper, Parcours.fait(Parcours.byId(Parcours.MURAILLES), Tutorial.etat(server, colony, player)), "l'étape « murailles » est faite");
        // The course's reward may have come in at the launch: the free wall is measured from here on
        final long kept = balance(helper, colony);

        final int[] step = {0};
        helper.onEachTick(() -> {
            if (Walls.building(colony) || step[0] > 3)
            {
                return;
            }
            switch (step[0]++)
            {
                case 0 ->
                {
                    Walls.demolish(player, colony);
                    EcoTests.check(helper, Walls.building(colony), "la démolition démarre");
                }
                case 1 ->
                {
                    EcoTests.check(helper, registry(helper).of(colony) == null, "la muraille est tombée");
                    EcoTests.expect(helper, kept, balance(helper, colony), "remboursement nul pour la muraille offerte");
                    EcoTests.check(helper, !registry(helper).firstWallOffered(key), "la démolition ne rend pas l'offre");
                    Walls.build(player, colony, payload(colony, points, gates, false));
                    EcoTests.check(helper, Walls.building(colony), "le deuxième chantier démarre");
                    EcoTests.expect(helper, kept - price, balance(helper, colony), "la deuxième muraille est payée en entier");
                    EcoTests.expect(helper, price, registry(helper).of(colony).spent(), "dépense gardée pour la deuxième");
                }
                case 2 ->
                {
                    Walls.demolish(player, colony);
                    EcoTests.check(helper, Walls.building(colony), "la deuxième démolition démarre");
                }
                default ->
                {
                    EcoTests.expect(helper, kept, balance(helper, colony), "la muraille payée est remboursée en entier");
                    release(helper, forced, colony);
                    helper.succeed();
                }
            }
        });
    }

    /**
     * A wall along the edge of the starting land, five gates: the wall, its towers and its first gate are the gift, the
     * four other gates keep their price (60 + 120 + 240 + 480). Without that sum nothing starts and the gift stays whole.
     */
    @GameTest(template = "empty", timeoutTicks = 3600)
    public static void grandeMurailleOfferteSaufLesPortesEnPlus(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final List<long[]> forced = new ArrayList<>();
        final int x = 42_000;
        final int z = 40_000;
        final int side = 160;
        ring(level, forced, x, z, side);
        final IColony colony = town(level, 9872, new BlockPos(x + side / 2, Y, z + side / 2));
        final String key = RegionalTreasury.keyOf(colony);
        final ServerPlayer player = player(helper, "muraille-9872");
        Tutorial.entry(server, colony);

        final List<WallTrace.Point> points = square(x, z, side);
        final List<WallTrace.Point> gates = gates(helper, points, true, new WallTrace.Point(x + 80, z), new WallTrace.Point(x + side, z + 80),
          new WallTrace.Point(x + 80, z + side), new WallTrace.Point(x, z + 80), new WallTrace.Point(x + 40, z));
        final WallLayout layout = layout(level, points, true, gates);
        EcoTests.check(helper, layout.cost(LEVEL) > 2_000, "une grande muraille à cinq portes vaut cher : " + layout.cost(LEVEL));
        EcoTests.expect(helper, 900, layout.gatesCost(LEVEL), "les quatre portes en plus");
        EcoTests.expect(helper, 0, balance(helper, colony), "la ville n'a rien");

        Walls.build(player, colony, payload(colony, points, gates, true));
        EcoTests.check(helper, !Walls.building(colony), "sans de quoi payer les portes en plus : refusé");
        EcoTests.check(helper, Walls.dernierRefus().contains("portes en plus") && Walls.dernierRefus().contains("offerts"), "le refus dit ce qui est à payer : " + Walls.dernierRefus());
        EcoTests.check(helper, registry(helper).firstWallOffered(key), "ce refus ne consomme pas l'offre");

        // One gate: nothing to pay at all, whatever the length
        final long credited = 900 + 55;
        RegionalTreasury.get(server).credit(colony, credited);
        final long before = balance(helper, colony);
        Walls.build(player, colony, payload(colony, points, gates, true));
        EcoTests.check(helper, Walls.building(colony), "le chantier démarre : " + Walls.dernierRefus());
        EcoTests.expect(helper, 5, registry(helper).of(colony).gates().size(), "les cinq portes sont du chantier");
        EcoTests.expect(helper, 900, registry(helper).of(colony).spent(), "seules les portes 2 à 5 sont dépensées");
        EcoTests.check(helper, balance(helper, colony) >= before - 900, "rien d'autre n'est débité (" + before + " → " + balance(helper, colony) + ")");
        EcoTests.check(helper, !registry(helper).firstWallOffered(key), "l'offre est consommée");
        helper.onEachTick(() -> {
            if (!Walls.building(colony))
            {
                EcoTests.expect(helper, 900, registry(helper).of(colony).spent(), "la démolition rendra les portes payées, rien de plus");
                release(helper, forced, colony);
                helper.succeed();
            }
        });
    }

    /**
     * A wall refused (closed without a gate, then through a building of the town) leaves the gift whole; a block a
     * player left on the trace is no refusal: the wall takes its place, and the building is never touched.
     */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void unRefusNeConsommePasLOffre(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final List<long[]> forced = new ArrayList<>();
        final int x = 44_000;
        final int z = 40_000;
        final int side = 40;
        ground(level, forced, x - 16, z - 16, x + side + 16, z + side + 16);
        final IColony colony = town(level, 9873, new BlockPos(x + side / 2, Y, z + side / 2));
        final String key = RegionalTreasury.keyOf(colony);
        final ServerPlayer player = player(helper, "muraille-9873");
        Tutorial.entry(server, colony);

        final List<WallTrace.Point> points = square(x, z, side);
        final List<WallTrace.Point> gates = gates(helper, points, true, new WallTrace.Point(x + 20, z));

        Walls.build(player, colony, payload(colony, points, List.of(), true));
        EcoTests.check(helper, !Walls.building(colony), "fermée sans porte : refusé");
        EcoTests.check(helper, registry(helper).firstWallOffered(key), "le refus « pas de porte » ne consomme pas l'offre");

        // A hut of the town across the east side: refused, said so, and not a block of it moves
        final BlockPos hutFrom = new BlockPos(x + side - 2, Y + 1, z + 18);
        final BlockPos hutTo = new BlockPos(x + side + 2, Y + 4, z + 22);
        for (final BlockPos pos : BlockPos.betweenClosed(hutFrom, hutTo))
        {
            level.setBlock(pos.immutable(), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        }
        building(9873, hutFrom, hutTo);
        Walls.build(player, colony, payload(colony, points, gates, true));
        EcoTests.check(helper, !Walls.building(colony), "à travers un bâtiment de la ville : refusé");
        EcoTests.check(helper, Walls.dernierRefus().contains("bâtiment"), "le refus dit pourquoi : " + Walls.dernierRefus());
        EcoTests.check(helper, registry(helper).of(colony) == null, "aucune muraille gardée après un refus");
        EcoTests.check(helper, registry(helper).firstWallOffered(key), "le refus « bâtiment » ne consomme pas l'offre");

        // The same hut no longer the town's (demolished in its books), its planks left standing, and a lone pillar on
        // the north side, taller than the wall: nothing is refused any more, the wall takes their place
        BUILDINGS.remove(9873);
        final BlockPos pillar = new BlockPos(x + 8, Y + 1, z);
        for (int dy = 0; dy < 14; dy++)
        {
            level.setBlock(pillar.above(dy), Blocks.COBBLESTONE.defaultBlockState(), 2);
        }
        // A hut beside the wall, two blocks from its side: no margin keeps the wall away, and the hut stays whole
        final BlockPos besideFrom = new BlockPos(x + 14, Y + 1, z + side + 5);
        final BlockPos besideTo = new BlockPos(x + 18, Y + 3, z + side + 9);
        for (final BlockPos pos : BlockPos.betweenClosed(besideFrom, besideTo))
        {
            level.setBlock(pos.immutable(), Blocks.BRICKS.defaultBlockState(), 2);
        }
        building(9873, besideFrom, besideTo);

        final long before = balance(helper, colony);
        Walls.build(player, colony, payload(colony, points, gates, true));
        EcoTests.check(helper, Walls.building(colony), "des blocs de joueur sur le tracé, un bâtiment à côté : le chantier démarre (" + Walls.dernierRefus() + ")");
        EcoTests.check(helper, balance(helper, colony) >= before, "et il est offert");
        EcoTests.expect(helper, 0, registry(helper).of(colony).spent(), "rien de dépensé");
        EcoTests.check(helper, !registry(helper).firstWallOffered(key), "l'offre est consommée cette fois");
        helper.onEachTick(() -> {
            if (!Walls.building(colony))
            {
                for (int dy = 0; dy < 14; dy++)
                {
                    EcoTests.check(helper, !level.getBlockState(pillar.above(dy)).is(Blocks.COBBLESTONE), "le pilier du joueur est dégagé à y+" + dy);
                }
                for (final BlockPos pos : BlockPos.betweenClosed(hutFrom, hutTo))
                {
                    EcoTests.check(helper, !level.getBlockState(pos).is(Blocks.OAK_PLANKS), "les planches laissées sur le tracé sont remplacées à " + pos.toShortString());
                }
                for (final BlockPos pos : BlockPos.betweenClosed(besideFrom, besideTo))
                {
                    EcoTests.check(helper, level.getBlockState(pos).is(Blocks.BRICKS), "le bâtiment voisin n'est pas touché à " + pos.toShortString());
                }
                release(helper, forced, colony);
                helper.succeed();
            }
        });
    }

    /**
     * « Réparer » (the standing wall's own drawing sent again): on a whole wall nothing is taken and no site starts, even
     * beside a building where a tower's rim was left out; a block knocked off, it costs the retouch price and comes back.
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void uneMurailleIntacteNeSeRepareNiNeSePaie(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final List<long[]> forced = new ArrayList<>();
        final int x = 48_000;
        final int z = 40_000;
        ground(level, forced, x - 16, z - 16, x + 48, z + 16);
        final IColony colony = town(level, 9875, new BlockPos(x + 10, Y, z));
        final ServerPlayer player = player(helper, "muraille-9875");
        Tutorial.entry(server, colony);
        // One block off the first tower's rim: its margin takes a few cells of the rim, not the tower's centre
        building(9875, new BlockPos(x - 10, Y + 1, z - 2), new BlockPos(x - 4, Y + 4, z + 3));

        final List<WallTrace.Point> points = List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + 30, z));
        final List<WallTrace.Point> gates = gates(helper, points, false, new WallTrace.Point(x + 15, z));
        Walls.build(player, colony, payload(colony, points, gates, false));
        EcoTests.check(helper, Walls.building(colony), "le chantier démarre : " + Walls.dernierRefus());

        final BlockPos bloc = new BlockPos(x + 7, Y + 3, z);
        final long[] avant = {0};
        final int[] step = {0};
        helper.onEachTick(() -> {
            if (Walls.building(colony) || step[0] > 1)
            {
                return;
            }
            switch (step[0]++)
            {
                case 0 ->
                {
                    RegionalTreasury.get(server).credit(colony, 500);
                    avant[0] = balance(helper, colony);
                    // Snow on the crest is no damage
                    level.setBlock(new BlockPos(x + 7, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + 7, z), z), Blocks.SNOW.defaultBlockState(), 2);
                    Walls.build(player, colony, payload(colony, points, gates, false));
                    EcoTests.expect(helper, avant[0], balance(helper, colony), "réparer une muraille intacte ne coûte rien");
                    EcoTests.check(helper, !Walls.building(colony), "aucun chantier sur une muraille intacte");
                    EcoTests.expect(helper, 0, registry(helper).of(colony).spent(), "rien ne s'ajoute à sa valeur");

                    EcoTests.check(helper, !level.getBlockState(bloc).isAir(), "le mur est là où le test le casse");
                    final int trous = Walls.trous(level, colony);
                    level.setBlock(bloc, Blocks.AIR.defaultBlockState(), 2);
                    EcoTests.expect(helper, trous + 1, Walls.trous(level, colony), "une brèche ouverte pendant que le planificateur est affiché se voit");
                    EcoTests.check(helper, Walls.manque(level, colony) > 0, "et compte comme une réparation à faire");
                    Walls.build(player, colony, payload(colony, points, gates, false));
                    EcoTests.check(helper, Walls.building(colony), "un bloc manque : la réparation démarre");
                    EcoTests.expect(helper, avant[0] - LEVEL.retouchPrice(), balance(helper, colony), "au prix d'une retouche");
                }
                default ->
                {
                    EcoTests.check(helper, !level.getBlockState(bloc).isAir(), "le bloc est reposé");
                    Walls.build(player, colony, payload(colony, points, gates, false));
                    EcoTests.check(helper, !Walls.building(colony), "réparée, elle est de nouveau intacte");
                    release(helper, forced, colony);
                    helper.succeed();
                }
            }
        });
    }

    /**
     * An open wall is walked round: it needs no gate. Two towers and the stretch between them, nothing else.
     */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void uneMurailleOuverteSePasseDePorte(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final List<long[]> forced = new ArrayList<>();
        final int x = 46_000;
        final int z = 40_000;
        ground(level, forced, x - 16, z - 16, x + 32, z + 16);
        final IColony colony = town(level, 9874, new BlockPos(x + 6, Y, z));
        final String key = RegionalTreasury.keyOf(colony);
        final ServerPlayer player = player(helper, "muraille-9874");
        Tutorial.entry(server, colony);

        // Ten blocks: too short for any gate, the trace a beginner's « two clicks » gives
        final List<WallTrace.Point> points = List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + 10, z));
        Walls.build(player, colony, payload(colony, points, List.of(), false));
        EcoTests.check(helper, Walls.building(colony), "ouverte, sans porte : le chantier démarre (" + Walls.dernierRefus() + ")");
        EcoTests.expect(helper, 0, registry(helper).of(colony).spent(), "offerte");
        EcoTests.check(helper, !registry(helper).firstWallOffered(key), "l'offre est consommée");
        EcoTests.check(helper, Tutorial.entry(server, colony).actions().contains(Parcours.MURAILLE), "l'action « muraille » du tuto est cochée");
        helper.onEachTick(() -> {
            if (!Walls.building(colony))
            {
                EcoTests.check(helper, !level.getBlockState(new BlockPos(x + 5, Y + 2, z)).isAir(), "le mur est debout");
                release(helper, forced, colony);
                helper.succeed();
            }
        });
    }
}
