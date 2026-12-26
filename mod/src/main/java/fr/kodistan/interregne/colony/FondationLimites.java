package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.music.CityZone;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * Where a town may be founded, around the imperial city (pretest-complet, B): its town hall stands at least
 * {@code citeExclusion} blocks from the city's edge, at least {@code espacementVilles} blocks from every other town's centre,
 * and at most {@code rayonRoyaume} blocks from the city's centre. 0 turns a rule off.
 * <p>
 * The three rules only hold in the dimension of a world that has a city ({@link CityZone}): the test worlds (tutorial world,
 * SandboxV2) have none and found as before. Pure: the build mode's red line, the server's refusals and the tutorial's way out
 * all ask this class, so they never disagree. {@code FondationLimitesTest}.
 */
public final class FondationLimites
{
    /** Translation keys of the refusals, sent in MineColonies' « cannot found » message (RefusFondation says them). */
    public static final String CLE_CITE = "interregne.fondation.cite";
    public static final String CLE_VILLE = "interregne.fondation.ville";
    public static final String CLE_ROYAUME = "interregne.fondation.royaume";

    /**
     * Default of {@code fondation.rayonRoyaume}: the imperial route's reach is worked out from it
     * ({@link fr.kodistan.interregne.routes.RoutePlanning#porteeImperiale}), so a town founded at the edge still reaches the city.
     */
    public static final int RAYON_ROYAUME_DEFAUT = 3000;

    /** Steps of the walk outward when looking for the first allowed spot of the way out. */
    private static final int PAS = 8;

    /**
     * The three distances, in blocks; 0 = no such rule.
     */
    public record Limites(int citeExclusion, int espacementVilles, int rayonRoyaume)
    {
        public static final Limites AUCUNE = new Limites(0, 0, 0);
    }

    /** The room the tutorial keeps beyond the city's limit: the town hall lands a few blocks from the player, maybe back toward the city (G10). */
    public static final int MARGE = 16;

    /** The limits as the tutorial sends the player past them; the refusals keep the real ones. */
    public static Limites avecMarge(final Limites limites)
    {
        return limites.citeExclusion() <= 0 ? limites : new Limites(limites.citeExclusion() + MARGE, limites.espacementVilles(), limites.rayonRoyaume());
    }

    /** A town's centre (its town hall), in its dimension ({@code minecraft:overworld}). */
    public record Centre(String dimension, int x, int z)
    {
    }

    public enum Regle
    {
        CITE, VILLE, ROYAUME
    }

    /**
     * A refusal and how many blocks are missing (at least 1).
     */
    public record Refus(Regle regle, int manque)
    {
        public String phrase()
        {
            return phrase(regle, manque);
        }

        public String cle()
        {
            return switch (regle)
            {
                case CITE -> CLE_CITE;
                case VILLE -> CLE_VILLE;
                case ROYAUME -> CLE_ROYAUME;
            };
        }

        public static String phrase(final Regle regle, final int manque)
        {
            final String blocs = manque + (manque == 1 ? " bloc" : " blocs");
            return switch (regle)
            {
                case CITE -> "Trop près de la cité impériale : éloigne-toi encore de " + blocs + ".";
                case VILLE -> "Trop près d'une autre ville : éloigne-toi encore de " + blocs + ".";
                case ROYAUME -> "Trop loin de la cité impériale : rapproche-toi de " + blocs + ".";
            };
        }
    }

    /** A spot in the world, flat. */
    public record Point(int x, int z)
    {
    }

    private FondationLimites()
    {
    }

    /**
     * The refusal of a town hall at (x, z), or null when the spot is allowed (or no city is known in this dimension).
     * Checked in this order: the city, the kingdom's radius, the other towns (the nearest one counts).
     *
     * @param villes the existing towns' centres, every dimension mixed; the town the spot already belongs to must be left out
     */
    @Nullable
    public static Refus refus(@Nullable final CityZone cite, final String dimension, final int x, final int z, final Collection<Centre> villes,
      final Limites limites)
    {
        if (cite == null || !cite.dimension().equals(dimension))
        {
            return null;
        }
        if (limites.citeExclusion() > 0)
        {
            final double d = Math.max(0, cite.distance(x, z));
            if (d < limites.citeExclusion())
            {
                return new Refus(Regle.CITE, manque(limites.citeExclusion() - d));
            }
        }
        final double dehors = horsEmpire(cite, dimension, x, z, limites);
        if (dehors > 0)
        {
            return new Refus(Regle.ROYAUME, manque(dehors));
        }
        if (limites.espacementVilles() > 0)
        {
            int pire = 0;
            for (final Centre ville : villes)
            {
                if (!ville.dimension().equals(dimension))
                {
                    continue;
                }
                final double d = Math.hypot(x - ville.x(), z - ville.z());
                if (d < limites.espacementVilles())
                {
                    pire = Math.max(pire, manque(limites.espacementVilles() - d));
                }
            }
            if (pire > 0)
            {
                return new Refus(Regle.VILLE, pire);
            }
        }
        return null;
    }

    /**
     * How far (x, z) lies beyond the Empire's limit, the one {@link Regle#ROYAUME} refuses at: positive outside, negative
     * inside, minus infinity when there is no such limit here (no city in this dimension, the rule at 0).
     */
    public static double horsEmpire(@Nullable final CityZone cite, final String dimension, final double x, final double z, final Limites limites)
    {
        if (cite == null || !cite.dimension().equals(dimension) || limites.rayonRoyaume() <= 0)
        {
            return Double.NEGATIVE_INFINITY;
        }
        final double[] c = centre(cite);
        return Math.hypot(x - c[0], z - c[1]) - limites.rayonRoyaume();
    }

    /**
     * Whether a player standing at (x, z) is still too close to the city to found (the tutorial's « sors de la cité »):
     * how many blocks are missing, 0 when he is far enough or no city is known in this dimension.
     */
    public static int resteAvantCite(@Nullable final CityZone cite, final String dimension, final double x, final double z, final Limites limites)
    {
        if (cite == null || !cite.dimension().equals(dimension) || limites.citeExclusion() <= 0)
        {
            return 0;
        }
        final double d = Math.max(0, cite.distance(x, z));
        return d < limites.citeExclusion() ? manque(limites.citeExclusion() - d) : 0;
    }

    /**
     * Where the tutorial's arrow sends a player too close to the city. Inside a generated city (walls and the south gate's
     * bridge): the far end of that bridge, the only way out the players know. Out of it: the first spot far enough, straight
     * away from the city's centre through the player, so the arrow keeps pointing outward whichever side he left by.
     */
    public static Point sortie(final CityZone cite, final double x, final double z, final int exclusion)
    {
        final CityZone.Box pont = pont(cite);
        if (pont != null && cite.contains(cite.dimension(), x, z, false))
        {
            return new Point((int) Math.round((pont.minX() + pont.maxX()) / 2), (int) Math.ceil(pont.maxZ()) + 2);
        }
        final double[] c = centre(cite);
        double dx = x - c[0];
        double dz = z - c[1];
        final double longueur = Math.hypot(dx, dz);
        if (longueur < 1)
        {
            // On the centre itself: south, toward the gate
            dx = 0;
            dz = 1;
        }
        else
        {
            dx /= longueur;
            dz /= longueur;
        }
        final double[] b = cite.bounds();
        final double loin = Math.hypot(b[2] - b[0], b[3] - b[1]) + exclusion + 2 * PAS;
        for (double t = Math.max(0, longueur); t <= loin; t += PAS)
        {
            final double px = c[0] + dx * t;
            final double pz = c[1] + dz * t;
            if (cite.distance(px, pz) >= exclusion + PAS)
            {
                return new Point((int) Math.round(px), (int) Math.round(pz));
            }
        }
        return new Point((int) Math.round(c[0] + dx * loin), (int) Math.round(c[1] + dz * loin));
    }

    /**
     * The south gate's bridge as the city's zone knows it: the southernmost box of a zone that has walls (a generated city).
     * Null for a zone of boxes only (a square set by command).
     */
    @Nullable
    static CityZone.Box pont(final CityZone cite)
    {
        if (cite.walls().size() < 3)
        {
            return null;
        }
        CityZone.Box sud = null;
        for (final CityZone.Box b : cite.boxes())
        {
            if (sud == null || b.maxZ() > sud.maxZ())
            {
                sud = b;
            }
        }
        return sud;
    }

    /** The centre of the city: the middle of the box around it. */
    public static double[] centre(final CityZone cite)
    {
        final double[] b = cite.bounds();
        return new double[] {(b[0] + b[2]) / 2, (b[1] + b[3]) / 2};
    }

    /** Blocks missing, rounded up, never 0 for a refusal (499.5 from the city is still refused, « encore 1 bloc »). */
    static int manque(final double ecart)
    {
        return Math.max(1, (int) Math.ceil(ecart - 1e-9));
    }
}
