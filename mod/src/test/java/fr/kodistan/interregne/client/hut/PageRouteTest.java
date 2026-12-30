package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageRouteTest
{
    private static final List<BlockPos> CENTRES = List.of(new BlockPos(0, 64, 0), new BlockPos(-1_240, 71, 388), new BlockPos(512, -12, -9_001),
      new BlockPos(-29_999_999, -64, -29_999_999), new BlockPos(29_999_999, 319, 29_999_999));

    /** The server drops an id it does not take without a word: read its own rule, not a copy. */
    @Test
    void theServerTakesTheId() throws ReflectiveOperationException
    {
        final Field field = Tutorial.class.getDeclaredField("TIP_ID");
        field.setAccessible(true);
        final Pattern regle = (Pattern) field.get(null);
        for (final BlockPos centre : CENTRES)
        {
            for (final int ville : new int[] {1, 42, Integer.MAX_VALUE})
            {
                final String id = PageRoute.vuId(ville, centre);
                assertTrue(regle.matcher(id).matches(), id);
            }
        }
        assertEquals("relais.ouverte.7.-1240_71_388", PageRoute.vuId(7, CENTRES.get(1)));
    }

    @Test
    void aTownFoundedAgainUnderTheSameNumberHasItsOwnPage()
    {
        assertNotEquals(PageRoute.vuId(1, new BlockPos(10, 64, 10)), PageRoute.vuId(1, new BlockPos(-10, 64, 10)));
    }

    @Test
    void theIdIsReadBackAfterASave()
    {
        final UUID joueur = new UUID(1, 2);
        final String id = PageRoute.vuId(3, CENTRES.get(2));
        final TutorialData data = new TutorialData();
        data.see(data.player(joueur), id);
        assertTrue(TutorialData.load(data.save(new CompoundTag(), null), null).player(joueur).vus().contains(id));
    }

    @Test
    void theCountSlidesToTheServersWordAndNeverPastIt()
    {
        final PageRoute.Avancee a = new PageRoute.Avancee();
        a.recu(100, 1_576, 57, 1_000);
        assertEquals(100, a.blocs(1_000));
        a.recu(113, 1_576, 56, 1_500);
        assertEquals(100, a.blocs(1_500));
        assertEquals(106.5, a.blocs(1_750), 1.0E-6);
        assertEquals(113, a.blocs(2_000), 1.0E-6);
        assertEquals(113, a.blocs(60_000), 1.0E-6);
    }

    @Test
    void neitherTheCountNorTheTimeGoBack()
    {
        final PageRoute.Avancee a = new PageRoute.Avancee();
        final int[] poses = {0, 40, 35, 90, 90, 10, 200, 260, 999};
        final int[] secondes = {20, 17, 18, 12, 13, 30, 4, 2, 0};
        double avant = 0;
        int resteAvant = Integer.MAX_VALUE;
        int maximum = 0;
        long now = 0;
        for (int i = 0; i < poses.length; i++)
        {
            a.recu(poses[i], 260, secondes[i], now);
            maximum = Math.max(maximum, Math.min(260, poses[i]));
            for (int k = 0; k < 10; k++, now += i % 2 == 0 ? 50 : 90)
            {
                final double blocs = a.blocs(now);
                assertTrue(blocs >= avant, "recule à " + now);
                assertTrue(blocs <= maximum + 1.0E-6, "dépasse à " + now);
                avant = blocs;
            }
            assertTrue(a.secondes() <= resteAvant && a.secondes() >= 1);
            resteAvant = a.secondes();
        }
        assertEquals(1, a.part(now + 5_000), 1.0E-9);
    }

    @Test
    void anotherSiteStartsItsOwnCount()
    {
        final PageRoute.Avancee a = new PageRoute.Avancee();
        a.recu(900, 1_000, 5, 0);
        a.recu(0, 0, 0, 500);
        assertEquals(0, a.total());
        assertEquals(0, a.part(600));
        a.recu(3, 1_000, 60, 1_000);
        assertEquals(3, a.blocs(1_000));
        assertEquals(60, a.secondes());
    }

    /** Every second of the works lays blocks one can see, the last quarter included; never back, all of them at the end. */
    @Test
    void thePictureMovesToTheEnd()
    {
        double avant = PageRoute.poses(0);
        assertEquals(0, avant, 1.0E-6);
        for (int i = 1; i <= 100; i++)
        {
            final double poses = PageRoute.poses(i / 100.0);
            assertTrue(poses > avant, "arrêt à " + i + " %");
            avant = poses;
        }
        assertEquals(9 * 14, avant, 1.0E-6);
        assertTrue(PageRoute.poses(1) - PageRoute.poses(0.75) > 9 * 14 * 0.25, "les blocs du fond, tout petits, vont plus vite");
        assertTrue(PageRoute.poses(0.5) > 9 * 14 * 0.25, "à la moitié, la route se voit");
    }
}
