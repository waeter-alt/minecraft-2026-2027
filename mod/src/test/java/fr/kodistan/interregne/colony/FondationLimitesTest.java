package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FondationLimitesTest
{
    private static final String OW = "minecraft:overworld";
    /** A city of 200 × 200 around the origin, counted whole: its edge is x = 100. */
    /** The way out goes 16 blocks past the limit, the refusal itself does not move (G10). */
    @Test
    void laSortieGardeUneMarge()
    {
        final FondationLimites.Limites vraies = new FondationLimites.Limites(500, 400, 3000);
        final FondationLimites.Limites marge = FondationLimites.avecMarge(vraies);
        assertEquals(1, FondationLimites.resteAvantCite(CITE, OW, 615, 0, marge));
        assertEquals(0, FondationLimites.resteAvantCite(CITE, OW, 616, 0, marge));
        assertNull(FondationLimites.refus(CITE, OW, 601, 0, List.of(), vraies));
        assertEquals(FondationLimites.Limites.AUCUNE, FondationLimites.avecMarge(FondationLimites.Limites.AUCUNE));
        final FondationLimites.Point p = FondationLimites.sortie(CITE, 300, 0, marge.citeExclusion());
        assertEquals(0, FondationLimites.resteAvantCite(CITE, OW, p.x(), p.z(), marge), "au bout de la flèche, la carte change");
    }

    private static final CityZone CITE = new CityZone(OW, List.of(), List.of(), List.of(new CityZone.Box(-100, -100, 100, 100)));
    private static final FondationLimites.Limites REGLES = new FondationLimites.Limites(300, 900, 3000);

    @Test
    void cityExclusionIsMeasuredFromItsEdgeToTheBlock()
    {
        final FondationLimites.Refus refus = FondationLimites.refus(CITE, OW, 100 + 299, 0, List.of(), REGLES);
        assertEquals(FondationLimites.Regle.CITE, refus.regle());
        assertEquals(1, refus.manque(), "299 blocs du bord : il en manque 1");
        assertNull(FondationLimites.refus(CITE, OW, 100 + 300, 0, List.of(), REGLES), "300 blocs du bord : permis");
        assertEquals(240, FondationLimites.refus(CITE, OW, 100 + 60, 0, List.of(), REGLES).manque());
        assertEquals(300, FondationLimites.refus(CITE, OW, 0, 0, List.of(), REGLES).manque(), "dans la cité : toute la distance manque");
    }

    @Test
    void theSentenceSaysTheMissingDistance()
    {
        assertEquals("Trop près de la cité impériale : éloigne-toi encore de 240 blocs.",
          FondationLimites.refus(CITE, OW, 100 + 60, 0, List.of(), REGLES).phrase());
        assertEquals("Trop près d'une autre ville : éloigne-toi encore de 100 blocs.",
          FondationLimites.Refus.phrase(FondationLimites.Regle.VILLE, 100));
        assertEquals("Trop près de la cité impériale : éloigne-toi encore de 1 bloc.", FondationLimites.Refus.phrase(FondationLimites.Regle.CITE, 1));
        assertEquals("Trop loin de la cité impériale : rapproche-toi de 3 blocs.", FondationLimites.Refus.phrase(FondationLimites.Regle.ROYAUME, 3));
    }

    @Test
    void townsAreSpacedCentreToCentre()
    {
        final List<FondationLimites.Centre> villes = List.of(new FondationLimites.Centre(OW, 1000, 0), new FondationLimites.Centre(OW, 1000, 850));
        final FondationLimites.Refus refus = FondationLimites.refus(CITE, OW, 1000, 400, villes, REGLES);
        assertEquals(FondationLimites.Regle.VILLE, refus.regle());
        assertEquals(500, refus.manque(), "la plus proche compte : 400 de la première, 450 de la seconde");
        assertNull(FondationLimites.refus(CITE, OW, 1000 + 900, 0, List.of(villes.get(0)), REGLES), "900 centre à centre : permis");
        assertEquals(1, FondationLimites.refus(CITE, OW, 1000 + 899, 0, List.of(villes.get(0)), REGLES).manque());
        assertNull(FondationLimites.refus(CITE, OW, 1000, 400, List.of(new FondationLimites.Centre("minecraft:the_nether", 1000, 0)), REGLES),
          "une ville d'une autre dimension ne compte pas");
    }

    @Test
    void theKingdomEndsAtItsRadiusFromTheCityCentre()
    {
        assertNull(FondationLimites.refus(CITE, OW, 3000, 0, List.of(), REGLES));
        final FondationLimites.Refus refus = FondationLimites.refus(CITE, OW, 3001, 0, List.of(), REGLES);
        assertEquals(FondationLimites.Regle.ROYAUME, refus.regle());
        assertEquals(1, refus.manque());
    }

    @Test
    void theLimitToldIsTheOneThatRefuses()
    {
        for (final int x : new int[] {0, 2_999, 3_000, 3_001, 5_000})
        {
            final FondationLimites.Refus refus = FondationLimites.refus(CITE, OW, x, 0, List.of(), new FondationLimites.Limites(0, 0, 3000));
            assertEquals(refus != null, FondationLimites.horsEmpire(CITE, OW, x, 0, REGLES) > 0, "x = " + x);
        }
        assertEquals(Double.NEGATIVE_INFINITY, FondationLimites.horsEmpire(null, OW, 9_999, 0, REGLES));
        assertEquals(Double.NEGATIVE_INFINITY, FondationLimites.horsEmpire(CITE, "interregne:arene", 9_999, 0, REGLES));
        assertEquals(Double.NEGATIVE_INFINITY, FondationLimites.horsEmpire(CITE, OW, 9_999, 0, FondationLimites.Limites.AUCUNE));
    }

    @Test
    void noCityOrZeroMeansNoRule()
    {
        assertNull(FondationLimites.refus(null, OW, 0, 0, List.of(new FondationLimites.Centre(OW, 1, 1)), REGLES), "monde sans cité : rien");
        assertNull(FondationLimites.refus(CITE, "minecraft:the_nether", 0, 0, List.of(), REGLES), "autre dimension que la cité : rien");
        assertNull(FondationLimites.refus(CITE, OW, 0, 0, List.of(new FondationLimites.Centre(OW, 1, 1)), FondationLimites.Limites.AUCUNE));
        assertNull(FondationLimites.refus(CITE, OW, 50_000, 0, List.of(), new FondationLimites.Limites(300, 900, 0)), "rayon à 0 : pas de bord");
    }

    @Test
    void theWayOutGoesOverTheBridgeThenAway()
    {
        // A hexagon-like city with its bridge box to the south, as CiteGenerator.musicZone builds it
        final CityZone cite = new CityZone(OW,
          List.of(new CityZone.Point(0, -300), new CityZone.Point(224, -175), new CityZone.Point(140, 115), new CityZone.Point(0, 150),
            new CityZone.Point(-140, 115), new CityZone.Point(-224, -175)),
          List.of(),
          List.of(new CityZone.Box(-20, 138, 20, 246), new CityZone.Box(-7, 246, 7, 270)));
        assertEquals(new FondationLimites.Point(0, 272), FondationLimites.sortie(cite, 0, 0, 300), "dans les murs : le bout du pont");
        final FondationLimites.Point dehors = FondationLimites.sortie(cite, 0, 300, 300);
        assertEquals(0, dehors.x(), "passé le pont : tout droit au sud");
        assertTrue(cite.distance(dehors.x(), dehors.z()) >= 300, "le point visé est permis : " + dehors);
        assertTrue(cite.distance(dehors.x(), dehors.z()) < 320, "et pas plus loin qu'il ne faut : " + dehors);
        final FondationLimites.Point nord = FondationLimites.sortie(cite, 0, -320, 300);
        assertTrue(nord.z() < -600, "sorti au nord : il continue vers le nord, pas vers le pont : " + nord);
    }

    @Test
    void remainingDistanceShrinksToZero()
    {
        assertEquals(300, FondationLimites.resteAvantCite(CITE, OW, 0, 0, REGLES));
        assertEquals(240, FondationLimites.resteAvantCite(CITE, OW, 160, 0, REGLES));
        assertEquals(0, FondationLimites.resteAvantCite(CITE, OW, 400, 0, REGLES));
        assertEquals(0, FondationLimites.resteAvantCite(null, OW, 0, 0, REGLES));
    }
}
