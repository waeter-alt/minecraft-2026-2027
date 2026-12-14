package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.gimmick.PortesGimmick;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The admins' commands on a game under way, typed as a player of Les Portes: /arene gimmick, largage, freekit. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaCommandTests
{
    @GameTest(template = "empty", batch = "arene_commandes", timeoutTicks = 200)
    public static void theGameCommandsActAtOnce(final GameTestHelper helper)
    {
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        // The file's layout, with its gimmick: the events' state is rebuilt from it at the next tick
        ArenaLayouts.clearOverride(arena.id());
        ArenaEvents.close(level, arena);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaEvents.close(level, arena);
            PortesGimmick.INSTANCE.resetForTest();
            ArenaAirdrops.clear();
            ArenaLoadout.setFreeKits(player.server, false);
            ArenaSessions.exit(player, true);
            ArenaSessionTests.leave(player);
        };
        ArenaPickupTests.step(cleanup, () -> ArenaSessionTests.enter(helper, player));
        helper.runAfterDelay(5, () -> ArenaPickupTests.step(cleanup, () -> {
            type(player, "arene gimmick");
            helper.assertTrue(ArenaEvents.active(PortesGimmick.SCRAMBLE), "le gimmick ne s'est pas lancé");

            type(player, "arene largage");
            helper.assertTrue(arena.kind() == ArenaDefinition.Kind.OUVERTE ? ArenaAirdrops.zone() != null : ArenaPickups.hasGolden(arena),
              "aucun largage lancé");

            type(player, "arene freekit");
            helper.assertTrue(ArenaLoadout.freeKits(), "les kits ne sont pas gratuits");
            type(player, "arene freekit");
            helper.assertFalse(ArenaLoadout.freeKits(), "les kits sont restés gratuits");

            cleanup.run();
            helper.succeed();
        }));
    }

    private static void type(final ServerPlayer player, final String command)
    {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
    }
}
