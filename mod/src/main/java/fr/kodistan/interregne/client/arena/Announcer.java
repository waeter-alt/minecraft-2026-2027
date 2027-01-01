package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.client.arena.match.Annonce;
import fr.kodistan.interregne.client.arena.match.SuiviMatch;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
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
 * The arena's voice and its crowd (mod/docs/mode-pvp.md, 6.1 to 6.3). Reads the events {@link ClientArena} keeps and
 * plays, the moment they come, the private announcer's clip when that sound event exists (everything works without the
 * pack) and the crowd at every kill. What is written on screen is {@link SuiviMatch}'s: no sound waits for it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Announcer
{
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

    /**
     * The voices: one at a time, each as soon as the one before is over. Nothing of the screen holds them back. Pure.
     */
    static final class Voix
    {
        /** Said this long after the kill, a clip would be about another fight. */
        static final long TROP_TARD_MS = 4000;

        private record Dite(String cle, long at)
        {
        }

        private final Deque<Dite> waiting = new ArrayDeque<>();

        void offrir(final String cle, final long now)
        {
            waiting.addLast(new Dite(cle, now));
        }

        /** @param parle a clip is being heard now */
        @Nullable
        String suivante(final long now, final boolean parle)
        {
            waiting.removeIf(dite -> now - dite.at() > TROP_TARD_MS);
            return parle || waiting.isEmpty() ? null : waiting.removeFirst().cle();
        }

        void vider()
        {
            waiting.clear();
        }
    }

    private static final Voix VOIX = new Voix();
    @Nullable
    private static SoundInstance voix;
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
    public static Announcement of(final ArenaEventPayload event, final boolean mine)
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
            // Written by SuiviMatch; no clip for them yet
            case TRAP_KILL, OBJECTIVE, BOUNTY, EVENT, MINUIT -> null;
        };
    }

    /**
     * The crate, and under it what it holds. Nobody's side. No voice yet (no clip for it in the announcer's folders); the
     * announcement's sound is {@link ArenaSounds#AIRDROP_ANNOUNCE}.
     */
    public static Announcement airdrop(final boolean fromGround)
    {
        return new Announcement("interregne.arena.match.announce." + (fromGround ? "crate_rises" : "crate_falls"), null,
          net.minecraft.network.chat.Component.translatable("interregne.arena.match.announce.crate.under").getString(), null, true);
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
        SuiviMatch.tick();
        if (arena == null || mc.player == null)
        {
            VOIX.vider();
            voix = null;
            SEEN.clear();
            entrySeen = 0;
            return;
        }
        if (ClientArena.enteredAtMillis() != entrySeen)
        {
            entrySeen = ClientArena.enteredAtMillis();
            // No entry voice yet: the key waits for Duncan's recordings, one per arena
            voix = play(AnnouncerKeys.entry(arena.arena()), SoundSource.VOICE);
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
            if (announcement != null && announcement.voice() != null)
            {
                VOIX.offrir(announcement.voice(), received.atMillis());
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
        final String next = VOIX.suivante(System.currentTimeMillis(), voix != null && mc.getSoundManager().isActive(voix));
        if (next != null)
        {
            voix = play(next, SoundSource.VOICE);
        }
    }

    /**
     * The listener, or a player of the listener's colony. The colony is told by its color: the client knows every
     * colony's color, and its own player's.
     */
    public static boolean ownSide(final UUID player, final int colony)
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

    /** One of the arena's sounds, for this client alone. */
    public static void son(final SoundEvent sound)
    {
        play(sound.getLocation(), SoundSource.AMBIENT);
    }

    @Nullable
    private static SoundInstance play(final String key, final SoundSource source)
    {
        return play(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, AnnouncerKeys.event(key)), source);
    }

    /** Plays a sound for this client alone, heard the same wherever it stands; nothing when no pack defines it. */
    @Nullable
    private static SoundInstance play(final ResourceLocation id, final SoundSource source)
    {
        final var sounds = Minecraft.getInstance().getSoundManager();
        if (sounds.getSoundEvent(id) == null)
        {
            return null;
        }
        final SoundInstance sound = new SimpleSoundInstance(id, source, 1.0F, 1.0F, SoundInstance.createUnseededRandom(), false, 0,
          SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        sounds.play(sound);
        return sound;
    }

    /**
     * Fake state for the UiShot captures: the events {@link ClientArena} holds now count as heard (no voice, no crowd,
     * no announcement from them), and the screen shows the one given.
     *
     * @param showing   the announcement on screen, null for none
     * @param shownAgo  how long it has been on screen
     * @param waiting   no longer shown: one at a time
     */
    public static void demo(@Nullable final Announcement showing, final long shownAgo, final List<Announcement> waiting)
    {
        SEEN.clear();
        SEEN.addAll(ClientArena.events());
        entrySeen = ClientArena.enteredAtMillis();
        VOIX.vider();
        if (showing == null)
        {
            SuiviMatch.demo((Annonce) null, 0);
        }
        else
        {
            SuiviMatch.demo(showing, shownAgo);
        }
    }
}
