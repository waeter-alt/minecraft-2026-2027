package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.build.ClicDroit.Cran;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** R31 : l'ordre des crans du clic droit, vue par vue, jusqu'au catalogue. */
class ClicDroitTest
{
    @Test
    void unBatimentPoseRevientALaSourisPuisPartAvecLeCatalogue()
    {
        assertEquals(Cran.REPRENDRE, ClicDroit.batiment(true, true, true));
        assertEquals(Cran.LACHER, ClicDroit.batiment(true, false, true));
        assertEquals(Cran.CATALOGUE, ClicDroit.batiment(true, false, false), "mains vides, ou chantier lancé : il continue");
    }

    @Test
    void leCampEtLeNavireSeReprennentMaisNOntPasDeCatalogue()
    {
        assertEquals(Cran.REPRENDRE, ClicDroit.batiment(false, true, true));
        assertEquals(Cran.RIEN, ClicDroit.batiment(false, false, true));
        assertEquals(Cran.RIEN, ClicDroit.batiment(false, false, false));
    }

    @Test
    void leCheminSeRetirePointParPointPuisOuvreLeCatalogue()
    {
        final PathClicks clics = new PathClicks();
        clics.click(new BlockPos(0, 64, 0));
        clics.click(new BlockPos(9, 64, 0));
        clics.click(new BlockPos(9, 64, 0));
        clics.click(new BlockPos(9, 64, 9));
        for (int reste = 2; reste >= 0; reste--)
        {
            assertEquals(Cran.RETIRER, ClicDroit.chemin(clics.points().size()));
            assertTrue(clics.undo());
            assertEquals(reste, clics.points().size());
        }
        assertEquals(Cran.CATALOGUE, ClicDroit.chemin(clics.points().size()));
        clics.annuler();
        assertEquals(1, clics.points().size(), "Ctrl+Z rend le point retiré par erreur");
    }

    @Test
    void leTerrainOuvreLeCatalogueSansRienAnnuler()
    {
        assertEquals(Cran.CATALOGUE, ClicDroit.terrain(false));
        assertEquals(Cran.RIEN, ClicDroit.terrain(true), "pas au milieu d'un coup de pinceau");
    }

    @Test
    void laMurailleRetireSesEtapesPuisOuvreLeCatalogue()
    {
        assertEquals(Cran.RETIRER, ClicDroit.muraille(false, false, true));
        assertEquals(Cran.CATALOGUE, ClicDroit.muraille(false, false, false));
        assertEquals(Cran.CATALOGUE, ClicDroit.muraille(false, true, true), "en chantier, le tracé ne bouge plus");
        assertEquals(Cran.RIEN, ClicDroit.muraille(true, false, true), "une tour est tenue au clic gauche");
    }
}
