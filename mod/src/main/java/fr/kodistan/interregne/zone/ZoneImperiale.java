package fr.kodistan.interregne.zone;

/**
 * Where a player stands from the imperial city's point of view (see {@link DetecteurZone}).
 */
public enum ZoneImperiale
{
    /**
     * No imperial city in this dimension: an arena, a dungeon, the Nether, a world without a city.
     */
    AUCUNE(""),
    /**
     * Inside the walls, or on the last quarter of the south gate's bridge ({@code music/CityZone}).
     */
    CITE("Cité impériale"),
    /**
     * Around the city, as far as founding a town is forbidden ({@code citeExclusion} blocks from the city's edge).
     */
    DOMAINE("Domaine impérial"),
    /**
     * Beyond.
     */
    VASTE_MONDE("Vaste Monde");

    private final String nom;

    ZoneImperiale(final String nom)
    {
        this.nom = nom;
    }

    public String nom()
    {
        return nom;
    }
}
