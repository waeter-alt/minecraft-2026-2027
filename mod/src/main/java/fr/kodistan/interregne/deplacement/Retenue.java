package fr.kodistan.interregne.deplacement;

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

    @Nullable
    private static Retenue active;

    private final ServerLevel level;
    private final Set<ChunkPos> chunks = new LinkedHashSet<>();
    private boolean donnees = true;
    private boolean donneesSautees;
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
            level.getServer().getAllLevels().forEach(l -> l.getDataStorage().save());
        }
    }

    void relacher()
    {
        chunks.forEach(c -> level.getChunkSource().removeRegionTicket(TENUE, c, 1, c));
        active = null;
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

    // ---- Appelé par le jeu

    public static boolean chunkRetenu(final Level level, final ChunkPos pos)
    {
        return active != null && active.level == level && active.chunks.contains(pos);
    }

    /** @return vrai si ces entités ne doivent pas être enregistrées */
    public static boolean entitesRetenues(final Level level, final ChunkPos pos)
    {
        return chunkRetenu(level, pos) && active.photo == null;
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
