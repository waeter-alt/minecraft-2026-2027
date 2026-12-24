package fr.kodistan.interregne.client.tutorial.consigne;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the tutorial asks for right now (conception tuto-interface, sections 2, 3 and 8), as plain data: one task, never
 * the ones to come. Laid out by {@link ConsigneMise}, drawn by {@link ConsigneDessin}.
 *
 * @param texte     the task, verb first (« Construis un entrepôt »)
 * @param raison    the pale sentence under it, until the task's first progress, or null
 * @param texteLong the sentence that replaces the reason when the player is stuck (P10), or null
 * @param icone     what to place or open, or null
 * @param compteur  « 2/5 », or null
 * @param pas       the tasks of the objective in progress (three at most), or the end card's ideas; empty for a single task
 * @param cible     the building the arrow points at, or null
 * @param ou        where to do it when no arrow shows it (« Catalogue › Fondamentaux »), or null
 * @param note      a small line at the bottom (« Un ami a déjà une ville ? … »), or null
 * @param chapitre  the chapter's short name (« Vers le niveau 2 », « Facultatif »), empty for none
 * @param faites    the chapter's objectives done
 * @param total     the chapter's objectives; 0 hides the dots
 * @param attente   nothing to do but wait (« Entrepôt en chantier… »): pale, no verb
 * @param pret      the chapter's last objective can be done now (« niveau 2 possible »): its dot turns gold
 */
public record Consigne(String texte, @Nullable String raison, @Nullable String texteLong, @Nullable Icone icone, @Nullable Compteur compteur,
                       List<Pas> pas, @Nullable Cible cible, @Nullable Ou ou, @Nullable String note, String chapitre, int faites, int total,
                       boolean attente, boolean pret)
{
    public Consigne
    {
        pas = List.copyOf(pas);
    }

    /**
     * The icon before the task: an item, or a catalogue category ({@code CatalogueIndex.Need} name).
     */
    public record Icone(@Nullable ItemStack objet, @Nullable String categorie)
    {
    }

    /**
     * @param unite what is counted when there is no total (« 120 blocs »), or null for « 2/5 »
     */
    public record Compteur(int fait, int total, @Nullable String unite)
    {
        public Compteur(final int fait, final int total)
        {
            this(fait, total, null);
        }

        public String texte()
        {
            return unite != null ? fait + " " + unite : fait + "/" + total;
        }
    }

    public enum Etat
    {
        FAIT, EN_COURS, A_VENIR, IDEE
    }

    public record Pas(String texte, Etat etat)
    {
    }

    public record Cible(String nom, int blocs)
    {
        public String texte()
        {
            return nom + " · " + blocs + (blocs > 1 ? " blocs" : " bloc");
        }
    }

    /**
     * @param categorie the catalogue category whose icon goes before the text, or null
     */
    public record Ou(String texte, @Nullable String categorie)
    {
    }

    /**
     * « 2/3 »: the step in progress among the objective's tasks, or null for a single task or a list of ideas.
     */
    @Nullable
    public Compteur compteurDePas()
    {
        int enCours = 0;
        int taches = 0;
        for (final Pas each : pas)
        {
            if (each.etat() == Etat.IDEE)
            {
                return null;
            }
            taches++;
            if (each.etat() == Etat.EN_COURS)
            {
                enCours = taches;
            }
        }
        return taches > 1 && enCours > 0 ? new Compteur(enCours, taches) : null;
    }
}
