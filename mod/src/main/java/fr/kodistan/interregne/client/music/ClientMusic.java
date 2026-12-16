package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.music.Fade;
import fr.kodistan.interregne.music.MusicSource;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.music.TrackPools;
import fr.kodistan.interregne.music.Voice;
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
 *   <li>Mini-game (strongest, while the server says one is under way): its track of the {@code minijeu} pool, played once,
 *   never looped nor restarted: the game lasts as long as the track (see {@code ArcheryGame.duree}).</li>
 *   <li>Arena: its pool, drawn at random like the colony's, with a short pause; empty until the music pack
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
     * Wait before the city theme: none, it starts fading in where the zone starts, three quarters across the south gate's
     * bridge (Duncan, 2026-12-12), not a second and four blocks further on.
     */
    private static final int CITY_FIRST = 0;
    /**
     * Wait before the city theme (or a game's track) is started again should it stop by itself, in ticks (2 s).
     */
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
     * The track the mini-game under way asks for ({@code stand_de_tir}), null when no game is under way.
     */
    @Nullable
    private static String miniGame;
    /**
     * The game under way has started its track: once it ends it is not played again (the game ends with it), until the
     * server announces the next game.
     */
    private static boolean miniJeuJoue;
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

    public static void setMiniGame(final boolean on, final String track)
    {
        miniGame = on ? track : null;
        if (on)
        {
            miniJeuJoue = false;
        }
        if (on && miniGameTrack() == null)
        {
            // Once per game, not per tick: the game goes on in silence
            InterregneMod.LOGGER.warn("Musique de mini-jeu « {} » : la pool {} est vide, partie en silence (./gradlew syncEnv)", track, TrackPools.MINIGAME);
        }
    }

    /**
     * The sound event the mini-game under way plays, null when none is under way or the pool is empty.
     */
    @Nullable
    static String miniGameTrack()
    {
        return miniGame == null ? null : TrackPools.minigameTrack(pool(TrackPools.MINIGAME), miniGame);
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
        final CityZone city = forced == MusicSource.CITY ? CityZone.square(dimension, x, z, 1_000_000) : forced == null ? cityZone : null;
        final boolean colony = forced == MusicSource.COLONY || (forced == null && inColony);
        final boolean arena = forced == MusicSource.ARENE || (forced == null && ClientArena.inArena());
        final MusicSource now = TRACKER.update(city, dimension, x, z, colony, !pool(TrackPools.CITY).isEmpty(), !pool(TrackPools.COLONY).isEmpty(),
          miniGameTrack() != null, arena, !pool(ARENA_POOL).isEmpty());

        if (now != owner)
        {
            // A mini-game's track starts with the game: what it replaces makes room fast, still with a fade
            fadeCurrentOut(now == MusicSource.MINIGAME ? Voice.YIELD_TICKS : Fade.OUT_TICKS);
            owner = now;
            // A game's music starts with the game, the city's at the zone's edge; a colony's after crossing in for good
            gap = switch (now)
            {
                case ARENE -> between(ARENA_GAP_MIN, ARENA_GAP_MAX);
                case CITY -> CITY_FIRST;
                case COLONY -> between(COLONY_FIRST_MIN, COLONY_FIRST_MAX);
                case MINIGAME, SURVIVAL -> 0;
            };
        }
        else if (owner == MusicSource.ARENE && current != null && !currentArena().equals(arenaId))
        {
            fadeCurrentOut(Fade.OUT_TICKS);
            gap = between(ARENA_GAP_MIN, ARENA_GAP_MAX);
        }
        FADING.removeIf(track -> track.isStopped() || (track.poll() > SETTLE_TICKS && !sounds.isActive(track)));
        if (current != null)
        {
            // Never two tracks at once: the new one waits, silent, until the last one has faded out
            current.voice().hold(othersAudible(sounds));
        }
        if (current != null && current.age() > SETTLE_TICKS && !sounds.isActive(current))
        {
            // The track ended (or could not play: no file, slider at zero): the next one comes after a pause
            if (owner == MusicSource.MINIGAME)
            {
                InterregneMod.LOGGER.info("Musique de mini-jeu « {} » finie après {} ticks, pas de relance", miniGame, current.age());
            }
            current = null;
            gap = owner == MusicSource.CITY || owner == MusicSource.MINIGAME ? CITY_RESTART
              : owner == MusicSource.ARENE ? between(ARENA_GAP_MIN, ARENA_GAP_MAX) : between(COLONY_GAP_MIN, COLONY_GAP_MAX);
        }
        if (current == null && owner != MusicSource.SURVIVAL && !(owner == MusicSource.MINIGAME && miniJeuJoue) && gap-- <= 0)
        {
            startTrack(sounds);
        }
    }

    private static void startTrack(final SoundManager sounds)
    {
        final boolean colony = owner == MusicSource.COLONY;
        final boolean arena = owner == MusicSource.ARENE;
        if (owner == MusicSource.ARENE)
        {
            arenaId = currentArena();
        }
        final String track = switch (owner)
        {
            case MINIGAME -> miniGameTrack();
            case CITY -> TrackPools.theme(pool(TrackPools.CITY));
            case ARENE -> TrackPools.arenaTrack(pool(ARENA_POOL), arenaId);
            default -> TrackPools.pick(pool(TrackPools.COLONY), lastColonyTrack, RANDOM::nextInt);
        };
        if (track == null)
        {
            return;
        }
        if (colony)
        {
            lastColonyTrack = track;
        }
        // The theme of the city and the track of an arena loop: a game lasts its track, a colony draws a new one after each
        current = new ZoneMusicInstance(eventId(track), owner == MusicSource.CITY || owner == MusicSource.ARENE, othersAudible(sounds));
        sounds.play(current);
        if (owner == MusicSource.MINIGAME)
        {
            miniJeuJoue = true;
            InterregneMod.LOGGER.info("Musique de mini-jeu « {} » : démarrage", track);
        }
    }

    /**
     * Whether a track fading out is still heard. Only those the sound engine plays: one it skipped (Music slider at zero)
     * never ticks, never fades and would hold the next track for good.
     */
    private static boolean othersAudible(final SoundManager sounds)
    {
        return Voice.mustWait(FADING.stream().filter(sounds::isActive).map(ZoneMusicInstance::voice).toList());
    }

    private static String currentArena()
    {
        final ArenaEnterPayload entered = ClientArena.arena();
        return entered == null ? "" : entered.arena();
    }

    private static void fadeCurrentOut(final int ticks)
    {
        if (current != null)
        {
            current.fadeOut(ticks);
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
        // A game cut short by leaving (or by a server gone) never carries its music into the next world
        miniGame = null;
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
            for (final String name : List.of(ARENA_POOL, TrackPools.CITY, TrackPools.COLONY, TrackPools.CREATIVE, TrackPools.MINIGAME))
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

    // For the debug command and the dev probe (client/dev/MusicProbe)

    /**
     * Every zone track alive, the current one first then those fading out: event, fade level, volume handed to the sound
     * engine, whether it is fading out, whether the engine plays it.
     */
    public static List<String> probeTracks()
    {
        final SoundManager sounds = Minecraft.getInstance().getSoundManager();
        final List<String> out = new ArrayList<>();
        final List<ZoneMusicInstance> all = new ArrayList<>();
        if (current != null)
        {
            all.add(current);
        }
        all.addAll(FADING);
        for (final ZoneMusicInstance t : all)
        {
            out.add(String.format(java.util.Locale.ROOT, "%s\t%.4f\t%.4f\t%s\t%s", t.event(), t.level(), t.rawVolume(), t.isFadingOut() ? "sortie" : t.isHeld() ? "attente" : "entree",
              sounds.isActive(t) ? "joue" : "muette"));
        }
        return out;
    }

    public static boolean probeInCity()
    {
        return TRACKER.inCity();
    }

    public static MusicSource probeOwner()
    {
        return owner;
    }

    @Nullable
    public static CityZone probeZone()
    {
        return cityZone;
    }

    static ZoneTracker tracker()
    {
        return TRACKER;
    }

    /**
     * The imperial city's zone as the server last said it, null in a world without one: the founding rules read it too.
     */
    @Nullable
    public static CityZone cityZone()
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
    static String miniGame()
    {
        return miniGame;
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
