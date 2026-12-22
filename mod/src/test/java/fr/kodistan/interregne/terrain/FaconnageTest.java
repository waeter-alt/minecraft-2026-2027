package fr.kodistan.interregne.terrain;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FaconnageTest
{
    @Test
    void relitCeQuIlAEcrit()
    {
        final Faconnage f = new Faconnage();
        f.noter(3, -1200, 845, 64, 65, 70);
        f.noter(3, 7, -3, -60, -59, 300);
        f.noter(9, 0, 0, 70, 71, 66);

        final Faconnage relu = Faconnage.lire(f.save(new CompoundTag(), null), null);

        assertArrayEquals(new int[] {64, 65, 70}, relu.entree(3, -1200, 845));
        assertArrayEquals(new int[] {-60, -59, 300}, relu.entree(3, 7, -3));
        assertArrayEquals(new int[] {70, 71, 66}, relu.entree(9, 0, 0));
        assertNull(relu.entree(3, 0, 0));
        assertEquals(2, relu.colonnes(3));
    }

    @Test
    void origineParDefautEstLeSolActuel()
    {
        final Faconnage f = new Faconnage();
        assertEquals(68, f.origine(1, 5, 5, 68));
        f.noter(1, 5, 5, 64, 65, 68);
        assertEquals(64, f.origine(1, 5, 5, 68));
    }

    @Test
    void estFaconneCouvreToutLeRemblaiEntreOrigineEtHaut()
    {
        final Faconnage f = new Faconnage();
        // Remblai de 65 à 68 sur un sol d'origine à 64, puis un geste plus récent qui n'a posé que 67 et 68
        f.noter(1, 5, 5, 64, 67, 68);
        assertFalse(f.estFaconne(new BlockPos(5, 64, 5)), "le sol d'origine n'est pas façonné");
        for (int y = 65; y <= 68; y++)
        {
            assertTrue(f.estFaconne(new BlockPos(5, y, 5)), "Y " + y);
        }
        assertFalse(f.estFaconne(new BlockPos(5, 69, 5)));
        assertFalse(f.estFaconne(new BlockPos(6, 66, 5)));
    }

    @Test
    void colonneSeulementCreuseeNEstPasFaconnee()
    {
        final Faconnage f = new Faconnage();
        f.noter(1, 0, 0, 70, 71, 66);
        for (int y = 60; y <= 72; y++)
        {
            assertFalse(f.estFaconne(new BlockPos(0, y, 0)));
        }
    }

    @Test
    void oublierEfface()
    {
        final Faconnage f = new Faconnage();
        f.noter(2, 1, 1, 60, 61, 62);
        f.noter(4, 1, 1, 60, 61, 62);
        f.oublier(2);
        assertNull(f.entree(2, 1, 1));
        assertTrue(f.estFaconne(new BlockPos(1, 61, 1)));
    }
}
