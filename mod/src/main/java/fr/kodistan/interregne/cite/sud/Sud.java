package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * Work site "sud": the buildings of the south and of the class quarter (13, 14, 17, 18, 20 to 23, 25) and their
 * shops. Each one is tied to its element of plan.json; the vendors' catalogues and behaviours are in {@link SudShops}.
 */
public final class Sud
{
    private Sud()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(TourDuMage.ID, CiteRegistry.BATIMENTS, new TourDuMage());
        r.element("tour_du_mage", TourDuMage.ID);

        r.structure(Apothicaire.ID, CiteRegistry.BATIMENTS, new Apothicaire());
        r.element("apothicaire", Apothicaire.ID);

        r.structure(Forge.ID, CiteRegistry.BATIMENTS, new Forge());
        r.element("forge", Forge.ID);

        r.structure(AtelierArmes.ID, CiteRegistry.BATIMENTS, new AtelierArmes());
        r.element("atelier_d_armes", AtelierArmes.ID);

        r.structure(Enchanteur.ID, CiteRegistry.BATIMENTS, new Enchanteur());
        r.element("enchanteur", Enchanteur.ID);

        r.structure(Bazar.ID, CiteRegistry.BATIMENTS, new Bazar());
        r.element("bazar", Bazar.ID);

        r.structure(Bijouterie.ID, CiteRegistry.BATIMENTS, new Bijouterie());
        r.element("bijouterie", Bijouterie.ID);

        r.structure(Ecuries.ID, CiteRegistry.BATIMENTS, new Ecuries());
        r.element("ecuries", Ecuries.ID);

        r.structure(StandDeTir.ID, CiteRegistry.BATIMENTS, new StandDeTir());
        // Not tied to the range's plot: the games site's stand (jeux/StandDeTir) is the one built there, with its playable range

        // The frontage of mitoyen shop-houses and the lanes between the shops: what turns isolated buildings into streets
        r.structure(Rangee.ID, CiteRegistry.BATIMENTS, new Rangee());
        r.structure(Ruelle.ID, CiteRegistry.BATIMENTS, new Ruelle());

        // Corners that are only pretty, on the plan-boutiques annex
        r.structure(ArbreViolet.ID, CiteRegistry.DECOR, new ArbreViolet());
        r.structure(PuitsVoeux.ID, CiteRegistry.DECOR, new PuitsVoeux());
    }
}
