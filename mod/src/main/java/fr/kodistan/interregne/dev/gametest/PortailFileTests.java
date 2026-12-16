package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.PortalService;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * CIT-06: a dungeon's line was only emptied when the wait ran out, at logout or at a stop. A player who went into an arena, a
 * siege's dimension or died stayed in it, and was pulled out of wherever they were once the dungeon opened. Leaving the
 * dimension, or dying, now takes the player out of the line.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PortailFileTests
{
    private static final String D1 = "donjon_1";

    private PortailFileTests()
    {
    }

    private static ServerPlayer waiting(final GameTestHelper helper, final String name)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        PortalService.QUEUES.join(D1, player.getUUID(), helper.getLevel().getGameTime());
        return player;
    }

    @GameTest(template = "empty", batch = "portailFile")
    public static void changerDeDimensionOuMourirQuitteLaFile(final GameTestHelper helper)
    {
        final ServerPlayer traveller = waiting(helper, "file-voyageur");
        final ServerPlayer dead = waiting(helper, "file-mort");
        try
        {
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(traveller, Level.OVERWORLD, Level.NETHER));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(dead, helper.getLevel().damageSources().generic()));
            if (PortalService.QUEUES.position(D1, traveller.getUUID()) > 0)
            {
                helper.fail("a player who left the dimension is still in the line");
                return;
            }
            if (PortalService.QUEUES.position(D1, dead.getUUID()) > 0)
            {
                helper.fail("a dead player is still in the line");
                return;
            }
            helper.succeed();
        }
        finally
        {
            PortalService.QUEUES.leave(traveller.getUUID());
            PortalService.QUEUES.leave(dead.getUUID());
        }
    }
}
