package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.CiteRegistry;

/**
 * Work site "Décor et vie": what makes the city lived in rather than merely built. Across the plan, street lamps and rows
 * of poplars along the canals; on their own plots (plan-jardins, plan-decor, plan-vie), the corners that serve no purpose
 * but to be pretty.
 */
public final class Decor
{
    private Decor()
    {
    }

    public static void register(final CiteRegistry r)
    {
        Lampadaires.register(r);
        Eclairage.register(r);
        Foule.register(r);
        Allees.register(r);
        Verdure.register(r);
        Ceinture.register(r);
        ZonesLibres.register(r);
        r.structure(Jardins.JardinFrancais.ID, CiteRegistry.DECOR, new Jardins.JardinFrancais());
        r.structure(Jardins.Verger.ID, CiteRegistry.DECOR, new Jardins.Verger());
        r.structure(Jardins.Bassin.ID, CiteRegistry.DECOR, new Jardins.Bassin());
        r.structure(Jardins.Tonnelle.ID, CiteRegistry.DECOR, new Jardins.Tonnelle());
        r.structure(Jardins.GrandArbre.ID, CiteRegistry.DECOR, new Jardins.GrandArbre());
        r.structure(Ouvrages.Belvedere.ID, CiteRegistry.DECOR, new Ouvrages.Belvedere());
        r.structure(Ouvrages.Statue.ID, CiteRegistry.DECOR, new Ouvrages.Statue());
        r.structure(Ouvrages.Kiosque.ID, CiteRegistry.DECOR, new Ouvrages.Kiosque());
        r.structure(Ouvrages.Puits.ID, CiteRegistry.DECOR, new Ouvrages.Puits());
        r.structure(Ouvrages.Cour.ID, CiteRegistry.DECOR, new Ouvrages.Cour());
        r.structure(Abords.Parvis.ID, CiteRegistry.DECOR, new Abords.Parvis());
        r.structure(Abords.Cimetiere.ID, CiteRegistry.DECOR, new Abords.Cimetiere());
        r.structure(Ouvrages.Pigeonnier.ID, CiteRegistry.DECOR, new Ouvrages.Pigeonnier());
    }
}
