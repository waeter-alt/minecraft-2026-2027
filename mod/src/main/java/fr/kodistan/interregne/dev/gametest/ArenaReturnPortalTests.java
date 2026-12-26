package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSafeZoneParts;
import fr.kodistan.interregne.arena.ArenaSafeZones;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The return portal of every spawn room of the seven arenas, in the rooms as they are built: a player walks from the
 * spawn into it, stopped by whatever is solid on the way, and comes home. The world of these tests carries the marks the
 * portals of 1.0.1 left in the wall, which must be gone.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaReturnPortalTests
{
    private static final double STEP = 0.2;

    private ArenaReturnPortalTests()
    {
    }

    @GameTest(template = "empty", batch = "arene_portail_abysses", timeoutTicks = 1200)
    public static void portalsOfAbysses(final GameTestHelper helper)
    {
        new Walk(helper, "abysses").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_croissant", timeoutTicks = 1200)
    public static void portalsOfCroissant(final GameTestHelper helper)
    {
        new Walk(helper, "croissant").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_feu", timeoutTicks = 1200)
    public static void portalsOfFeu(final GameTestHelper helper)
    {
        new Walk(helper, "feu").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_jungle", timeoutTicks = 1200)
    public static void portalsOfJungle(final GameTestHelper helper)
    {
        new Walk(helper, "jungle").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_piege", timeoutTicks = 1200)
    public static void portalsOfPiege(final GameTestHelper helper)
    {
        new Walk(helper, "piege").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_portes", timeoutTicks = 1200)
    public static void portalsOfPortes(final GameTestHelper helper)
    {
        new Walk(helper, "portes").start();
    }

    @GameTest(template = "empty", batch = "arene_portail_tenebres", timeoutTicks = 1200)
    public static void portalsOfTenebres(final GameTestHelper helper)
    {
        new Walk(helper, "tenebres").start();
    }

    /** The rooms of one arena, one after the other: four walks as a player, then one as a hidden admin in a room not his. */
    private static final class Walk
    {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ArenaDefinition arena;
        private final ServerLevel level;
        private final List<ArenaLayout.SafeZone> zones;
        private final ServerPlayer player;

        Walk(final GameTestHelper helper, final String id)
        {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.arena = Arenas.get(id);
            this.level = ArenaImporter.level(server, arena);
            ArenaLayouts.clearOverride(id);
            this.zones = ArenaLayouts.get(arena).safeZones();
            this.player = ArenaSessionTests.player(helper);
        }

        void start()
        {
            helper.assertTrue(zones.size() == 4, arena.id() + " : " + zones.size() + " salles");
            for (final ArenaLayout.SafeZone zone : zones)
            {
                force(zone, true);
                room(zone);
                oldMarks(zone);
            }
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.open(arena.id()));
            ArenaRuntime.apply(server);
            helper.assertTrue(arena.id().equals(ArenaRuntime.open()), arena.id() + " ne s'ouvre pas");
            ArenaCamps.setResolver(ArenaSessionTests::alone);
            next(0);
        }

        /** The room as built, walls included. */
        private void room(final ArenaLayout.SafeZone zone)
        {
            final BoundingBox box = zone.box().inflatedBy(1);
            for (final ArenaDefinition.Layer layer : arena.layers())
            {
                server.getStructureManager().get(layer.structure()).orElseThrow().placeInWorld(level, layer.origin(), layer.origin(),
                  new StructurePlaceSettings().setKnownShape(true).setBoundingBox(box).setIgnoreEntities(true), level.getRandom(),
                  Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }

        /** What an arena opened then closed under 1.0.1 looks like: crying obsidian and a hole in the wall behind the spawn. */
        private void oldMarks(final ArenaLayout.SafeZone zone)
        {
            for (final BlockPos pos : wall(zone))
            {
                level.setBlock(pos, (pos.getY() & 1) == 0 ? Blocks.AIR.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        /** The wall behind the spawn where the old frame was, from the second block up. */
        private List<BlockPos> wall(final ArenaLayout.SafeZone zone)
        {
            final Vec3 in = inwards(zone);
            final BlockPos spawn = spawn(zone);
            final BlockPos foot = spawn.offset((int) -in.x, zone.box().minY() - spawn.getY(), (int) -in.z);
            final List<BlockPos> list = new ArrayList<>();
            for (int h = 1; h <= 3; h++)
            {
                list.add(foot.above(h));
            }
            return list;
        }

        private BlockPos spawn(final ArenaLayout.SafeZone zone)
        {
            return arena.spawns().stream().map(ArenaDefinition.Placement::pos).filter(pos -> zone.box().isInside(pos)).findFirst().orElseThrow();
        }

        /** From the wall behind the spawn towards the pad. */
        private Vec3 inwards(final ArenaLayout.SafeZone zone)
        {
            final BlockPos to = zone.pad().subtract(spawn(zone));
            return Math.abs(to.getX()) >= Math.abs(to.getZ()) ? new Vec3(Math.signum(to.getX()), 0, 0) : new Vec3(0, 0, Math.signum(to.getZ()));
        }

        private void force(final ArenaLayout.SafeZone zone, final boolean on)
        {
            final BoundingBox box = zone.box().inflatedBy(1);
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
            {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                {
                    level.getChunk(x, z);
                    level.setChunkForced(x, z, on);
                }
            }
        }

        private void next(final int index)
        {
            final boolean hidden = index == zones.size();
            final ArenaLayout.SafeZone zone = zones.get(hidden ? 2 : index);
            final String where = arena.id() + "/" + zone.side() + (hidden ? " (admin invisible)" : "");
            final ArenaSessionTests.ResourceKeyPos home = ArenaSessionTests.ResourceKeyPos.of(player);
            if (hidden)
            {
                player.server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 4, false));
                final String refusal = ArenaSessions.enterHidden(player, arena);
                helper.assertTrue(refusal == null, where + " : entrée refusée : " + refusal);
            }
            else
            {
                ArenaSessionTests.enter(helper, player);
            }
            ArenaRuntime.ensureFixtures(level, arena);
            final BlockPos spawn = spawn(zone);
            player.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
            if (!hidden)
            {
                ArenaSafeZones.allow(player, zone);
            }

            final ArenaSafeZones.ReturnPortal portal = ArenaSafeZones.returnPortal(zone);
            for (final BlockPos pos : portal.surface())
            {
                helper.assertTrue(level.getBlockState(pos).is(ArenaSafeZoneParts.RETURN_PORTAL.get()), where + " : pas de portail en " + pos.toShortString());
            }
            final BlockState stone = level.getBlockState(wall(zone).getFirst().below());
            for (final BlockPos pos : wall(zone))
            {
                helper.assertTrue(!stone.isAir() && level.getBlockState(pos).equals(stone), where + " : mur pas réparé en " + pos.toShortString() + " : "
                  + level.getBlockState(pos));
            }
            clearInFront(zone, portal, where);
            for (final BlockPos pos : portal.signs())
            {
                helper.assertTrue(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign && sign.getFrontText().hasMessage(player)
                  && level.getBlockState(pos).canSurvive(level, pos), where + " : pas de panneau « PORTAIL DE RETOUR » en " + pos.toShortString());
            }

            // Along the room to the front of the opening, then straight into it
            final Vec3 goal = portal.threshold().getCenter();
            final Vec3 in = inwards(zone);
            final Vec3 front = in.x != 0 ? new Vec3(goal.x, 0, spawn.getZ() + 0.5) : new Vec3(spawn.getX() + 0.5, 0, goal.z);
            walk(where, List.of(front, goal), 0, 0, home, index);
        }

        /** Two blocks of free room before the opening, over its whole width and height, with a floor; nothing hangs before the frame. */
        private void clearInFront(final ArenaLayout.SafeZone zone, final ArenaSafeZones.ReturnPortal portal, final String where)
        {
            final Vec3 middle = zone.aabb().getCenter();
            for (final BlockPos pos : portal.frame())
            {
                final BlockPos free = portal.axis() == Direction.Axis.X ? pos.relative(middle.z > pos.getZ() + 0.5 ? Direction.SOUTH : Direction.NORTH)
                  : pos.relative(middle.x > pos.getX() + 0.5 ? Direction.EAST : Direction.WEST);
                helper.assertTrue(level.getBlockState(free).isAir() || portal.signs().contains(free), where + " : " + level.getBlockState(free) + " devant l'encadrement en " + free.toShortString());
            }
            for (final BlockPos pos : portal.surface())
            {
                final Direction out = portal.axis() == Direction.Axis.X ? middle.z > pos.getZ() + 0.5 ? Direction.SOUTH : Direction.NORTH
                  : middle.x > pos.getX() + 0.5 ? Direction.EAST : Direction.WEST;
                for (int i = 1; i <= 2; i++)
                {
                    final BlockPos free = pos.relative(out, i);
                    helper.assertTrue(level.getBlockState(free).isAir(), where + " : " + level.getBlockState(free) + " devant le portail en " + free.toShortString());
                }
                if (pos.getY() == zone.box().minY())
                {
                    helper.assertTrue(!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(), where + " : pas de sol sous le portail");
                }
            }
        }

        private void walk(final String where, final List<Vec3> path, final int leg, final int ticks, final ArenaSessionTests.ResourceKeyPos home,
          final int index)
        {
            if (!ArenaSessions.inGame(player))
            {
                helper.assertTrue(leg == path.size() - 1, where + " : sorti avant d'être devant le portail");
                helper.assertFalse(ArenaDimensions.isArena(player.level()), where + " : sorti de la partie mais resté dans l'arène");
                helper.assertFalse(ArenaIncognito.is(player), where + " : encore invisible dehors");
                ArenaSessionTests.near(helper, player, home, where);
                if (index < zones.size())
                {
                    next(index + 1);
                }
                else
                {
                    close();
                }
                return;
            }
            helper.assertTrue(ticks < 100, where + " : pas arrivé au portail, bloqué en " + player.position() + " vers " + path.get(leg));
            final Vec3 to = path.get(leg).subtract(player.position()).multiply(1, 0, 1);
            if (to.length() < 0.05 && leg < path.size() - 1)
            {
                walk(where, path, leg + 1, ticks, home, index);
                return;
            }
            player.move(MoverType.SELF, (to.length() > STEP ? to.normalize().scale(STEP) : to).add(0, -0.08, 0));
            helper.runAfterDelay(1, () -> walk(where, path, leg, ticks + 1, home, index));
        }

        /** Closed, nothing of the portals is left, the walls are whole. */
        private void close()
        {
            ArenaState.get(server).setForcing(new ArenaRotation.Forcing(ArenaRotation.Mode.CLOSED, null));
            ArenaRuntime.apply(server);
            for (final ArenaLayout.SafeZone zone : zones)
            {
                final ArenaSafeZones.ReturnPortal portal = ArenaSafeZones.returnPortal(zone);
                final List<BlockPos> all = new ArrayList<>(portal.frame());
                all.addAll(portal.surface());
                all.addAll(portal.signs());
                for (final BlockPos pos : all)
                {
                    helper.assertTrue(level.getBlockState(pos).isAir(), arena.id() + "/" + zone.side() + " : il reste " + level.getBlockState(pos) + " après la fermeture");
                }
                final BlockState stone = level.getBlockState(wall(zone).getFirst().below());
                for (final BlockPos pos : wall(zone))
                {
                    helper.assertTrue(level.getBlockState(pos).equals(stone), arena.id() + "/" + zone.side() + " : trou dans le mur après la fermeture");
                }
                for (final BlockPos pos : BlockPos.betweenClosed(zone.box().minX() - 1, zone.box().minY() - 1, zone.box().minZ() - 1, zone.box().maxX() + 1,
                  zone.box().maxY() + 1, zone.box().maxZ() + 1))
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                force(zone, false);
            }
            server.getPlayerList().deop(player.getGameProfile());
            ArenaSessionTests.leave(player);
            ArenaCamps.setResolver(null);
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.AUTO);
            ArenaRuntime.apply(server);
            helper.succeed();
        }
    }
}
