package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.savedata.ServerColonySaveData;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Le journal d'un déplacement (conception sans arrêt, § 1 et 7) : un fichier par numéro, qui change d'état par renommage. Tant que
 * les images n'y sont pas, le disque est à l'ancienne place ; dès qu'elles y sont, un serveur coupé finit le déplacement avant de
 * charger le monde.
 *
 * <p>Rien ici ne touche au jeu : tout peut tourner sur un autre fil que celui du serveur.
 */
public final class Journal
{
    static final String DOSSIER = "interregne/deplacements";
    static final String SUFFIXE = ".dat";
    static final String TEMPORAIRE = ".tmp";
    static final String ABIME = ".abime";
    static final String IGNORER = "ignorer";

    private static final long SIGNATURE = 0x494E54444550_02L;
    private static final int EMPREINTE = 32;
    private static final int ESSAIS_RETRAIT = 10;
    /** Sans cette place, l'écriture des images échouerait une fois le bâtiment déjà déplacé. */
    private static final long PLACE = 256L << 20;

    public enum Etat
    {
        /** Rien n'a bougé, ou rien n'est écrit. */
        INTENTION,
        /** Les images y sont : le déplacement a eu lieu. */
        COMPLET,
        /** Les images sont à leur place ; la ville et les données du mod peut-être pas encore. */
        COURT,
        /** Coupé avant les images : qui a vu ce numéro doit revenir en arrière. */
        ANNULE
    }

    /** Les trois rangements d'un chunk : son dossier et le nom que Minecraft donne à ce rangement. */
    public enum Famille
    {
        BLOCS("region", "chunk"), ENTITES("entities", "entities"), INTERETS("poi", "poi");

        final String dossier;
        final String type;

        Famille(final String dossier, final String type)
        {
            this.dossier = dossier;
            this.type = type;
        }

        public Path dossier(final Path monde, final ResourceKey<Level> dimension)
        {
            return DimensionType.getStorageFolder(dimension, monde).resolve(dossier);
        }
    }

    /** Un chunk d'une famille ; {@code nbt} null : il ne contient rien. */
    public record Image(Famille famille, ChunkPos pos, @Nullable CompoundTag nbt)
    {
    }

    /**
     * @param huttes   anciennes positions des huttes déplacées
     * @param comblees trous de mine ou de carrière quittés
     */
    public record Contenu(int numero, Etat etat, ResourceKey<Level> dimension, int ville, Transformation transformation, List<BlockPos> huttes,
                          List<BoundingBox> comblees, List<Image> images)
    {
        Contenu devenu(final Etat autre, final List<Image> avec)
        {
            return new Contenu(numero, autre, dimension, ville, transformation, huttes, comblees, avec);
        }
    }

    /** Le fichier est là mais son contenu n'est pas celui qui a été écrit. */
    public static final class Abime extends IOException
    {
        Abime(final String raison, @Nullable final Throwable cause)
        {
            super(raison, cause);
        }
    }

    /** Le serveur ne doit pas démarrer ; le message dit quoi faire. */
    public static final class DemarrageRefuse extends RuntimeException
    {
        DemarrageRefuse(final String message, final Throwable cause)
        {
            super(message, cause);
        }
    }

    /** Appelé avant chaque écriture d'une reprise ; les tests y coupent. */
    @FunctionalInterface
    interface Etape
    {
        void avant(String quoi) throws IOException;
    }

    private Journal()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Écrire

    static Path fichier(final Path monde, final int numero)
    {
        return monde.resolve(DOSSIER).resolve(numero + SUFFIXE);
    }

    /** @throws IOException s'il n'y a pas la place d'aller au bout */
    static void intention(final Path monde, final Contenu contenu) throws IOException
    {
        final Path dossier = Files.createDirectories(monde.resolve(DOSSIER));
        if (Files.getFileStore(dossier).getUsableSpace() < PLACE)
        {
            throw new IOException("moins de " + (PLACE >> 20) + " Mo libres");
        }
        poser(monde, contenu);
    }

    /** Nom temporaire, forcé sur le disque, relu, puis renommé d'un coup : l'ancien état ou le nouveau, jamais un morceau. */
    static void poser(final Path monde, final Contenu contenu) throws IOException
    {
        final byte[] octets = ecrire(contenu);
        final Path cible = fichier(monde, contenu.numero());
        final Path temporaire = cible.resolveSibling(cible.getFileName() + TEMPORAIRE);
        Files.createDirectories(cible.getParent());
        try
        {
            ecrireForce(temporaire, octets);
            verifier(Files.readAllBytes(temporaire));
            remplacer(temporaire, cible);
        }
        catch (final IOException e)
        {
            Files.deleteIfExists(temporaire);
            throw e;
        }
    }

    static void retirer(final Path monde, final int numero) throws IOException
    {
        retirer(fichier(monde, numero));
    }

    /** Un antivirus ou une sauvegarde peut tenir le fichier un instant. */
    private static void retirer(final Path fichier) throws IOException
    {
        for (int essai = 1; ; essai++)
        {
            try
            {
                Files.deleteIfExists(fichier);
                return;
            }
            catch (final IOException e)
            {
                if (essai == ESSAIS_RETRAIT)
                {
                    throw e;
                }
                try
                {
                    Thread.sleep(50);
                }
                catch (final InterruptedException interrompu)
                {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Les fichiers de données

    static Path donnees(final Path monde, final ResourceKey<Level> dimension, final String nom)
    {
        return DimensionType.getStorageFolder(dimension, monde).resolve("data").resolve(nom + SUFFIXE);
    }

    /** Les fichiers à attendre avant d'oublier un déplacement. */
    static List<Path> attendus(final Path monde, final ResourceKey<Level> dimension)
    {
        final List<Path> fichiers = new ArrayList<>();
        fichiers.add(donnees(monde, dimension, ServerColonySaveData.NAME));
        fichiers.add(donnees(monde, Level.OVERWORLD, DeplacementsData.NOM));
        for (final RemappageMod.Fichier f : RemappageMod.Fichier.values())
        {
            fichiers.add(donnees(monde, f.dimension(dimension), f.nom));
        }
        return fichiers;
    }

    /** Le dernier déplacement que ce fichier connaît ; 0 s'il n'existe pas. */
    static int marque(final Path fichier) throws IOException
    {
        return Files.exists(fichier) ? NbtIo.readCompressed(fichier, NbtAccounter.unlimitedHeap()).getInt(Retenue.MARQUE) : 0;
    }

    /** Le dernier déplacement que cette ville connaît, ou un nombre immense si le fichier n'a pas la ville. */
    static int marqueVille(final Path fichier, final int ville) throws IOException
    {
        if (!Files.exists(fichier))
        {
            return Integer.MAX_VALUE;
        }
        final CompoundTag racine = NbtIo.readCompressed(fichier, NbtAccounter.unlimitedHeap());
        for (final Tag t : racine.getCompound("data").getCompound("minecolonies").getList("colonies", Tag.TAG_COMPOUND))
        {
            if (((CompoundTag) t).getInt("id") == ville)
            {
                return ((CompoundTag) t).getInt(Retenue.MARQUE);
            }
        }
        return Integer.MAX_VALUE;
    }

    /**
     * Efface le journal court d'un déplacement si tout le connaît sur le disque.
     *
     * @return vrai s'il est effacé
     */
    static boolean conclure(final Path monde, final Contenu contenu) throws IOException
    {
        final Path villes = donnees(monde, contenu.dimension(), ServerColonySaveData.NAME);
        if (marqueVille(villes, contenu.ville()) < contenu.numero())
        {
            return false;
        }
        final List<Path> fichiers = attendus(monde, contenu.dimension());
        for (final Path f : fichiers)
        {
            if (marque(f) < contenu.numero())
            {
                return false;
            }
        }
        for (final Path f : fichiers)
        {
            forcerSurDisque(f);
        }
        retirer(monde, contenu.numero());
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Au démarrage

    /** Ce que le jeu doit finir une fois le monde chargé. */
    public record Reprise(List<Contenu> courts, List<Contenu> annules, Map<Path, Integer> marques, Map<Integer, Integer> villes, int plusHaut)
    {
    }

    /**
     * Finit ce qui a été coupé, avant tout chargement du monde.
     *
     * @throws DemarrageRefuse si un journal est abîmé ou ne peut pas être suivi
     */
    public static Reprise auDemarrage(final Path monde)
    {
        return auDemarrage(monde, quoi -> { });
    }

    static Reprise auDemarrage(final Path monde, final Etape etape)
    {
        final List<Contenu> courts = new ArrayList<>();
        final List<Contenu> annules = new ArrayList<>();
        final Map<Path, Integer> marques = new HashMap<>();
        final Map<Integer, Integer> villes = new HashMap<>();
        final Path dossier = monde.resolve(DOSSIER);
        final Path ignorer = dossier.resolve(IGNORER);
        int plusHaut = 0;
        for (final int numero : numeros(dossier))
        {
            plusHaut = Math.max(plusHaut, numero);
            final Path fichier = fichier(monde, numero);
            if (!Files.exists(fichier))
            {
                continue;
            }
            try
            {
                Contenu c = lire(Files.readAllBytes(fichier));
                if (c.etat() == Etat.INTENTION)
                {
                    c = c.devenu(Etat.ANNULE, List.of());
                    etape.avant("annulation");
                    poser(monde, c);
                    InterregneMod.LOGGER.warn("Le serveur s'était coupé pendant le déplacement d'un bâtiment : il est resté en {}.",
                      c.transformation().ancienneAncre().toShortString());
                }
                else if (c.etat() == Etat.COMPLET)
                {
                    recopier(monde, c, etape);
                    c = c.devenu(Etat.COURT, List.of());
                    etape.avant("version courte");
                    poser(monde, c);
                    InterregneMod.LOGGER.warn("Le serveur s'était coupé pendant le déplacement d'un bâtiment : il est arrivé en {}, avec tout son contenu.",
                      c.transformation().nouvelleAncre().toShortString());
                }
                if (c.etat() == Etat.ANNULE)
                {
                    annules.add(c);
                    continue;
                }
                for (final Path f : attendus(monde, c.dimension()))
                {
                    if (!marques.containsKey(f))
                    {
                        marques.put(f, marque(f));
                    }
                }
                villes.put(numero, marqueVille(donnees(monde, c.dimension(), ServerColonySaveData.NAME), c.ville()));
                courts.add(c);
            }
            catch (final IOException | RuntimeException e)
            {
                if (Files.exists(ignorer))
                {
                    forcer(fichier, ignorer, e);
                    continue;
                }
                final String message = (e instanceof Abime ? "Le journal d'un déplacement de bâtiment est abîmé"
                                          : "Le déplacement d'un bâtiment, coupé en route, n'a pas pu être terminé (" + e + ")")
                                         + " : le monde est peut-être à moitié enregistré, le serveur ne démarre pas. "
                                         + (e instanceof Abime ? "" : "Vérifie la place sur le disque et qu'aucun programme ne tient les fichiers du monde, puis relance. Sinon : ")
                                         + "Remets la dernière sauvegarde du monde, puis supprime " + fichier
                                         + ". Pour démarrer quand même, sans garantie, crée un fichier vide " + ignorer + ".";
                InterregneMod.LOGGER.error(message, e);
                throw new DemarrageRefuse(message, e);
            }
        }
        // Une autorisation oubliée ferait ignorer la prochaine panne
        menage(ignorer);
        return new Reprise(courts, annules, marques, villes, plusHaut);
    }

    /** Les numéros de tous les fichiers du dossier, abîmés compris ; efface les temporaires. */
    private static List<Integer> numeros(final Path dossier)
    {
        if (!Files.isDirectory(dossier))
        {
            return List.of();
        }
        final Set<Integer> numeros = new LinkedHashSet<>();
        try (Stream<Path> fichiers = Files.list(dossier))
        {
            for (final Path f : fichiers.toList())
            {
                final String nom = f.getFileName().toString();
                if (nom.endsWith(TEMPORAIRE))
                {
                    menage(f);
                }
                else if (nom.matches("\\d+\\..*"))
                {
                    numeros.add(Integer.parseInt(nom.substring(0, nom.indexOf('.'))));
                }
            }
        }
        catch (final IOException e)
        {
            throw new DemarrageRefuse("Le dossier " + dossier + " ne se lit pas : un déplacement de bâtiment y est peut-être à finir, le serveur ne démarre pas.", e);
        }
        return numeros.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private static void menage(final Path fichier)
    {
        try
        {
            Files.deleteIfExists(fichier);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("Déplacement : {} impossible à supprimer", fichier, e);
        }
    }

    /** Le journal est mis de côté ; son nom reste, pour que son numéro ne serve plus. */
    private static void forcer(final Path fichier, final Path ignorer, final Exception cause)
    {
        InterregneMod.LOGGER.error("Démarrage forcé par {} sans finir le déplacement coupé en route", ignorer, cause);
        try
        {
            Files.move(fichier, fichier.resolveSibling(fichier.getFileName() + ABIME), StandardCopyOption.REPLACE_EXISTING);
        }
        catch (final IOException e)
        {
            throw new DemarrageRefuse("Impossible de mettre de côté " + fichier + " : supprime ce fichier à la main, puis relance.", e);
        }
    }

    /** Recopie les images que le disque n'a pas encore ; un contenu plus récent reste. */
    private static void recopier(final Path monde, final Contenu c, final Etape etape) throws IOException
    {
        final Map<Path, List<Image>> parRegion = new LinkedHashMap<>();
        for (final Image image : c.images())
        {
            final Path dossier = image.famille().dossier(monde, c.dimension());
            if (image.famille() != Famille.INTERETS)
            {
                try (LecteurRegion lecteur = new LecteurRegion(dossier))
                {
                    final CompoundTag la = lecteur.nbt(image.pos());
                    if (la != null && la.getInt(Retenue.MARQUE) >= c.numero())
                    {
                        continue;
                    }
                }
            }
            parRegion.computeIfAbsent(dossier.resolve(LecteurRegion.fichier(image.pos())), k -> new ArrayList<>()).add(image);
        }
        for (final Map.Entry<Path, List<Image>> entree : parRegion.entrySet())
        {
            recopierRegion(monde, c.dimension(), entree.getKey(), entree.getValue(), etape);
        }
    }

    private static void recopierRegion(final Path monde, final ResourceKey<Level> dimension, final Path region, final List<Image> images, final Etape etape)
      throws IOException
    {
        final Path dossier = region.getParent();
        if (images.stream().allMatch(i -> i.nbt() == null) && !Files.exists(region))
        {
            return;
        }
        Files.createDirectories(dossier);
        final RegionStorageInfo info = new RegionStorageInfo(monde.getFileName().toString(), dimension, images.getFirst().famille().type);
        final Set<Path> aPart = new LinkedHashSet<>();
        try (RegionFile fichier = new RegionFile(info, region, dossier, false))
        {
            for (final Image image : images)
            {
                etape.avant(image.famille() + " " + image.pos());
                final Path grand = dossier.resolve(LecteurRegion.fichierAPart(image.pos()));
                if (image.nbt() == null)
                {
                    fichier.clear(image.pos());
                    Files.deleteIfExists(grand);
                    continue;
                }
                try (DataOutputStream out = fichier.getChunkDataOutputStream(image.pos()))
                {
                    NbtIo.write(image.nbt(), out);
                }
                aPart.add(grand);
            }
            fichier.flush();
        }
        for (final Path grand : aPart)
        {
            if (Files.exists(grand))
            {
                forcerSurDisque(grand);
            }
        }
        try (LecteurRegion lecteur = new LecteurRegion(dossier))
        {
            for (final Image image : images)
            {
                final CompoundTag la = lecteur.nbt(image.pos());
                // Le texte ensuite : un nombre invalide (NaN) n'est jamais égal à lui-même
                if (image.nbt() == null ? la != null : !image.nbt().equals(la) && !image.nbt().toString().equals(String.valueOf(la)))
                {
                    throw new IOException("le chunk " + image.pos() + " (" + image.famille().dossier + ") n'a pas été recopié");
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le fichier : signature, longueur, contenu compressé, empreinte

    static byte[] ecrire(final Contenu c) throws IOException
    {
        final ByteArrayOutputStream corps = new ByteArrayOutputStream(1 << 20);
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(corps, new Deflater(Deflater.BEST_SPEED)), 1 << 16)))
        {
            out.writeInt(c.numero());
            out.writeUTF(c.etat().name());
            out.writeUTF(c.dimension().location().toString());
            out.writeInt(c.ville());
            NbtIo.write(c.transformation().ecrire(), out);
            out.writeInt(c.huttes().size());
            for (final BlockPos p : c.huttes())
            {
                out.writeLong(p.asLong());
            }
            out.writeInt(c.comblees().size());
            for (final BoundingBox b : c.comblees())
            {
                for (final int n : new int[] {b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()})
                {
                    out.writeInt(n);
                }
            }
            out.writeInt(c.images().size());
            for (final Image image : c.images())
            {
                out.writeByte(image.famille().ordinal());
                out.writeInt(image.pos().x);
                out.writeInt(image.pos().z);
                out.writeBoolean(image.nbt() != null);
                if (image.nbt() != null)
                {
                    NbtIo.write(image.nbt(), out);
                }
            }
        }
        final ByteBuffer entier = ByteBuffer.allocate(2 * Long.BYTES + corps.size() + EMPREINTE);
        entier.putLong(SIGNATURE).putLong(corps.size()).put(corps.toByteArray());
        entier.put(empreinte(entier.array(), entier.position()));
        return entier.array();
    }

    private static void verifier(final byte[] entier) throws Abime
    {
        final int fin = entier.length - EMPREINTE;
        if (fin < 2 * Long.BYTES || ByteBuffer.wrap(entier).getLong() != SIGNATURE || ByteBuffer.wrap(entier).getLong(Long.BYTES) != fin - 2 * Long.BYTES
              || !Arrays.equals(empreinte(entier, fin), Arrays.copyOfRange(entier, fin, entier.length)))
        {
            throw new Abime("l'empreinte ne correspond pas", null);
        }
    }

    static Contenu lire(final byte[] entier) throws Abime
    {
        verifier(entier);
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(
          new InflaterInputStream(new ByteArrayInputStream(entier, 2 * Long.BYTES, entier.length - EMPREINTE - 2 * Long.BYTES)), 1 << 16)))
        {
            final int numero = in.readInt();
            final Etat etat = Etat.valueOf(in.readUTF());
            final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(in.readUTF()));
            final int ville = in.readInt();
            final Transformation transformation = Transformation.lire(NbtIo.read(in));
            final List<BlockPos> huttes = new ArrayList<>();
            for (int reste = in.readInt(); reste > 0; reste--)
            {
                huttes.add(BlockPos.of(in.readLong()));
            }
            final List<BoundingBox> comblees = new ArrayList<>();
            for (int reste = in.readInt(); reste > 0; reste--)
            {
                comblees.add(new BoundingBox(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt()));
            }
            final List<Image> images = new ArrayList<>();
            for (int reste = in.readInt(); reste > 0; reste--)
            {
                final Famille famille = Famille.values()[in.readByte()];
                final ChunkPos pos = new ChunkPos(in.readInt(), in.readInt());
                images.add(new Image(famille, pos, in.readBoolean() ? NbtIo.read(in) : null));
            }
            return new Contenu(numero, etat, dimension, ville, transformation, List.copyOf(huttes), List.copyOf(comblees), List.copyOf(images));
        }
        catch (final IOException | RuntimeException e)
        {
            throw new Abime("contenu illisible", e);
        }
    }

    private static byte[] empreinte(final byte[] octets, final int longueur)
    {
        try
        {
            final MessageDigest calcul = MessageDigest.getInstance("SHA-256");
            calcul.update(octets, 0, longueur);
            return calcul.digest();
        }
        catch (final NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Disque

    private static void ecrireForce(final Path fichier, final byte[] contenu) throws IOException
    {
        try (FileChannel canal = FileChannel.open(fichier, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE))
        {
            final ByteBuffer reste = ByteBuffer.wrap(contenu);
            while (reste.hasRemaining())
            {
                canal.write(reste);
            }
            canal.force(true);
        }
    }

    private static void forcerSurDisque(final Path fichier) throws IOException
    {
        try (FileChannel canal = FileChannel.open(fichier, StandardOpenOption.WRITE))
        {
            canal.force(true);
        }
    }

    private static void remplacer(final Path temporaire, final Path cible) throws IOException
    {
        try
        {
            Files.move(temporaire, cible, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (final AtomicMoveNotSupportedException e)
        {
            Files.move(temporaire, cible, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
