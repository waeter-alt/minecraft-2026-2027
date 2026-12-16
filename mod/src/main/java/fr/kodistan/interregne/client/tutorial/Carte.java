package fr.kodistan.interregne.client.tutorial;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the HUD card says (conception tuto-refonte 3.1), as plain data: the big goal on top, the short list of objectives,
 * and the followed one unfolded. Built by a pure function of the state ({@code conseils.Cartes}), drawn by {@link CarteHud}.
 *
 * @param but    the big goal (« Passe ta ville au niveau 2 »), or null in act 1 where the objective is the goal
 * @param lignes the short list of what is left, the followed one marked; empty for a single objective
 * @param detail the followed objective unfolded
 * @param note   a small line at the bottom (« Un ami a déjà une ville ? … »), or null
 * @param fin    the end card « Et maintenant ? »: its lines are ideas, not tasks
 * @param avance the objectives of the big goal done, folded into its header (« 2 / 4 »), or null
 */
public record Carte(@Nullable String but, List<Ligne> lignes, @Nullable Detail detail, @Nullable String note, boolean fin, @Nullable String avance)
{
    public Carte
    {
        lignes = List.copyOf(lignes);
    }

    public Carte(@Nullable final String but, final List<Ligne> lignes, @Nullable final Detail detail, @Nullable final String note, final boolean fin)
    {
        this(but, lignes, detail, note, fin, null);
    }

    public enum Marque
    {
        FAIT, SUIVI, A_FAIRE
    }

    /**
     * One objective in the short list.
     *
     * @param compte « 2/5 », or null
     */
    public record Ligne(String id, String texte, Marque marque, @Nullable String compte)
    {
    }

    /**
     * The followed objective unfolded.
     *
     * @param titre      its title
     * @param raison     the sentence under it, or null
     * @param taches     its tasks, each with its mark (only the first not done is {@code SUIVI})
     * @param ou         where to do it (« Catalogue › Fondamentaux », « Suis la flèche dorée. »), or null
     * @param icone      the catalogue category whose icon goes before {@code ou} ({@code CatalogueIndex.Need} name), or null
     */
    public record Detail(String titre, @Nullable String raison, List<Ligne> taches, @Nullable String ou, @Nullable String icone)
    {
        public Detail
        {
            taches = List.copyOf(taches);
        }
    }
}
