package fr.kodistan.interregne.deplacement;

import net.minecraft.Util;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.Deque;
import java.util.ArrayDeque;
import java.io.File;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Entre la bascule et le journal, le disque ne doit rien recevoir du nouvel état : ni les chunks concernés, ni leurs entités, ni les
 * fichiers de données (conception sans arrêt, § 6). Ce qui est retenu reste « à enregistrer » et part après.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Retenue
{
    /** Le dernier déplacement connu d'un contenu enregistré, à la racine de son NBT. */
    public static final String MARQUE = "interregne_deplacement";
    /** Sans fin : retiré à la main. Un chunk déchargé pendant la retenue perdrait son contenu. */
    private static final TicketType<ChunkPos> TENUE = TicketType.create("interregne_retenue", Comparator.comparingLong(ChunkPos::toLong));

    /** Un fichier que l'enregistrement automatique voulait écrire pendant la retenue. */
    private record Sautee(DimensionDataStorage rangement, String nom, ServerLevel level)
    {
    }

    /** Au-delà, le disque refuse : les autres joueurs ne perdent pas leur enregistrement pour autant. */
    private static final long REPORT_MS = 120_000;
    private static final Deque<Sautee> SAUTEES = new ArrayDeque<>();

    @Nullable
    private static Retenue active;

    private final ServerLevel level;
    private final Set<ChunkPos> chunks = new LinkedHashSet<>();
    private boolean donnees = true;
    private boolean donneesSautees;
    private boolean entitesSautees;
    private final long depuis = Util.getMillis();
    /** Pendant la photo, ce que Minecraft croit écrire arrive ici. */
    @Nullable
    private Map<ChunkPos, CompoundTag> photo;

    private Retenue(final ServerLevel level)
    {
        this.level = level;
    }

    static Retenue ouvrir(final ServerLevel level)
    {
        if (active != null)
        {
            throw new IllegalStateException("un déplacement retient déjà les enregistrements");
        }
        active = new Retenue(level);
        return active;
    }

    void tenir(final ChunkPos chunk)
    {
        if (chunks.add(chunk))
        {
            level.getChunkSource().addRegionTicket(TENUE, chunk, 1, chunk);
        }
    }

    Set<ChunkPos> chunks()
    {
        return chunks;
    }

    /** Le journal est sur le disque : les fichiers de données peuvent partir. */
    void relacherDonnees()
    {
        donnees = false;
        if (donneesSautees)
        {
            level.getServer().getAllLevels().forEach(l -> {
                final DimensionDataStorage rangement = l.getDataStorage();
                final Map<String, SavedData> tous = ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, rangement, "cache");
                tous.forEach((nom, donnee) -> {
                    if (donnee != null && donnee.isDirty())
                    {
                        SAUTEES.add(new Sautee(rangement, nom, l));
                    }
                });
            });
        }
    }

    void relacher()
    {
        chunks.forEach(c -> level.getChunkSource().removeRegionTicket(TENUE, c, 1, c));
        active = null;
    }

    /** Un enregistrement complet est passé sans les entités de ces chunks : ses voisins sont plus récents qu'eux. */
    boolean entitesSautees()
    {
        return entitesSautees;
    }

    /** Pour les tests, et quand un serveur s'arrête sans pouvoir finir. */
    static void oublier()
    {
        if (active != null)
        {
            active.relacher();
        }
    }

    /** Ce que les entités de ces chunks écriraient maintenant ; null pour un chunk sans entité. */
    Map<ChunkPos, CompoundTag> photographier(final java.util.function.Consumer<ChunkPos> enregistrer)
    {
        photo = new HashMap<>();
        try
        {
            chunks.forEach(c -> {
                photo.put(c, null);
                enregistrer.accept(c);
            });
            return photo;
        }
        finally
        {
            photo = null;
        }
    }

    /** Un seul fichier par tick : tous ensemble, c'est la secousse de l'enregistrement automatique. */
    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (active != null && Util.getMillis() - active.depuis < REPORT_MS)
        {
            // L'enregistrement automatique attend la fin : il n'écrirait qu'une partie du monde
            final Integer reste = ObfuscationReflectionHelper.getPrivateValue(MinecraftServer.class, event.getServer(), "ticksUntilAutosave");
            if (reste != null && reste < 3)
            {
                ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, event.getServer(), 3, "ticksUntilAutosave");
            }
        }
        if (SAUTEES.isEmpty() || active != null && active.donnees)
        {
            return;
        }
        final Sautee s = SAUTEES.poll();
        final Map<String, SavedData> tous = ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, s.rangement(), "cache");
        final File dossier = ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, s.rangement(), "dataFolder");
        if (tous.get(s.nom()) instanceof SavedData donnee)
        {
            donnee.save(new File(dossier, s.nom() + ".dat"), s.level().registryAccess());
        }
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        SAUTEES.clear();
    }

    // ---- Appelé par le jeu

    public static boolean chunkRetenu(final Level level, final ChunkPos pos)
    {
        return active != null && active.level == level && active.chunks.contains(pos);
    }

    /** @return vrai si ces entités ne doivent pas être enregistrées */
    public static boolean entitesRetenues(final Level level, final ChunkPos pos)
    {
        if (!chunkRetenu(level, pos) || active.photo != null)
        {
            return false;
        }
        active.entitesSautees = true;
        return true;
    }

    /** @return vrai si la photo l'a pris : rien ne doit partir vers le disque */
    public static boolean photographiees(final Level level, final ChunkPos pos, @Nullable final CompoundTag tag)
    {
        if (!chunkRetenu(level, pos) || active.photo == null)
        {
            return false;
        }
        active.photo.put(pos, tag);
        return true;
    }

    public static boolean donneesRetenues()
    {
        if (active == null || !active.donnees)
        {
            return false;
        }
        active.donneesSautees = true;
        return true;
    }

    /** Le numéro à écrire dans ce qui est enregistré maintenant. */
    public static int marque(@Nullable final MinecraftServer server)
    {
        return server == null ? 0 : DeplacementsData.numero(server);
    }

    @SubscribeEvent
    public static void onSave(final ChunkDataEvent.Save event)
    {
        if (event.getLevel() instanceof ServerLevel level)
        {
            event.getData().putInt(MARQUE, marque(level.getServer()));
        }
    }
}
