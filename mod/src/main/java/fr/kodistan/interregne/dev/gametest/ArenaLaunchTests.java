package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaLaunch;
import fr.kodistan.interregne.arena.LaunchArc;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.DROP;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.ICE_PAD;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.ICE_PAD_LANDING;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.PAD;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.PAD_APEX;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.PAD_LANDING;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.done;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.fighter;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.hurts;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.standOut;
import static fr.kodistan.interregne.dev.gametest.ArenaSafeZoneTests.useZones;

/**
 * Launchpads and drops (mod/docs/arenes-gameplay.md, 3.3): a player on a pad of the open arena gets exactly the speed
 * of the {@link LaunchArc} to its landing, and is in flight without fall damage, a blow still landing; a drop only
 * cushions the fall. Same layout and batch as {@link ArenaSafeZoneTests}. The arc itself is checked in JUnit
 * ({@code LaunchArcTest}) and measured in a real client ({@code /arene dev tremplin}).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaLaunchTests
{
    private ArenaLaunchTests()
    {
    }

    @GameTest(template = "empty", batch = ArenaSafeZoneTests.BATCH, timeoutTicks = 300)
    public static void aLaunchpadSetsTheSpeedOfItsArc(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        final ServerPlayer enemy = fighter(helper);
        standOut(enemy, PAD.east(3));
        final ServerLevel level = player.serverLevel();
        final Vec3 from = ArenaLaunch.standOn(level, PAD);
        helper.assertTrue(from.y > PAD.getY() && from.y < PAD.getY() + 0.5, "le dessus du tremplin n'est pas une dalle basse : " + from.y);
        player.teleportTo(level, from.x, from.y, from.z, 0, 0);
        helper.runAfterDelay(2, () -> {
            final LaunchArc.Solution arc = ArenaLaunch.arc(level, from, PAD_LANDING, PAD_APEX);
            final Vec3 speed = player.getDeltaMovement();
            helper.assertTrue(Math.abs(speed.x - arc.vx()) < 1e-6 && Math.abs(speed.y - arc.vy()) < 1e-6 && Math.abs(speed.z - arc.vz()) < 1e-6,
              "vitesse " + speed + " au lieu de celle de l'arc " + arc);
            helper.assertTrue(arc.vx() > 0 && arc.vy() > 0, "arc vers l'est et vers le haut attendu : " + arc);
            helper.assertTrue(ArenaLaunch.inFlight(player), "pas en vol après le tremplin");
        });
        helper.runAfterDelay(ArenaSafeZoneTests.afterProtection(), () -> {
            helper.assertTrue(ArenaLaunch.inFlight(player), "le vol s'est arrêté sans atterrissage");
            ArenaSafeZoneTests.ready(player);
            final float before = player.getHealth();
            player.hurt(player.damageSources().fall(), 6);
            helper.assertTrue(player.getHealth() == before, "dégâts de chute pendant le vol");
            helper.assertTrue(hurts(player, enemy), "on ne peut plus toucher un joueur en vol" + ArenaSafeZoneTests.why(player));
            helper.assertTrue(ArenaLaunch.inFlight(player), "un coup reçu a mis fin au vol");
            done(player, enemy);
            helper.succeed();
        });
    }

    /**
     * The first tick of a jump is slowed by the block half a block under the feet: under a low pad, the one beneath it.
     * On packed ice that keeps 0.98 * 0.91 of the speed instead of 0.6 * 0.91, so the arc starts slower, or the jump
     * would land several blocks past its aim (the Croissant de glace).
     */
    @GameTest(template = "empty", batch = ArenaSafeZoneTests.BATCH, timeoutTicks = 200)
    public static void aLaunchpadOnIceTakesTheIcesFriction(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        final ServerLevel level = player.serverLevel();
        final Vec3 from = ArenaLaunch.standOn(level, ICE_PAD);
        helper.assertTrue(ArenaLaunch.movementBlock(from).equals(ICE_PAD.below()), "le bloc qui freine n'est pas celui sous le tremplin : "
          + ArenaLaunch.movementBlock(from));
        player.teleportTo(level, from.x, from.y, from.z, 0, 0);
        helper.runAfterDelay(2, () -> {
            final LaunchArc.Solution arc = ArenaLaunch.arc(level, from, ICE_PAD_LANDING, PAD_APEX);
            helper.assertTrue(Math.abs(arc.friction() - 0.98) < 1e-4, "friction de la glace compactée attendue : " + arc.friction());
            final Vec3 speed = player.getDeltaMovement();
            helper.assertTrue(Math.abs(speed.x - arc.vx()) < 1e-6 && Math.abs(speed.y - arc.vy()) < 1e-6 && Math.abs(speed.z - arc.vz()) < 1e-6,
              "vitesse " + speed + " au lieu de celle de l'arc " + arc);
            final Vec3 aim = ArenaLaunch.aim(ICE_PAD_LANDING);
            final LaunchArc.Solution stone = LaunchArc.solve(from.x, from.y, from.z, aim.x, aim.y, aim.z, PAD_APEX, LaunchArc.BLOCK_FRICTION);
            helper.assertTrue(arc.vx() < stone.vx() * 0.8, "sur la glace, l'élan devrait partir bien moins vite : " + arc.vx() + " contre " + stone.vx());
            done(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = ArenaSafeZoneTests.BATCH, timeoutTicks = 400)
    public static void aDropOnlyCushionsTheFall(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        final ServerLevel level = player.serverLevel();
        // Out of the zone first, and past the cushion of that exit: what follows can only come from the drop
        standOut(player, DROP.below(8).west(3));
        final int cushion = Config.ARENA_LAUNCH_FALL_IMMUNITY_SECONDS.get() * 20 + 10;
        helper.runAfterDelay(cushion, () -> {
            helper.assertFalse(ArenaLaunch.inFlight(player), "toujours en vol après la sortie de zone");
            player.teleportTo(level, DROP.getX() + 0.5, DROP.getY(), DROP.getZ() + 0.5, 0, 0);
            player.setDeltaMovement(Vec3.ZERO);
        });
        helper.runAfterDelay(cushion + 2, () -> {
            helper.assertTrue(ArenaLaunch.inFlight(player), "pas d'atterrissage amorti dans la chute");
            helper.assertTrue(player.getDeltaMovement().lengthSqr() < 1e-9, "une chute lance le joueur : " + player.getDeltaMovement());
            ArenaSafeZoneTests.ready(player);
            final float before = player.getHealth();
            player.hurt(player.damageSources().fall(), 6);
            helper.assertTrue(player.getHealth() == before, "dégâts de chute au bout d'une chute amortie");
            done(player);
            helper.succeed();
        });
    }
}
