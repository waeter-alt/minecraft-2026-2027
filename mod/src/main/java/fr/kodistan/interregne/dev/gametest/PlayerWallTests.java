package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.PlayerWalls;
import fr.kodistan.interregne.war.WallPierce;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarRuinsData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Players' walls in an assault, the rules Duncan validated on 2026-12-19 (memory murs-joueurs-assaut): the troops
 * break through a player's wall instead of teleporting, one narrow corridor only, the clock stands still meanwhile
 * (a minute at most, then a charge opens the rest), natural terrain is never touched, nothing drops, and "Tout
 * reconstruire" puts the broken blocks back except where the player built since.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerWallTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 6;
    /** Where the troops appear: this far east of the defender's town hall, on the same floor. */
    private static final int RALLY = 30;
    private static final int HIGH = 3;

    private PlayerWallTests()
    {
    }

    /** Rules 1, 3 and 5: a plank wall all round the town is pierced by one corridor two blocks high, the clock stands still meanwhile. */
    @GameTest(template = "empty", batch = "murs_assaut_bois", timeoutTicks = 2400)
    public static void aPlankWallIsPiercedByOneNarrowCorridor(final GameTestHelper helper)
    {
        siege(helper, "bois", Blocks.OAK_PLANKS, 2, 0, (town, ring, broken, start) -> {
            helper.assertTrue(broken >= 2, "les troupes sont entrées sans rien casser (téléportées ?) : " + broken + " bloc(s) cassé(s)");
            helper.assertTrue(broken <= 2 * 2 + 2, "un seul couloir étroit : " + broken + " blocs cassés sur " + ring.size());
            helper.assertTrue(WarAssaults.wallDelay(town) > 0, "le chrono n'a jamais été arrêté pendant la percée");
            final long pushed = WarAssaults.deadline(town) - start;
            helper.assertTrue(Math.abs(pushed - WarAssaults.wallDelay(town)) <= 2,
              "le chrono a reculé de " + pushed + " ticks pour " + WarAssaults.wallDelay(town) + " ticks de percée");
            noDrops(helper, Items.OAK_PLANKS);
            helper.assertTrue(PlayerWalls.pierced(helper.getLevel(), town) >= broken, "blocs cassés non enregistrés pour la reconstruction");
        });
    }

    /** Rule 4: the delay used up, a charge opens the whole corridor at once through three blocks of obsidian. */
    @GameTest(template = "empty", batch = "murs_assaut_charge", timeoutTicks = 2400)
    public static void theDelayUsedUpAChargeOpensTheRest(final GameTestHelper helper)
    {
        siege(helper, "charge", Blocks.OBSIDIAN, 3, WallPierce.DELAY_CAP - 40, (town, ring, broken, start) -> {
            helper.assertTrue(broken >= 3 * 2, "l'obsidienne n'a pas été ouverte : " + broken + " bloc(s)");
            helper.assertTrue(broken <= 3 * 2 + 3, "la charge a ouvert plus qu'un couloir : " + broken);
            helper.assertTrue(WarAssaults.wallDelay(town) == WallPierce.DELAY_CAP, "retard non plafonné : " + WarAssaults.wallDelay(town));
            final long pushed = WarAssaults.deadline(town) - start;
            helper.assertTrue(pushed <= 42, "le chrono a reculé de " + pushed + " ticks au-delà du plafond");
            noDrops(helper, Items.OBSIDIAN);
        });
    }

    /** Rule 6: a ring of natural stone is never touched, and the clock never stops for it. */
    @GameTest(template = "empty", batch = "murs_assaut_terre", timeoutTicks = 1200)
    public static void naturalTerrainIsNeverPierced(final GameTestHelper helper)
    {
        final Fixture fx = fixture(helper, "terre", Blocks.STONE, 2);
        helper.runAfterDelay(900, () -> fx.step(() -> {
            helper.assertTrue(missing(helper.getLevel(), fx.ring, Blocks.STONE) == 0, "la troupe a creusé dans la pierre naturelle");
            helper.assertTrue(WarAssaults.wallDelay(fx.defender) == 0, "chrono arrêté pour du terrain naturel");
            fx.clean.run();
            helper.succeed();
        }));
    }

    /**
     * "Tout reconstruire": the pierced blocks come back (a torch and a door with them, a chest empty), except where the
     * player built since; the record survives a restart, nothing dropped, the price is on the bill.
     */
    @GameTest(template = "empty", batch = "murs_assaut_rebuild", timeoutTicks = 300)
    public static void rebuildPutsBackThePiercedBlocks(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        floor(helper, -4, 24);
        final ServerPlayer owner = player(helper, "mur_rb", new BlockPos(1, 2, 1));
        final IColony town = AdminTests.town(helper, owner, "Mur rebâti " + NEXT.incrementAndGet(), new BlockPos(2, 2, 2));
        final Runnable clean = () -> {
            WarRuinsData.forget(level.getServer(), RegionalTreasury.keyOf(town));
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            ArenaSessionTests.leave(owner);
        };
        final BlockPos plank = helper.absolutePos(new BlockPos(10, 2, 10));
        final BlockPos torch = plank.east();
        final BlockPos chest = helper.absolutePos(new BlockPos(12, 2, 12));
        final BlockPos door = helper.absolutePos(new BlockPos(14, 2, 10));
        level.setBlock(plank, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(torch, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity box)
        {
            box.setItem(0, new ItemStack(Items.DIAMOND, 3));
        }
        final BlockState lower = Blocks.OAK_DOOR.defaultBlockState();
        level.setBlock(door, lower, Block.UPDATE_ALL);
        level.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);

        helper.runAfterDelay(70, () -> step(helper, clean, () -> {
            PlayerWalls.breakBlock(level, town, plank);
            PlayerWalls.breakBlock(level, town, chest);
            PlayerWalls.breakBlock(level, town, door);
            helper.assertTrue(level.getBlockState(torch).isAir(), "la torche est restée accrochée au vide");
            helper.assertTrue(level.getBlockState(door.above()).isAir(), "le haut de la porte est resté");
            final int pierced = PlayerWalls.pierced(level, town);
            helper.assertTrue(pierced == 5, "5 blocs cassés à remettre (planche, torche, coffre, 2 moitiés de porte), trouvé " + pierced);
            for (final net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {Items.OAK_PLANKS, Items.TORCH, Items.CHEST, Items.OAK_DOOR})
            {
                noDrops(helper, item);
            }
            helper.assertTrue(count(helper, Items.DIAMOND) == 3, "le contenu du coffre doit tomber là où il était");
            // Picked up at once: the tests next door count what lies on the ground
            for (final ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(chest).inflate(8)))
            {
                drop.discard();
            }
            helper.assertTrue(PlayerWalls.piercedPrice(pierced) > 0, "la remise en place des murs n'a pas de prix");
            final int afterRestart = WarRuinsData.roundTrip(level.getServer()).brokenOf(RegionalTreasury.keyOf(town), WarRuinsData.PIERCED, 0L).size();
            helper.assertTrue(afterRestart == pierced, "après un redémarrage : " + afterRestart + " blocs sur " + pierced);

            // The player built on the chest's spot since: left as it is
            level.setBlock(chest, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
            // No money: refused, nothing put back
            owner.setGameMode(GameType.SURVIVAL);
            WarAssaults.rebuildAll(owner, town);
            helper.assertTrue(level.getBlockState(plank).isAir(), "reconstruit sans payer");
            owner.setGameMode(GameType.CREATIVE);
            WarAssaults.rebuildAll(owner, town);
            helper.assertTrue(level.getBlockState(plank).is(Blocks.OAK_PLANKS), "la planche n'est pas revenue");
            helper.assertTrue(level.getBlockState(torch).is(Blocks.WALL_TORCH), "la torche n'est pas revenue");
            helper.assertTrue(level.getBlockState(door).is(Blocks.OAK_DOOR) && level.getBlockState(door.above()).is(Blocks.OAK_DOOR), "la porte n'est pas revenue entière");
            helper.assertTrue(level.getBlockState(chest).is(Blocks.COBBLESTONE), "la construction du joueur a été écrasée");
            helper.assertTrue(PlayerWalls.pierced(level, town) == 0, "des blocs restent à remettre");
            clean.run();
            helper.succeed();
        }));
    }

    /** The players' own blocks in a fallen building's footprint come back once it is rebuilt at the level it fell at. */
    @GameTest(template = "empty", batch = "murs_assaut_batiment", timeoutTicks = 300)
    public static void aFallenBuildingsBlocksComeBackWithItsRebuild(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        floor(helper, -4, 24);
        final ServerPlayer owner = player(helper, "mur_bat", new BlockPos(1, 2, 1));
        final IColony town = AdminTests.town(helper, owner, "Mur bâtiment " + NEXT.incrementAndGet(), new BlockPos(2, 2, 2));
        final Runnable clean = () -> {
            WarRuinsData.forget(level.getServer(), RegionalTreasury.keyOf(town));
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            ArenaSessionTests.leave(owner);
        };
        helper.runAfterDelay(20, () -> step(helper, clean, () -> {
            final BlockPos hut = town.getCenter();
            final IBuilding hall = town.getBuildingManager().getBuilding(hut);
            final int at = hall.getBuildingLevel();
            final BlockPos lamp = helper.absolutePos(new BlockPos(8, 2, 3));
            final BlockPos old = helper.absolutePos(new BlockPos(9, 2, 3));
            level.setBlock(lamp, Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(old, Blocks.BOOKSHELF.defaultBlockState(), Block.UPDATE_ALL);
            WarAssaults.debugRecordSwept(level, town, lamp, hut, at);
            WarAssaults.debugRecordSwept(level, town, old, hut, at + 1);
            level.setBlock(lamp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(old, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            WarAssaults.debugMarkRuined(level, hut);
            WarAssaults.onRepairCompleted(level, town, hut);
            helper.assertTrue(level.getBlockState(lamp).is(Blocks.LANTERN), "le bloc du joueur n'est pas revenu avec le bâtiment");
            helper.assertTrue(level.getBlockState(old).isAir(), "un bloc d'un autre niveau du bâtiment est revenu");
            helper.assertTrue(WarRuinsData.get(level).brokenOf(RegionalTreasury.keyOf(town), WarRuinsData.BUILDING, hut.asLong()).isEmpty(),
              "les blocs du bâtiment rebâti restent en attente");
            clean.run();
            helper.succeed();
        }));
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** What a siege test checks once a troop stands inside the ring. */
    private interface Inside
    {
        void check(IColony defender, List<BlockPos> ring, int broken, long startDeadline);
    }

    private static final class Fixture
    {
        GameTestHelper helper;
        IColony defender;
        List<BlockPos> ring;
        Runnable clean;
        int radius;
        BlockPos hall;

        void step(final Runnable body)
        {
            PlayerWallTests.step(helper, clean, body);
        }
    }

    /**
     * Two towns at war, the defender's town hall walled all round by {@code wall} ({@code thick} deep, 3 high, outside
     * its footprint), an assault of one légionnaire launched from {@value #RALLY} blocks east. Succeeds through
     * {@code inside} once a troop stands within the ring.
     */
    private static void siege(final GameTestHelper helper, final String tag, final Block wall, final int thick, final long delayUsed, final Inside inside)
    {
        final Fixture fx = fixture(helper, tag, wall, thick);
        final AtomicLong start = new AtomicLong(-1);
        if (delayUsed > 0)
        {
            helper.runAfterDelay(80, () -> fx.step(() -> WarAssaults.debugSetWallDelay(fx.defender, delayUsed)));
        }
        helper.runAfterDelay(81, () -> start.set(WarAssaults.deadline(fx.defender)));
        // Just before the timeout: say where things stand rather than a bare "didn't succeed"
        helper.runAfterDelay(2380, () -> fx.step(() -> {
            final StringBuilder where = new StringBuilder();
            for (final AssaultTroop troop : WarAssaults.troopsOf(fx.defender))
            {
                final var path = troop.getNavigation().getPath();
                final BlockPos target = WarAssaults.assignedTarget(troop);
                where.append(" [").append(troop.blockPosition().subtract(fx.hall).toShortString())
                  .append(String.format(java.util.Locale.ROOT, " y=%.2f hall.y=%d", troop.getY(), fx.hall.getY()))
                  .append(" pieds=").append(helper.getLevel().getBlockState(troop.blockPosition()).getBlock().getName().getString())
                  .append(" dessous=").append(helper.getLevel().getBlockState(troop.blockPosition().below()).getBlock().getName().getString())
                  .append(" nav=").append(troop.getNavigation().isDone() ? "finie" : "en cours")
                  .append(" chemin=").append(path == null ? "aucun" : path.getNodeCount() + (path.canReach() ? " atteint" : " partiel"))
                  .append(" cible=").append(target == null ? "aucune" : target.subtract(fx.hall).toShortString())
                  .append(" ennemi=").append(troop.getTarget() == null ? "-" : troop.getTarget().getName().getString())
                  .append(" ia=").append(troop.isNoAi() ? "coupée" : "oui").append(']');
            }
            helper.fail("aucune troupe dans l'enceinte : assaut=" + WarAssaults.hasAssault(fx.defender) + ", troupes (par rapport à l'hôtel de ville, rayon "
                        + fx.radius + ") :" + where + ", blocs cassés=" + missing(helper.getLevel(), fx.ring, wall) + ", retard=" + WarAssaults.wallDelay(fx.defender));
        }));
        helper.onEachTick(() -> {
            if (start.get() < 0 || !WarAssaults.hasAssault(fx.defender))
            {
                return;
            }
            for (final AssaultTroop troop : WarAssaults.troopsOf(fx.defender))
            {
                if (Math.max(Math.abs(troop.getBlockX() - fx.hall.getX()), Math.abs(troop.getBlockZ() - fx.hall.getZ())) < fx.radius)
                {
                    fx.step(() -> {
                        final int broken = missing(helper.getLevel(), fx.ring, wall);
                        inside.check(fx.defender, fx.ring, broken, start.get());
                        fx.clean.run();
                        helper.succeed();
                    });
                    return;
                }
            }
        });
    }

    private static Fixture fixture(final GameTestHelper helper, final String tag, final Block wall, final int thick)
    {
        final Fixture fx = new Fixture();
        fx.helper = helper;
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        floor(helper, -24, 90);
        // Nothing but the floor and this test's wall: the barriers around each test and what the tests run before left on
        // this ground (planks, construction tape) are no natural blocks. A stuck troop wanders up to 40 blocks off, and
        // stopped the clock on them with no wall of the player's in sight (naturalTerrainIsNeverPierced)
        clear(helper);
        final ServerPlayer pa = player(helper, "mur_a_" + tag, new BlockPos(-20, 2, -20));
        final ServerPlayer pd = player(helper, "mur_d_" + tag, new BlockPos(30, 2, 20));
        final IColony a = AdminTests.town(helper, pa, "Assaillant " + tag + NEXT.incrementAndGet(), new BlockPos(-20, 2, -20));
        final IColony d = AdminTests.town(helper, pd, "Murée " + tag + NEXT.incrementAndGet(), new BlockPos(30, 2, 30));
        fx.defender = d;
        fx.hall = d.getCenter();
        final Wars wars = Wars.get(server);
        final long t0 = server.overworld().getGameTime();
        wars.declare(a.getID(), d.getID(), t0 - Diplomacy.noticeTicks() - 1);
        // The ring stands 3 blocks outside the town hall's footprint, whatever its blueprint's size
        final IBuilding building = d.getBuildingManager().getBuilding(fx.hall);
        // A building never built is no target: the town hall stands at level 1 (its blocks need not be there)
        building.setBuildingLevel(1);
        int half = 2;
        if (building != null)
        {
            final BlockPos ca = building.getCorners().getA();
            final BlockPos cb = building.getCorners().getB();
            for (final BlockPos corner : new BlockPos[] {ca, cb})
            {
                half = Math.max(half, Math.max(Math.abs(corner.getX() - fx.hall.getX()), Math.abs(corner.getZ() - fx.hall.getZ())));
            }
        }
        fx.radius = half + 3;
        fx.ring = new ArrayList<>();
        for (int dx = -fx.radius - thick + 1; dx <= fx.radius + thick - 1; dx++)
        {
            for (int dz = -fx.radius - thick + 1; dz <= fx.radius + thick - 1; dz++)
            {
                if (Math.max(Math.abs(dx), Math.abs(dz)) < fx.radius)
                {
                    continue;
                }
                for (int y = 0; y < HIGH; y++)
                {
                    final BlockPos pos = new BlockPos(fx.hall.getX() + dx, fx.hall.getY() + y, fx.hall.getZ() + dz);
                    level.setBlock(pos, wall.defaultBlockState(), Block.UPDATE_ALL);
                    fx.ring.add(pos);
                }
            }
        }
        // Three blocks high: no troop jumps over it, the only way in is through the wall
        final int ccx = fx.hall.getX() >> 4;
        final int ccz = fx.hall.getZ() >> 4;
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                level.setChunkForced(ccx + dx, ccz + dz, true);
            }
        }
        fx.clean = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                WarAssaults.recall(pair[0], pair[1].getID());
            }
            for (final IColony town : new IColony[] {a, d})
            {
                WarRuinsData.forget(server, RegionalTreasury.keyOf(town));
                wars.removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
            clear(helper);
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    level.setChunkForced(ccx + dx, ccz + dz, false);
                }
            }
        };
        // Launched once the players' protection after joining is over, the troops appearing east of the ring
        helper.runAfterDelay(70, () -> fx.step(() -> {
            final BlockPos rally = fx.hall.offset(RALLY, 0, 0);
            final String refused = WarAssaults.launch(level, a, d, null, List.of(0), List.of(), rally, false);
            helper.assertTrue(refused == null, "assaut refusé : " + refused);
            // The rally looks for solid ground and may put the troop's feet in the floor: set it on top
            for (final AssaultTroop troop : WarAssaults.troopsOf(d))
            {
                troop.teleportTo(rally.getX() + 0.5D, rally.getY(), rally.getZ() + 0.5D);
            }
        }));
        return fx;
    }

    /** Takes away everything standing on the floor of {@link #fixture}. */
    private static void clear(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-24, 2, -24)), helper.absolutePos(new BlockPos(90, 24, 90))))
        {
            if (!level.getBlockState(pos).isAir())
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    private static int missing(final ServerLevel level, final List<BlockPos> ring, final Block wall)
    {
        int missing = 0;
        for (final BlockPos pos : ring)
        {
            if (!level.getBlockState(pos).is(wall))
            {
                missing++;
            }
        }
        return missing;
    }

    private static void noDrops(final GameTestHelper helper, final net.minecraft.world.item.Item item)
    {
        helper.assertTrue(count(helper, item) == 0, "des blocs cassés par les troupes sont tombés en objets : " + item);
    }

    private static int count(final GameTestHelper helper, final net.minecraft.world.item.Item item)
    {
        final BlockPos o = helper.absolutePos(BlockPos.ZERO);
        int count = 0;
        for (final ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(48)))
        {
            if (drop.getItem().is(item))
            {
                count += drop.getItem().getCount();
            }
        }
        return count;
    }

    /** Two blocks thick: no gap left under it for a troop to be spawned in (the rally looks for solid ground with air above). */
    private static void floor(final GameTestHelper helper, final int from, final int to)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(from, 0, from)), helper.absolutePos(new BlockPos(to, 1, to))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void step(final GameTestHelper helper, final Runnable clean, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }
}
