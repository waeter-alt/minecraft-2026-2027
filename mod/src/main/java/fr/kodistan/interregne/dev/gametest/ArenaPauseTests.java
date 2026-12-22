package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The admin pause shuts the arena (players sent home), the resume reopens it; MineColonies is not touched. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaPauseTests
{
    private static final String BATCH = "arene_pause";

    private ArenaPauseTests()
    {
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void pauseShutsTheArenaAndResumeReopensIt(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.open(helper);
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        ArenaSessionTests.enter(helper, player);
        try
        {
            helper.assertTrue(Pause.pause(server, "test") == null, "pause refusée");
            helper.assertTrue(ArenaRuntime.open() == null, "arène encore ouverte pendant la pause");
            helper.assertTrue(ArenaRuntime.status() == ArenaRuntime.Status.CLOSED, "portail encore ouvert pendant la pause");
            helper.assertFalse(ArenaSessions.inGame(player), "joueur encore dans l'arène");
            helper.assertFalse(ArenaDimensions.isArena(player.level()), "joueur encore dans la dimension de l'arène");
            helper.assertTrue(ArenaSessions.unavailable(server) != null, "entrée possible pendant la pause");
        }
        finally
        {
            Pause.resume(server, "test");
        }
        helper.assertTrue("portes".equals(ArenaRuntime.open()), "arène non rouverte à la reprise");
        ArenaSessions.leave(player);
        ArenaSessionTests.leave(player);
        helper.succeed();
    }
}
