package fr.kodistan.interregne.politics.membres;

import javax.annotation.Nullable;

/**
 * The town-members rules as pure functions: every one takes the facts it needs and {@code now} (real milliseconds),
 * never reads the world, so JUnit runs them as they are. A refusal is the sentence shown to the player, null = allowed.
 * Player texts say « ville », never « colonie ».
 */
public final class Regles
{
    public static final long HEURE = 3_600_000L;
    public static final long INVITATION = 24 * HEURE;
    public static final long PREAVIS = 24 * HEURE;
    /** After leaving of one's own will; none after being sent away. */
    public static final long ATTENTE = 24 * HEURE;

    public static final String SANS_VILLE = "Tu n'as pas de ville.";
    public static final String COMPLETE = "Ta ville est complète.";
    public static final String GUERRE = "Impossible pendant une guerre.";
    public static final String DEPART_PREVU = "Ton départ est déjà prévu.";
    public static final String DERNIER = "Tu es le dernier membre : ta ville ne peut pas rester sans personne.";
    public static final String INCONNU = "Ce joueur n'est jamais venu sur le serveur.";
    public static final String SOI = "Tu fais déjà partie de ta ville.";
    public static final String DEJA_INVITE = "Invitation déjà envoyée.";
    public static final String PAS_MEMBRE = "Ce joueur ne fait pas partie de ta ville.";
    public static final String PREAVIS_EN_COURS = "Un préavis est déjà en cours.";
    public static final String EXPIREE = "Cette invitation a expiré.";
    public static final String VILLE_DISPARUE = "Cette ville n'existe plus.";
    public static final String DEJA_MEMBRE = "Tu fais déjà partie d'une ville.";

    private Regles()
    {
    }

    /** « 23 h 59 », « 12 min », « moins d'une minute »: the mock-up's countdown format. */
    public static String duree(final long ms)
    {
        final long minutes = Math.max(0, ms) / 60_000L;
        if (minutes >= 60)
        {
            return minutes / 60 + " h " + String.format("%02d", minutes % 60);
        }
        return minutes > 0 ? minutes + " min" : "moins d'une minute";
    }

    public static long reste(final long fin, final long now)
    {
        return Math.max(0, fin - now);
    }

    /** The sentence of a player still waiting after leaving a town. */
    public static String attente(final long resteMs)
    {
        return "Tu pourras fonder ou rejoindre une ville dans " + duree(resteMs) + ".";
    }

    public static String villeComplete(final String ville)
    {
        return ville + " est complète.";
    }

    public static String dejaDansUneVille(final String nom)
    {
        return nom + " fait déjà partie d'une ville.";
    }

    /** Fewest and most player places a town can be given from the admin tablet. */
    public static final int PLACES_MIN = 1;
    public static final int PLACES_MAX = 8;

    /** Player places of a town: the common number plus what the admins added or took away. */
    public static int places(final int bonus)
    {
        return Math.max(PLACES_MIN, Math.min(PLACES_MAX, fr.kodistan.interregne.politics.Membership.MAX + bonus));
    }

    /** The bonus after one press of − or + (delta -1 or 1), kept inside the bounds. */
    public static int bonusApres(final int bonus, final int delta)
    {
        return places(bonus + delta) - fr.kodistan.interregne.politics.Membership.MAX;
    }

    /**
     * @param attenteFin end of the player's waiting time, 0 if none
     */
    public static boolean enAttente(final long attenteFin, final long now)
    {
        return attenteFin > now;
    }

    public static boolean expiree(final long expireA, final long now)
    {
        return now >= expireA;
    }

    /**
     * A member invites a player.
     *
     * @param membres         members of the inviter's town now (-1: the inviter has no town)
     * @param places          player places of that town ({@link #places})
     * @param cibleConnue     the server has seen this player
     * @param cibleNom        their name, for the sentence
     * @param cibleAUneVille  they already belong to a town
     * @param dejaInvitee     this town already has a pending invitation for them
     */
    @Nullable
    public static String refusInviter(final int membres, final int places, final boolean soiMeme, final boolean cibleConnue, final String cibleNom, final boolean cibleAUneVille,
      final boolean dejaInvitee)
    {
        if (membres < 0)
        {
            return SANS_VILLE;
        }
        if (soiMeme)
        {
            return SOI;
        }
        if (!cibleConnue)
        {
            return INCONNU;
        }
        if (membres >= places)
        {
            return COMPLETE;
        }
        if (cibleAUneVille)
        {
            return dejaDansUneVille(cibleNom);
        }
        return dejaInvitee ? DEJA_INVITE : null;
    }

    /**
     * The invited player accepts.
     *
     * @param villeExiste  the town still stands
     * @param membres      its members now
     * @param places       its player places
     * @param aUneVille    the invited player joined a town in the meantime
     * @param attenteFin   end of the invited player's waiting time, 0 if none
     */
    @Nullable
    public static String refusAccepter(final long expireA, final boolean villeExiste, final String ville, final int membres, final int places, final boolean aUneVille,
      final long attenteFin, final long now)
    {
        if (expiree(expireA, now))
        {
            return EXPIREE;
        }
        if (!villeExiste)
        {
            return VILLE_DISPARUE;
        }
        if (aUneVille)
        {
            return DEJA_MEMBRE;
        }
        if (enAttente(attenteFin, now))
        {
            return attente(attenteFin - now);
        }
        // Places taken away below the members already there send nobody off: they only close the door (à confirmer)
        return membres >= places ? villeComplete(ville) : null;
    }

    /**
     * A member leaves of their own will.
     *
     * @param membres      members of the town now, the leaver included (-1: no town)
     * @param preavisSurMoi a notice already sends this member away
     */
    @Nullable
    public static String refusQuitter(final int membres, final boolean guerre, final boolean preavisSurMoi, final boolean abandonActif)
    {
        if (membres < 0)
        {
            return SANS_VILLE;
        }
        if (guerre)
        {
            return GUERRE;
        }
        if (preavisSurMoi)
        {
            return DEPART_PREVU;
        }
        return membres <= 1 && !abandonActif ? DERNIER : null;
    }

    /**
     * A member sends the other away.
     *
     * @param membres         members of the town now (-1: no town)
     * @param cibleMembre     the target is a member of the same town, and not the sender
     * @param preavisEnCours  a notice already runs in this town
     */
    @Nullable
    public static String refusRenvoyer(final int membres, final boolean cibleMembre, final boolean guerre, final boolean preavisEnCours)
    {
        if (membres < 0)
        {
            return SANS_VILLE;
        }
        if (!cibleMembre)
        {
            return PAS_MEMBRE;
        }
        if (guerre)
        {
            return GUERRE;
        }
        return preavisEnCours ? PREAVIS_EN_COURS : null;
    }

    /** A notice takes effect once its 24 h ran out, and only in peace: during a war it waits. */
    public static boolean preavisEchu(final long fin, final long now, final boolean guerre)
    {
        return now >= fin && !guerre;
    }

    /** Founding a town (or placing a town hall): refused to a member of a town and during the waiting time. */
    @Nullable
    public static String refusFondation(final boolean aUneVille, final long attenteFin, final long now)
    {
        if (aUneVille)
        {
            return DEJA_MEMBRE;
        }
        return enAttente(attenteFin, now) ? attente(attenteFin - now) : null;
    }
}
