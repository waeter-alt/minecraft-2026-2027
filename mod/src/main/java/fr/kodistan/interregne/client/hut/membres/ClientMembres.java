package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import fr.kodistan.interregne.network.MembresListePayload;
import fr.kodistan.interregne.network.MembresReponsePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * What this client knows of its town's members, as the server last sent it, and the hooks the screens listen on.
 * Every listener runs on the client thread. Emptied when leaving a world.
 * <p>
 * Durations in the payloads are what was left when they were sent; {@link #reste(long, long)} counts down from the
 * moment they arrived.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientMembres
{
    private static MembresEtatPayload etat = MembresEtatPayload.AUCUNE;
    private static long etatRecuA;
    private static boolean connu;
    private static List<MembresJoueursPayload.Joueur> joueurs = List.of();
    private static long joueursRecusA;
    private static List<MembresInvitationsPayload.Invitation> invitations = List.of();
    private static long invitationsRecuesA;
    /** Invitations the server judged safe to show and the letter has not opened yet. */
    private static boolean lettreAOuvrir;
    private static final ArrayDeque<MembresAvisPayload> AVIS = new ArrayDeque<>();

    private static final List<Runnable> SUR_ETAT = new CopyOnWriteArrayList<>();
    private static final List<Runnable> SUR_JOUEURS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<MembresInvitationsPayload>> SUR_INVITATIONS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<MembresAvisPayload>> SUR_AVIS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<MembresReponsePayload>> SUR_REPONSE = new CopyOnWriteArrayList<>();

    private ClientMembres()
    {
    }

    // ---- state ----

    public static MembresEtatPayload etat()
    {
        return etat;
    }

    /** Time left before this player may found or join a town again, 0 = free. */
    public static long attente()
    {
        return reste(etat.attenteResteMs(), etatRecuA);
    }

    /** True once the server sent the members' state for this world. */
    public static boolean connu()
    {
        return connu;
    }

    public static List<MembresJoueursPayload.Joueur> joueurs()
    {
        return joueurs;
    }

    public static List<MembresInvitationsPayload.Invitation> invitations()
    {
        return invitations;
    }

    /** True when the server said the invitation letter may be shown and nobody took it yet (see {@link #lettrePrise}). */
    public static boolean lettreAOuvrir()
    {
        return lettreAOuvrir && !invitations.isEmpty();
    }

    /** The letter opened: it is not shown again before the server pushes it once more. */
    public static void lettrePrise()
    {
        lettreAOuvrir = false;
    }

    /** Notices not shown yet, oldest first; the toast layer takes them with {@code poll()}. */
    public static ArrayDeque<MembresAvisPayload> avis()
    {
        return AVIS;
    }

    /** Time left on a duration of the members' state ({@code dansMs} as sent), counted from its arrival. */
    public static long resteEtat(final long dansMs)
    {
        return reste(dansMs, etatRecuA);
    }

    /** Time left on an invitation of {@link #invitations()}. */
    public static long resteInvitation(final MembresInvitationsPayload.Invitation invitation)
    {
        return reste(invitation.expireDansMs(), invitationsRecuesA);
    }

    public static long reste(final long dansMs, final long recuA)
    {
        return Math.max(0, dansMs - (Util.getMillis() - recuA));
    }

    public static long joueursRecusA()
    {
        return joueursRecusA;
    }

    // ---- hooks ----

    public static void surEtat(final Runnable listener)
    {
        SUR_ETAT.add(listener);
    }

    public static void surJoueurs(final Runnable listener)
    {
        SUR_JOUEURS.add(listener);
    }

    public static void surInvitations(final Consumer<MembresInvitationsPayload> listener)
    {
        SUR_INVITATIONS.add(listener);
    }

    public static void surAvis(final Consumer<MembresAvisPayload> listener)
    {
        SUR_AVIS.add(listener);
    }

    public static void surReponse(final Consumer<MembresReponsePayload> listener)
    {
        SUR_REPONSE.add(listener);
    }

    /** Stops a listener added by any {@code sur*} method (a screen that closes). */
    public static void retirer(final Object listener)
    {
        SUR_ETAT.remove(listener);
        SUR_JOUEURS.remove(listener);
        SUR_INVITATIONS.remove(listener);
        SUR_AVIS.remove(listener);
        SUR_REPONSE.remove(listener);
    }

    // ---- sending ----

    public static void envoyer(final MembresActionPayload.Action action, @Nullable final UUID cible, final int invitationId)
    {
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new MembresActionPayload(action, cible, invitationId));
        }
    }

    public static void demanderJoueurs()
    {
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new MembresListePayload());
        }
    }

    // ---- receiving (from Net.toClient lambdas, network thread) ----

    public static void recevoir(final MembresEtatPayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            etat = payload;
            etatRecuA = Util.getMillis();
            connu = true;
            SUR_ETAT.forEach(Runnable::run);
        });
    }

    public static void recevoir(final MembresJoueursPayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            joueurs = payload.joueurs();
            joueursRecusA = Util.getMillis();
            SUR_JOUEURS.forEach(Runnable::run);
        });
    }

    public static void recevoir(final MembresInvitationsPayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            invitations = payload.invitations();
            invitationsRecuesA = Util.getMillis();
            if (payload.ouvrir())
            {
                lettreAOuvrir = true;
            }
            if (invitations.isEmpty())
            {
                lettreAOuvrir = false;
            }
            SUR_INVITATIONS.forEach(l -> l.accept(payload));
        });
    }

    public static void recevoir(final MembresAvisPayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            AVIS.add(payload);
            SUR_AVIS.forEach(l -> l.accept(payload));
        });
    }

    public static void recevoir(final MembresReponsePayload payload)
    {
        Minecraft.getInstance().execute(() -> SUR_REPONSE.forEach(l -> l.accept(payload)));
    }

    /** For UiShot: set the state by hand. */
    public static void forcer(final MembresEtatPayload e, final List<MembresJoueursPayload.Joueur> j, final List<MembresInvitationsPayload.Invitation> i)
    {
        etat = e == null ? MembresEtatPayload.AUCUNE : e;
        joueurs = j == null ? List.of() : j;
        invitations = i == null ? List.of() : i;
        etatRecuA = joueursRecusA = invitationsRecuesA = Util.getMillis();
        connu = true;
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        etat = MembresEtatPayload.AUCUNE;
        connu = false;
        joueurs = List.of();
        invitations = List.of();
        lettreAOuvrir = false;
        AVIS.clear();
    }
}
