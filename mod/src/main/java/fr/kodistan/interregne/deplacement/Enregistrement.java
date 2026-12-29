package fr.kodistan.interregne.deplacement;

import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Tout ce qui suit la bascule, un peu à chaque tick (conception sans arrêt, § 1, étapes 4 à 7) : montrer les blocs aux joueurs,
 * refaire la lumière, photographier les chunks, écrire le journal sur un autre fil, puis les images à leur place.
 */
final class Enregistrement
{
    /** Une case changée dans le vrai monde. */
    record Case(BlockPos pos, BlockState avant, BlockState apres)
    {
    }

    enum Phase
    {
        MONTRER, LUMIERE, IMAGES, ENTITES, JOURNAL, PLACES, COURT, FINI
    }

    /** Un paquet par section et un par coffre : les autres joueurs les reçoivent petit à petit. */
    private static final int SECTIONS_PAR_TICK = 6;
    private static final long REESSAI_MS = 5_000;

    /** Un seul fil : un journal ne double jamais le précédent. */
    private static final ExecutorService DISQUE = Executors.newSingleThreadExecutor(r -> {
        final Thread fil = new Thread(r, "Journal des déplacements");
        fil.setDaemon(true);
        return fil;
    });

    private final ServerLevel level;
    private final Path monde;
    private final Consumer<Phase> temoin;
    private final Deque<List<Case>> sections = new ArrayDeque<>();
    private final List<Case> interets = new ArrayList<>();
    /** Null : essai sans disque. */
    @Nullable
    private final Retenue retenue;
    private final Journal.Contenu intention;
    private final Deque<ChunkPos> aPhotographier = new ArrayDeque<>();
    private final List<Journal.Image> images = new ArrayList<>();

    private Phase phase = Phase.MONTRER;
    @Nullable
    private CompletableFuture<?> attendu;
    private long pasAvant;

    Enregistrement(final ServerLevel level, final Collection<Case> cases, final BlockPos dabord, @Nullable final Retenue retenue, final Journal.Contenu intention,
      final Consumer<Phase> temoin)
    {
        this.level = level;
        this.retenue = retenue;
        this.intention = intention;
        this.temoin = temoin;
        monde = level.getServer().getWorldPath(LevelResource.ROOT).normalize();
        final Map<SectionPos, List<Case>> parSection = new LinkedHashMap<>();
        for (final Case c : cases)
        {
            parSection.computeIfAbsent(SectionPos.of(c.pos()), s -> new ArrayList<>()).add(c);
            if (!PoiTypes.forState(c.avant()).equals(PoiTypes.forState(c.apres())))
            {
                interets.add(c);
            }
        }
        final SectionPos centre = SectionPos.of(dabord);
        parSection.entrySet().stream().sorted(java.util.Comparator.comparingDouble(e -> e.getKey().distSqr(centre))).forEach(e -> sections.add(e.getValue()));
    }

    static <T> CompletableFuture<T> surLeDisque(final Callable<T> action)
    {
        return CompletableFuture.supplyAsync(() -> {
            try
            {
                return action.call();
            }
            catch (final Exception e)
            {
                throw new CompletionException(e);
            }
        }, DISQUE);
    }

    Phase phase()
    {
        return phase;
    }

    /** Un peu de travail. @return vrai quand tout est écrit */
    boolean avancer(final long budgetNs)
    {
        final long fin = System.nanoTime() + budgetNs;
        int montrees = 0;
        while (phase != Phase.FINI)
        {
            if (attendu != null)
            {
                if (!attendu.isDone())
                {
                    level.getChunkSource().getLightEngine().tryScheduleUpdate();
                    return false;
                }
                final boolean rate = attendu.isCompletedExceptionally();
                if (rate && phase == Phase.PLACES)
                {
                    InterregneMod.LOGGER.error("Déplacement {} : un fichier du monde ne s'écrit pas, nouvel essai ; le journal garde tout en attendant",
                      intention.numero(), attendu.exceptionNow());
                    attendu = null;
                    phase = Phase.JOURNAL;
                    pasAvant = Util.getMillis() + REESSAI_MS;
                    return false;
                }
                attendu.join();
                attendu = null;
            }
            if (phase == Phase.MONTRER && montrees++ >= SECTIONS_PAR_TICK || System.nanoTime() > fin)
            {
                return false;
            }
            if (Util.getMillis() < pasAvant)
            {
                return false;
            }
            final Phase avant = phase;
            unPas();
            if (phase != avant)
            {
                temoin.accept(avant);
                if (phase == Phase.ENTITES)
                {
                    // Les entités partent d'un seul coup : leur tick à elles
                    return false;
                }
            }
        }
        return true;
    }

    /** Jusqu'au bout, en attendant le disque : pour les tests. */
    void finir()
    {
        finir(Long.MAX_VALUE / 4);
    }

    /** À l'arrêt du serveur. @return faux si le disque n'a pas tout pris à temps */
    boolean finir(final long limiteMs)
    {
        final long debut = Util.getMillis();
        while (!avancerSansCompter())
        {
            if (Util.getMillis() - debut > limiteMs)
            {
                return false;
            }
            try
            {
                Thread.sleep(1);
            }
            catch (final InterruptedException e)
            {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return true;
    }

    private boolean avancerSansCompter()
    {
        return avancer(Long.MAX_VALUE / 4);
    }

    private void unPas()
    {
        switch (phase)
        {
            case MONTRER ->
            {
                if (sections.isEmpty())
                {
                    attendu = lumiere();
                    phase = Phase.LUMIERE;
                    return;
                }
                montrer(sections.poll());
            }
            case LUMIERE ->
            {
                if (retenue == null)
                {
                    interets.forEach(c -> level.onBlockStateChange(c.pos(), c.avant(), c.apres()));
                    phase = Phase.FINI;
                    return;
                }
                retenue.chunks().forEach(c -> level.getChunk(c.x, c.z).setLightCorrect(true));
                aPhotographier.addAll(retenue.chunks());
                phase = Phase.IMAGES;
            }
            case IMAGES ->
            {
                if (aPhotographier.isEmpty())
                {
                    phase = Phase.ENTITES;
                    return;
                }
                final LevelChunk chunk = level.getChunk(aPhotographier.peek().x, aPhotographier.peek().z);
                final CompoundTag nbt = ChunkSerializer.write(level, chunk);
                NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, level, nbt));
                images.add(new Journal.Image(Journal.Famille.BLOCS, chunk.getPos(), nbt));
                // Le jeu les refait depuis les blocs quand il n'en trouve pas
                images.add(new Journal.Image(Journal.Famille.INTERETS, chunk.getPos(), null));
                aPhotographier.poll();
            }
            case ENTITES ->
            {
                retenue.photographier(this::enregistrerEntites).forEach((pos, nbt) -> images.add(new Journal.Image(Journal.Famille.ENTITES, pos, nbt)));
                attendu = journal(Journal.Etat.COMPLET, List.copyOf(images));
                phase = Phase.JOURNAL;
            }
            case JOURNAL ->
            {
                retenue.relacherDonnees();
                attendu = places();
                phase = Phase.PLACES;
            }
            case PLACES ->
            {
                images.clear();
                attendu = journal(Journal.Etat.COURT, List.of());
                phase = Phase.COURT;
            }
            case COURT ->
            {
                // Pas avant : jusque-là une coupure recopie les images, et un chunk vidé entre-temps retrouverait ses entités
                final List<ChunkPos> tenus = List.copyOf(retenue.chunks());
                final boolean enRetard = retenue.entitesSautees();
                retenue.relacher();
                if (enRetard)
                {
                    tenus.forEach(this::enregistrerEntites);
                }
                RetraitJournal.attendre(intention.devenu(Journal.Etat.COURT, List.of()));
                phase = Phase.FINI;
            }
            default -> throw new IllegalStateException(phase.name());
        }
    }

    private void montrer(final List<Case> cases)
    {
        for (final Case c : cases)
        {
            if (LightEngine.hasDifferentLightProperties(level, c.pos(), c.avant(), c.apres()))
            {
                final LevelChunk chunk = level.getChunkAt(c.pos());
                chunk.getSkyLightSources().update(chunk, c.pos().getX() & 15, c.pos().getY(), c.pos().getZ() & 15);
                level.getChunkSource().getLightEngine().checkBlock(c.pos());
            }
            level.getChunkSource().blockChanged(c.pos());
        }
    }

    private CompletableFuture<?> lumiere()
    {
        final Collection<ChunkPos> chunks = retenue == null ? List.of() : retenue.chunks();
        return CompletableFuture.allOf(chunks.stream().map(c -> level.getChunkSource().getLightEngine().waitForPendingTasks(c.x, c.z)).toArray(CompletableFuture[]::new));
    }

    /** Recommence tant que le disque refuse : en attendant, tout y est encore à l'ancienne place. */
    private CompletableFuture<?> journal(final Journal.Etat etat, final List<Journal.Image> avec)
    {
        return surLeDisque(() -> {
            for (int essai = 1; ; essai++)
            {
                try
                {
                    Journal.poser(monde, intention.devenu(etat, avec));
                    return null;
                }
                catch (final java.io.IOException e)
                {
                    InterregneMod.LOGGER.error("Déplacement : journal {} impossible à écrire, essai {} ; les chunks autour du bâtiment ne s'enregistrent pas en attendant",
                      intention.numero(), essai, e);
                    Thread.sleep(REESSAI_MS);
                }
            }
        });
    }

    /** Les images à leur place, par les fils de Minecraft : ce qu'un chunk enregistrera ensuite passera après. */
    private CompletableFuture<?> places()
    {
        final SimpleRegionStorage entites = ObfuscationReflectionHelper.getPrivateValue(EntityStorage.class, disqueEntites(), "simpleRegionStorage");
        final List<CompletableFuture<?>> ecrits = new ArrayList<>();
        for (final Journal.Image image : images)
        {
            if (image.famille() == Journal.Famille.BLOCS)
            {
                ecrits.add(level.getChunkSource().chunkMap.write(image.pos(), image.nbt()));
            }
            else if (image.famille() == Journal.Famille.ENTITES)
            {
                ecrits.add(entites.write(image.pos(), image.nbt()));
            }
        }
        // Un lit a pu être cassé depuis la bascule
        interets.forEach(c -> level.onBlockStateChange(c.pos(), c.avant(), level.getBlockState(c.pos())));
        interets.clear();
        retenue.chunks().forEach(level.getPoiManager()::flush);
        final SimpleRegionStorage lieux = ObfuscationReflectionHelper.getPrivateValue(SectionStorage.class, level.getPoiManager(), "simpleRegionStorage");
        ecrits.add(((IOWorker) level.getChunkSource().chunkMap.chunkScanner()).synchronize(true));
        ecrits.add(entites.synchronize(true));
        ecrits.add(lieux.synchronize(true));
        return CompletableFuture.allOf(ecrits.toArray(CompletableFuture[]::new));
    }

    /** Avant de couper un serveur dont le disque refuse la fin d'un déplacement : tout le reste du monde, si le disque le prend. */
    static void enregistrerLeReste(final MinecraftServer server, final long limiteMs)
    {
        try
        {
            server.getPlayerList().saveAll();
            server.saveAllChunks(true, false, true);
            final List<CompletableFuture<?>> ecrits = new ArrayList<>();
            for (final ServerLevel l : server.getAllLevels())
            {
                ecrits.add(((IOWorker) l.getChunkSource().chunkMap.chunkScanner()).synchronize(true));
                final SimpleRegionStorage entites = ObfuscationReflectionHelper.getPrivateValue(EntityStorage.class, disqueEntites(l), "simpleRegionStorage");
                ecrits.add(entites.synchronize(true));
            }
            CompletableFuture.allOf(ecrits.toArray(CompletableFuture[]::new)).get(limiteMs, TimeUnit.MILLISECONDS);
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.error("Le reste du monde n'a pas pu être enregistré avant l'arrêt", e);
        }
    }

    private PersistentEntitySectionManager<Entity> gestion()
    {
        return gestion(level);
    }

    private static PersistentEntitySectionManager<Entity> gestion(final ServerLevel level)
    {
        return ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
    }

    private EntityStorage disqueEntites()
    {
        return disqueEntites(level);
    }

    private static EntityStorage disqueEntites(final ServerLevel level)
    {
        return ObfuscationReflectionHelper.getPrivateValue(PersistentEntitySectionManager.class, gestion(level), "permanentStorage");
    }

    private void enregistrerEntites(final ChunkPos chunk)
    {
        try
        {
            final Method m = ObfuscationReflectionHelper.findMethod(PersistentEntitySectionManager.class, "storeChunkSections", long.class, Consumer.class);
            if (!(boolean) m.invoke(gestion(), chunk.toLong(), (Consumer<Entity>) e -> { }))
            {
                throw new IllegalStateException("entités pas encore chargées en " + chunk);
            }
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
