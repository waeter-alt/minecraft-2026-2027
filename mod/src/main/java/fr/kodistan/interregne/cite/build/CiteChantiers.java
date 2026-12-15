package fr.kodistan.interregne.cite.build;

/**
 * The one shared file of the city's work sites: one line each, under its own heading, so two sites adding their line
 * at the same time do not collide in git. Everything else of a site lives in its own package.
 */
final class CiteChantiers
{
    private CiteChantiers()
    {
    }

    static void registerAll(final CiteRegistry r)
    {
        // Socle : rues, places et canaux
        fr.kodistan.interregne.cite.rues.Rues.register(r);

        // Socle : maisons à colombages (29)
        fr.kodistan.interregne.cite.maisons.Maisons.register(r);

        // Palais, grand escalier, salle du Trésor (1, 2, 4, 5)
        fr.kodistan.interregne.cite.palais.Palais.register(r);

        // Place du Croissant, fontaine, marché (6, 10)
        fr.kodistan.interregne.cite.place.Place.register(r);

        // Église et salle des portails (11, 16)
        fr.kodistan.interregne.cite.eglise.Eglise.register(r);

        // Banque, Hôtel des Ventes, boutiques (8, 9, 13 à 25)
        fr.kodistan.interregne.cite.centre.Centre.register(r);
        fr.kodistan.interregne.cite.sud.Sud.register(r);
        fr.kodistan.interregne.cite.jeux.Jeux.register(r);

        // Entrepôts de la Couronne (10), à l'avant du lot du stand de tir
        fr.kodistan.interregne.cite.entrepots.Entrepots.register(r);

        // Murailles, porte, tours, péages (3, 31 à 33)
        fr.kodistan.interregne.cite.murailles.Murailles.register(r);

        // Décor et vie (jardins, arbres, lampadaires, animaux)
        fr.kodistan.interregne.cite.decor.Decor.register(r);

        // Hors les murs (34 à 40)
    }
}
