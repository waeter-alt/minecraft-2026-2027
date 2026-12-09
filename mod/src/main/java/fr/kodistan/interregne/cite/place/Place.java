package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * Work site "Place du Croissant, fontaine, marché" (n° 6, 10): the tiered fountain of the square and the market stalls of
 * the crescent, both drawn across the plan in the "decor" layer.
 */
public final class Place
{
    private Place()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(Fontaine.ID, CiteRegistry.DECOR, new Fontaine());
        r.pass(Fontaine.ID);
        r.structure(Marche.ID, CiteRegistry.DECOR, new Marche());
        r.pass(Marche.ID);
    }
}
