package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * "Palais" work site (n° 1, 2, 4, 5): the imperial palace with its treasury and the Intendants' map room, the great white
 * stair down to the square, and the gardens of the platform. Its plan elements are in plan-palais.json.
 */
public final class Palais
{
    private Palais()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure("palais_imperial", CiteRegistry.BATIMENTS, new PalaisImperial());
        r.element("palais_imperial", "palais_imperial");
        r.structure("grand_escalier", CiteRegistry.BATIMENTS, new GrandEscalier());
        r.element("grand_escalier", "grand_escalier");
        r.structure("jardin_palais", CiteRegistry.DECOR, new Jardins());
        r.structure("canaux_palais", CiteRegistry.DECOR, new Canaux());
        r.pass("canaux_palais");
    }
}
