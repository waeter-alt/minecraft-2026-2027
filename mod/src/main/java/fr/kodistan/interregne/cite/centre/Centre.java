package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * Work site "centre": the bank (n° 8), the auction house (n° 9), the tavern (n° 15), the casino (n° 24) and the town hall's
 * plot (n° 7), tied to their elements of plan.json.
 */
public final class Centre
{
    private Centre()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(Banque.ID, CiteRegistry.BATIMENTS, new Banque());
        r.element("banque_imperiale", Banque.ID);
        r.structure(HotelDesVentes.ID, CiteRegistry.BATIMENTS, new HotelDesVentes());
        r.element("hotel_des_ventes", HotelDesVentes.ID);
        r.structure(Taverne.ID, CiteRegistry.BATIMENTS, new Taverne());
        r.element("taverne_auberge", Taverne.ID);
        r.structure(Casino.ID, CiteRegistry.BATIMENTS, new Casino());
        // Not tied to the "casino" plot: the games site's casino (jeux/CasinoImperial) is the one built there, with its playable machines
        r.structure(ParcelleHotelDeVille.ID, CiteRegistry.DECOR, new ParcelleHotelDeVille());
        r.element("parcelle_hotel_de_ville", ParcelleHotelDeVille.ID);
    }
}
