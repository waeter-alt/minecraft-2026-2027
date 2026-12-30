package fr.kodistan.interregne.commerce;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ContourTest
{
    private static Set<Long> chunks(final int[]... ou)
    {
        final Set<Long> chunks = new HashSet<>();
        for (final int[] c : ou)
        {
            chunks.add(Contour.cle(c[0], c[1]));
        }
        return chunks;
    }

    /** The land inside a closed line, in blocks. */
    private static long aire(final int[][] bord)
    {
        long somme = 0;
        for (int i = 0; i + 1 < bord.length; i++)
        {
            somme += (long) bord[i][0] * bord[i + 1][1] - (long) bord[i + 1][0] * bord[i][1];
        }
        return somme / 2;
    }

    @Test
    void unChunkEstUnCarreFerme()
    {
        final List<int[][]> bords = Contour.bords(chunks(new int[] {-1, 2}), 16);
        assertEquals(1, bords.size());
        assertEquals(5, bords.getFirst().length);
        assertArrayEquals(bords.getFirst()[0], bords.getFirst()[4]);
        assertEquals(256, Math.abs(aire(bords.getFirst())));
        assertEquals(9, Contour.bords(chunks(new int[] {-1, 2}), 8).getFirst().length);
    }

    @Test
    void unTrouADeuxBordsEtLAireResteJuste()
    {
        final Set<Long> anneau = new HashSet<>();
        for (int x = 0; x < 3; x++)
        {
            for (int z = 0; z < 3; z++)
            {
                if (x != 1 || z != 1)
                {
                    anneau.add(Contour.cle(x, z));
                }
            }
        }
        final List<int[][]> bords = Contour.bords(anneau, 8);
        assertEquals(2, bords.size());
        assertEquals(8 * 256, Math.abs(bords.stream().mapToLong(ContourTest::aire).sum()));
    }

    @Test
    void deuxChunksQuiSeTouchentParUnCoinSontFermes()
    {
        final List<int[][]> bords = Contour.bords(chunks(new int[] {0, 0}, new int[] {1, 1}), 16);
        assertEquals(2 * 256, Math.abs(bords.stream().mapToLong(ContourTest::aire).sum()));
        bords.forEach(bord -> assertArrayEquals(bord[0], bord[bord.length - 1]));
    }

    @Test
    void uneLigneDroiteNaQueSesBoutsEtUneBossereste()
    {
        final int[][] droite = new int[50][];
        Arrays.setAll(droite, i -> new int[] {i, 64, 2 * i});
        assertEquals(2, Contour.simplifier(droite, 1).length);
        droite[20][1] = 80;
        assertEquals(80, Arrays.stream(Contour.simplifier(droite, 1)).mapToInt(p -> p[1]).max().orElse(0));
    }

    @Test
    void unBordFermeResteFerme()
    {
        final int[][] carre = {{0, 64, 0}, {8, 64, 0}, {16, 64, 0}, {16, 64, 16}, {0, 64, 16}, {0, 64, 0}};
        final int[][] reste = Contour.simplifier(carre, 1);
        assertEquals(5, reste.length);
        assertArrayEquals(reste[0], reste[4]);
    }
}
