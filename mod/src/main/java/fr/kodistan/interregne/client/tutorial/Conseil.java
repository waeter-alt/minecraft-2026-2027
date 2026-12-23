package fr.kodistan.interregne.client.tutorial;

import org.jetbrains.annotations.Nullable;

/**
 * One tip on a screen, deduced from the state at each frame (conception tuto-refonte 3): a gold frame on its target, an
 * arrow, and a one-sentence bubble. Nothing here remembers a sequence: the provider gives the tip that fits now.
 *
 * @param id      stable id: a tip marked {@link #unique} is remembered by it ({@code ClientTutorial.marquerVu})
 * @param cible   what the frame lights, or null for a bubble about the whole screen
 * @param texte   the sentence, or null for a frame without bubble (« accompagné » in the catalogue)
 * @param petit   a smaller line under the sentence (keys of the build mode, a counter), or null
 * @param compris shows « Compris »: only for a bubble that points at nothing to click
 * @param voile   darkens the rest of the screen lightly, until the player clicks elsewhere
 * @param unique  shown once per player: gone at the first click, at « Compris » or when the screen closes (first openings)
 * @param alerte  a red bubble: something refused or wrong, said plainly
 * @param fleche  an arrow points at the target (off for a frame around a whole area: an arrow seemed to pick one item in it)
 * @param choix   a bubble with a title, a link and a main button (« Je joue seul » / « Inviter »), or null
 */
public record Conseil(String id, @Nullable Zone cible, @Nullable String texte, @Nullable String petit, boolean compris, boolean voile, boolean unique,
                      boolean alerte, boolean fleche, @Nullable Choix choix)
{
    /**
     * The two ways out of a bubble that asks the player to choose (mock-up {@code bulleTuto}): a small title above the sentence,
     * a link on the left and a main button on the right. Each names an action registered with {@code Conseils.action}.
     *
     * @param titre  the small title above the sentence, or empty for none
     * @param lien   the link's words (« Je joue seul »)
     * @param bouton the main button's words (« Inviter »)
     */
    public record Choix(String titre, String lien, String actionLien, String bouton, String actionBouton)
    {
    }

    public Conseil(final String id, @Nullable final Zone cible, @Nullable final String texte, @Nullable final String petit, final boolean compris,
      final boolean voile, final boolean unique, final boolean alerte, final boolean fleche)
    {
        this(id, cible, texte, petit, compris, voile, unique, alerte, fleche, null);
    }

    public Conseil(final String id, @Nullable final Zone cible, @Nullable final String texte, @Nullable final String petit, final boolean compris,
      final boolean voile, final boolean unique, final boolean alerte)
    {
        this(id, cible, texte, petit, compris, voile, unique, alerte, true);
    }

    public Conseil(final String id, @Nullable final Zone cible, @Nullable final String texte, @Nullable final String petit, final boolean compris,
      final boolean voile)
    {
        this(id, cible, texte, petit, compris, voile, false, false);
    }

    /**
     * A guided tip: frame on the target, sentence, veil.
     */
    public static Conseil guide(final String id, final String ancre, final String texte)
    {
        return new Conseil(id, Zone.ancre(ancre), texte, null, false, true);
    }

    /**
     * A frame without sentence (« accompagné »): the player knows what to do, the frame says where.
     */
    public static Conseil cadre(final String id, final String ancre)
    {
        return new Conseil(id, Zone.ancre(ancre), null, null, false, false);
    }

    /**
     * A tip on a target, without veil.
     */
    public static Conseil sur(final String id, final String ancre, final String texte)
    {
        return new Conseil(id, Zone.ancre(ancre), texte, null, false, false);
    }

    /**
     * A bubble that points at nothing: it closes with « Compris ».
     */
    public static Conseil lecture(final String id, final String texte)
    {
        return new Conseil(id, null, texte, null, true, false);
    }

    /**
     * The bubble of a first opening: once per player, gone at the first click.
     */
    public static Conseil premiere(final String id, @Nullable final String ancre, final String texte)
    {
        return new Conseil(id, ancre == null ? null : Zone.ancre(ancre), texte, null, ancre == null, false, true, false);
    }

    public Conseil avecPetit(@Nullable final String ligne)
    {
        return new Conseil(id, cible, texte, ligne, compris, voile, unique, alerte, fleche, choix);
    }

    public Conseil avecCompris()
    {
        return new Conseil(id, cible, texte, petit, true, voile, unique, alerte, fleche, choix);
    }

    public Conseil sansVoile()
    {
        return new Conseil(id, cible, texte, petit, compris, false, unique, alerte, fleche, choix);
    }

    public Conseil avecVoile()
    {
        return new Conseil(id, cible, texte, petit, compris, true, unique, alerte, fleche, choix);
    }

    public Conseil enAlerte()
    {
        return new Conseil(id, cible, texte, petit, compris, voile, unique, true, fleche, choix);
    }

    public Conseil sansFleche()
    {
        return new Conseil(id, cible, texte, petit, compris, voile, unique, alerte, false, choix);
    }

    public Conseil uneFois()
    {
        return new Conseil(id, cible, texte, petit, compris, voile, true, alerte, fleche, choix);
    }

    public Conseil avecChoix(final Choix value)
    {
        return new Conseil(id, cible, texte, petit, compris, voile, unique, alerte, fleche, value);
    }

    /**
     * The anchor id of the target, or null.
     */
    @Nullable
    public String ancre()
    {
        return cible == null ? null : cible.ancre();
    }

    /**
     * What the frame lights: an anchor marked by the screen this frame ({@link Anchors}), or a rectangle given as is.
     */
    public record Zone(@Nullable String ancre, @Nullable Anchors.Rect rect)
    {
        public static Zone ancre(final String id)
        {
            return new Zone(id, null);
        }

        public static Zone rect(final int x, final int y, final int width, final int height)
        {
            return new Zone(null, new Anchors.Rect(x, y, width, height, 0));
        }

        /**
         * Where it is this frame, or null when the screen did not mark it.
         */
        @Nullable
        public Anchors.Rect resoudre()
        {
            return rect != null ? rect : ancre == null ? null : Anchors.get(ancre);
        }
    }
}
