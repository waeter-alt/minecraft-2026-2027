package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteScene;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.client.cite.foule.FouleClient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The crowd divided by 1.5 (Duncan's visit of 2026-12-11), then 30 % fewer (2027-01-01): on the city's real ways, the passers-by a client walks with
 * the new factor are those of the old one over 1.5 and times 0.7, within a passer-by of rounding. Also holds the city's real ways and
 * zones for the other crowd tests of this package.
 */
class FouleDensiteTest
{
    /** Passers-by per {@link FouleSim#nombre} on a client before the visit (FouleClient.FACTEUR at 35ea83f6). */
    static final double FACTEUR_AVANT = 2.5;
    /**
     * The client's real factor: a compile-time constant, inlined here, so FouleClient (a client class) is never loaded.
     * Read from the client rather than copied, so forgetting to change it there fails the test.
     */
    static final double FACTEUR = FouleClient.FACTEUR;
    /** The clients' seed (FouleClient). */
    static final long GRAINE_CLIENT = 0x43495445L;

    private static FouleZones zones;
    private static FouleGraphe voies;

    /** The vendors' and counters' zones of the whole city in memory (CiteScene, real markers). */
    static synchronized FouleZones zones()
    {
        if (zones == null)
        {
            final CiteScene scene = CiteScene.get();
            final List<Marker> markers = new ArrayList<>();
            final Set<String> inScene = new HashSet<>();
            for (final CiteScene.Part part : scene.parts)
            {
                inScene.add(part.job().name());
                markers.addAll(part.canvas().markers());
            }
            for (final CiteRegistry.Job job : CiteRegistry.get().allJobs(scene.plan))
            {
                if (!inScene.contains(job.name()))
                {
                    markers.addAll(job.build(scene.plan, scene.terrain).markers());
                }
            }
            zones = FouleZones.de(FouleZones.reperes(markers), FouleZones.Ecarts.AUCUN);
        }
        return zones;
    }

    /** The city's ways, clipped out of the zones: what a client walks. */
    static synchronized FouleGraphe voies()
    {
        if (voies == null)
        {
            final CiteScene scene = CiteScene.get();
            voies = FouleVoies.clip(FouleVoies.build(scene.plan, scene.terrain, FouleVoiesTest::debout), zones());
        }
        return voies;
    }

    /** How many passers-by a client walks on these ways. */
    static int client(final FouleGraphe clipped)
    {
        return (int) Math.round(FouleSim.nombre(clipped) * FACTEUR);
    }

    @Test
    void theCrowdIsDividedByOneAndAHalfThenThirtyPercentFewer()
    {
        final int base = FouleSim.nombre(voies());
        final long avant = Math.round(base * FACTEUR_AVANT);
        assertEquals(FACTEUR_AVANT / 1.5 * 0.7, FACTEUR, 1e-12, "FouleClient.FACTEUR is not the old factor over 1.5, less 30 %");
        final int apres = client(voies());
        System.out.println("Foule : " + avant + " passants par client avant, " + apres + " après");
        assertTrue(apres > 100, "too few passers-by left: " + apres);
        assertTrue(Math.abs(avant / 1.5 * 0.7 - apres) <= 1, avant + " / 1.5 less 30 % is not " + apres);
        assertTrue(new FouleSim(voies(), zones(), GRAINE_CLIENT, apres).passants().size() == apres, "the walk does not hold them all");
    }
}
