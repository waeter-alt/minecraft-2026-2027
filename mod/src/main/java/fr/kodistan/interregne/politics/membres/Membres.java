package fr.kodistan.interregne.politics.membres;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.ColonyPlayer;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import fr.kodistan.interregne.network.MembresListePayload;
import fr.kodistan.interregne.network.MembresReponsePayload;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Server side of the town members (lot 2 of tuto-suite): invite, accept, decline, answer later, leave, send away with
 * 24 h notice, waiting time after leaving. A town has at most its player places of members ({@link MembresData#places}, {@link Membership#MAX} unless an admin changed it), MineColonies' Owner and
 * Officer, all leaders; the technical owner passes to the other member when he goes, unseen.
 * <p>
 * Nothing here writes in the chat: every answer is a {@link MembresReponsePayload}, every news a
 * {@link MembresAvisPayload} toast, kept for an offline player and replayed at login. Time is real time
 * ({@link #horloge}), frozen by the admin pause like the tithe.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Membres
{
    /** The last member's leaving abandons the town ({@link Abandon}, lot 4). */
    public static final boolean ABANDON_ACTIF = true;

    /** Real time in milliseconds; GameTests put a clock of their own. */
    public static volatile LongSupplier horloge = System::currentTimeMillis;

    /** Test hook: sees every payload before it is sent; returning true swallows it. */
    public static volatile BiPredicate<ServerPlayer, CustomPacketPayload> envoiPourTest;

    /** Invitations already pushed to an online player this session (the letter opened once is not pushed again). */
    private static final Map<UUID, Set<Integer>> POUSSEES = new ConcurrentHashMap<>();
    private static final List<Consumer<IColony>> SUR_INVITATION = new CopyOnWriteArrayList<>();
    private static long derniereVue;

    private static final int PERIODE_POUSSEE = 60;

    private Membres()
    {
    }

    public static long now()
    {
        return horloge.getAsLong();
    }

    /**
     * Whether this town was abandoned by its last member ({@link Abandon}): open to anyone to take (huts, chests,
     * treasury, warehouse, depot, mine), closed to anyone to lead. {@link Membership#isMember} stays false for all.
     */
    public static boolean abandonnee(final IColony colony)
    {
        return Abandon.abandonnee(colony);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // For the tutorial (block B)

    /** True once this town sent its first invitation. */
    public static boolean aInvite(final IColony colony)
    {
        final MinecraftServer server = colony.getWorld() == null ? null : colony.getWorld().getServer();
        return server != null && MembresData.get(server).aInvite(colony.getID());
    }

    /** Called (server thread) each time a town sends an invitation. */
    public static void surInvitation(final Consumer<IColony> hook)
    {
        SUR_INVITATION.add(hook);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Network

    static void onAction(final MembresActionPayload payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                agir(player, payload);
            }
        });
    }

    static void onListe(final MembresListePayload payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                envoyer(player, joueurs(player));
            }
        });
    }

    /** One move, answered to the player; returns the refusal (null = done), for GameTests. */
    @Nullable
    public static String agir(final ServerPlayer player, final MembresActionPayload payload)
    {
        final String refus = switch (payload.action())
        {
            case INVITER -> payload.cible() == null ? Regles.INCONNU : inviter(player, payload.cible());
            case ACCEPTER -> accepter(player, payload.invitationId());
            case DECLINER -> decliner(player, payload.invitationId());
            case PLUS_TARD -> plusTard(player);
            case QUITTER -> quitter(player);
            case RENVOYER -> payload.cible() == null ? Regles.PAS_MEMBRE : renvoyer(player, payload.cible());
            case JOUER_SEUL -> null;
        };
        envoyer(player, new MembresReponsePayload(payload.action(), refus == null, refus == null ? "" : refus));
        return refus;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Moves

    @Nullable
    public static String inviter(final ServerPlayer par, final UUID cible)
    {
        final MinecraftServer server = par.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final IColony ville = Membership.colonyOf(server, par.getUUID());
        final JoueursVus.Vu vu = JoueursVus.get(server).de(cible);
        final String cibleNom = vu != null ? vu.nom() : "";
        final String refus = Regles.refusInviter(ville == null ? -1 : Membership.members(ville).size(), ville == null ? 0 : data.places(ville.getID()), par.getUUID().equals(cible), vu != null, cibleNom,
          Membership.colonyOf(server, cible) != null, ville != null && data.dejaInvitee(ville.getID(), cible, now));
        if (refus != null)
        {
            return refus;
        }
        data.inviter(ville.getID(), ville.getName(), par.getUUID(), par.getGameProfile().getName(), cible, cibleNom, now);
        final boolean enLigne = server.getPlayerList().getPlayer(cible) != null;
        avis(server, par.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_ENVOYEE, cible, cibleNom, "Invitation envoyée à " + cibleNom,
          enLigne ? "Réponse attendue sous 24 h." : cibleNom + " la verra à sa prochaine connexion.", true, tex(vu), sig(vu)));
        synchroniser(server, ville);
        final ServerPlayer invite = server.getPlayerList().getPlayer(cible);
        if (invite != null)
        {
            pousser(invite, now);
        }
        for (final Consumer<IColony> hook : SUR_INVITATION)
        {
            hook.accept(ville);
        }
        return null;
    }

    @Nullable
    public static String accepter(final ServerPlayer joueur, final int id)
    {
        final MinecraftServer server = joueur.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final MembresData.Invitation invitation = data.invitation(id);
        if (invitation == null || !invitation.cible.equals(joueur.getUUID()))
        {
            return Regles.EXPIREE;
        }
        final IColony trouvee = colonie(server, invitation.ville);
        // An abandoned town is claimed from its town hall, never joined by an old invitation
        final IColony ville = trouvee != null && Abandon.abandonnee(trouvee) ? null : trouvee;
        final String refus = Regles.refusAccepter(invitation.expireA, ville != null, invitation.villeNom, ville == null ? 0 : Membership.members(ville).size(),
          ville == null ? 0 : data.places(ville.getID()),
          Membership.colonyOf(server, joueur.getUUID()) != null, data.attenteFin(joueur.getUUID()), now);
        if (refus != null)
        {
            if (Regles.EXPIREE.equals(refus) || Regles.VILLE_DISPARUE.equals(refus))
            {
                data.retirer(id);
                rafraichirInvitations(server, joueur.getUUID());
            }
            return refus;
        }
        final IPermissions perms = ville.getPermissions();
        if (perms.getPlayers().containsKey(joueur.getUUID()))
        {
            perms.setPlayerRank(joueur.getUUID(), perms.getRankOfficer(), joueur.level());
        }
        else
        {
            perms.addPlayer(joueur.getUUID(), joueur.getGameProfile().getName(), perms.getRankOfficer());
        }
        final Set<Integer> villesTouchees = new LinkedHashSet<>();
        for (final MembresData.Invitation autre : data.retirerToutes(joueur.getUUID()))
        {
            villesTouchees.add(autre.ville);
        }
        final JoueursVus.Vu vu = JoueursVus.get(server).de(joueur.getUUID());
        for (final ColonyPlayer membre : Membership.members(ville))
        {
            if (!membre.getID().equals(joueur.getUUID()))
            {
                avis(server, membre.getID(), new MembresAvisPayload(MembresAvisPayload.T_REJOINT, joueur.getUUID(), joueur.getGameProfile().getName(),
                  joueur.getGameProfile().getName() + " a rejoint ta ville", "Vous la dirigez à deux.", true, tex(vu), sig(vu)));
            }
        }
        rafraichirInvitations(server, joueur.getUUID());
        for (final int v : villesTouchees)
        {
            final IColony touchee = colonie(server, v);
            if (touchee != null)
            {
                synchroniser(server, touchee);
            }
        }
        synchroniser(server, ville, joueur.getUUID());
        apresChangement(server, ville, joueur.getUUID());
        return null;
    }

    @Nullable
    public static String decliner(final ServerPlayer joueur, final int id)
    {
        final MinecraftServer server = joueur.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final MembresData.Invitation invitation = data.invitation(id);
        if (invitation == null || !invitation.cible.equals(joueur.getUUID()))
        {
            return Regles.EXPIREE;
        }
        data.retirer(id);
        final JoueursVus.Vu vu = JoueursVus.get(server).de(joueur.getUUID());
        avis(server, invitation.par, new MembresAvisPayload(MembresAvisPayload.T_DECLINE, joueur.getUUID(), joueur.getGameProfile().getName(),
          joueur.getGameProfile().getName() + " a décliné l'invitation", "Invite un autre joueur quand tu veux.", false, tex(vu), sig(vu)));
        if (data.aMontrer(joueur.getUUID(), now).isEmpty())
        {
            final JoueursVus.Vu parVu = JoueursVus.get(server).de(invitation.par);
            avis(server, joueur.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_DECLINEE, invitation.par, invitation.parNom, "Invitation déclinée",
              invitation.parNom + " reçoit ta réponse.", false, tex(parVu), sig(parVu)));
        }
        rafraichirInvitations(server, joueur.getUUID());
        final IColony ville = colonie(server, invitation.ville);
        if (ville != null)
        {
            synchroniser(server, ville);
        }
        return null;
    }

    /** Escape on the letter: the invitations come back at the next login, until they expire. */
    @Nullable
    public static String plusTard(final ServerPlayer joueur)
    {
        final MinecraftServer server = joueur.server;
        final MembresData data = MembresData.get(server);
        if (data.aMontrer(joueur.getUUID(), now()).isEmpty())
        {
            return null;
        }
        data.reporter(joueur.getUUID());
        avis(server, joueur.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_GARDEE, null, "", "Invitation gardée",
          "Elle revient à ta prochaine connexion, jusqu'à son expiration.", false, "", ""));
        rafraichirInvitations(server, joueur.getUUID());
        return null;
    }

    @Nullable
    public static String quitter(final ServerPlayer joueur)
    {
        final MinecraftServer server = joueur.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final IColony ville = Membership.colonyOf(server, joueur.getUUID());
        final MembresData.Preavis preavis = ville == null ? null : data.preavis(ville.getID());
        final String refus = Regles.refusQuitter(ville == null ? -1 : Membership.members(ville).size(), ville != null && guerre(server, ville.getID()),
          preavis != null && preavis.cible().equals(joueur.getUUID()), ABANDON_ACTIF);
        if (refus != null)
        {
            return refus;
        }
        final List<ColonyPlayer> restants = autres(ville, joueur.getUUID());
        if (restants.isEmpty())
        {
            Abandon.abandonner(server, ville, joueur.getUUID());
            return null;
        }
        retirerMembre(server, ville, joueur.getUUID());
        data.preavis(ville.getID(), null);
        data.attendre(joueur.getUUID(), now + Regles.ATTENTE);
        final String nom = joueur.getGameProfile().getName();
        final JoueursVus.Vu vu = JoueursVus.get(server).de(joueur.getUUID());
        avis(server, joueur.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_QUITTE, null, "", "Tu as quitté " + ville.getName(),
          "Dans 24 h, tu pourras fonder ou rejoindre une ville.", false, "", ""));
        for (final ColonyPlayer reste : restants)
        {
            avis(server, reste.getID(), new MembresAvisPayload(MembresAvisPayload.T_PARTI, joueur.getUUID(), nom, nom + " a quitté la ville",
              "Une place est libre dans ta ville.", false, tex(vu), sig(vu)));
        }
        synchroniser(server, ville, joueur.getUUID());
        apresChangement(server, ville, joueur.getUUID());
        return null;
    }

    @Nullable
    public static String renvoyer(final ServerPlayer par, final UUID cible)
    {
        final MinecraftServer server = par.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final IColony ville = Membership.colonyOf(server, par.getUUID());
        final String refus = Regles.refusRenvoyer(ville == null ? -1 : Membership.members(ville).size(),
          ville != null && !par.getUUID().equals(cible) && Membership.isMember(ville, cible), ville != null && guerre(server, ville.getID()),
          ville != null && data.preavis(ville.getID()) != null);
        if (refus != null)
        {
            return refus;
        }
        final String cibleNom = nom(ville, cible);
        final String parNom = par.getGameProfile().getName();
        data.preavis(ville.getID(), new MembresData.Preavis(cible, cibleNom, par.getUUID(), parNom, now + Regles.PREAVIS));
        final JoueursVus.Vu cibleVu = JoueursVus.get(server).de(cible);
        final JoueursVus.Vu parVu = JoueursVus.get(server).de(par.getUUID());
        avis(server, par.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_PREAVIS, cible, cibleNom, "Préavis envoyé à " + cibleNom, "Départ dans 24 h.",
          false, tex(cibleVu), sig(cibleVu)));
        avis(server, cible, new MembresAvisPayload(MembresAvisPayload.T_QUITTE_BIENTOT, par.getUUID(), parNom, "Tu quittes " + ville.getName() + " dans 24 h",
          parNom + " met fin à votre binôme. Ensuite, tu pourras rejoindre une autre ville sans attendre.", false, tex(parVu), sig(parVu)));
        synchroniser(server, ville);
        return null;
    }

    /**
     * /admin: takes a player out of his town at once, with no notice and no 24 h wait. Refused for the last member (the
     * town would be abandoned, open to looting) and during a war of the town.
     */
    @Nullable
    public static String retirerParAdmin(final MinecraftServer server, final UUID cible)
    {
        final IColony ville = Membership.colonyOf(server, cible);
        if (ville == null)
        {
            return "Ce joueur n'a pas de ville.";
        }
        if (Membership.members(ville).size() < 2)
        {
            return "Seul membre de " + ville.getName() + " : la ville serait abandonnée.";
        }
        if (guerre(server, ville.getID()))
        {
            return ville.getName() + " est en guerre : personne ne la quitte avant la paix.";
        }
        final String cibleNom = nom(ville, cible);
        final List<ColonyPlayer> restants = autres(ville, cible);
        final MembresData data = MembresData.get(server);
        final MembresData.Preavis preavis = data.preavis(ville.getID());
        if (preavis != null && preavis.cible().equals(cible))
        {
            data.preavis(ville.getID(), null);
        }
        retirerMembre(server, ville, cible);
        avis(server, cible, new MembresAvisPayload(MembresAvisPayload.T_RENVOYE, null, "", "Tu ne fais plus partie de " + ville.getName(),
          "Tu peux rejoindre une autre ville sans attendre.", false, "", ""));
        final JoueursVus.Vu vu = JoueursVus.get(server).de(cible);
        for (final ColonyPlayer reste : restants)
        {
            avis(server, reste.getID(), new MembresAvisPayload(MembresAvisPayload.T_PARTI, cible, cibleNom, cibleNom + " a quitté la ville",
              "Une place est libre dans ta ville.", false, tex(vu), sig(vu)));
        }
        synchroniser(server, ville, cible);
        apresChangement(server, ville, cible);
        return null;
    }

    /** /admin: a player without a town joins this one at once, as an accepted invitation would make him. */
    @Nullable
    public static String ajouterParAdmin(final MinecraftServer server, final IColony ville, final UUID cible, final String cibleNom)
    {
        final IColony actuelle = Membership.colonyOf(server, cible);
        if (actuelle != null)
        {
            return actuelle.getID() == ville.getID() ? cibleNom + " est déjà membre de " + ville.getName() + "." : cibleNom + " est membre de " + actuelle.getName()
                                                                                                                   + " : retire-le d'abord.";
        }
        if (Abandon.abandonnee(ville))
        {
            return ville.getName() + " est abandonnée : elle se reprend depuis son hôtel de ville.";
        }
        final MembresData data = MembresData.get(server);
        if (Membership.members(ville).size() >= data.places(ville.getID()))
        {
            return ville.getName() + " n'a plus de place : ajoute-lui une place d'abord.";
        }
        final IPermissions perms = ville.getPermissions();
        final ServerPlayer enLigne = server.getPlayerList().getPlayer(cible);
        if (perms.getPlayers().containsKey(cible))
        {
            perms.setPlayerRank(cible, perms.getRankOfficer(), server.overworld());
        }
        else
        {
            perms.addPlayer(cible, cibleNom, perms.getRankOfficer());
        }
        data.attendre(cible, 0);
        data.purgerAttentes(now());
        final Set<Integer> villesTouchees = new LinkedHashSet<>();
        for (final MembresData.Invitation autre : data.retirerToutes(cible))
        {
            villesTouchees.add(autre.ville);
        }
        final JoueursVus.Vu vu = JoueursVus.get(server).de(cible);
        for (final ColonyPlayer membre : Membership.members(ville))
        {
            if (!membre.getID().equals(cible))
            {
                avis(server, membre.getID(), new MembresAvisPayload(MembresAvisPayload.T_REJOINT, cible, cibleNom, cibleNom + " a rejoint ta ville",
                  "Vous la dirigez à deux.", true, tex(vu), sig(vu)));
            }
        }
        if (enLigne != null)
        {
            enLigne.sendSystemMessage(net.minecraft.network.chat.Component.literal("L'Intendance t'a ajouté à " + ville.getName() + "."));
        }
        rafraichirInvitations(server, cible);
        for (final int v : villesTouchees)
        {
            final IColony touchee = colonie(server, v);
            if (touchee != null)
            {
                synchroniser(server, touchee);
            }
        }
        synchroniser(server, ville, cible);
        apresChangement(server, ville, cible);
        return null;
    }

    /** /admin: the 24 h wait after leaving a town is over for this player. */
    public static boolean leverAttente(final MinecraftServer server, final UUID joueur)
    {
        final MembresData data = MembresData.get(server);
        if (data.attenteFin(joueur) <= now())
        {
            return false;
        }
        data.attendre(joueur, 0);
        data.purgerAttentes(now());
        final ServerPlayer p = server.getPlayerList().getPlayer(joueur);
        if (p != null)
        {
            envoyer(p, etat(server, joueur));
        }
        return true;
    }

    /** The notice ran out (in peace): the member leaves, without any waiting time. */
    static void appliquerPreavis(final MinecraftServer server, final IColony ville, final MembresData.Preavis preavis)
    {
        final MembresData data = MembresData.get(server);
        data.preavis(ville.getID(), null);
        if (!Membership.isMember(ville, preavis.cible()) || Membership.members(ville).size() < 2)
        {
            synchroniser(server, ville);
            return;
        }
        final List<ColonyPlayer> restants = autres(ville, preavis.cible());
        retirerMembre(server, ville, preavis.cible());
        final JoueursVus.Vu vu = JoueursVus.get(server).de(preavis.cible());
        avis(server, preavis.cible(), new MembresAvisPayload(MembresAvisPayload.T_RENVOYE, null, "", "Tu ne fais plus partie de " + ville.getName(),
          "Tu peux rejoindre une autre ville sans attendre.", false, "", ""));
        for (final ColonyPlayer reste : restants)
        {
            avis(server, reste.getID(), new MembresAvisPayload(MembresAvisPayload.T_PARTI, preavis.cible(), preavis.cibleNom(),
              preavis.cibleNom() + " a quitté la ville", "Une place est libre dans ta ville.", false, tex(vu), sig(vu)));
        }
        synchroniser(server, ville, preavis.cible());
        apresChangement(server, ville, preavis.cible());
    }

    /**
     * Takes a member out of the town. When he is MineColonies' owner, the other member becomes owner first
     * ({@code setOwner} drops the former owner from the list by itself): a FakePlayer stands in if that one is offline.
     */
    static void retirerMembre(final MinecraftServer server, final IColony ville, final UUID partant)
    {
        final IPermissions perms = ville.getPermissions();
        if (partant.equals(perms.getOwner()))
        {
            final ColonyPlayer heritier = autres(ville, partant).stream().findFirst().orElse(null);
            if (heritier != null)
            {
                final ServerPlayer enLigne = server.getPlayerList().getPlayer(heritier.getID());
                final Player nouveau = enLigne != null ? enLigne : FakePlayerFactory.get(server.overworld(), new GameProfile(heritier.getID(), heritier.getName()));
                perms.setOwner(nouveau);
            }
            if (perms.getPlayers().containsKey(partant) && !partant.equals(perms.getOwner()))
            {
                perms.removePlayer(partant);
            }
            return;
        }
        perms.removePlayer(partant);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Founding (doors of colony founding)

    /** Why this player may not found a town now (member of one, or waiting after leaving); null = allowed. */
    @Nullable
    public static String refusFondation(final Player player)
    {
        final MinecraftServer server = player.getServer();
        if (server == null || fr.kodistan.interregne.admin.AdminTesteur.mayFoundSeveral(player))
        {
            return null;
        }
        return Regles.refusFondation(Membership.colonyOf(server, player.getUUID()) != null, MembresData.get(server).attenteFin(player.getUUID()), now());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // State sent to clients

    public static MembresEtatPayload etat(final MinecraftServer server, final UUID joueur)
    {
        final long now = now();
        final MembresData data = MembresData.get(server);
        final long attente = Regles.reste(data.attenteFin(joueur), now);
        final IColony ville = Membership.colonyOf(server, joueur);
        if (ville == null)
        {
            return new MembresEtatPayload(-1, "", List.of(), List.of(), null, 0, false, attente, ABANDON_ACTIF, 0);
        }
        final JoueursVus vus = JoueursVus.get(server);
        final List<MembresEtatPayload.Membre> membres = new ArrayList<>();
        for (final ColonyPlayer m : Membership.members(ville))
        {
            final JoueursVus.Vu vu = vus.de(m.getID());
            membres.add(new MembresEtatPayload.Membre(m.getID(), m.getName(), server.getPlayerList().getPlayer(m.getID()) != null, tex(vu), sig(vu)));
        }
        final List<MembresEtatPayload.Sortie> sorties = new ArrayList<>();
        for (final MembresData.Invitation i : data.sorties(ville.getID(), now))
        {
            final JoueursVus.Vu vu = vus.de(i.cible);
            sorties.add(new MembresEtatPayload.Sortie(i.cible, i.cibleNom, Regles.reste(i.expireA, now), tex(vu), sig(vu)));
        }
        final MembresData.Preavis preavis = data.preavis(ville.getID());
        return new MembresEtatPayload(ville.getID(), ville.getName(), membres, sorties, preavis == null ? null : preavis.cible(),
          preavis == null ? 0 : Regles.reste(preavis.fin(), now), guerre(server, ville.getID()), attente, ABANDON_ACTIF, data.places(ville.getID()));
    }

    /** Every player seen by the server except the asker, for the « choose a player » list. */
    public static MembresJoueursPayload joueurs(final ServerPlayer demandeur)
    {
        final MinecraftServer server = demandeur.server;
        final long now = now();
        final MembresData data = MembresData.get(server);
        final IColony mienne = Membership.colonyOf(server, demandeur.getUUID());
        final List<IColony> villes = Membership.overworldColonies(server);
        final List<MembresJoueursPayload.Joueur> list = new ArrayList<>();
        for (final JoueursVus.Vu vu : JoueursVus.get(server).tous())
        {
            if (vu.uuid().equals(demandeur.getUUID()))
            {
                continue;
            }
            final IColony sa = Membership.colonyOf(villes, vu.uuid());
            list.add(new MembresJoueursPayload.Joueur(vu.uuid(), vu.nom(), server.getPlayerList().getPlayer(vu.uuid()) != null, sa == null ? "" : sa.getName(),
              mienne != null && data.dejaInvitee(mienne.getID(), vu.uuid(), now), vu.texValeur(), vu.texSignature()));
        }
        return new MembresJoueursPayload(list);
    }

    private static MembresInvitationsPayload invitations(final MinecraftServer server, final UUID joueur, final long now, final boolean ouvrir)
    {
        final List<MembresInvitationsPayload.Invitation> list = new ArrayList<>();
        for (final MembresData.Invitation i : MembresData.get(server).aMontrer(joueur, now))
        {
            final IColony ville = colonie(server, i.ville);
            int niveau = 0;
            int habitants = 0;
            int couleur = 0;
            String banniere = "";
            if (ville != null)
            {
                try
                {
                    niveau = ville.getBuildingManager().getTownHall() == null ? 0 : ville.getBuildingManager().getTownHall().getBuildingLevel();
                    habitants = ville.getCitizenManager().getCurrentCitizenCount();
                    couleur = 0xFF000000 | fr.kodistan.interregne.colony.ColonyColors.rgb(ville);
                    banniere = motifs(server, ville.getColonyFlag());
                }
                catch (final RuntimeException e)
                {
                    // A stand-in colony of a test knows only its id and name
                }
            }
            final JoueursVus.Vu inviteur = JoueursVus.get(server).de(i.par);
            list.add(new MembresInvitationsPayload.Invitation(i.id, i.ville, ville == null ? i.villeNom : ville.getName(), i.parNom, i.par, niveau, habitants,
              Regles.reste(i.expireA, now), couleur, banniere, inviteur == null ? "" : inviteur.texValeur(), inviteur == null ? "" : inviteur.texSignature()));
        }
        return new MembresInvitationsPayload(list, ouvrir);
    }

    /** A town's flag as the JSON the client's {@code Banniere} reads, "" if it has none. */
    static String motifs(final MinecraftServer server, @Nullable final net.minecraft.world.level.block.entity.BannerPatternLayers flag)
    {
        if (flag == null || flag.layers().isEmpty())
        {
            return "";
        }
        return net.minecraft.world.level.block.entity.BannerPatternLayers.CODEC
          .encodeStart(server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), flag)
          .result().map(Object::toString).orElse("");
    }

    /** Sends the state to the town's online members and to the {@code autres} players (who just left it). */
    public static void synchroniser(final MinecraftServer server, final IColony ville, final UUID... autres)
    {
        final Set<UUID> qui = new HashSet<>();
        for (final ColonyPlayer m : Membership.members(ville))
        {
            qui.add(m.getID());
        }
        qui.addAll(List.of(autres));
        for (final UUID id : qui)
        {
            final ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null)
            {
                envoyer(p, etat(server, id));
                fr.kodistan.interregne.politics.Politics.syncInfluence(p, true);
            }
        }
    }

    /**
     * Admin (tablette) : lève tout de suite les 24 h d'attente d'un joueur qui a quitté ou abandonné une ville, pour qu'il
     * puisse fonder ou accepter une invitation. La règle reste pour les joueurs. Faux s'il n'attendait pas.
     */
    public static boolean leverAttente(final MinecraftServer server, final UUID joueur)
    {
        if (!MembresData.get(server).leverAttente(joueur))
        {
            return false;
        }
        final ServerPlayer p = server.getPlayerList().getPlayer(joueur);
        if (p != null)
        {
            envoyer(p, etat(server, joueur));
        }
        rafraichirInvitations(server, joueur);
        return true;
    }

    static void rafraichirInvitations(final MinecraftServer server, final UUID joueur)
    {
        final ServerPlayer p = server.getPlayerList().getPlayer(joueur);
        if (p != null)
        {
            envoyer(p, invitations(server, joueur, now(), false));
        }
    }

    /** After a member came or went: the tutorial of both follows the town (a new member takes up where it stands). */
    private static void apresChangement(final MinecraftServer server, final IColony ville, final UUID joueur)
    {
        final Set<UUID> qui = new HashSet<>();
        Membership.members(ville).forEach(m -> qui.add(m.getID()));
        qui.add(joueur);
        for (final UUID id : qui)
        {
            final ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null)
            {
                fr.kodistan.interregne.tutorial.Tutorial.sync(p);
                fr.kodistan.interregne.politics.Alliances.syncTo(p);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Safe moment

    /**
     * Whether the invitation letter may be pushed to this player now: alive, not in a fight (recently hit), not in an
     * arena, at the shooting range, in a dungeon or in an assault of his town.
     */
    public static boolean momentSur(final ServerPlayer p)
    {
        if (!p.isAlive() || p.isDeadOrDying() || p.isSpectator())
        {
            return false;
        }
        if (ArenaSessions.recentlyHit(p) || ArenaSessions.inGame(p) || ArenaDimensions.isArena(p.level()) || ArcheryGame.of(p.getUUID()) != null)
        {
            return false;
        }
        if (donjon(p.level()))
        {
            return false;
        }
        final IColony ville = Membership.colonyOf(p.server, p.getUUID());
        if (ville != null)
        {
            for (final IColony[] pair : WarAssaults.running())
            {
                if (pair[0].getID() == ville.getID() || pair[1].getID() == ville.getID())
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean donjon(final Level level)
    {
        if (level.dimension() == Level.OVERWORLD)
        {
            return false;
        }
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final PortalConfig.Destination d = def.dungeon() ? PortalConfig.destination(def) : null;
            if (d != null && d.dimension().equals(level.dimension().location()))
            {
                return true;
            }
        }
        return false;
    }

    /** Pushes the letter if there is something new to show and the moment is safe. */
    static void pousser(final ServerPlayer p, final long now)
    {
        final List<MembresData.Invitation> list = MembresData.get(p.server).aMontrer(p.getUUID(), now);
        if (list.isEmpty())
        {
            return;
        }
        final Set<Integer> deja = POUSSEES.computeIfAbsent(p.getUUID(), k -> ConcurrentHashMap.newKeySet());
        if (list.stream().allMatch(i -> deja.contains(i.id)) || !momentSur(p))
        {
            return;
        }
        list.forEach(i -> deja.add(i.id));
        envoyer(p, invitations(p.server, p.getUUID(), now, true));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Time

    /**
     * Expired invitations go silently, notices that ran out apply (in peace), waiting times end, and pending
     * letters are pushed to whoever is at a safe moment. Public for GameTests, which call it after moving the clock.
     */
    public static void avancer(final MinecraftServer server)
    {
        final long now = now();
        final MembresData data = MembresData.get(server);
        if (!Pause.active())
        {
            for (final MembresData.Invitation i : data.expirer(now))
            {
                rafraichirInvitations(server, i.cible);
                final IColony ville = colonie(server, i.ville);
                if (ville != null)
                {
                    synchroniser(server, ville);
                }
            }
            for (final Map.Entry<Integer, MembresData.Preavis> e : data.preavis().entrySet())
            {
                final IColony ville = colonie(server, e.getKey());
                if (ville == null)
                {
                    data.preavis(e.getKey(), null);
                }
                else if (Regles.preavisEchu(e.getValue().fin(), now, guerre(server, ville.getID())))
                {
                    appliquerPreavis(server, ville, e.getValue());
                }
            }
            data.purgerAttentes(now);
        }
        for (final ServerPlayer p : server.getPlayerList().getPlayers())
        {
            pousser(p, now);
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        final int tick = server.getTickCount();
        if (tick % 20 == 0)
        {
            final long now = now();
            if (Pause.active() && derniereVue > 0)
            {
                final MembresData data = MembresData.get(server);
                data.glisser(now - derniereVue);
                data.derniereGlisse = now;
            }
            derniereVue = now;
        }
        if (tick % PERIODE_POUSSEE == 0)
        {
            avancer(server);
        }
    }

    /** A server stopped while paused: the real time it was off slides too, as the tithe does. */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        final long now = now();
        final MembresData data = MembresData.get(server);
        if (Pause.state(server).paused() && data.derniereGlisse > 0)
        {
            data.glisser(now - data.derniereGlisse);
            data.derniereGlisse = now;
        }
        derniereVue = now;
        POUSSEES.clear();
        if (!abonne)
        {
            abonne = true;
            // Colony ids come back after a deletion: the old town's invitations, notice and « has invited » go with it
            com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().subscribe(com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent.class,
              e -> oublier(e.getColony()));
            com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().subscribe(com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent.class,
              e -> fondee(e.getColony()));
        }
    }

    private static boolean abonne;

    /** The founder learns the town is theirs at once: until their next login the « Membres » tool was missing from its town hall. */
    private static void fondee(final IColony colony)
    {
        oublier(colony);
        final MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && Level.OVERWORLD.equals(colony.getDimension()))
        {
            synchroniser(server, colony);
        }
    }

    private static void oublier(final IColony colony)
    {
        final MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || !Level.OVERWORLD.equals(colony.getDimension()))
        {
            return;
        }
        for (final UUID cible : MembresData.get(server).oublierVille(colony.getID()))
        {
            rafraichirInvitations(server, cible);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Login

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (!(event.getEntity() instanceof final ServerPlayer player) || player.getServer() == null)
        {
            return;
        }
        final MinecraftServer server = player.server;
        JoueursVus.get(server).vu(player.getGameProfile(), now());
        final MembresData data = MembresData.get(server);
        data.rendre(player.getUUID());
        POUSSEES.remove(player.getUUID());
        for (final MembresAvisPayload a : data.prendreAvis(player.getUUID()))
        {
            envoyer(player, a);
        }
        envoyer(player, etat(server, player.getUUID()));
        pousser(player, now());
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        POUSSEES.remove(event.getEntity().getUUID());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Helpers

    /** A notice: sent now to an online player, kept for the next login otherwise. */
    static void avis(final MinecraftServer server, final UUID joueur, final MembresAvisPayload payload)
    {
        final ServerPlayer p = server.getPlayerList().getPlayer(joueur);
        if (p != null)
        {
            envoyer(p, payload);
        }
        else
        {
            MembresData.get(server).garderAvis(joueur, payload);
        }
    }

    static void envoyer(final ServerPlayer player, final CustomPacketPayload payload)
    {
        final BiPredicate<ServerPlayer, CustomPacketPayload> hook = envoiPourTest;
        if (hook != null && hook.test(player, payload))
        {
            return;
        }
        PacketDistributor.sendToPlayer(player, payload);
    }

    /** The town is on one side of a declared war (notice included). */
    public static boolean guerre(final MinecraftServer server, final int ville)
    {
        return Wars.get(server).all().stream().anyMatch(w -> w.attacker() == ville || w.defender() == ville);
    }

    @Nullable
    static IColony colonie(final MinecraftServer server, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }

    private static List<ColonyPlayer> autres(final IColony ville, final UUID joueur)
    {
        return Membership.members(ville).stream().filter(m -> !m.getID().equals(joueur)).toList();
    }

    private static String nom(final IColony ville, final UUID joueur)
    {
        final ColonyPlayer p = ville.getPermissions().getPlayers().get(joueur);
        return p == null ? "" : p.getName();
    }

    private static String tex(@Nullable final JoueursVus.Vu vu)
    {
        return vu == null ? "" : vu.texValeur();
    }

    private static String sig(@Nullable final JoueursVus.Vu vu)
    {
        return vu == null ? "" : vu.texSignature();
    }
}
