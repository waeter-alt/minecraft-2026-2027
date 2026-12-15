package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Everything a tip provider reads, frozen for one frame, without Minecraft: the tutorial's pure state, the objective
 * followed and its task, the anchors the screen marked, what the screen says of itself ({@link #faits}), and whether the
 * player is stuck ({@link #cale}). The providers are pure functions of it, so JUnit picks the tip for any state.
 *
 * @param etat     the player's and his town's state
 * @param suivi    the objective the card details, or null
 * @param tache    its first task not done, or null
 * @param ancres   anchors marked and shown on screen this frame
 * @param faits    what the screen says of itself (« hutte » = building type, « pose » = ghost set down…), as text
 * @param cale     the player is stuck here (Secours): help goes up a step
 * @param ville    the player has a town
 * @param vus      tips this player has seen (first openings)
 */
public record Contexte(Parcours.Etat etat, @Nullable Parcours.Objectif suivi, @Nullable Parcours.Tache tache, Set<String> ancres,
                       Map<String, String> faits, boolean cale, boolean ville, Set<String> vus)
{
    public Contexte
    {
        ancres = Set.copyOf(ancres);
        faits = Map.copyOf(faits);
        vus = Set.copyOf(vus);
    }

    /**
     * A context from the pure state alone: suivi and tâche as {@link Parcours} derives them.
     */
    public static Contexte de(final Parcours.Etat etat, @Nullable final String dernierAvance, final boolean ville)
    {
        final Parcours.Objectif suivi = Parcours.suivi(etat, dernierAvance);
        return new Contexte(etat, suivi, Parcours.tache(suivi, etat), Set.of(), Map.of(), false, ville, etat.vus());
    }

    public Contexte avecAncres(final Set<String> visibles)
    {
        return new Contexte(etat, suivi, tache, visibles, faits, cale, ville, vus);
    }

    public Contexte avecFait(final String cle, final String valeur)
    {
        final Map<String, String> copy = new HashMap<>(faits);
        copy.put(cle, valeur);
        return new Contexte(etat, suivi, tache, ancres, copy, cale, ville, vus);
    }

    public Contexte avecFaits(final Map<String, String> autres)
    {
        final Map<String, String> copy = new HashMap<>(faits);
        copy.putAll(autres);
        return new Contexte(etat, suivi, tache, ancres, copy, cale, ville, vus);
    }

    public Contexte cale(final boolean value)
    {
        return new Contexte(etat, suivi, tache, ancres, faits, value, ville, vus);
    }

    // --- Reading ---

    /**
     * Whether the followed objective is this one.
     */
    public boolean suit(final String objectifId)
    {
        return suivi != null && suivi.id().equals(objectifId);
    }

    /**
     * Whether this objective is open (not done, those before done).
     */
    public boolean ouvert(final String objectifId)
    {
        final Parcours.Objectif objectif = Parcours.byId(objectifId);
        return objectif != null && Parcours.ouvert(objectif, etat);
    }

    public boolean fait(final String objectifId)
    {
        final Parcours.Objectif objectif = Parcours.byId(objectifId);
        return objectif != null && Parcours.fait(objectif, etat);
    }

    /**
     * Whether the followed task is a BATIR of this building type.
     */
    public boolean batir(final String type)
    {
        return tache != null && tache.type() == Parcours.Tache.Type.BATIR && tache.cle().equals(type);
    }

    /**
     * Whether the followed task is to build something placed from the catalogue (not an upgrade from a window).
     */
    public boolean batirAuCatalogue()
    {
        // Placed already (its site under way): nothing left to take from the catalogue
        return tache != null && tache.type() == Parcours.Tache.Type.BATIR && !(tache.nombre() == 1 && tache.niveau() > 1)
          && etat.poses(tache.cle()) < tache.nombre();
    }

    /**
     * Whether an open objective still asks this building (the catalogue's stars).
     */
    public boolean demande(final String type)
    {
        return Parcours.demandes(etat).contains(type);
    }

    public boolean vu(final String idConseil)
    {
        return vus.contains(idConseil);
    }

    public boolean visible(final String ancre)
    {
        return ancres.contains(ancre);
    }

    @Nullable
    public String fait(final String cle, @Nullable final String defaut)
    {
        return faits.getOrDefault(cle, defaut);
    }

    public boolean oui(final String cle)
    {
        return "oui".equals(faits.get(cle));
    }

    public int nombre(final String cle)
    {
        try
        {
            return Integer.parseInt(faits.getOrDefault(cle, "0"));
        }
        catch (final NumberFormatException e)
        {
            return 0;
        }
    }
}
