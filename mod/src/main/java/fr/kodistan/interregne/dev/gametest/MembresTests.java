package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Politics;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.politics.membres.MembresData;
import fr.kodistan.interregne.politics.membres.Regles;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Town members (politics/membres) on real towns and real players: invite, accept, decline, the offline invitation
 * delivered at login then expired, two invitations, full town, leaving and its 24 h, no leaving at war, sending away
 * with notice (which waits for peace), the technical owner passed on both ways, the last member kept, the old
 * Permissions packet dropped, the second member leading diplomacy and treasury, and never a chat line.
 * <p>
 * The clock is {@link Membres#horloge}, moved by hand; payloads are caught by {@link Membres#envoiPourTest}; players are
 * real ServerPlayers in the player list (mock connection, as in {@link ArenaSessionTests}) whose system messages are
 * recorded. Each test has its own batch: clock and hook are shared.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class MembresTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final AtomicLong NOW = new AtomicLong();
    private static final Map<UUID, List<CustomPacketPayload>> RECUS = new ConcurrentHashMap<>();

    private MembresTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    /** A real player who keeps every system (chat) message sent to him. */
    static final class Joueur extends ServerPlayer
    {
        final List<Component> chat = new ArrayList<>();

        Joueur(final MinecraftServer server, final ServerLevel level, final GameProfile profile, final CommonListenerCookie cookie)
        {
            super(server, level, profile, cookie.clientInformation());
        }

        @Override
        public void sendSystemMessage(final Component component, final boolean bypassHiddenChat)
        {
            // Joining, leaving and advancement lines are Minecraft's own broadcast, not ours
            if (!(component.getContents() instanceof final net.minecraft.network.chat.contents.TranslatableContents t
                  && (t.getKey().startsWith("multiplayer.player.") || t.getKey().startsWith("chat.type.advancement."))))
            {
                // Sent to every login and drawn as nothing: not a message of this feature
                if (!component.getString().equals(fr.kodistan.interregne.commerce.SansRadar.FAIR_PLAY))
                {
                    chat.add(component);
                }
            }
            super.sendSystemMessage(component, bypassHiddenChat);
        }
    }

    private static GameProfile profil()
    {
        return new GameProfile(UUID.randomUUID(), "membre_" + NEXT.incrementAndGet());
    }

    private static Joueur entre(final GameTestHelper helper, final GameProfile profile)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final Joueur player = new Joueur(server, helper.getLevel(), profile, cookie);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        if (player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL)
        {
            player.setGameMode(GameType.SURVIVAL);
        }
        return player;
    }

    private static Joueur entre(final GameTestHelper helper)
    {
        return entre(helper, profil());
    }

    private static void sort(final ServerPlayer player)
    {
        player.server.getPlayerList().remove(player);
    }

    private static void debut()
    {
        NOW.set(1_800_000_000_000L);
        Membres.horloge = NOW::get;
        RECUS.clear();
        Membres.envoiPourTest = (p, payload) -> {
            RECUS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(payload);
            return true;
        };
    }

    private static void fin(final GameTestHelper helper, final List<Joueur> joueurs, final IColony... villes)
    {
        Membres.horloge = System::currentTimeMillis;
        Membres.envoiPourTest = null;
        for (final IColony ville : villes)
        {
            if (ville != null)
            {
                Wars.get(helper.getLevel().getServer()).removeColony(ville.getID());
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, helper.getLevel());
            }
        }
        for (final Joueur j : joueurs)
        {
            if (j.server.getPlayerList().getPlayer(j.getUUID()) == j)
            {
                sort(j);
            }
        }
    }

    private static int villes;

    private static IColony ville(final GameTestHelper helper, final ServerPlayer owner, final String name)
    {
        final int k = villes++ % 3;
        final IColony colony = AdminTests.town(helper, owner, name, new BlockPos(2 + 18 * k, 2, 2 + 18 * k));
        // Founding is not under test here: whatever it says is forgotten
        if (owner instanceof final Joueur j)
        {
            j.chat.clear();
        }
        return colony;
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    private static void refus(final String attendu, final String obtenu, final String what)
    {
        if (!attendu.equals(obtenu))
        {
            throw new GameTestAssertException(what + " : attendu « " + attendu + " », obtenu « " + obtenu + " »");
        }
    }

    private static void reussi(final String refus, final String what)
    {
        if (refus != null)
        {
            throw new GameTestAssertException(what + " : refusé (« " + refus + " »)");
        }
    }

    private static List<MembresAvisPayload> avis(final ServerPlayer p)
    {
        return RECUS.getOrDefault(p.getUUID(), List.of()).stream().filter(MembresAvisPayload.class::isInstance).map(MembresAvisPayload.class::cast).toList();
    }

    private static boolean aRecuAvis(final ServerPlayer p, final String genre)
    {
        return avis(p).stream().anyMatch(a -> a.genre().equals(genre));
    }

    @org.jetbrains.annotations.Nullable
    private static MembresInvitationsPayload derniereLettre(final ServerPlayer p)
    {
        MembresInvitationsPayload last = null;
        for (final CustomPacketPayload payload : RECUS.getOrDefault(p.getUUID(), List.of()))
        {
            if (payload instanceof final MembresInvitationsPayload i)
            {
                last = i;
            }
        }
        return last;
    }

    private static int invitationDe(final ServerPlayer cible, final IColony ville)
    {
        return MembresData.get(cible.server).recues(cible.getUUID(), NOW.get()).stream().filter(i -> i.ville == ville.getID()).findFirst()
                 .orElseThrow(() -> new GameTestAssertException("aucune invitation de " + ville.getName())).id;
    }

    private static void sansChat(final List<Joueur> joueurs)
    {
        for (final Joueur j : joueurs)
        {
            if (!j.chat.isEmpty())
            {
                throw new GameTestAssertException(j.getGameProfile().getName() + " a reçu un message dans le chat : " + j.chat.get(0).getString());
            }
        }
    }

    private static void avance(final MinecraftServer server, final long ms)
    {
        NOW.addAndGet(ms);
        Membres.avancer(server);
    }

    /** A owns a town, B joined it by invitation. */
    private static IColony binome(final GameTestHelper helper, final Joueur a, final Joueur b, final String nom)
    {
        final IColony ville = ville(helper, a, nom);
        reussi(Membres.inviter(a, b.getUUID()), "inviter");
        reussi(Membres.accepter(b, invitationDe(b, ville)), "accepter");
        return ville;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tests

    @GameTest(template = "empty", batch = "membres_accepter", timeoutTicks = 200)
    public static void inviterPuisAccepter(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Accepter");
            ok(Membership.members(ville).size() == 1, "le fondateur est le seul membre");
            final int fondee = ville.getID();
            ok(RECUS.getOrDefault(a.getUUID(), List.of()).stream().anyMatch(p -> p instanceof final MembresEtatPayload e && e.villeId() == fondee && e.membres().size() == 1),
              "le fondateur sait tout de suite que la ville est la sienne (outil « Membres » de l'hôtel de ville)");
            reussi(Membres.inviter(a, b.getUUID()), "inviter");
            ok(aRecuAvis(a, MembresAvisPayload.T_ENVOYEE), "celui qui invite voit « Invitation envoyée »");
            final MembresInvitationsPayload lettre = derniereLettre(b);
            ok(lettre != null && lettre.ouvrir() && lettre.invitations().size() == 1, "la lettre est poussée tout de suite à l'invité en ligne");
            ok(lettre.invitations().get(0).villeNom().equals("Membres Accepter") && lettre.invitations().get(0).parNom().equals(a.getGameProfile().getName()),
              "la lettre dit la ville et qui invite");
            ok(Membres.aInvite(ville), "la ville a invité (tutoriel)");
            final var styles = fr.kodistan.interregne.colony.StylesJoueurs.get(helper.getLevel().getServer());
            styles.choisir(b.getUUID(), "Pagoda");
            reussi(Membres.accepter(b, lettre.invitations().get(0).id()), "accepter");
            helper.assertTrue(styles.de(b.getUUID()).isEmpty(), "le style choisi seul passe avant celui de la ville rejointe");
            ok(Membership.isMember(ville, b.getUUID()) && Membership.members(ville).size() == 2, "l'invité est membre");
            ok(Membership.colonyOf(helper.getLevel().getServer(), b.getUUID()) == ville, "sa ville est celle-ci");
            ok(aRecuAvis(a, MembresAvisPayload.T_REJOINT), "celui qui a invité est prévenu");
            ok(MembresData.get(a.server).recues(b.getUUID(), NOW.get()).isEmpty(), "plus aucune invitation en attente");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_decliner", timeoutTicks = 200)
    public static void inviterPuisDecliner(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Decliner");
            reussi(Membres.inviter(a, b.getUUID()), "inviter");
            reussi(Membres.decliner(b, invitationDe(b, ville)), "décliner");
            ok(!Membership.isMember(ville, b.getUUID()), "l'invité n'est pas membre");
            ok(aRecuAvis(a, MembresAvisPayload.T_DECLINE), "celui qui a invité reçoit l'avis du refus");
            ok(aRecuAvis(b, MembresAvisPayload.T_DECLINEE), "l'invité voit « Invitation déclinée »");
            ok(MembresData.get(a.server).sorties(ville.getID(), NOW.get()).isEmpty(), "l'invitation a disparu");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_hors_ligne", timeoutTicks = 200)
    public static void invitationHorsLigneLivreeALaConnexionPuisExpiree(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final GameProfile profilB = profil();
        final Joueur premier = entre(helper, profilB);
        sort(premier);
        final List<Joueur> joueurs = new ArrayList<>(List.of(a, premier));
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Hors ligne");
            reussi(Membres.inviter(a, profilB.getId()), "inviter un joueur hors ligne");
            ok(avis(a).stream().anyMatch(x -> x.genre().equals(MembresAvisPayload.T_ENVOYEE) && x.detail().isEmpty()),
              "l'avis d'envoi part, sans détail (la liste dit « invitation à la prochaine connexion »)");
            avance(server, Regles.HEURE);
            final Joueur b = entre(helper, profilB);
            joueurs.add(b);
            final MembresInvitationsPayload lettre = derniereLettre(b);
            ok(lettre != null && lettre.ouvrir() && lettre.invitations().size() == 1, "la lettre arrive à la connexion");
            ok(lettre.invitations().get(0).expireDansMs() == 23 * Regles.HEURE, "il reste 23 h");
            avance(server, 23 * Regles.HEURE);
            ok(MembresData.get(server).recues(b.getUUID(), NOW.get()).isEmpty(), "expirée à 24 h");
            final MembresInvitationsPayload maj = derniereLettre(b);
            ok(maj != null && !maj.ouvrir() && maj.invitations().isEmpty(), "le client apprend qu'elle a disparu, sans lettre");
            ok(avis(b).isEmpty() && avis(a).size() == 1, "l'expiration se fait en silence");
            sansChat(joueurs);
            helper.succeed();
        }
        finally
        {
            fin(helper, joueurs, ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_deux_invitations", timeoutTicks = 200)
    public static void deuxInvitationsUneAccepteeAnnuleLAutre(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur c = entre(helper);
        final Joueur b = entre(helper);
        IColony v1 = null;
        IColony v2 = null;
        try
        {
            v1 = ville(helper, a, "Membres Deux A");
            v2 = ville(helper, c, "Membres Deux C");
            reussi(Membres.inviter(a, b.getUUID()), "première invitation");
            reussi(Membres.inviter(c, b.getUUID()), "seconde invitation");
            ok(MembresData.get(a.server).recues(b.getUUID(), NOW.get()).size() == 2, "deux invitations attendent");
            final MembresInvitationsPayload lettre = derniereLettre(b);
            ok(lettre != null && lettre.invitations().size() == 2, "la lettre montre les deux");
            reussi(Membres.accepter(b, invitationDe(b, v1)), "accepter la première");
            ok(Membership.isMember(v1, b.getUUID()) && !Membership.isMember(v2, b.getUUID()), "membre de la première seulement");
            ok(MembresData.get(a.server).recues(b.getUUID(), NOW.get()).isEmpty(), "l'autre invitation est annulée");
            ok(MembresData.get(a.server).sorties(v2.getID(), NOW.get()).isEmpty(), "la seconde ville ne la voit plus");
            sansChat(List.of(a, b, c));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, c), v1, v2);
        }
    }

    @GameTest(template = "empty", batch = "membres_pleine", timeoutTicks = 200)
    public static void villePleineADeux(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur d = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Pleine");
            reussi(Membres.inviter(a, b.getUUID()), "inviter B");
            reussi(Membres.inviter(a, d.getUUID()), "inviter D avant que la ville soit pleine");
            reussi(Membres.accepter(b, invitationDe(b, ville)), "B accepte");
            refus(Regles.villeComplete("Membres Pleine"), Membres.accepter(d, invitationDe(d, ville)), "D accepte une ville devenue pleine");
            refus(Regles.COMPLETE, Membres.inviter(b, d.getUUID()), "inviter dans une ville pleine");
            ok(Membership.members(ville).size() == 2 && !Membership.isMember(ville, d.getUUID()), "toujours deux membres");
            sansChat(List.of(a, b, d));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, d), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_quitter", timeoutTicks = 200)
    public static void quitterPuisAttendre24h(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur c = entre(helper);
        IColony ville = null;
        IColony autre = null;
        try
        {
            ville = binome(helper, a, b, "Membres Quitter");
            autre = ville(helper, c, "Membres Quitter C");
            reussi(Membres.quitter(b), "quitter");
            ok(!Membership.isMember(ville, b.getUUID()) && Membership.members(ville).size() == 1, "B n'est plus membre");
            ok(aRecuAvis(a, MembresAvisPayload.T_PARTI), "A apprend le départ dans l'interface");
            ok(aRecuAvis(b, MembresAvisPayload.T_QUITTE), "B voit « Tu as quitté »");
            avance(server, 30_000);
            refus("Tu pourras fonder ou rejoindre une ville dans 23 h 59.", Membres.refusFondation(b), "B ne fonde rien pendant 24 h");
            reussi(Membres.inviter(c, b.getUUID()), "on peut inviter B pendant son attente");
            avance(server, Regles.HEURE);
            refus(Regles.attente(MembresData.get(server).attenteFin(b.getUUID()) - NOW.get()), Membres.accepter(b, invitationDe(b, autre)),
              "B ne rejoint rien pendant 24 h");
            avance(server, 23 * Regles.HEURE);
            ok(Membres.refusFondation(b) == null, "B peut fonder après 24 h");
            sansChat(List.of(a, b, c));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, c), ville, autre);
        }
    }

    /** L'admin lève les 24 h d'attente : le joueur accepte aussitôt l'invitation d'une autre ville (cas du test à deux joueurs). */
    @GameTest(template = "empty", batch = "membres_attente_levee", timeoutTicks = 200)
    public static void lAdminLeveLAttenteEtLeJoueurRejoint(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur c = entre(helper);
        IColony ville = null;
        IColony autre = null;
        try
        {
            ville = binome(helper, a, b, "Membres Levee");
            autre = ville(helper, c, "Membres Levee C");
            reussi(Membres.quitter(b), "quitter");
            reussi(Membres.inviter(c, b.getUUID()), "C invite B pendant son attente");
            ok(Membres.refusFondation(b) != null, "B attend");
            ok(Membres.leverAttente(server, b.getUUID()), "l'admin lève l'attente");
            ok(!Membres.leverAttente(server, b.getUUID()), "plus rien à lever");
            ok(Membres.refusFondation(b) == null, "B peut fonder tout de suite");
            reussi(Membres.accepter(b, invitationDe(b, autre)), "B rejoint la ville de C");
            ok(Membership.isMember(autre, b.getUUID()), "B est membre de la ville de C");
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, c), ville, autre);
        }
    }

    /** The Influence on the HUD follows the town at once when a member joins or leaves, without waiting for the minute tick. */
    @GameTest(template = "empty", batch = "membres_influence", timeoutTicks = 200)
    public static void lInfluenceDuHudSuitLaVilleTouteDeSuite(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Influence");
            final int id = ville.getID();
            Influence.add(server, id, 70, "test membres");
            reussi(Membres.inviter(a, b.getUUID()), "inviter");
            reussi(Membres.accepter(b, invitationDe(b, ville)), "accepter");
            long[] hud = Politics.lastSentInfluence(b.getUUID());
            ok(hud != null && hud[0] == 70 && hud[1] == id, "B voit tout de suite les 70 d'Influence de sa nouvelle ville");
            reussi(Membres.quitter(b), "quitter");
            hud = Politics.lastSentInfluence(b.getUUID());
            ok(hud != null && hud[0] == 0 && hud[1] == -1, "B parti ne voit plus l'Influence de la ville");
            ok(Influence.get(server, id) == 70, "l'Influence reste à la ville");
            hud = Politics.lastSentInfluence(a.getUUID());
            ok(hud != null && hud[0] == 70 && hud[1] == id, "A garde l'Influence de la ville");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_guerre", timeoutTicks = 200)
    public static void niDepartNiRenvoiEnGuerre(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur e = entre(helper);
        IColony ville = null;
        IColony ennemie = null;
        try
        {
            ville = binome(helper, a, b, "Membres Guerre");
            ennemie = ville(helper, e, "Membres Guerre E");
            Wars.get(server).declare(ennemie.getID(), ville.getID(), helper.getLevel().getGameTime());
            refus(Regles.GUERRE, Membres.quitter(b), "quitter en guerre (préavis de guerre compris)");
            refus(Regles.GUERRE, Membres.renvoyer(a, b.getUUID()), "renvoyer en guerre");
            ok(Membres.etat(server, a.getUUID()).guerre(), "l'état dit « Ville en guerre »");
            Wars.get(server).end(ennemie.getID(), ville.getID());
            reussi(Membres.quitter(b), "quitter en paix");
            sansChat(List.of(a, b, e));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, e), ville, ennemie);
        }
    }

    @GameTest(template = "empty", batch = "membres_renvoi", timeoutTicks = 200)
    public static void renvoiAvecPreavisQuiAttendLaPaix(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur e = entre(helper);
        IColony ville = null;
        IColony ennemie = null;
        try
        {
            ville = binome(helper, a, b, "Membres Renvoi");
            ennemie = ville(helper, e, "Membres Renvoi E");
            reussi(Membres.renvoyer(a, b.getUUID()), "renvoyer");
            ok(aRecuAvis(a, MembresAvisPayload.T_PREAVIS) && aRecuAvis(b, MembresAvisPayload.T_QUITTE_BIENTOT), "les deux sont prévenus tout de suite");
            ok(b.getUUID().equals(Membres.etat(server, a.getUUID()).preavis()), "l'état montre le préavis");
            refus(Regles.DEPART_PREVU, Membres.quitter(b), "le renvoyé ne quitte pas en plus");
            refus(Regles.PREAVIS_EN_COURS, Membres.renvoyer(b, a.getUUID()), "pas de second préavis");
            avance(server, 23 * Regles.HEURE);
            ok(Membership.isMember(ville, b.getUUID()), "toujours membre à 23 h");
            Wars.get(server).declare(ennemie.getID(), ville.getID(), helper.getLevel().getGameTime());
            avance(server, 2 * Regles.HEURE);
            ok(Membership.isMember(ville, b.getUUID()), "le préavis attend la paix");
            Wars.get(server).end(ennemie.getID(), ville.getID());
            Membres.avancer(server);
            ok(!Membership.isMember(ville, b.getUUID()) && Membership.isMember(ville, a.getUUID()), "B part dès la paix revenue");
            ok(aRecuAvis(b, MembresAvisPayload.T_RENVOYE) && aRecuAvis(a, MembresAvisPayload.T_PARTI), "avis aux deux");
            ok(Membres.refusFondation(b) == null, "aucune attente après un renvoi");
            sansChat(List.of(a, b, e));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b, e), ville, ennemie);
        }
    }

    @GameTest(template = "empty", batch = "membres_proprio_part", timeoutTicks = 200)
    public static void leProprietaireQuiPartTransmetLaVille(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final GameProfile profilB = profil();
        final Joueur b = entre(helper, profilB);
        IColony ville = null;
        try
        {
            ville = binome(helper, a, b, "Membres Transmise");
            ok(a.getUUID().equals(ville.getPermissions().getOwner()), "A est le propriétaire technique");
            sort(b);
            reussi(Membres.quitter(a), "le propriétaire part (l'héritier est hors ligne)");
            ok(profilB.getId().equals(ville.getPermissions().getOwner()), "B devient propriétaire technique");
            ok(!ville.getPermissions().getPlayers().containsKey(a.getUUID()), "A n'est plus du tout inscrit");
            ok(Membership.members(ville).size() == 1, "un seul membre");
            ok(MembresData.get(a.server).prendreAvis(profilB.getId()).stream().anyMatch(x -> x.genre().equals(MembresAvisPayload.T_PARTI)),
              "l'avis attend B hors ligne");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_proprio_renvoye", timeoutTicks = 200)
    public static void leProprietaireRenvoyeTransmetLaVille(final GameTestHelper helper)
    {
        debut();
        final MinecraftServer server = helper.getLevel().getServer();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = binome(helper, a, b, "Membres Renverse");
            reussi(Membres.renvoyer(b, a.getUUID()), "le second membre renvoie le propriétaire");
            avance(server, Regles.PREAVIS);
            ok(b.getUUID().equals(ville.getPermissions().getOwner()), "B devient propriétaire technique");
            ok(!Membership.isMember(ville, a.getUUID()) && !ville.getPermissions().getPlayers().containsKey(a.getUUID()), "A est parti");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    @GameTest(template = "empty", batch = "membres_dernier", timeoutTicks = 200)
    public static void leDernierMembreNePartPas(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        IColony ville = null;
        try
        {
            ville = ville(helper, a, "Membres Dernier");
            // Lot 4: the last member may leave, the town is then abandoned (AbandonTests); here he stays
            ok(Regles.refusQuitter(1, false, false, Membres.ABANDON_ACTIF) == null, "l'abandon est actif pour le dernier membre");
            ok(Membership.isMember(ville, a.getUUID()), "toujours membre");
            refus(Regles.DEJA_MEMBRE, Membres.refusFondation(a), "un membre ne fonde pas une seconde ville");
            sansChat(List.of(a));
            helper.succeed();
        }
        finally
        {
            fin(helper, List.of(a), ville);
        }
    }

    /**
     * The old Permissions screen's « remove player » packet, sent by the owner himself (who has the right in MineColonies):
     * dropped by MembresPortesMixin, the second member stays.
     */
    @GameTest(template = "empty", batch = "membres_paquet", timeoutTicks = 200)
    public static void lePaquetPermissionsEstRefuse(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        IColony ville = null;
        try
        {
            ville = binome(helper, a, b, "Membres Paquet");
            final Class<?> type = Class.forName("com.minecolonies.core.network.messages.PermissionsMessage$RemovePlayer");
            final Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            final Object unsafe = unsafeField.get(null);
            final Object message = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
            final Class<?> base = Class.forName("com.minecolonies.core.network.messages.server.AbstractColonyServerMessage");
            champ(base, "colonyId").setInt(message, ville.getID());
            champ(base, "dimensionId").set(message, ville.getDimension());
            champ(type, "playerID").set(message, b.getUUID());
            final Method onExecute = base.getMethod("onExecute", net.neoforged.neoforge.network.handling.IPayloadContext.class, ServerPlayer.class);
            onExecute.invoke(message, null, a);
            ok(Membership.isMember(ville, b.getUUID()), "le paquet de l'ancien écran Permissions n'a rien retiré");
            ok(fr.kodistan.interregne.politics.membres.PortesFermees.commandeFermee("/mc colony addOfficer 3 Luca"), "commande addOfficer fermée");
            ok(fr.kodistan.interregne.politics.membres.PortesFermees.commandeFermee("minecolonies colony setowner 3 Luca"), "commande setowner fermée");
            ok(!fr.kodistan.interregne.politics.membres.PortesFermees.commandeFermee("/mc colony info 3"), "les autres commandes restent");
            sansChat(List.of(a, b));
            helper.succeed();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("paquet non construit : " + e);
        }
        finally
        {
            fin(helper, List.of(a, b), ville);
        }
    }

    private static Field champ(final Class<?> owner, final String name) throws NoSuchFieldException
    {
        final Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @GameTest(template = "empty", batch = "membres_chefs", timeoutTicks = 200)
    public static void leSecondMembreDirigeAussi(final GameTestHelper helper)
    {
        debut();
        final Joueur a = entre(helper);
        final Joueur b = entre(helper);
        final Joueur x = entre(helper);
        IColony ville = null;
        try
        {
            ville = binome(helper, a, b, "Membres Chefs");
            ok(Alliances.mayAct(ville, b, DiplomacyActionPayload.PROPOSE), "le second membre propose une alliance");
            ok(Alliances.mayAct(ville, b, DiplomacyActionPayload.BREAK), "et la rompt");
            ok(!Alliances.mayAct(ville, x, DiplomacyActionPayload.PROPOSE), "un inconnu non");
            final Method isManager = Class.forName("fr.kodistan.interregne.economy.RegionalBank").getDeclaredMethod("isManager", IColony.class,
              net.minecraft.world.entity.player.Player.class);
            isManager.setAccessible(true);
            ok((Boolean) isManager.invoke(null, ville, b), "le second membre retire au trésor");
            ok(!(Boolean) isManager.invoke(null, ville, x), "un inconnu non");
            ok(fr.kodistan.interregne.economy.ImperialBank.colonyOf(b) == ville, "la ville de B pour l'or et les sièges");
            sansChat(List.of(a, b, x));
            helper.succeed();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("RegionalBank.isManager introuvable : " + e);
        }
        finally
        {
            fin(helper, List.of(a, b, x), ville);
        }
    }
}
