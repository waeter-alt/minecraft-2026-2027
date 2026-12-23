package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import fr.kodistan.interregne.cite.eglise.EgliseMats;
import fr.kodistan.interregne.cite.eglise.PortalBlock;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/**
 * Luca's dungeons from the portal hall: through the dungeon's portal into its own dimension, at Luca's arrival point;
 * back by the portal at its entrance, in front of the hall's portal, with the respawn point from before (the dungeon's
 * checkpoints move it into the dungeon); the hall's portal does not take you straight back in. A dungeon not posed yet
 * is « en préparation » and takes no one.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DonjonPortailTests
{
    private static final String BATCH = "donjon_portail";
    private static final BlockPos PORTAL = new BlockPos(2, 2, 2);

    private DonjonPortailTests()
    {
    }

    private static BlockPos hall(final GameTestHelper helper, final PortalDefs.Def def)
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

    private static ServerPlayer inPortal(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos at = helper.absolutePos(PORTAL);
        // The north half of the portal: the way back is on the north side
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.2, 180f, 0);
        return player;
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
