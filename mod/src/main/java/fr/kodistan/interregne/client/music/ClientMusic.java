package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.music.MusicSource;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.music.TrackPools;
import fr.kodistan.interregne.music.ZoneTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The music of the imperial city, of the colonies and of survival, played on this client. See {@code mod/docs/musiques.md}.
 * <ul>
 *   <li>Arena (strongest): its pool, drawn at random like the colony's, with a short pause; empty until the music pack
 *   has arena tracks, and then Minecraft's own music plays.</li>
 *   <li>City: its theme, looped, fades in over everything else; Minecraft's own music is held silent.</li>
 *   <li>Colony: its pool, tracks drawn at random (never the same twice in a row), a pause between two tracks.</li>
 *   <li>Survival (weakest): Minecraft's own choice, with the creative tracks drawn in now and then.</li>
 * </ul>
 * The player's "Musique" slider governs all three: everything is played in the MUSIC sound category.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientMusic
{
    /**
     * Share of the survival tracks that come from the creative pool: about its weight in a pool of Minecraft's own
     * tracks plus the six creative ones.
     */
    private static final double CREATIVE_SHARE = 0.25;
    /**
     * Pause between two colony tracks, in ticks (15 to 45 s): a colony has more music than the wild, but not wall to wall.
     */
    private static final int COLONY_GAP_MIN = 300;
    private static final int COLONY_GAP_MAX = 900;
    /**
     * Wait before the first colony track, in ticks (2 to 6 s), so crossing a border does not start a song.
     */
    private static final int COLONY_FIRST_MIN = 40;
    private static final int COLONY_FIRST_MAX = 120;
    /**
     * Wait before the city theme, in ticks (1 s), and before it is restarted should it stop by itself.
     */
    private static final int CITY_FIRST = 20;
    private static final int CITY_RESTART = 40;
    /**
     * Pool of the arenas, as the music pack names it (music.arene.*).
     */
    static final String ARENA_POOL = "arene";
    /**
     * Wait before the arena track, and before it is restarted should it stop (1 to 4 s).
     */
    private static final int ARENA_GAP_MIN = 20;
    private static final int ARENA_GAP_MAX = 80;
    /**
     * A new track needs a few ticks before the sound engine reports it as playing.
     */
    private static final int SETTLE_TICKS = 5;

    private static final RandomSource RANDOM = RandomSource.create();
    private static final ZoneTracker TRACKER = new ZoneTracker();

    @Nullable
    private static CityZone cityZone;
    private static boolean inColony;
    private static String colonyName = "";
    /**
     * Debug: pretend to be in this source's zone ({@code /musique forcer}), null for the real position.
     */
    @Nullable
    private static MusicSource forced;

    @Nullable
    private static ZoneMusicInstance current;
    private static final List<ZoneMusicInstance> FADING = new ArrayList<>();
    private static MusicSource owner = MusicSource.SURVIVAL;
    private static int gap;
    @Nullable
    private static String lastColonyTrack;
    @Nullable
    /**
     * The arena whose track plays, to change track should the player move to another arena directly.
     */
    private static String arenaId;

    /**
     * What the survival mix decided for the next track: set once per track, so Minecraft's per-tick question
     * always gets the same answer. Null with {@link #decided} true means "leave Minecraft's own choice".
     */
    @Nullable
    private static Music pending;
    private static boolean decided;
    @Nullable
    private static String lastCreative;

    @Nullable
    private static Map<String, List<String>> pools;

    private ClientMusic()
    {
    }

    // Server says

    public static void setCityZone(@Nullable final CityZone zone)
    {
        cityZone = zone;
    }

    public static void setColony(final boolean in, final String name)
    {
        inColony = in;
        colonyName = name;
    }

    // Minecraft's own music

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onSelectMusic(final SelectMusicEvent event)
    {
        if (TRACKER.silencesVanilla())
        {
            decided = false;
            event.overrideMusic(null);
            return;
        }
        final Music original = event.getOriginalMusic();
        final ResourceLocation id = original.getEvent().value().getLocation();
        final List<String> creative = pool(TrackPools.CREATIVE);
        if (!id.getNamespace().equals("minecraft") || !TrackPools.creativeMixesInto(id.getPath()) || creative.isEmpty() || event.getPlayingMusic() != null)
        {
            // Something is playing, or this moment is not for the mix: the next time Minecraft starts a track, draw again
            decided = false;
            return;
        }
        if (!decided)
        {
            decided = true;
            pending = null;
            if (RANDOM.nextDouble() < CREATIVE_SHARE)
            {
                final String track = TrackPools.pick(creative, lastCreative, RANDOM::nextInt);
                lastCreative = track;
                pending = new Music(Holder.direct(SoundEvent.createVariableRangeEvent(eventId(track))), original.getMinDelay(), original.getMaxDelay(), false);
            }
        }
        if (pending != null)
        {
            event.setMusic(pending);
        }
    }

    // Zones

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
        {
            clearPlayback();
            return;
        }
        if (mc.isPaused())
        {
            return;
        }
        final SoundManager sounds = mc.getSoundManager();
        final String dimension = mc.level.dimension().location().toString();
        final double x = mc.player.getX();
        final double z = mc.player.getZ();
        final CityZone city = forced == MusicSource.CITY ? new CityZone(dimension, (int) x, (int) z, 1_000_000) : forced == null ? cityZone : null;
        final boolean colony = forced == MusicSource.COLONY || (forced == null && inColony);
        final boolean arena = forced == MusicSource.ARENE || (forced == null && ClientArena.inArena());
        final MusicSource now = TRACKER.update(city, dimension, x, z, colony, !pool(TrackPools.CITY).isEmpty(), !pool(TrackPools.COLONY).isEmpty(),
          arena, !pool(ARENA_POOL).isEmpty());

        if (now != owner)
        {
            fadeCurrentOut();
            owner = now;
            gap = switch (now)
            {
                case ARENE -> between(ARENA_GAP_MIN, ARENA_GAP_MAX);
                case CITY -> CITY_FIRST;
                case COLONY -> between(COLONY_FIRST_MIN, COLONY_FIRST_MAX);
                case SURVIVAL -> 0;
            };
        }
        else if (owner == MusicSource.ARENE && current != null && !currentArena().equals(arenaId))
        {
            fadeCurrentOut();
            gap = between(ARENA_GAP_MIN, ARENA_GAP_MAX);
        }
        FADING.removeIf(track -> track.isStopped() || (track.age() > SETTLE_TICKS && !sounds.isActive(track)));
        if (current != null && current.age() > SETTLE_TICKS && !sounds.isActive(current))
        {
            // The track ended (or could not play: no file, slider at zero): the next one comes after a pause
            current = null;
            gap = owner == MusicSource.CITY ? CITY_RESTART : owner == MusicSource.ARENE ? between(ARENA_GAP_MIN, ARENA_GAP_MAX) : between(COLONY_GAP_MIN, COLONY_GAP_MAX);
        }
        if (current == null && owner != MusicSource.SURVIVAL && gap-- <= 0)
        {
            startTrack(sounds);
        }
    }

    private static void startTrack(final SoundManager sounds)
    {
        final boolean city = owner == MusicSource.CITY;
        final boolean arena = owner == MusicSource.ARENE;
        final List<String> pool = pool(city ? TrackPools.CITY : arena ? ARENA_POOL : TrackPools.COLONY);
        if (arena)
        {
            arenaId = currentArena();
        }
        final String track = city ? TrackPools.theme(pool) : arena ? TrackPools.arenaTrack(pool, arenaId) : TrackPools.pick(pool, lastColonyTrack, RANDOM::nextInt);
        if (track == null)
        {
            return;
        }
        if (!city && !arena)
        {
            lastColonyTrack = track;
        }
        current = new ZoneMusicInstance(eventId(track), city || arena);
        sounds.play(current);
    }

    private static String currentArena()
    {
        final ArenaEnterPayload entered = ClientArena.arena();
        return entered == null ? "" : entered.arena();
    }

    private static void fadeCurrentOut()
    {
        if (current != null)
        {
            current.fadeOut();
            FADING.add(current);
            current = null;
        }
    }

    /**
     * Stops everything that plays and forgets where the player was (leaving a world, or no world yet).
     */
    private static void clearPlayback()
    {
        if (current != null)
        {
            current.cut();
            current = null;
        }
        FADING.forEach(ZoneMusicInstance::cut);
        FADING.clear();
        TRACKER.reset();
        owner = MusicSource.SURVIVAL;
        decided = false;
        pending = null;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        clearPlayback();
        cityZone = null;
        inColony = false;
        colonyName = "";
        forced = null;
    }

    // Pools

    /**
     * Called when resources reload: the tracks of a pool may have changed (a resource pack came or went).
     */
    static void forgetPools()
    {
        pools = null;
    }

    /**
     * The tracks of a pool (sound event paths), read from the mod's sound events once per resource load.
     */
    static List<String> pool(final String pool)
    {
        if (pools == null)
        {
            final List<String> paths = new ArrayList<>();
            for (final ResourceLocation id : Minecraft.getInstance().getSoundManager().getAvailableSounds())
            {
                if (id.getNamespace().equals(InterregneMod.MODID))
                {
                    paths.add(id.getPath());
                }
            }
            final Map<String, List<String>> built = new HashMap<>();
            for (final String name : List.of(ARENA_POOL, TrackPools.CITY, TrackPools.COLONY, TrackPools.CREATIVE))
            {
                built.put(name, TrackPools.tracks(paths, name));
            }
            pools = built;
        }
        return pools.getOrDefault(pool, List.of());
    }

    private static ResourceLocation eventId(final String path)
    {
        return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, path);
    }

    private static int between(final int min, final int max)
    {
        return min + RANDOM.nextInt(max - min + 1);
    }

    // For the debug command

    static ZoneTracker tracker()
    {
        return TRACKER;
    }

    @Nullable
    static CityZone cityZone()
    {
        return cityZone;
    }

    static boolean inColony()
    {
        return inColony;
    }

    static String colonyName()
    {
        return colonyName;
    }

    @Nullable
    static MusicSource forced()
    {
        return forced;
    }

    static void force(@Nullable final MusicSource source)
    {
        forced = source;
    }

    static MusicSource owner()
    {
        return owner;
    }

    @Nullable
    static ZoneMusicInstance current()
    {
        return current;
    }

    static int gap()
    {
        return gap;
    }

    @Nullable
    static Music pending()
    {
        return pending;
    }

    static boolean decided()
    {
        return decided;
    }
}
