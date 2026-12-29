package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.savedata.ServerColonySaveData;
import com.minecolonies.api.util.BlockPosUtil;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Tout enregistrer, puis relire le disque. Minecraft écrit ses erreurs d'écriture au journal et marque quand même la donnée
 * comme enregistrée : sans relecture, un disque plein ou un fichier tenu par un autre programme passerait inaperçu
 * (conception, § 4.3). Remplaçable en test ({@link #SANS}).
 */
@FunctionalInterface
public interface Barriere
{
    Barriere DISQUE = new Disque();
    /** N'enregistre rien et réussit toujours, pour les tests qui ne portent pas sur la coupure. */
    Barriere SANS = (server, portee) -> List.of();

    /**
     * @return les raisons de l'échec, rien si tout est sur le disque. En cas d'échec, tout est de nouveau marqué à enregistrer.
     */
    List<String> franchir(MinecraftServer server, Portee portee);

    /**
     * Ce qui doit être relu.
     *
     * @param complete   relire aussi les données qui ne se disent pas modifiées (barrière 1) : une écriture ratée plus tôt les a
     *                   peut-être marquées enregistrées à tort. Inutile à la barrière 2, dans le même tick
     * @param chunks     les chunks relus un par un ; ils sont réécrits même s'ils n'ont pas changé
     * @param batiments  où la ville enregistrée doit avoir ses bâtiments
     */
    record Portee(boolean complete, Map<ResourceKey<Level>, ? extends Collection<ChunkPos>> chunks, List<Batiment> batiments)
    {
    }

    /**
     * @param present position qui doit être celle d'un bâtiment de la ville
     * @param absent  position qui ne doit plus l'être, ou null
     */
    record Batiment(ResourceKey<Level> dimension, int ville, BlockPos present, @Nullable BlockPos absent)
    {
    }

    /** Les chunks chargés que le prochain enregistrement écrira, toutes dimensions. */
    static Map<ResourceKey<Level>, Set<ChunkPos>> modifies(final MinecraftServer server)
    {
        final Map<ResourceKey<Level>, Set<ChunkPos>> out = new LinkedHashMap<>();
        for (final ServerLevel level : server.getAllLevels())
        {
            for (final ChunkHolder holder : level.getChunkSource().chunkMap.getChunks())
            {
                final ChunkAccess chunk = holder.getLatestChunk();
                if (chunk != null && chunk.isUnsaved())
                {
                    out.computeIfAbsent(level.dimension(), k -> new LinkedHashSet<>()).add(chunk.getPos());
                }
            }
        }
        return out;
    }

    /**
     * Les fichiers entiers que le prochain enregistrement écrira, chemins depuis la racine du monde : les données modifiées, plus
     * celles de MineColonies et du mod dans tous les cas, et les joueurs connectés. {@code level.dat} n'y est pas : en solo il
     * est lu avant toute restauration.
     */
    static Set<String> fichiers(final MinecraftServer server)
    {
        final Path monde = monde(server);
        final Set<String> out = new LinkedHashSet<>();
        for (final ServerLevel level : server.getAllLevels())
        {
            Disque.donnees(level).forEach((nom, donnee) -> {
                if (donnee.isDirty() || nom.startsWith(InterregneMod.MODID) || nom.startsWith("minecolonies"))
                {
                    out.add(relatif(monde, Disque.fichier(level, nom)));
                }
            });
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            out.add(relatif(monde, Disque.fichier(player)));
        }
        return out;
    }

    static Path monde(final MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).normalize();
    }

    private static String relatif(final Path monde, final Path fichier)
    {
        return monde.relativize(fichier).toString().replace(File.separatorChar, '/');
    }

    /** Pourquoi ce chunk n'est pas sur le disque tel qu'il a été donné à écrire, ou null s'il y est. */
    @Nullable
    static String ecart(final LecteurRegion lecteur, final ChunkPos pos, final CompoundTag attendu)
    {
        try
        {
            final byte[] lu = lecteur.octets(pos);
            if (lu == null)
            {
                return "le chunk " + pos + " est absent du disque";
            }
            final ByteArrayOutputStream octets = new ByteArrayOutputStream(lu.length);
            NbtIo.write(attendu, new DataOutputStream(octets));
            // Octet par octet d'abord : une valeur « pas un nombre » n'est jamais égale à elle-même en NBT
            return Arrays.equals(lu, octets.toByteArray()) || attendu.equals(LecteurRegion.nbt(lu)) ? null
                     : "le chunk " + pos + " n'est pas à jour sur le disque";
        }
        catch (final IOException e)
        {
            return "le chunk " + pos + " ne se relit pas : " + e;
        }
    }

    /** La vraie. */
    final class Disque implements Barriere
    {
        private Disque()
        {
        }

        @Override
        public List<String> franchir(final MinecraftServer server, final Portee portee)
        {
            final long debut = System.currentTimeMillis();
            final long[] temps = {System.nanoTime(), 0, 0, 0, 0, 0};
            final List<String> echecs = new ArrayList<>();
            // Le NBT exact donné à écrire, relevé au passage : le recalculer après coup différerait (lumière, horloges)
            final Map<ResourceKey<Level>, Map<ChunkPos, CompoundTag>> ecrits = new HashMap<>();
            final Map<ServerLevel, Map<String, SavedData>> modifiees = new LinkedHashMap<>();
            final Map<Path, CompletableFuture<CompoundTag>> surDisque = new HashMap<>();
            if (portee.complete())
            {
                server.getAllLevels().forEach(level -> donnees(level).forEach((nom, donnee) -> {
                    if (aComparer(donnee))
                    {
                        surDisque.put(fichier(level, nom), lireAPart(fichier(level, nom)));
                    }
                }));
            }
            for (final ServerLevel level : server.getAllLevels())
            {
                for (final ChunkPos pos : chunks(portee, level))
                {
                    final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                    if (chunk != null)
                    {
                        chunk.setUnsaved(true);
                    }
                }
                modifiees.put(level, aEcrire(level, surDisque));
            }
            final Consumer<ChunkDataEvent.Save> releve = event -> {
                if (event.getLevel() instanceof ServerLevel level)
                {
                    ecrits.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(event.getChunk().getPos(), event.getData());
                }
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ChunkDataEvent.Save.class, releve);
            temps[1] = System.nanoTime();
            try
            {
                enregistrer(server, portee, modifiees);
                temps[2] = System.nanoTime();
                for (final ServerLevel level : server.getAllLevels())
                {
                    if (vide(level, portee, modifiees))
                    {
                        continue;
                    }
                    // Les points d'intérêt ont leur propre fil, que l'enregistrement complet n'attend pas
                    final SimpleRegionStorage interets = ObfuscationReflectionHelper.getPrivateValue(SectionStorage.class, level.getPoiManager(), "simpleRegionStorage");
                    interets.synchronize(true).join();
                }
                IOUtilities.waitUntilIOWorkerComplete();
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Déplacement : l'enregistrement du monde a échoué", e);
                echecs.add("l'enregistrement a échoué : " + e);
            }
            finally
            {
                NeoForge.EVENT_BUS.unregister(releve);
            }
            temps[3] = System.nanoTime();
            if (echecs.isEmpty())
            {
                for (final ServerLevel level : server.getAllLevels())
                {
                    relireChunks(level, chunks(portee, level), ecrits.getOrDefault(level.dimension(), Map.of()), echecs);
                    relireDonnees(level, modifiees.get(level), debut, echecs);
                }
                temps[4] = System.nanoTime();
                for (final ServerPlayer player : server.getPlayerList().getPlayers())
                {
                    relireJoueur(player, debut, echecs);
                }
                for (final Batiment batiment : portee.batiments())
                {
                    relireBatiment(server, batiment, echecs);
                }
                temps[5] = System.nanoTime();
                InterregneMod.LOGGER.debug("Déplacement, barrière : comparer {} ms, enregistrer {}, attendre {}, relire chunks et données {}, joueurs et ville {}",
                  (temps[1] - temps[0]) / 1_000_000, (temps[2] - temps[1]) / 1_000_000, (temps[3] - temps[2]) / 1_000_000, (temps[4] - temps[3]) / 1_000_000,
                  (temps[5] - temps[4]) / 1_000_000);
            }
            if (!echecs.isEmpty())
            {
                InterregneMod.LOGGER.error("Déplacement : le monde n'est pas entièrement enregistré : {}", echecs);
                remarquer(server, portee, ecrits, modifiees);
            }
            return List.copyOf(echecs);
        }

        /**
         * Tout, sauf les dimensions endormies : forcer leurs fichiers un par un sur le disque prenait l'essentiel du temps, avec
         * douze dimensions dont dix vides (arènes, donjons).
         */
        private static void enregistrer(final MinecraftServer server, final Portee portee, final Map<ServerLevel, Map<String, SavedData>> modifiees)
        {
            final Map<ServerLevel, Boolean> avant = new LinkedHashMap<>();
            server.getAllLevels().forEach(level -> avant.put(level, level.noSave));
            try
            {
                // Un « save-off » ne doit rien retenir ici ; seul noSave, lu quand l'enregistrement n'est pas forcé, saute une dimension
                avant.keySet().forEach(level -> level.noSave = vide(level, portee, modifiees));
                server.saveEverything(true, true, false);
            }
            finally
            {
                avant.forEach((level, noSave) -> level.noSave = noSave);
            }
        }

        /** Rien à écrire : ni joueur, ni entité, ni chunk ou donnée modifiés. Le disque y est déjà à jour. */
        private static boolean vide(final ServerLevel level, final Portee portee, final Map<ServerLevel, Map<String, SavedData>> modifiees)
        {
            if (level.dimension() == Level.OVERWORLD || !level.players().isEmpty() || !chunks(portee, level).isEmpty() || !modifiees.get(level).isEmpty()
                  || level.getAllEntities().iterator().hasNext())
            {
                return false;
            }
            for (final ChunkHolder holder : level.getChunkSource().chunkMap.getChunks())
            {
                final ChunkAccess chunk = holder.getLatestChunk();
                if (chunk != null && chunk.isUnsaved())
                {
                    return false;
                }
            }
            return true;
        }

        private static Collection<ChunkPos> chunks(final Portee portee, final ServerLevel level)
        {
            final Collection<ChunkPos> chunks = portee.chunks().get(level.dimension());
            return chunks == null ? List.of() : new LinkedHashSet<>(chunks);
        }

        private static void remarquer(final MinecraftServer server, final Portee portee, final Map<ResourceKey<Level>, Map<ChunkPos, CompoundTag>> ecrits,
          final Map<ServerLevel, Map<String, SavedData>> modifiees)
        {
            for (final ServerLevel level : server.getAllLevels())
            {
                final Set<ChunkPos> tous = new HashSet<>(chunks(portee, level));
                tous.addAll(ecrits.getOrDefault(level.dimension(), Map.of()).keySet());
                for (final ChunkPos pos : tous)
                {
                    final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                    if (chunk != null)
                    {
                        chunk.setUnsaved(true);
                    }
                }
                modifiees.getOrDefault(level, Map.of()).values().forEach(SavedData::setDirty);
            }
        }

        // --- Chunks et entités ---

        private static void relireChunks(final ServerLevel level, final Collection<ChunkPos> chunks, final Map<ChunkPos, CompoundTag> ecrits,
          final List<String> echecs)
        {
            if (chunks.isEmpty())
            {
                return;
            }
            final Path monde = monde(level.getServer());
            final Map<ChunkPos, List<Entity>> entites = new HashMap<>();
            for (final Entity entity : level.getAllEntities())
            {
                if (entity.shouldBeSaved())
                {
                    entites.computeIfAbsent(entity.chunkPosition(), k -> new ArrayList<>()).add(entity);
                }
            }
            try (LecteurRegion blocs = new LecteurRegion(CopieDeSecours.Famille.BLOCS.dossier(monde, level.dimension()));
                 LecteurRegion vivants = new LecteurRegion(CopieDeSecours.Famille.ENTITES.dossier(monde, level.dimension())))
            {
                for (final ChunkPos pos : chunks)
                {
                    if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null)
                    {
                        // Pas chargé : rien en mémoire qui puisse différer du disque
                        continue;
                    }
                    final CompoundTag attendu = ecrits.get(pos);
                    final String ecart = attendu == null ? "le chunk " + pos + " n'a pas été écrit" : ecart(blocs, pos, attendu);
                    if (ecart != null)
                    {
                        echecs.add(ecart);
                    }
                    if (level.areEntitiesLoaded(pos.toLong()))
                    {
                        relireEntites(vivants, pos, entites.getOrDefault(pos, List.of()), echecs);
                    }
                }
            }
        }

        private static void relireEntites(final LecteurRegion lecteur, final ChunkPos pos, final List<Entity> entites, final List<String> echecs)
        {
            final Map<UUID, CompoundTag> lues = new HashMap<>();
            try
            {
                final CompoundTag tag = lecteur.nbt(pos);
                if (tag != null)
                {
                    for (final Tag entite : tag.getList("Entities", Tag.TAG_COMPOUND))
                    {
                        lues.put(((CompoundTag) entite).getUUID("UUID"), (CompoundTag) entite);
                    }
                }
            }
            catch (final IOException | RuntimeException e)
            {
                echecs.add("les entités du chunk " + pos + " ne se relisent pas : " + e);
                return;
            }
            for (final Entity entite : entites)
            {
                final CompoundTag memoire = nbt(entite);
                if (memoire == null)
                {
                    continue;
                }
                final CompoundTag lue = lues.remove(entite.getUUID());
                if (lue == null || !lue.getList("Pos", Tag.TAG_DOUBLE).equals(memoire.getList("Pos", Tag.TAG_DOUBLE)) || !pareil(lue, memoire, () -> nbt(entite)))
                {
                    echecs.add(entite.getType().toShortString() + " en " + entite.blockPosition().toShortString() + (lue == null ? " manque sur le disque" : " n'est pas à jour sur le disque"));
                }
            }
            if (!lues.isEmpty())
            {
                echecs.add("le chunk " + pos + " a encore sur le disque " + lues.size() + " entités qui n'y sont plus");
            }
        }

        @Nullable
        private static CompoundTag nbt(final Entity entite)
        {
            final CompoundTag tag = new CompoundTag();
            return entite.save(tag) ? tag : null;
        }

        /**
         * Le disque dit la même chose que la mémoire. Certaines données changent d'elles-mêmes d'un calcul à l'autre (une heure, un
         * tirage) : celles-là ne se comparent pas, l'appelant vérifie autrement qu'elles viennent d'être écrites.
         */
        private static boolean pareil(final CompoundTag lue, final CompoundTag memoire, final Supplier<CompoundTag> encore)
        {
            if (lue.equals(memoire))
            {
                return true;
            }
            try
            {
                Thread.sleep(3);
            }
            catch (final InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
            return !memoire.equals(encore.get());
        }

        // --- Données ---

        /** Les données en mémoire d'une dimension, par nom de fichier. */
        static Map<String, SavedData> donnees(final ServerLevel level)
        {
            final Map<String, SavedData> cache = ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, level.getDataStorage(), "cache");
            final Map<String, SavedData> out = new LinkedHashMap<>();
            cache.forEach((nom, donnee) -> {
                if (donnee != null)
                {
                    out.put(nom, donnee);
                }
            });
            return out;
        }

        static Path fichier(final ServerLevel level, final String nom)
        {
            return DimensionType.getStorageFolder(level.dimension(), monde(level.getServer())).resolve("data").resolve(nom + ".dat");
        }

        static Path fichier(final ServerPlayer player)
        {
            return player.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).normalize().resolve(player.getStringUUID() + ".dat");
        }

        /** Les données que l'enregistrement va écrire ; celles relues qui ne sont pas à jour sur le disque sont d'abord marquées. */
        private static Map<String, SavedData> aEcrire(final ServerLevel level, final Map<Path, CompletableFuture<CompoundTag>> surDisque)
        {
            final Map<String, SavedData> out = new LinkedHashMap<>();
            donnees(level).forEach((nom, donnee) -> {
                final CompletableFuture<CompoundTag> lue = surDisque.get(fichier(level, nom));
                if (lue != null && aComparer(donnee) && !aJour(level, donnee, lue))
                {
                    donnee.setDirty();
                }
                if (donnee.isDirty())
                {
                    out.put(nom, donnee);
                }
            });
            return out;
        }

        private static boolean aComparer(final SavedData donnee)
        {
            return !donnee.isDirty() && !ecritAutrement(donnee);
        }

        /** Un fichier absent ou illisible n'est pas à jour. */
        private static boolean aJour(final ServerLevel level, final SavedData donnee, final CompletableFuture<CompoundTag> lue)
        {
            try
            {
                return lue.join().getCompound("data").equals(nbt(level, donnee));
            }
            catch (final RuntimeException e)
            {
                return false;
            }
        }

        /** Décompresser une trentaine de fichiers l'un après l'autre prenait 100 ms de l'arrêt du serveur. */
        private static CompletableFuture<CompoundTag> lireAPart(final Path fichier)
        {
            return CompletableFuture.supplyAsync(() -> {
                try
                {
                    return lire(fichier);
                }
                catch (final IOException e)
                {
                    throw new UncheckedIOException(e);
                }
            }, Util.ioPool());
        }

        /** Une donnée d'un autre mod qui choisit elle-même son format de fichier : seule la date de l'écriture se vérifie. */
        private static boolean ecritAutrement(final SavedData donnee)
        {
            try
            {
                return donnee.getClass().getMethod("save", File.class, HolderLookup.Provider.class).getDeclaringClass() != SavedData.class;
            }
            catch (final NoSuchMethodException e)
            {
                return false;
            }
        }

        private static void relireDonnees(final ServerLevel level, final Map<String, SavedData> modifiees, final long debut, final List<String> echecs)
        {
            final Map<String, CompletableFuture<CompoundTag>> lues = new HashMap<>();
            modifiees.forEach((nom, donnee) -> {
                if (!ecritAutrement(donnee))
                {
                    lues.put(nom, lireAPart(fichier(level, nom)));
                }
            });
            modifiees.forEach((nom, donnee) -> {
                final Path fichier = fichier(level, nom);
                try
                {
                    if (!recent(fichier, debut) || !ecritAutrement(donnee) && !pareil(lues.get(nom).join().getCompound("data"), nbt(level, donnee), () -> nbt(level, donnee)))
                    {
                        echecs.add("data/" + nom + ".dat n'est pas à jour sur le disque");
                    }
                }
                catch (final IOException | RuntimeException e)
                {
                    echecs.add("data/" + nom + ".dat ne se relit pas : " + e);
                }
            });
        }

        private static CompoundTag nbt(final ServerLevel level, final SavedData donnee)
        {
            return donnee.save(new CompoundTag(), level.registryAccess());
        }

        private static CompoundTag lire(final Path fichier) throws IOException
        {
            return NbtIo.readCompressed(fichier, NbtAccounter.unlimitedHeap());
        }

        /** Deux secondes de marge : la date d'un fichier est arrondie sur certains disques. */
        private static boolean recent(final Path fichier, final long debut) throws IOException
        {
            return Files.exists(fichier) && Files.getLastModifiedTime(fichier).toMillis() >= debut - 2000;
        }

        private static void relireJoueur(final ServerPlayer player, final long debut, final List<String> echecs)
        {
            final Path fichier = fichier(player);
            try
            {
                if (!recent(fichier, debut) || !pareil(lire(fichier), player.saveWithoutId(new CompoundTag()), () -> player.saveWithoutId(new CompoundTag())))
                {
                    echecs.add("le joueur " + player.getGameProfile().getName() + " n'est pas à jour sur le disque");
                }
            }
            catch (final IOException | RuntimeException e)
            {
                echecs.add("le joueur " + player.getGameProfile().getName() + " ne se relit pas : " + e);
            }
        }

        private static void relireBatiment(final MinecraftServer server, final Batiment attendu, final List<String> echecs)
        {
            final ServerLevel level = server.getLevel(attendu.dimension());
            final Set<BlockPos> positions = new HashSet<>();
            try
            {
                final ListTag villes = lire(fichier(level, ServerColonySaveData.NAME)).getCompound("data").getCompound("minecolonies").getList("colonies", Tag.TAG_COMPOUND);
                for (final Tag ville : villes)
                {
                    if (((CompoundTag) ville).getInt("id") == attendu.ville())
                    {
                        for (final Tag batiment : ((CompoundTag) ville).getCompound("buildingManager").getList("buildings", Tag.TAG_COMPOUND))
                        {
                            positions.add(BlockPosUtil.read((CompoundTag) batiment, "location"));
                        }
                    }
                }
            }
            catch (final IOException | RuntimeException e)
            {
                echecs.add("la ville " + attendu.ville() + " ne se relit pas : " + e);
                return;
            }
            if (!positions.contains(attendu.present()) || attendu.absent() != null && positions.contains(attendu.absent()))
            {
                echecs.add("la ville " + attendu.ville() + " n'a pas son bâtiment au bon endroit sur le disque");
            }
        }
    }
}
