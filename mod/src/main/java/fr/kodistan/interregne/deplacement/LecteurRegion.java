package fr.kodistan.interregne.deplacement;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;

/**
 * Lit les chunks d'un dossier de régions ({@code .mca}, et {@code .mcc} pour les gros) sans jamais y écrire : le serveur tient
 * les mêmes fichiers ouverts. Contrairement à Minecraft, un chunk abîmé est une erreur et non un chunk absent.
 *
 * <p>L'en-tête d'une région est lu une fois : un lecteur ne sert que le temps d'une lecture, le serveur n'écrivant pas.
 */
public final class LecteurRegion implements AutoCloseable
{
    private static final int SECTEUR = 4096;
    private static final int EXTERNE = 128;

    /**
     * Un chunk tel qu'il est rangé, encore compressé.
     *
     * @param version le numéro de compression, sans la marque « rangé à part »
     */
    public record Brut(int version, byte[] donnees)
    {
        public byte[] ouvrir() throws IOException
        {
            final RegionFileVersion compression = RegionFileVersion.fromId(version);
            if (compression == null || compression == RegionFileVersion.VERSION_CUSTOM)
            {
                throw new IOException("compression inconnue : " + version);
            }
            try (InputStream in = compression.wrap(new ByteArrayInputStream(donnees)))
            {
                return in.readAllBytes();
            }
            catch (final RuntimeException e)
            {
                throw new IOException("contenu illisible", e);
            }
        }
    }

    private record Region(FileChannel canal, int[] places)
    {
    }

    private final Path dossier;
    /** Null pour une région sans fichier. */
    private final Map<Long, Region> regions = new HashMap<>();

    public LecteurRegion(final Path dossier)
    {
        this.dossier = dossier;
    }

    public static String fichier(final ChunkPos pos)
    {
        return "r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca";
    }

    public static String fichierAPart(final ChunkPos pos)
    {
        return "c." + pos.x + "." + pos.z + ".mcc";
    }

    /**
     * @return null si le chunk n'a jamais été enregistré
     * @throws IOException s'il l'a été et ne se lit pas
     */
    @Nullable
    public Brut brut(final ChunkPos pos) throws IOException
    {
        final Region region = region(pos);
        final int place = region == null ? 0 : region.places()[pos.getRegionLocalX() + pos.getRegionLocalZ() * 32];
        if (place == 0)
        {
            return null;
        }
        final long debut = (long) (place >> 8 & 0xFFFFFF) * SECTEUR;
        final ByteBuffer tete = lire(region.canal(), debut, 5, pos);
        final int longueur = tete.getInt() - 1;
        final int version = tete.get() & 0xFF;
        if (debut < 2 * SECTEUR || longueur < 0 || longueur > (place & 0xFF) * SECTEUR - 5)
        {
            throw new IOException("chunk " + pos + " mal rangé dans " + dossier.resolve(fichier(pos)));
        }
        if ((version & EXTERNE) != 0)
        {
            return new Brut(version & ~EXTERNE, Files.readAllBytes(dossier.resolve(fichierAPart(pos))));
        }
        return new Brut(version, lire(region.canal(), debut + 5, longueur, pos).array());
    }

    /** Le NBT décompressé, en octets ; null si le chunk n'existe pas. */
    @Nullable
    public byte[] octets(final ChunkPos pos) throws IOException
    {
        final Brut brut = brut(pos);
        return brut == null ? null : brut.ouvrir();
    }

    @Nullable
    public CompoundTag nbt(final ChunkPos pos) throws IOException
    {
        final byte[] octets = octets(pos);
        return octets == null ? null : nbt(octets);
    }

    static CompoundTag nbt(final byte[] octets) throws IOException
    {
        try
        {
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(octets)));
        }
        catch (final RuntimeException e)
        {
            throw new IOException("NBT illisible", e);
        }
    }

    @Nullable
    private Region region(final ChunkPos pos) throws IOException
    {
        final long cle = ChunkPos.asLong(pos.getRegionX(), pos.getRegionZ());
        if (regions.containsKey(cle))
        {
            return regions.get(cle);
        }
        final Path fichier = dossier.resolve(fichier(pos));
        Region region = null;
        if (Files.exists(fichier))
        {
            final FileChannel canal = FileChannel.open(fichier, StandardOpenOption.READ);
            try
            {
                final int[] places = new int[1024];
                // Un fichier neuf, encore vide, ne contient aucun chunk
                if (canal.size() > 0)
                {
                    lire(canal, 0, SECTEUR, pos).asIntBuffer().get(places);
                }
                region = new Region(canal, places);
            }
            catch (final IOException | RuntimeException e)
            {
                canal.close();
                throw e;
            }
        }
        regions.put(cle, region);
        return region;
    }

    private ByteBuffer lire(final FileChannel canal, final long debut, final int longueur, final ChunkPos pos) throws IOException
    {
        final ByteBuffer out = ByteBuffer.allocate(longueur);
        while (out.hasRemaining())
        {
            if (canal.read(out, debut + out.position()) < 0)
            {
                throw new IOException("chunk " + pos + " tronqué dans " + dossier.resolve(fichier(pos)));
            }
        }
        return out.flip();
    }

    @Override
    public void close()
    {
        for (final Region region : regions.values())
        {
            if (region != null)
            {
                try
                {
                    region.canal().close();
                }
                catch (final IOException ignoree)
                {
                    // Rien n'a été écrit : rien à perdre
                }
            }
        }
        regions.clear();
    }
}
