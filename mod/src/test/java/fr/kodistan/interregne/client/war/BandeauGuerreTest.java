package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.network.SignalDefensePayload.Camp;
import fr.kodistan.interregne.network.SignalDefensePayload.Genre;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Each side reads what is true for it: an attacker never reads that his own troops fall back. */
class BandeauGuerreTest
{
    private static String titre(final Genre genre, final Camp camp, final Integer... gardes)
    {
        return BandeauGuerre.titre(new SignalDefensePayload(genre, camp, "Grisemont", BlockPos.ZERO, List.of(gardes)));
    }

    @Test
    void chaqueCampLitLeSien()
    {
        assertEquals("Tes gardes se mettent en formation", titre(Genre.FORMATION, Camp.SIEN, 1, 2));
        assertEquals("Les gardes alliés sont en formation", titre(Genre.FORMATION, Camp.ALLIE, 1, 2));
        assertEquals("Les gardes ennemis sont en formation", titre(Genre.FORMATION, Camp.ENNEMI, 1, 2));
        assertEquals("Repli des troupes en défense de l'hôtel de ville", titre(Genre.REPLI, Camp.SIEN, 1, 2));
        assertEquals("Repli des troupes en défense de l'hôtel de ville", titre(Genre.REPLI, Camp.ALLIE, 1));
        assertEquals("Les gardes ennemis se replient sur l'hôtel de ville", titre(Genre.REPLI, Camp.ENNEMI, 1, 2));
    }

    /** Window of 480×300: the counters start at 359, the banner would end at 370. */
    @Test
    void leBandeauNeMordPasSurLesCompteurs()
    {
        final int[] compteurs = {359, 6, 474, 56};
        assertArrayEquals(new int[] {95, 31}, BandeauGuerre.horsCompteurs(compteurs, List.of(new int[] {149, 0, 331, 27}), 110, 31, 260, 32));
        assertArrayEquals(new int[] {209, 60}, BandeauGuerre.horsCompteurs(compteurs, List.of(new int[] {4, 6, 205, 93}), 209, 7, 200, 32));
        assertArrayEquals(new int[] {140, 7}, BandeauGuerre.horsCompteurs(compteurs, List.of(), 140, 7, 200, 32));
        assertArrayEquals(new int[] {110, 7}, BandeauGuerre.horsCompteurs(null, List.of(), 110, 7, 260, 32));
    }

    @Test
    void unGardeSeulAuSingulier()
    {
        assertEquals("Ton garde prend position", titre(Genre.FORMATION, Camp.SIEN, 1));
        assertEquals("Le garde allié est en position", titre(Genre.FORMATION, Camp.ALLIE, 1));
        assertEquals("Le garde ennemi se replie sur l'hôtel de ville", titre(Genre.REPLI, Camp.ENNEMI, 1));
    }
}
