package fr.kodistan.interregne.client.arena.match;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The one place for short messages (docs/oneshot/arenes-combat-conception.md, 8.2): one at a time, in the order they
 * came. An event's notice is no message of this line: it fills the place whenever none of them is there, so a short one
 * takes it for its time and the notice comes back. Sounds and voices do not go through here. Pure, tested without a
 * client.
 */
final class Annonces
{
    /** A message not shown after this long is old news. */
    static final long ATTENTE_MAX_MS = 3000;
    /** What belongs to one kill or one capture comes within this. */
    static final long FUSION_MS = 1000;

    private static final class Place
    {
        private Annonce annonce;
        private final long arrivee;
        private long debut = -1;

        private Place(final Annonce annonce, final long arrivee)
        {
            this.annonce = annonce;
            this.arrivee = arrivee;
        }
    }

    private final List<Place> attente = new ArrayList<>();
    @Nullable
    private Place courante;
    /** A capture's gain comes just before the capture itself. */
    private int gainEnAvance;
    private long gainEnAvanceA;

    /** @param preavis an event's notice holds the place now */
    void offrir(final Annonce nouvelle, final long now, final boolean preavis)
    {
        avancer(now);
        if (nouvelle.sorte() == Annonce.Sorte.OBJET && (preavis || courante != null || !attente.isEmpty()))
        {
            return;
        }
        Annonce annonce = nouvelle;
        if (annonce.sorte() == Annonce.Sorte.CAPTURE && annonce.moi() && gainEnAvance > 0 && now - gainEnAvanceA <= FUSION_MS)
        {
            annonce = annonce.avecGain(gainEnAvance);
            gainEnAvance = 0;
        }
        if (!annonce.cle().isEmpty())
        {
            for (final Place place : places())
            {
                if (place.annonce.cle().equals(annonce.cle()) && now - place.arrivee <= FUSION_MS)
                {
                    place.annonce = place.annonce.avec(annonce);
                    return;
                }
            }
        }
        final Place place = new Place(annonce, now);
        if (annonce.sorte() == Annonce.Sorte.ARENE)
        {
            attente.addFirst(place);
        }
        else
        {
            attente.addLast(place);
        }
        avancer(now);
    }

    /** The Influence just paid to this player, written on the kill or the capture that earned it. */
    void gain(final boolean objectif, final int montant, final long now)
    {
        final Place place = derniere(objectif ? Annonce.Sorte.CAPTURE : Annonce.Sorte.ELIMINATION, now);
        if (place != null)
        {
            place.annonce = place.annonce.avecGain(montant);
        }
        else if (objectif)
        {
            gainEnAvance = montant;
            gainEnAvanceA = now;
        }
    }

    /** What a series just gave, under the kill that reached it; false when that kill is not there. */
    boolean recompense(final Component texte, final long now)
    {
        final Place place = derniere(Annonce.Sorte.ELIMINATION, now);
        if (place == null)
        {
            return false;
        }
        place.annonce = place.annonce.avecSous(texte);
        return true;
    }

    /** Ends the one shown when its time is over, throws the old ones away, starts the next. */
    void avancer(final long now)
    {
        if (courante != null && now - courante.debut >= courante.annonce.duree())
        {
            courante = null;
        }
        for (final Iterator<Place> it = attente.iterator(); it.hasNext(); )
        {
            final Place place = it.next();
            if (now - place.arrivee > ATTENTE_MAX_MS && place.annonce.sorte() != Annonce.Sorte.PRIME_MOI)
            {
                it.remove();
            }
        }
        if (courante == null && !attente.isEmpty())
        {
            courante = attente.removeFirst();
            courante.debut = now;
        }
    }

    @Nullable
    Annonce courante()
    {
        return courante == null ? null : courante.annonce;
    }

    long depuis(final long now)
    {
        return courante == null ? 0 : now - courante.debut;
    }

    int attendent()
    {
        return attente.size();
    }

    void vider()
    {
        attente.clear();
        courante = null;
        gainEnAvance = 0;
    }

    private List<Place> places()
    {
        final List<Place> places = new ArrayList<>(attente);
        if (courante != null)
        {
            places.addFirst(courante);
        }
        return places;
    }

    @Nullable
    private Place derniere(final Annonce.Sorte sorte, final long now)
    {
        final List<Place> places = places();
        for (int i = places.size() - 1; i >= 0; i--)
        {
            final Place place = places.get(i);
            if (place.annonce.sorte() == sorte && place.annonce.moi() && now - place.arrivee <= FUSION_MS)
            {
                return place;
            }
        }
        return null;
    }
}
