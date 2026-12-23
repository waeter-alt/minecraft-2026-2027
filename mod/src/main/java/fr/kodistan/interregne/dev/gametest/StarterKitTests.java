package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.StarterKit;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.Map;
import java.util.UUID;

/** The starter kit (colony/StarterKit): the whole of it at the first login, nothing at the next. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class StarterKitTests
{
    private StarterKitTests()
    {
    }

    @GameTest(template = "empty", batch = "kit_depart")
    public static void kitAuPremierLoginSeulement(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = new GameProfile(UUID.randomUUID(), "kit_depart");
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final MembresTests.Joueur player = new MembresTests.Joueur(server, helper.getLevel(), profile, cookie);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        try
        {
            final Map<Item, Integer> attendu = Map.of(
              Items.BREAD, 24,
              Items.COOKED_BEEF, 16,
              Items.STONE_SWORD, 1,
              Items.STONE_PICKAXE, 1,
              Items.STONE_AXE, 1,
              Items.STONE_SHOVEL, 1,
              Items.TORCH, 48);
            attendu.forEach((item, n) -> helper.assertTrue(player.getInventory().countItem(item) == n,
              "premier login : " + n + " " + item + " attendus, " + player.getInventory().countItem(item) + " reçus"));

            player.getInventory().clearContent();
            StarterKit.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(player.getInventory().isEmpty(), "second login : rien ne doit être redonné");
        }
        finally
        {
            server.getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
