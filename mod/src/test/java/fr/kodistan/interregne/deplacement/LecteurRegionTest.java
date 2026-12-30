package fr.kodistan.interregne.deplacement;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LecteurRegionTest
{
    @TempDir
    Path dossier;

    /** Du bruit : incompressible, il finit en {@code .mcc} au-delà d'un mégaoctet. */
    static CompoundTag chunk(final int valeur, final int taille)
    {
        final byte[] bruit = new byte[taille];
        new Random(valeur).nextBytes(bruit);
        final CompoundTag tag = new CompoundTag();
        tag.putInt("valeur", valeur);
        tag.putByteArray("bruit", bruit);
        return tag;
    }

    /** Écrit comme le jeu ; null retire le chunk. */
    static void ecrire(final Path dossier, final String type, final ChunkPos pos, final CompoundTag tag) throws IOException
    {
        Files.createDirectories(dossier);
        try (RegionFile region = new RegionFile(new RegionStorageInfo("test", Level.OVERWORLD, type), dossier.resolve(LecteurRegion.fichier(pos)), dossier, false))
        {
            if (tag == null)
            {
                region.clear(pos);
                return;
            }
            try (DataOutputStream out = region.getChunkDataOutputStream(pos))
            {
                NbtIo.write(tag, out);
            }
        }
    }

    private CompoundTag lire(final ChunkPos pos) throws IOException
    {
        try (LecteurRegion lecteur = new LecteurRegion(dossier))
        {
            return lecteur.nbt(pos);
        }
    }

    @Test
    void relitCeQueLeJeuEcritYComprisEnCoordonneesNegatives() throws IOException
    {
        final ChunkPos[] chunks = {new ChunkPos(0, 0), new ChunkPos(31, 31), new ChunkPos(-1, -1), new ChunkPos(-33, 40)};
        for (int i = 0; i < chunks.length; i++)
        {
            ecrire(dossier, "chunk", chunks[i], chunk(i, 9000 * i + 10));
        }
        for (int i = 0; i < chunks.length; i++)
        {
            assertEquals(chunk(i, 9000 * i + 10), lire(chunks[i]));
        }
        assertNull(lire(new ChunkPos(1, 0)), "chunk jamais écrit dans une région qui existe");
        assertNull(lire(new ChunkPos(500, 500)), "région sans fichier");
    }

    @Test
    void litUnGrosChunkRangeAPart() throws IOException
    {
        final ChunkPos pos = new ChunkPos(-5, 7);
        ecrire(dossier, "chunk", pos, chunk(1, 1_500_000));
        assertTrue(Files.exists(dossier.resolve("c.-5.7.mcc")));
        assertEquals(chunk(1, 1_500_000), lire(pos));
        Files.delete(dossier.resolve("c.-5.7.mcc"));
        assertThrows(IOException.class, () -> lire(pos), "un .mcc perdu n'est pas un chunk absent");
    }

    @Test
    void unChunkAbimeEstUneErreurPasUneAbsence() throws IOException
    {
        final ChunkPos pos = new ChunkPos(2, 3);
        ecrire(dossier, "chunk", pos, chunk(1, 20_000));
        final Path region = dossier.resolve(LecteurRegion.fichier(pos));
        try (RandomAccessFile fichier = new RandomAccessFile(region.toFile(), "rw"))
        {
            fichier.seek(2 * 4096 + 5 + 100);
            fichier.write(new byte[500]);
        }
        assertThrows(IOException.class, () -> lire(pos));
        try (RandomAccessFile fichier = new RandomAccessFile(region.toFile(), "rw"))
        {
            fichier.setLength(2 * 4096 + 50);
        }
        assertThrows(IOException.class, () -> lire(pos));
    }

    @Test
    void neModifieRienEtLaisseLeFichierAuJeu() throws IOException
    {
        final ChunkPos pos = new ChunkPos(0, 0);
        ecrire(dossier, "chunk", pos, chunk(1, 5000));
        final Path region = dossier.resolve(LecteurRegion.fichier(pos));
        final byte[] avant = Files.readAllBytes(region);
        try (LecteurRegion lecteur = new LecteurRegion(dossier))
        {
            assertNotNull(lecteur.nbt(pos));
            assertNull(lecteur.nbt(new ChunkPos(99, 99)));
            assertArrayEquals(avant, Files.readAllBytes(region));
            // Le jeu écrit pendant qu'un lecteur est ouvert
            ecrire(dossier, "chunk", pos, chunk(2, 5000));
        }
        assertEquals(chunk(2, 5000), lire(pos));
        assertEquals(1, dossier.toFile().list().length, "la région absente n'a pas été créée");
    }
}
