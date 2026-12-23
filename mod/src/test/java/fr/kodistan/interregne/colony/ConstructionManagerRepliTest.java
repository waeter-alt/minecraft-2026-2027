package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le repli du gestionnaire de chantiers : un rappel de fin qui lève une exception ne doit ni être rejoué (route
 * enregistrée deux fois), ni faire tomber le serveur.
 */
class ConstructionManagerRepliTest
{
    /** Imite RouteSite : finish() enregistre la route, puis un crochet qui plante ; finishNow() repasse par finish(). */
    private static final class SiteFautif implements Site
    {
        private final boolean garde;
        private boolean finished;
        int enregistrements;
        int finishNowAppels;

        SiteFautif(final boolean garde)
        {
            this.garde = garde;
        }

        private void finish()
        {
            if (garde && finished)
            {
                return;
            }
            finished = true;
            enregistrements++;
            throw new IllegalStateException("crochet fautif");
        }

        @Override
        public void start()
        {
        }

        @Override
        public boolean tick()
        {
            finish();
            return true;
        }

        @Override
        public void finishNow()
        {
            finishNowAppels++;
            finish();
        }

        @Override
        public IBuilding building()
        {
            return null;
        }

        @Override
        public int targetLevel()
        {
            return 0;
        }

        @Override
        public BlockPos anchor()
        {
            return BlockPos.ZERO;
        }

        @Override
        public float progress()
        {
            return 1F;
        }
    }

    @Test
    void unRappelQuiPlanteDeuxFoisNeFaitPasTomberLeServeur()
    {
        final SiteFautif site = new SiteFautif(false);
        final boolean[] fini = new boolean[1];
        assertDoesNotThrow(() -> fini[0] = ConstructionManager.tickSite(site));
        assertTrue(fini[0], "le site fautif quitte la liste");
        assertEquals(1, site.finishNowAppels);
    }

    @Test
    void avecLaGardeLeRappelNeTourneQuUneFois()
    {
        final SiteFautif site = new SiteFautif(true);
        assertTrue(ConstructionManager.tickSite(site));
        assertEquals(1, site.enregistrements, "la route n'est enregistrée qu'une fois");
    }
}
