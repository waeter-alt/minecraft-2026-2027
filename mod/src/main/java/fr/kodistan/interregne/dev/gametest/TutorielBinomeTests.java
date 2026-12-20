package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.politics.membres.JoueursVus;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.tutorial.BinomeDevCommands;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The tutorial's « binome » objective on real towns (block B): ticked by the first invitation sent, by « Je joue seul », or
 * by a town already of two; and the referee's command that makes a stand-in partner accept. Stand-in towns of
 * {@link TutorielTests} have no permissions, hence real towns and real players here.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TutorielBinomeTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final AtomicLong NOW = new AtomicLong();

    private TutorielBinomeTests()
    {
    }

    private static ServerPlayer entre(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = new GameProfile(UUID.randomUUID(), "binome_" + NEXT.incrementAndGet());
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static void debut()
    {
        NOW.set(1_800_000_000_000L);
        Membres.horloge = NOW::get;
        // The members' notices and letters are not under test here
        Membres.envoiPourTest = (p, payload) -> true;
    }

    private static void fin(final GameTestHelper helper, final List<ServerPlayer> joueurs, final IColony ville)
    {
        Membres.horloge = System::currentTimeMillis;
        Membres.envoiPourTest = null;
        final MinecraftServer server = helper.getLevel().getServer();
        if (ville != null)
        {
            final RegionalTreasury treasury = RegionalTreasury.get(server);
            treasury.spend(ville, treasury.balance(ville));
            TutorialData.get(server).forget(RegionalTreasury.keyOf(ville));
            Wars.get(server).removeColony(ville.getID());
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, helper.getLevel());
        }
        for (final ServerPlayer j : joueurs)
        {
            if (server.getPlayerList().getPlayer(j.getUUID()) == j)
            {
                server.getPlayerList().remove(j);
            }
        }
    }

    private static int villes;

    private static IColony ville(final GameTestHelper helper, final ServerPlayer owner, final String name)
    {
        final int k = villes++ % 3;
        return AdminTests.town(helper, owner, name, new BlockPos(2 + 18 * k, 2, 2 + 18 * k));
    }

    private static boolean paye(final GameTestHelper helper, final IColony ville)
    {
        return Tutorial.entry(helper.getLevel().getServer(), ville).payes().contains(Parcours.BINOME);
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    @GameTest(template = "empty", batch = "tuto_binome_invitation", timeoutTicks = 200)
    public static void binomeParInvitation(final GameTestHelper helper)
    {
        debut();
        final ServerPlayer a = entre(helper);
        final ServerPlayer b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Binome Invitation");
            ok(!paye(helper, ville), "une ville neuve n'a pas son binôme");
            final long avant = RegionalTreasury.get(a.server).balance(ville);
            ok(Membres.inviter(a, b.getUUID()) == null, "invitation envoyée");
            ok(paye(helper, ville), "la première invitation coche « binome », sans attendre la réponse");
            ok(RegionalTreasury.get(a.server).balance(ville) == avant, "sans Couronne");
            ok(Parcours.fait(Parcours.byId(Parcours.BINOME), Tutorial.etat(a.server, ville, a)), "fait pour celui qui invite");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "tuto_binome_seul", timeoutTicks = 200)
    public static void binomeSeul(final GameTestHelper helper)
    {
        debut();
        final ServerPlayer a = entre(helper);
        final ServerPlayer etranger = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Binome Seul");
            Tutorial.handle(etranger, ville, TutorialActionPayload.of(TutorialActionPayload.Kind.SEUL));
            ok(!paye(helper, ville), "« Je joue seul » d'un joueur hors de la ville ne coche rien");
            Tutorial.handle(a, ville, TutorialActionPayload.of(TutorialActionPayload.Kind.SEUL));
            ok(paye(helper, ville), "« Je joue seul » du fondateur coche « binome »");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, etranger), ville);
        }
    }

    @GameTest(template = "empty", batch = "tuto_binome_deux", timeoutTicks = 200)
    public static void binomeDejaADeux(final GameTestHelper helper)
    {
        debut();
        final ServerPlayer a = entre(helper);
        final ServerPlayer b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Binome Deux");
            final IPermissions perms = ville.getPermissions();
            // A second member without any invitation of this town (an admin's doing, an older world)
            perms.addPlayer(b.getUUID(), b.getGameProfile().getName(), perms.getRankOfficer());
            ok(Membership.members(ville).size() == 2 && !Membres.aInvite(ville), "deux membres, aucune invitation");
            Tutorial.advance(a.server, ville, null);
            ok(paye(helper, ville), "une ville déjà à deux a son binôme");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    /**
     * {@code /interregne dev binome}: a stand-in partner of a given name is « seen », so the player can invite him, then
     * accepts the invitation waiting for him and becomes a member.
     */
    @GameTest(template = "empty", batch = "tuto_binome_arbitre", timeoutTicks = 200)
    public static void binomeDeLArbitre(final GameTestHelper helper)
    {
        debut();
        final ServerPlayer a = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Binome Arbitre");
            final String nom = "Arbitre" + NEXT.incrementAndGet();
            final GameProfile profil = BinomeDevCommands.vu(a.server, nom);
            ok(JoueursVus.get(a.server).de(profil.getId()) != null, "le binôme factice est un joueur vu");
            ok(BinomeDevCommands.accepter(a.server, profil) != null, "sans invitation, rien à accepter");
            ok(Membres.inviter(a, profil.getId()) == null, "le joueur l'invite");
            ok(BinomeDevCommands.accepter(a.server, profil) == null, "il accepte");
            ok(Membership.isMember(ville, profil.getId()) && Membership.members(ville).size() == 2, "il est membre");
            ok(paye(helper, ville), "« binome » coché");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a), ville);
        }
    }
}
