package fr.kodistan.interregne.cite.maisons;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * Socle work site: the timber-framed houses (n° 29). The "maisons" zones of the plan fill themselves; a single house
 * can be put on any plot with "structure": "maison_colombages".
 */
public final class Maisons
{
    private Maisons()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(MaisonColombages.ID, CiteRegistry.BATIMENTS, new MaisonColombages());
        r.structure(QuartierMaisons.ID, CiteRegistry.BATIMENTS, new QuartierMaisons());
        r.kind("maisons", QuartierMaisons.ID);
    }
}
