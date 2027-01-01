package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The arena's voice and its crowd (mod/docs/mode-pvp.md, 6.1 to 6.3). Reads the events {@link ClientArena} keeps, turns
 * each into an announcement written in big high on the screen (one at a time, in the order they came), plays
 * the private announcer's clip only when that sound event exists (everything works without the pack), and the crowd at
 * every kill. The text is drawn by {@link ArenaHudLayer}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Announcer
{
    static final long ZOOM_MS = 250;
    static final long HOLD_MS = 2000;
    static final long FADE_MS = 500;
    static final long SHOWN_MS = ZOOM_MS + HOLD_MS + FADE_MS;
    /** The arena's name shown in big at the entry; announcements wait for it. */
    static final long ENTRY_MS = 3000;
    static final long ENTRY_FADE_MS = 600;
    /** Announcements waiting beyond this many: the oldest waiting one is dropped, the screen does not lag a fight behind. */
    static final int MAX_WAITING = 4;

    /**
     * One announcement.
     *
     * @param titleKey  the big line
     * @param streakKey the streak reached by the same kill, written small under a multi-kill, null without one
     * @param who       the killer's name
     * @param voice     the announcer key ({@link AnnouncerKeys}), null for a text alone
     * @param mine      the listener or their colony did it
     */
    public record Announcement(String titleKey, @Nullable String streakKey, String who, @Nullable String voice, boolean mine)
    {
    }

    /** How loud the crowd cheers. */
    enum Crowd
    {
        NONE, KILL, BIG
    }

    /** The announcements in line: one shown, the others waiting, oldest first. */
    static final class Queue
    {
        private final Deque<Announcement> waiting = new ArrayDeque<>();
        @Nullable
        private Announcement current;
        private long startedAt;

        void offer(final Announcement announcement)
        {
            waiting.addLast(announcement);
            while (waiting.size() > MAX_WAITING)
            {
                waiting.removeFirst();
            }
        }

        /**
         * Lets the shown announcement end and starts the next one when its turn has come.
         *
         * @param notBefore nothing starts before this moment (the arena's name is still shown)
         * @return the announcement that starts now, null when none does
         */
        @Nullable
        Announcement advance(final long now, final long notBefore)
        {
            if (current != null && now - startedAt >= SHOWN_MS)
            {
                current = null;
            }
            if (current == null && now >= notBefore && !waiting.isEmpty())
            {
                current = waiting.removeFirst();
                startedAt = now;
                return current;
            }
            return null;
        }

        @Nullable
        Announcement current()
        {
            return current;
        }

        long startedAt()
        {
            return startedAt;
        }

        int waiting()
        {
            return waiting.size();
        }

        void show(final Announcement announcement, final long since)
        {
            current = announcement;
            startedAt = since;
        }

        void clear()
        {
            waiting.clear();
            current = null;
        }
    }

    private static final Queue QUEUE = new Queue();
    private static final Set<ClientArena.Received> SEEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static long entrySeen;

    private Announcer()
    {
    }

    /**
     * What an event announces. The multi-kill wins over the streak when both fall on the same kill: one voice, and the
     * streak is written small under it. A plain kill announces nothing (the kill feed shows it).
     *
     * @param mine the listener or their colony did it (picks the clip's variant)
     */
    @Nullable
    static Announcement of(final ArenaEventPayload event, final boolean mine)
    {
        if (event.kind() == ArenaEventPayload.Kind.AIRDROP)
        {
            return airdrop(ArenaEventPayload.FROM_GROUND.equals(event.victimName()));
        }
        if (event.kind() == ArenaEventPayload.Kind.MINUIT)
        {
            return new Announcement("interregne.arena.match.announce.midnight", null, net.minecraft.network.chat.Component
              .translatable("interregne.arena.match.announce.midnight.under", event.secondsToMidnight()).getString(), null, true);
        }
        if (!event.hasKiller())
        {
            return null;
        }
        return switch (event.kind())
        {
            case FIRST_BLOOD -> new Announcement("interregne.arena.announce.first_blood", null, event.killerName(), AnnouncerKeys.firstBlood(), mine);
            case SHUTDOWN -> new Announcement("interregne.arena.announce.shutdown", null, event.killerName(), AnnouncerKeys.shutdown(), mine);
            // A trap's kill comes as a KILL for the lever's puller first: its TRAP_KILL only changes the feed's icon
            case KILL -> {
                final String multi = multiKey(event.multiKill());
                final String streak = event.streak() >= 3 ? "interregne.arena.announce.streak." + Math.min(event.streak(), 8) : null;
                final String voice = AnnouncerKeys.kill(event.multiKill(), event.streak(), mine);
                if (multi != null)
                {
                    yield new Announcement(multi, streak, event.killerName(), voice, mine);
                }
                yield streak == null ? null : new Announcement(streak, null, event.killerName(), voice, mine);
            }
            case AIRDROP -> airdrop(ArenaEventPayload.FROM_GROUND.equals(event.victimName()));
            // Lots 5 to 8: their banners are drawn by their HUD parts until the announcer gets their clips
            case TRAP_KILL, OBJECTIVE, BOUNTY, EVENT, MINUIT -> null;
        };
    }

    /**
     * « LARGAGE », and under it what it means. Nobody's side: written in gold for everyone. No voice yet (no clip for it
     * in the announcer's folders); the announcement's sound is {@link ArenaSounds#AIRDROP_ANNOUNCE}.
     */
    public static Announcement airdrop(final boolean fromGround)
    {
        return new Announcement("interregne.arena.announce.airdrop", null,
          net.minecraft.network.chat.Component.translatable(fromGround ? "interregne.arena.airdrop.rising" : "interregne.arena.airdrop.incoming").getString(), null, true);
    }

    @Nullable
    static String multiKey(final int multiKill)
    {
        return switch (Math.min(multiKill, 6))
        {
            case 2 -> "interregne.arena.announce.double";
            case 3 -> "interregne.arena.announce.triple";
            case 4 -> "interregne.arena.announce.quadra";
            case 5 -> "interregne.arena.announce.penta";
            case 6 -> "interregne.arena.announce.sextuple";
            default -> null;
        };
    }

    /** The public cheers every kill, paid or not, and longer for a multi-kill or a shutdown. A fall is not a kill. */
    static Crowd crowd(final ArenaEventPayload event)
    {
        if (!event.hasKiller())
        {
            return Crowd.NONE;
        }
        return switch (event.kind())
        {
            case KILL -> event.multiKill() >= 2 ? Crowd.BIG : Crowd.KILL;
            case SHUTDOWN -> Crowd.BIG;
            case TRAP_KILL, FIRST_BLOOD, AIRDROP, OBJECTIVE, BOUNTY, EVENT, MINUIT -> Crowd.NONE;
        };
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final ArenaEnterPayload arena = ClientArena.arena();
        if (arena == null || mc.player == null)
        {
            QUEUE.clear();
            SEEN.clear();
            entrySeen = 0;
            return;
        }
        if (ClientArena.enteredAtMillis() != entrySeen)
        {
            entrySeen = ClientArena.enteredAtMillis();
            // No entry voice yet: the key waits for Duncan's recordings, one per arena
            play(AnnouncerKeys.entry(arena.arena()), SoundSource.VOICE);
        }
        final List<ClientArena.Received> events = ClientArena.events();
        Crowd crowd = Crowd.NONE;
        boolean airdrop = false;
        for (final ClientArena.Received received : events)
        {
            if (!SEEN.add(received))
            {
                continue;
            }
            final ArenaEventPayload payload = received.event();
            airdrop |= payload.kind() == ArenaEventPayload.Kind.AIRDROP;
            final Announcement announcement = of(payload, ownSide(payload.killer(), payload.killerColony()));
            if (announcement != null)
            {
                QUEUE.offer(announcement);
            }
            final Crowd cheer = crowd(payload);
            if (cheer.ordinal() > crowd.ordinal())
            {
                crowd = cheer;
            }
        }
        SEEN.removeIf(seen -> events.stream().noneMatch(kept -> kept == seen));
        // One cheer for what came in together (the kill and its shutdown arrive in the same tick)
        if (crowd != Crowd.NONE)
        {
            play((crowd == Crowd.BIG ? ArenaSounds.CROWD_BIG : ArenaSounds.CROWD_KILL).getLocation(), SoundSource.AMBIENT);
        }
        if (airdrop)
        {
            play(ArenaSounds.AIRDROP_ANNOUNCE.getLocation(), SoundSource.AMBIENT);
        }
        final Announcement started = QUEUE.advance(System.currentTimeMillis(), entrySeen + ENTRY_MS);
        if (started != null && started.voice() != null)
        {
            play(started.voice(), SoundSource.VOICE);
        }
    }

    /** The announcement shown now, null for none. */
    @Nullable
    static Announcement current()
    {
        return QUEUE.current();
    }

    static long currentStartedAt()
    {
        return QUEUE.startedAt();
    }

    /**
     * The listener, or a player of the listener's colony. The colony is told by its color: the client knows every
     * colony's color, and its own player's.
     */
    static boolean ownSide(final UUID player, final int colony)
    {
        final Player self = Minecraft.getInstance().player;
        if (self == null)
        {
            return false;
        }
        if (self.getUUID().equals(player))
        {
            return true;
        }
        final Integer mine = ColonyColors.of(self);
        return colony >= 0 && mine != null && Objects.equals(mine, ColonyColors.ofColony(colony, true));
    }

    private static void play(final String key, final SoundSource source)
    {
        play(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, AnnouncerKeys.event(key)), source);
    }

    /** Plays a sound for this client alone, heard the same wherever it stands; nothing when no pack defines it. */
    private static void play(final ResourceLocation id, final SoundSource source)
    {
        final var sounds = Minecraft.getInstance().getSoundManager();
        if (sounds.getSoundEvent(id) == null)
        {
            return;
        }
        sounds.play(new SimpleSoundInstance(id, source, 1.0F, 1.0F, SoundInstance.createUnseededRandom(), false, 0,
          SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /**
     * Fake state for the UiShot captures: the events {@link ClientArena} holds now count as heard (no voice, no crowd,
     * no announcement from them), and the line is the one given.
     *
     * @param showing   the announcement on screen, null for none
     * @param shownAgo  how long it has been on screen
     */
    public static void demo(@Nullable final Announcement showing, final long shownAgo, final List<Announcement> waiting)
    {
        SEEN.clear();
        SEEN.addAll(ClientArena.events());
        entrySeen = ClientArena.enteredAtMillis();
        QUEUE.clear();
        if (showing != null)
        {
            QUEUE.show(showing, System.currentTimeMillis() - shownAgo);
        }
        waiting.forEach(QUEUE::offer);
    }
}
