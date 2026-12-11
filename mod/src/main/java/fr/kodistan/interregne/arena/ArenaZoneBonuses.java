package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bonus a capture gives, as the HUD shows it (docs/oneshot/arenes-retours-2-conception.md, 6.3): every capturable
 * zone pays Influence and a bonus one feels. The gimmicks grant it from their {@code onCapture}; this class only keeps
 * per player which bonus runs until when, and fills the HUD's bonus lines. The effect itself (speed, vision…) stays
 * with the gimmick. The Forge ardente keeps its own provider ({@code FeuGimmick.fillHud}), the Surge as well.
 * <p>
 * Nothing to put back: an entry lapses at its end, and every entry of a player goes at an arena death and at the exit
 * (death hook, which also runs at the exit). The check in {@link #ticksLeft} only covers a player gone some other way.
 */
public final class ArenaZoneBonuses
{
    /** The types: {@code interregne.arena.bonus.<type>}, icon in {@code ItemClientParts.bonusEffect}. */
    public static final String HEART = "coeur_abysses";
    public static final String OVERLOAD = "surcharge";
    public static final String WARMTH = "chaleur";
    public static final String BLESSING = "benediction";
    public static final String FLAME = "flamme";

    private record Entry(int until, int total)
    {
    }

    private static final Map<UUID, Map<String, Entry>> ACTIVE = new ConcurrentHashMap<>();

    static
    {
        ArenaHud.addProvider(ArenaZoneBonuses::fillHud);
        // Registered with the first grant, before any entry exists: the HUD pushes of a death all come before the
        // arena death state, those of the respawn after it, so the lazy check alone never sees the dead player
        ArenaSessions.addDeathHook(ArenaZoneBonuses::clear);
    }

    private ArenaZoneBonuses()
    {
    }

    /** The bonus {@code type} for {@code ticks} from now (a running one starts again), and the HUD told. */
    public static void grant(final ServerPlayer player, final String type, final int ticks)
    {
        grant(player, type, ticks, ticks);
    }

    /**
     * The bonus {@code type} for {@code ticks} from now, its HUD bar drawn as part of {@code total}: a camp's bonus
     * given back after a death runs on with the time it has left.
     */
    public static void grant(final ServerPlayer player, final String type, final int ticks, final int total)
    {
        if (ticks <= 0)
        {
            return;
        }
        ACTIVE.computeIfAbsent(player.getUUID(), id -> new ConcurrentHashMap<>())
          .put(type, new Entry(player.server.getTickCount() + ticks, Math.max(ticks, total)));
        ArenaHud.push(player);
    }

    /** Whether the bonus {@code type} runs for this player now: alive, in an arena, before its end. */
    public static boolean has(final ServerPlayer player, final String type)
    {
        return ticksLeft(player, type) > 0;
    }

    /** The ticks left of the bonus {@code type}, 0 when it does not run (an ended one is forgotten). */
    public static int ticksLeft(final ServerPlayer player, final String type)
    {
        final Map<String, Entry> mine = ACTIVE.get(player.getUUID());
        if (mine == null)
        {
            return 0;
        }
        if (!ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            ACTIVE.remove(player.getUUID());
            return 0;
        }
        final Entry entry = mine.get(type);
        if (entry == null)
        {
            return 0;
        }
        final int left = entry.until() - player.server.getTickCount();
        if (left <= 0)
        {
            mine.remove(type);
            return 0;
        }
        return left;
    }

    /** Every bonus of this player ends now: arena death, exit (death hook), the GameTests. */
    public static void clear(final ServerPlayer player)
    {
        if (ACTIVE.remove(player.getUUID()) != null)
        {
            ArenaHud.push(player);
        }
    }

    /** The HUD provider: one bonus line per running zone bonus, with its time left. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State hud)
    {
        final Map<String, Entry> mine = ACTIVE.get(player.getUUID());
        if (mine == null)
        {
            return;
        }
        for (final Map.Entry<String, Entry> bonus : Map.copyOf(mine).entrySet())
        {
            final int left = ticksLeft(player, bonus.getKey());
            if (left > 0)
            {
                hud.bonuses.add(new ArenaStatePayload.Bonus(bonus.getKey(), left, bonus.getValue().total()));
            }
        }
    }
}
