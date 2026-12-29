package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.jetbrains.annotations.Nullable;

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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * L'état d'avant un déplacement, dans un seul fichier, le temps que le nouvel état soit écrit (conception, § 4). Tant que ce
 * fichier existe, le déplacement n'a pas eu lieu : un serveur coupé le remet en place avant de charger le monde.
 *
 * <p>Déroulé : {@link #relever} lit le disque, {@link #poser} écrit le fichier, {@link #conclure} enregistre le nouvel état et
 * retire le fichier.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CopieDeSecours
{
    static final String DOSSIER = "interregne";
    static final String COPIE = "deplacement.dat";
    static final String TEMPORAIRE = "deplacement.dat.tmp";
    static final String ABIMEE = "deplacement.dat.abime";
    static final String IGNORER = "deplacement-ignorer";
    static final String NOTE = "deplacement-annule.dat";

    private static final long MARQUE = 0x494E54444550_01L;
    private static final int EMPREINTE = 32;
    private static final int ESSAIS_RETRAIT = 10;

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

    /** Un chunk d'une famille ; {@code brut} null : il n'existait pas. */
    public record Morceau(ResourceKey<Level> dimension, Famille famille, ChunkPos pos, @Nullable LecteurRegion.Brut brut)
    {
    }

    /** Un fichier entier, chemin depuis la racine du monde avec des « / » ; {@code contenu} null : il n'existait pas. */
    public record Fichier(String chemin, @Nullable byte[] contenu)
    {
    }

    /**
     * @param numero         numéro du déplacement, celui que portent les joueurs qui l'ont vu
     * @param dimension      où est le bâtiment
     * @param transformation le déplacement qui sera annulé
     */
    public record Copie(int numero, ResourceKey<Level> dimension, Transformation transformation, List<Morceau> morceaux, List<Fichier> fichiers)
    {
    }

    /**
     * Ce qu'une restauration laisse au jeu : un joueur dont le numéro dépasse celui du monde (l'hôte d'une partie solo, lu dans
     * {@code level.dat}) a gardé l'état d'après, il faut lui appliquer l'inverse. À effacer une fois appliqué : le prochain
     * déplacement reprend le même numéro.
     */
    public record Note(int numero, ResourceKey<Level> dimension, Transformation transformation)
    {
    }

    /** Le fichier est là mais son contenu n'est pas celui qui a été écrit. */
    public static final class Abimee extends IOException
    {
        Abimee(final String raison, @Nullable final Throwable cause)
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

    /** Appelé avant chaque écriture d'une restauration ; les tests y coupent. */
    @FunctionalInterface
    interface Etape
    {
        void avant(String quoi) throws IOException;
    }

    private CopieDeSecours()
    {
    }

    // --- Avant la barrière 2 ---

    /**
     * Lit sur le disque l'état d'avant. Le serveur ne doit pas être en train d'écrire (juste après une {@link Barriere}).
     *
     * @param chunks   tous les chunks que la barrière 2 écrira ({@link Barriere#modifies}), et ceux où quelqu'un a été déplacé
     * @param fichiers les fichiers entiers qu'elle écrira ({@link Barriere#fichiers})
     */
    public static Copie relever(final Path monde, final int numero, final ResourceKey<Level> dimension, final Transformation transformation,
      final Map<ResourceKey<Level>, ? extends Collection<ChunkPos>> chunks, final Collection<String> fichiers) throws IOException
    {
        final List<Morceau> morceaux = new ArrayList<>();
        for (final Map.Entry<ResourceKey<Level>, ? extends Collection<ChunkPos>> entree : chunks.entrySet())
        {
            for (final Famille famille : Famille.values())
            {
                try (LecteurRegion lecteur = new LecteurRegion(famille.dossier(monde, entree.getKey())))
                {
                    for (final ChunkPos pos : new LinkedHashSet<>(entree.getValue()))
                    {
                        morceaux.add(new Morceau(entree.getKey(), famille, pos, lecteur.brut(pos)));
                    }
                }
            }
        }
        final List<Fichier> entiers = new ArrayList<>();
        for (final String chemin : new LinkedHashSet<>(fichiers))
        {
            final Path fichier = dansLeMonde(monde, chemin);
            entiers.add(new Fichier(chemin, Files.exists(fichier) ? Files.readAllBytes(fichier) : null));
        }
        return new Copie(numero, dimension, transformation, List.copyOf(morceaux), List.copyOf(entiers));
    }

    /**
     * Écrit la copie : nom temporaire, forcée sur le disque, relue, puis renommée d'un coup. Avant le renommage rien n'a changé ;
     * après, un redémarrage restaure.
     */
    public static void poser(final Path monde, final Copie copie) throws IOException
    {
        final byte[] contenu = ecrire(copie);
        final Path dossier = Files.createDirectories(monde.resolve(DOSSIER));
        final Path temporaire = dossier.resolve(TEMPORAIRE);
        try
        {
            ecrireForce(temporaire, contenu);
            lire(Files.readAllBytes(temporaire));
            Files.move(temporaire, dossier.resolve(COPIE), StandardCopyOption.ATOMIC_MOVE);
        }
        catch (final IOException e)
        {
            Files.deleteIfExists(temporaire);
            throw e;
        }
    }

    public static boolean presente(final Path monde)
    {
        return Files.exists(monde.resolve(DOSSIER).resolve(COPIE));
    }

    /**
     * Enregistre le nouvel état, en deux essais, puis retire la copie : le déplacement devient définitif.
     *
     * @param barriere rend les raisons de son échec, rien si tout est sur le disque
     * @return rien si c'est fait. Sinon la copie est restée et l'appelant coupe par {@link ArretNet} : continuer à jouer avec
     *         elle ferait perdre, au prochain démarrage, tout ce qui aura été fait depuis
     */
    public static List<String> conclure(final Path monde, final Supplier<List<String>> barriere)
    {
        List<String> echecs = barriere.get();
        if (!echecs.isEmpty())
        {
            InterregneMod.LOGGER.warn("Déplacement : enregistrement raté, second essai ({})", echecs);
            echecs = barriere.get();
        }
        if (!echecs.isEmpty())
        {
            return echecs;
        }
        try
        {
            retirer(monde.resolve(DOSSIER).resolve(COPIE));
            return List.of();
        }
        catch (final IOException e)
        {
            return List.of("la copie de secours ne se supprime pas : " + e);
        }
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

    // --- Au démarrage ---

    /** Avant tout chargement du monde, en solo comme sur un serveur dédié. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerAboutToStart(final ServerAboutToStartEvent event)
    {
        final MinecraftServer server = event.getServer();
        auDemarrage(server.getWorldPath(LevelResource.ROOT).normalize());
    }

    /**
     * Remet l'état d'avant si un déplacement a été coupé.
     *
     * @throws DemarrageRefuse si la copie est abîmée ou ne peut pas être remise : le monde est peut-être à moitié déplacé
     */
    public static void auDemarrage(final Path monde)
    {
        auDemarrage(monde, quoi -> { });
    }

    static void auDemarrage(final Path monde, final Etape etape)
    {
        final Path dossier = monde.resolve(DOSSIER);
        final Path copie = dossier.resolve(COPIE);
        final Path ignorer = dossier.resolve(IGNORER);
        menage(dossier.resolve(TEMPORAIRE));
        if (!Files.exists(copie))
        {
            // Une autorisation oubliée ferait ignorer la prochaine panne
            menage(ignorer);
            return;
        }
        try
        {
            final Copie lue = lire(Files.readAllBytes(copie));
            restaurer(monde, lue, etape);
            ecrireNote(monde, new Note(lue.numero(), lue.dimension(), lue.transformation()));
            etape.avant("retrait de la copie");
            retirer(copie);
            menage(ignorer);
            InterregneMod.LOGGER.warn("Le serveur s'était coupé pendant le déplacement d'un bâtiment : il est revenu en {}, avec tout son contenu.",
              lue.transformation().ancienneAncre().toShortString());
        }
        catch (final IOException | RuntimeException e)
        {
            if (Files.exists(ignorer))
            {
                forcer(copie, ignorer, e);
                return;
            }
            final String message = (e instanceof Abimee ? "La copie de secours d'un déplacement de bâtiment est abîmée"
                                      : "Le déplacement d'un bâtiment, coupé en route, n'a pas pu être annulé (" + e + ")")
                                     + " : le monde est peut-être à moitié enregistré, le serveur ne démarre pas. "
                                     + (e instanceof Abimee ? "" : "Vérifie la place sur le disque et qu'aucun programme ne tient les fichiers du monde, puis relance. Sinon : ")
                                     + "Remets la dernière sauvegarde du monde, puis supprime " + copie
                                     + ". Pour démarrer quand même, sans garantie, crée un fichier vide " + ignorer + ".";
            InterregneMod.LOGGER.error(message, e);
            throw new DemarrageRefuse(message, e);
        }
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

    /** La copie est mise de côté et l'autorisation consommée : une autre panne, plus tard, doit encore arrêter le serveur. */
    private static void forcer(final Path copie, final Path ignorer, final Exception cause)
    {
        InterregneMod.LOGGER.error("Démarrage forcé par {} sans annuler le déplacement coupé en route", ignorer, cause);
        try
        {
            Files.move(copie, copie.resolveSibling(ABIMEE), StandardCopyOption.REPLACE_EXISTING);
            Files.delete(ignorer);
        }
        catch (final IOException e)
        {
            throw new DemarrageRefuse("Impossible de mettre de côté " + copie + " : supprime ce fichier à la main, puis relance.", e);
        }
    }

    private static void restaurer(final Path monde, final Copie copie, final Etape etape) throws IOException
    {
        final Map<Path, List<Morceau>> parRegion = new LinkedHashMap<>();
        for (final Morceau morceau : copie.morceaux())
        {
            final Path region = morceau.famille().dossier(monde, morceau.dimension()).resolve(LecteurRegion.fichier(morceau.pos()));
            parRegion.computeIfAbsent(region, k -> new ArrayList<>()).add(morceau);
        }
        for (final Map.Entry<Path, List<Morceau>> entree : parRegion.entrySet())
        {
            restaurerRegion(monde, entree.getKey(), entree.getValue(), etape);
        }
        for (final Fichier fichier : copie.fichiers())
        {
            etape.avant(fichier.chemin());
            final Path cible = dansLeMonde(monde, fichier.chemin());
            if (fichier.contenu() == null)
            {
                retirer(cible);
            }
            else if (!Files.isRegularFile(cible) || !Arrays.equals(Files.readAllBytes(cible), fichier.contenu()))
            {
                remplacer(cible, fichier.contenu());
            }
        }
        verifier(monde, copie);
    }

    private static void restaurerRegion(final Path monde, final Path region, final List<Morceau> morceaux, final Etape etape) throws IOException
    {
        final Path dossier = region.getParent();
        final boolean vide = morceaux.stream().allMatch(morceau -> morceau.brut() == null);
        if (vide && !Files.exists(region))
        {
            return;
        }
        Files.createDirectories(dossier);
        final Morceau premier = morceaux.getFirst();
        final RegionStorageInfo info = new RegionStorageInfo(monde.getFileName().toString(), premier.dimension(), premier.famille().type);
        final Set<Path> aPart = new LinkedHashSet<>();
        try (RegionFile fichier = new RegionFile(info, region, dossier, false))
        {
            for (final Morceau morceau : morceaux)
            {
                etape.avant(morceau.famille() + " " + morceau.pos());
                final Path grand = dossier.resolve(LecteurRegion.fichierAPart(morceau.pos()));
                if (morceau.brut() == null)
                {
                    fichier.clear(morceau.pos());
                    Files.deleteIfExists(grand);
                    continue;
                }
                try (DataOutputStream out = fichier.getChunkDataOutputStream(morceau.pos()))
                {
                    out.write(morceau.brut().ouvrir());
                }
                aPart.add(grand);
            }
        }
        for (final Path grand : aPart)
        {
            if (Files.exists(grand))
            {
                forcerSurDisque(grand);
            }
        }
    }

    private static void verifier(final Path monde, final Copie copie) throws IOException
    {
        final Map<Path, LecteurRegion> lecteurs = new LinkedHashMap<>();
        try
        {
            for (final Morceau morceau : copie.morceaux())
            {
                final byte[] remis = lecteurs.computeIfAbsent(morceau.famille().dossier(monde, morceau.dimension()), LecteurRegion::new).octets(morceau.pos());
                if (!Arrays.equals(remis, morceau.brut() == null ? null : morceau.brut().ouvrir()))
                {
                    throw new IOException("le chunk " + morceau.pos() + " (" + morceau.famille().dossier + ") n'a pas été remis");
                }
            }
        }
        finally
        {
            lecteurs.values().forEach(LecteurRegion::close);
        }
        for (final Fichier fichier : copie.fichiers())
        {
            final Path cible = dansLeMonde(monde, fichier.chemin());
            if (fichier.contenu() == null ? Files.exists(cible) : !Arrays.equals(Files.readAllBytes(cible), fichier.contenu()))
            {
                throw new IOException(fichier.chemin() + " n'a pas été remis");
            }
        }
    }

    // --- La note laissée au jeu ---

    /** La note de la dernière restauration, null s'il n'y en a pas (ou plus). */
    @Nullable
    public static Note note(final Path monde)
    {
        final Path fichier = monde.resolve(DOSSIER).resolve(NOTE);
        if (!Files.exists(fichier))
        {
            return null;
        }
        try
        {
            final CompoundTag tag = NbtIo.readCompressed(fichier, NbtAccounter.unlimitedHeap());
            return new Note(tag.getInt("numero"), dimension(tag.getString("dimension")), Transformation.lire(tag.getCompound("transformation")));
        }
        catch (final IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.error("Note de déplacement annulé illisible : {}", fichier, e);
            return null;
        }
    }

    public static void effacerNote(final Path monde) throws IOException
    {
        retirer(monde.resolve(DOSSIER).resolve(NOTE));
    }

    private static void ecrireNote(final Path monde, final Note note) throws IOException
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("numero", note.numero());
        tag.putString("dimension", note.dimension().location().toString());
        tag.put("transformation", note.transformation().ecrire());
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        remplacer(monde.resolve(DOSSIER).resolve(NOTE), out.toByteArray());
    }

    // --- Le fichier : marque, longueur, contenu, empreinte ---

    static byte[] ecrire(final Copie copie) throws IOException
    {
        final ByteArrayOutputStream corps = new ByteArrayOutputStream(1 << 20);
        final DataOutputStream out = new DataOutputStream(corps);
        out.writeInt(copie.numero());
        out.writeUTF(copie.dimension().location().toString());
        NbtIo.write(copie.transformation().ecrire(), out);
        out.writeInt(copie.morceaux().size());
        for (final Morceau morceau : copie.morceaux())
        {
            out.writeUTF(morceau.dimension().location().toString());
            out.writeByte(morceau.famille().ordinal());
            out.writeInt(morceau.pos().x);
            out.writeInt(morceau.pos().z);
            out.writeByte(morceau.brut() == null ? 0 : morceau.brut().version());
            octets(out, morceau.brut() == null ? null : morceau.brut().donnees());
        }
        out.writeInt(copie.fichiers().size());
        for (final Fichier fichier : copie.fichiers())
        {
            out.writeUTF(fichier.chemin());
            octets(out, fichier.contenu());
        }
        final ByteBuffer entier = ByteBuffer.allocate(2 * Long.BYTES + corps.size() + EMPREINTE);
        entier.putLong(MARQUE).putLong(corps.size()).put(corps.toByteArray());
        entier.put(empreinte(entier.array(), entier.position()));
        return entier.array();
    }

    static Copie lire(final byte[] entier) throws Abimee
    {
        final int fin = entier.length - EMPREINTE;
        if (fin < 2 * Long.BYTES || ByteBuffer.wrap(entier).getLong() != MARQUE || ByteBuffer.wrap(entier).getLong(Long.BYTES) != fin - 2 * Long.BYTES
              || !Arrays.equals(empreinte(entier, fin), Arrays.copyOfRange(entier, fin, entier.length)))
        {
            throw new Abimee("l'empreinte ne correspond pas", null);
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(entier, 2 * Long.BYTES, fin - 2 * Long.BYTES)))
        {
            final int numero = in.readInt();
            final ResourceKey<Level> dimension = dimension(in.readUTF());
            final Transformation transformation = Transformation.lire(NbtIo.read(in));
            final List<Morceau> morceaux = new ArrayList<>();
            for (int reste = in.readInt(); reste > 0; reste--)
            {
                final ResourceKey<Level> ou = dimension(in.readUTF());
                final Famille famille = Famille.values()[in.readByte()];
                final ChunkPos pos = new ChunkPos(in.readInt(), in.readInt());
                final int version = in.readByte();
                final byte[] donnees = octets(in);
                morceaux.add(new Morceau(ou, famille, pos, donnees == null ? null : new LecteurRegion.Brut(version, donnees)));
            }
            final List<Fichier> fichiers = new ArrayList<>();
            for (int reste = in.readInt(); reste > 0; reste--)
            {
                fichiers.add(new Fichier(in.readUTF(), octets(in)));
            }
            return new Copie(numero, dimension, transformation, List.copyOf(morceaux), List.copyOf(fichiers));
        }
        catch (final IOException | RuntimeException e)
        {
            throw new Abimee("contenu illisible", e);
        }
    }

    private static void octets(final DataOutputStream out, @Nullable final byte[] octets) throws IOException
    {
        out.writeInt(octets == null ? -1 : octets.length);
        if (octets != null)
        {
            out.write(octets);
        }
    }

    @Nullable
    private static byte[] octets(final DataInputStream in) throws IOException
    {
        final int longueur = in.readInt();
        return longueur < 0 ? null : in.readNBytes(longueur);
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

    // --- Disque ---

    private static ResourceKey<Level> dimension(final String nom)
    {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(nom));
    }

    private static Path dansLeMonde(final Path monde, final String chemin) throws IOException
    {
        final Path fichier = monde.resolve(chemin).normalize();
        if (!fichier.startsWith(monde.normalize()))
        {
            throw new IOException("hors du monde : " + chemin);
        }
        return fichier;
    }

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

    /** Un fichier entier ou l'ancien, jamais un morceau, même si on est coupé ici. */
    private static void remplacer(final Path cible, final byte[] contenu) throws IOException
    {
        Files.createDirectories(cible.getParent());
        final Path temporaire = cible.resolveSibling(cible.getFileName() + ".interregne-tmp");
        ecrireForce(temporaire, contenu);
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
