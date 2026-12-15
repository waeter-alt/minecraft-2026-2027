package fr.kodistan.interregne.client.tutorial;

/**
 * The tutorial's banners at the top of the HUD (conception tuto-refonte 3.4): rewards, founding, level 2, end. Receives
 * {@code BandeauPayload}. Empty shell of the server task; the client engine draws them.
 */
public final class Bandeaux
{
    private Bandeaux()
    {
    }

    /**
     * A banner to show after those already waiting.
     *
     * @param grand a big title (founding, level 2)
     */
    public static void montrer(final String titre, final String sousTitre, final boolean grand)
    {
    }
}
