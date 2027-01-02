package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccueil;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.network.ArenaAccueilPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The arena's welcome: offered at each appearance until it is seen, then never again; not to an unseen admin. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaAccueilTests
{
    private static final String BATCH = "arene_accueil";

    private ArenaAccueilTests()
    {
    }

    private static List<ArenaAccueilPayload> recus(final ServerPlayer player)
    {
        final EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        channel.flushOutbound();
        final List<ArenaAccueilPayload> recus = new ArrayList<>();
        for (final Object packet : channel.outboundMessages())
        {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ArenaAccueilPayload accueil)
            {
                recus.add(accueil);
            }
        }
        channel.outboundMessages().clear();
        return recus;
    }

    private static void entrer(final GameTestHelper helper, final ServerPlayer player)
    {
        recus(player);
        final String refus = ArenaSessions.enter(player);
        helper.assertTrue(refus == null, "Entrée refusée : " + refus);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theWelcomeComesUntilSeenThenNeverAgain(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ArenaLayout avant = ArenaLayouts.get(arena.id());
        ArenaLayouts.override(arena.id(), ArenaLayouts.fromFile(arena.id()));
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaAccueil.Memoire memoire = ArenaAccueil.Memoire.get(server);
        try
        {
            entrer(helper, player);
            final List<ArenaAccueilPayload> premier = recus(player);
            helper.assertTrue(premier.size() == 1, "Première entrée : " + premier.size() + " accueil envoyé au lieu d'un");
            helper.assertTrue(premier.getFirst().arena().equals(arena.id()) && premier.getFirst().plan() == 0, "Mauvais accueil : " + premier);
            helper.assertTrue(ArenaLayouts.get(arena.id()).safeZones().stream()
              .anyMatch(zone -> zone.side().equals(premier.getFirst().cote()) && zone.contains(player.position())), "Pas la salle du joueur");

            // Left without having seen it to the end: offered again
            ArenaSessions.exit(player, true);
            entrer(helper, player);
            helper.assertTrue(recus(player).size() == 1, "Pas vu jusqu'au bout : il doit revenir");

            memoire.noter(player.getUUID(), true);
            ArenaSessions.exit(player, true);
            helper.assertTrue(memoire.vu(player.getUUID()), "La sortie de l'arène a effacé la mémoire");
            entrer(helper, player);
            helper.assertTrue(recus(player).isEmpty(), "Accueil revenu alors qu'il est vu");

            final CompoundTag ecrit = memoire.save(new CompoundTag(), server.registryAccess());
            helper.assertTrue(ArenaAccueil.Memoire.load(ecrit, server.registryAccess()).vu(player.getUUID()), "Mémoire perdue au redémarrage");
        }
        finally
        {
            ArenaSessions.exit(player, true);
            memoire.noter(player.getUUID(), false);
            ArenaSessionTests.leave(player);
            ArenaLayouts.override(arena.id(), avant);
        }
        helper.succeed();
    }

    private static void tuto(final ServerPlayer player)
    {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "tuto arenes");
    }

    @GameTest(template = "empty", batch = BATCH + "_commande", timeoutTicks = 200)
    public static void theCommandBringsTheWelcomeBack(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ArenaLayout avant = ArenaLayouts.get(arena.id());
        ArenaLayouts.override(arena.id(), ArenaLayouts.fromFile(arena.id()));
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ServerPlayer autre = ArenaSessionTests.player(helper);
        final ArenaAccueil.Memoire memoire = ArenaAccueil.Memoire.get(server);
        try
        {
            memoire.noter(player.getUUID(), true);
            memoire.noter(autre.getUUID(), true);

            // Outside any arena: only forgotten
            recus(player);
            tuto(player);
            helper.assertTrue(!memoire.vu(player.getUUID()), "Hors arène : l'accueil n'est pas oublié");
            helper.assertTrue(recus(player).isEmpty(), "Hors arène : un film est parti");
            helper.assertTrue(memoire.vu(autre.getUUID()), "Un autre joueur a été touché");

            // From a departure room: filmed at once
            memoire.noter(player.getUUID(), true);
            entrer(helper, player);
            helper.assertTrue(recus(player).isEmpty(), "Accueil parti alors qu'il est vu");
            tuto(player);
            final List<ArenaAccueilPayload> rejoue = recus(player);
            helper.assertTrue(rejoue.size() == 1 && rejoue.getFirst().plan() == 0, "Salle de départ : " + rejoue);
            helper.assertTrue(!memoire.vu(player.getUUID()), "Salle de départ : pas oublié, un film coupé ne reviendrait pas");

            // Out in the fight: only forgotten
            memoire.noter(player.getUUID(), true);
            player.setPos(player.getX(), player.getY() + 100, player.getZ());
            tuto(player);
            helper.assertTrue(!memoire.vu(player.getUUID()), "En combat : l'accueil n'est pas oublié");
            helper.assertTrue(recus(player).isEmpty(), "En combat : un film est parti");
        }
        finally
        {
            ArenaSessions.exit(player, true);
            memoire.noter(player.getUUID(), false);
            memoire.noter(autre.getUUID(), false);
            ArenaSessionTests.leave(player);
            ArenaSessionTests.leave(autre);
            ArenaLayouts.override(arena.id(), avant);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_admin", timeoutTicks = 200)
    public static void anUnseenAdminHasNoWelcome(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ArenaLayout avant = ArenaLayouts.get(arena.id());
        ArenaLayouts.override(arena.id(), ArenaLayouts.fromFile(arena.id()));
        ArenaState.get(server).markPlaced(arena.id(), arena.version(), 1);
        final ServerPlayer admin = ArenaSessionTests.player(helper);
        server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(), 4, false));
        try
        {
            recus(admin);
            final String refus = ArenaSessions.enterHidden(admin, Arenas.get(arena.id()));
            helper.assertTrue(refus == null, "Visite refusée : " + refus);
            helper.assertTrue(recus(admin).isEmpty(), "Accueil envoyé à un admin invisible");
        }
        finally
        {
            ArenaSessions.exit(admin, true);
            server.getPlayerList().deop(admin.getGameProfile());
            ArenaSessionTests.leave(admin);
            ArenaLayouts.override(arena.id(), avant);
        }
        helper.succeed();
    }
}
