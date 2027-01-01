package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import fr.kodistan.interregne.cite.eglise.EgliseMats;
import fr.kodistan.interregne.cite.eglise.PortalBlock;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/**
 * Luca's dungeons from the portal hall: through the dungeon's portal into its own dimension, at Luca's arrival point;
 * back by the portal at its entrance, in front of the hall's portal, with the respawn point from before (the dungeon's
 * checkpoints move it into the dungeon); the hall's portal does not take you straight back in. A death does not lead out of
 * the dungeon. A dungeon not posed yet, or posed in another version than the mod's, is « en préparation » and takes no one.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DonjonPortailTests
{
    private static final String BATCH = "donjon_portail";
    static final BlockPos PORTAL = new BlockPos(2, 2, 2);

    private DonjonPortailTests()
    {
    }

    static BlockPos hall(final GameTestHelper helper, final PortalDefs.Def def)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
                for (int y = 2; y < 5; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        helper.setBlock(PORTAL, EgliseMats.portal(def.index(), Direction.Axis.X));
        helper.setBlock(PORTAL.above(), EgliseMats.portal(def.index(), Direction.Axis.X));
        return helper.absolutePos(PORTAL);
    }

    static ServerPlayer inPortal(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos at = helper.absolutePos(PORTAL);
        // The north half of the portal: the way back is on the north side
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.2, 180f, 0);
        return player;
    }

    /** Dead, the respawn screen open: a second later, the game has taken the player out of the level's own list. */
    static void die(final GameTestHelper helper, final ServerPlayer player)
    {
        player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
        for (int tick = 0; tick < 20; tick++)
        {
            player.doTick();
        }
        helper.assertTrue(player.isDeadOrDying() && player.isRemoved(), "la mort n'a pas eu lieu");
    }

    static ServerPlayer respawn(final ServerPlayer player)
    {
        final ServerPlayer back = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        // What the respawn button does once respawn() returns
        back.connection.player = back;
        return back;
    }

    private static void configure(final DonjonInstances.Instance instance)
    {
        PortalConfig.put(Map.of(instance.id(), new PortalConfig.Entry("Donjon d'essai", instance.arrival())));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void allerEtRetourParLesPortails(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            final PortalDefs.Def def = instance.def();
            final ServerLevel dungeon = server.getLevel(instance.dimension());
            helper.assertTrue(def != null && dungeon != null, instance.id() + " : pas de portail ou pas de dimension");
            configure(instance);
            DonjonInstances.markPosed(server, instance, true);
            final BlockPos portal = hall(helper, def);
            final ServerPlayer player = inPortal(helper);
            final BlockPos bed = helper.absolutePos(new BlockPos(0, 2, 0));
            player.setRespawnPosition(Level.OVERWORLD, bed, 0f, true, false);
            try
            {
                // In
                final PortalService.Result in = PortalService.use(player, def, false, portal);
                helper.assertTrue(in.ok(), instance.id() + " : entrée refusée : " + in.message());
                helper.assertTrue(player.level().dimension() == instance.dimension(), instance.id() + " : arrivé dans " + player.level().dimension().location());
                final Vec3 arrival = new Vec3(instance.arrival().x(), instance.arrival().y(), instance.arrival().z());
                helper.assertTrue(player.position().distanceTo(arrival) < 0.01, instance.id() + " : arrivé en " + player.position() + " au lieu de " + arrival);
                player.hasChangedDimension();

                // A checkpoint of the dungeon, then the way back at its entrance
                player.setRespawnPosition(instance.dimension(), instance.gate().north(4), 0f, true, false);
                dungeon.getChunk(instance.gate());
                DonjonInstances.placeGate(dungeon, instance);
                helper.assertTrue(dungeon.getBlockState(instance.gate()).getBlock() instanceof PortalBlock, instance.id() + " : pas de portail du retour");
                final PortalService.Result out = PortalService.use(player, def, false, instance.gate());
                helper.assertTrue(out.ok(), instance.id() + " : retour refusé : " + out.message());
                player.hasChangedDimension();
                helper.assertTrue(player.level().dimension() == Level.OVERWORLD, instance.id() + " : revenu dans " + player.level().dimension().location());
                final BlockPos front = helper.absolutePos(PORTAL.north(2));
                helper.assertTrue(player.blockPosition().equals(front), instance.id() + " : revenu en " + player.blockPosition() + " au lieu de " + front);
                helper.assertTrue(player.getRespawnDimension() == Level.OVERWORLD && bed.equals(player.getRespawnPosition()),
                  instance.id() + " : point de réapparition pas rendu (" + player.getRespawnDimension().location() + " " + player.getRespawnPosition() + ")");

                // Not straight back in
                helper.assertTrue(PortalService.use(player, def, false, portal).message().equals(DonjonInstances.JUST_BACK), instance.id() + " : repris tout de suite");
            }
            finally
            {
                ArenaSessionTests.leave(player);
                DonjonInstances.markPosed(server, instance, false);
            }
        }
        PortalConfig.put(Map.of());
        helper.succeed();
    }

    /**
     * A death leads to the point the dungeon gave, else to its entrance, never to the city. Whatever the deaths, the way back
     * gives the respawn point from before.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void uneMortNeFaitPasSortirDuDonjon(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            final ServerLevel dungeon = server.getLevel(instance.dimension());
            configure(instance);
            DonjonInstances.markPosed(server, instance, true);
            final BlockPos portal = hall(helper, instance.def());
            final BlockPos bed = helper.absolutePos(new BlockPos(0, 2, 0));
            final BlockPos point = instance.gate().north(4);
            final Vec3 entrance = new Vec3(instance.arrival().x(), instance.arrival().y(), instance.arrival().z());
            ServerPlayer player = inPortal(helper);
            player.setRespawnPosition(Level.OVERWORLD, bed, 0f, true, false);
            try
            {
                PortalService.use(player, instance.def(), false, portal);
                player.hasChangedDimension();

                die(helper, player);
                player = respawn(player);
                cameBack(helper, instance, player, entrance, "sans point du donjon");

                dungeon.setBlockAndUpdate(point, Blocks.AIR.defaultBlockState());
                dungeon.setBlockAndUpdate(point.above(), Blocks.AIR.defaultBlockState());
                player.setRespawnPosition(instance.dimension(), point, 0f, true, false);
                die(helper, player);
                player = respawn(player);
                cameBack(helper, instance, player, new Vec3(point.getX() + 0.5, point.getY() + 0.1, point.getZ() + 0.5), "avec un point du donjon");

                // As the chest that appears on the point of the Suspendu's green room
                dungeon.setBlockAndUpdate(point, Blocks.STONE.defaultBlockState());
                die(helper, player);
                player = respawn(player);
                cameBack(helper, instance, player, entrance, "point du donjon bouché");

                PortalService.use(player, instance.def(), false, instance.gate());
                player.hasChangedDimension();
                helper.assertTrue(player.level() == helper.getLevel(), instance.id() + " : pas ressorti");
                helper.assertTrue(player.getRespawnDimension() == Level.OVERWORLD && bed.equals(player.getRespawnPosition()),
                  instance.id() + " : point de réapparition pas rendu (" + player.getRespawnDimension().location() + " " + player.getRespawnPosition() + ")");
            }
            finally
            {
                dungeon.setBlockAndUpdate(point, Blocks.AIR.defaultBlockState());
                ArenaSessionTests.leave(player);
                DonjonInstances.markPosed(server, instance, false);
            }
        }
        PortalConfig.put(Map.of());
        helper.succeed();
    }

    private static void cameBack(final GameTestHelper helper, final DonjonInstances.Instance instance, final ServerPlayer player, final Vec3 at,
      final String when)
    {
        helper.assertTrue(player.level().dimension() == instance.dimension() && player.position().distanceTo(at) < 0.01,
          instance.id() + ", " + when + " : réapparu dans " + player.level().dimension().location() + " en " + player.position() + " au lieu de " + at);
    }

    /** A mod that brings another version of a dungeon: the one of the world is to pose again, and is so once this version's pose has run. */
    @GameTest(template = "empty", batch = BATCH)
    public static void uneAutreVersionDuDonjonEstAReposer(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final DonjonInstances.Instance instance : DonjonInstances.all())
        {
            // As when the server starts, in a world whose pose left what they all did before there were versions
            final CommandSourceStack source = server.createCommandSourceStack().withLevel(server.getLevel(instance.dimension())).withSuppressedOutput();
            server.getFunctions().getTag(instance.tag("charger")).forEach(function -> server.getFunctions().execute(function, source));
            final Scoreboard board = server.getScoreboard();
            board.getOrCreatePlayerScore(ScoreHolder.forNameOnly(instance.holder()), board.getObjective(DonjonInstances.OBJECTIVE)).set(1);
            try
            {
                helper.assertFalse(DonjonInstances.posed(server, instance), instance.id() + " : la version d'avant passe pour celle du mod");
                DonjonInstances.markPosed(server, instance, true);
                helper.assertTrue(DonjonInstances.posed(server, instance), instance.id() + " : la version du mod ne passe pas pour posée");
            }
            finally
            {
                DonjonInstances.markPosed(server, instance, false);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void donjonPasEncorePoseEnPreparation(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final DonjonInstances.Instance instance = DonjonInstances.all().get(0);
        final PortalDefs.Def def = instance.def();
        configure(instance);
        DonjonInstances.markPosed(server, instance, false);
        final BlockPos portal = hall(helper, def);
        final ServerPlayer player = inPortal(helper);
        try
        {
            helper.assertTrue(PortalService.status(server, def) == PortalStatePayload.PREPARING, "pas « en préparation »");
            PortalService.use(player, def, false, portal);
            helper.assertTrue(player.level().dimension() == Level.OVERWORLD, "emmené dans un donjon pas posé");
        }
        finally
        {
            PortalService.QUEUES.leave(player.getUUID());
            ArenaSessionTests.leave(player);
            PortalConfig.put(Map.of());
        }
        helper.succeed();
    }
}
