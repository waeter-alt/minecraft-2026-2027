package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Geant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parchment takes the book's place in Duncan's locked world: every cell it fills was the book's (so nothing he placed
 * by hand is overwritten), it is centred like the book, and it is exported whole.
 */
class EnseigneEnchanteurTest
{
    @Test
    void leParcheminTientDansLaPlaceDuLivre()
    {
        assertTrue(Geant.exportee(EnseigneEnchanteur.ID), "parchemin non exporté (geants_cellules.json)");
        for (final Direction out : Direction.Plane.HORIZONTAL)
        {
            final Set<BlockPos> livre = new HashSet<>(Geant.cells(EnseigneEnchanteur.LIVRE, out));
            final List<BlockPos> parchemin = Geant.cells(EnseigneEnchanteur.ID, out);
            assertEquals(70, parchemin.size(), "10 × 7 cellules pleines");
            for (final BlockPos c : parchemin)
            {
                assertTrue(livre.contains(c), out + " : " + c + " hors du livre");
            }
        }
    }

    @Test
    void centreSurLaFacadeCommeLeLivre()
    {
        final List<BlockPos> livre = Geant.cells(EnseigneEnchanteur.LIVRE, Direction.WEST);
        final List<BlockPos> parchemin = Geant.cells(EnseigneEnchanteur.ID, Direction.WEST);
        assertEquals(livre.stream().mapToInt(BlockPos::getZ).min().getAsInt() + livre.stream().mapToInt(BlockPos::getZ).max().getAsInt(),
          parchemin.stream().mapToInt(BlockPos::getZ).min().getAsInt() + parchemin.stream().mapToInt(BlockPos::getZ).max().getAsInt());
    }
}
