package fr.kodistan.interregne.politics;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The wars between colonies, by colony id. A war is one battle: troops march ({@link Etat#MARCHE}), then fight
 * ({@link Etat#BATAILLE}), and whatever ends the battle ends the war ({@link Guerres}). Also the shields, which outlive
 * the wars.
 */
public final class Wars extends SavedData
{
    private static final String NAME = "interregne_wars";

    public enum Etat
    {
        MARCHE,
        BATAILLE
    }

    /** {@link War#arrivee} of troops that wait for something else than the clock: the player, against his tutorial rival. */
    public static final long SANS_ARRIVEE = -1;

    /**
     * One war.
     *
     * @param declaredAt game time the troops left
     * @param arrivee    game time they reach the defender, the only clock of a march, or {@link #SANS_ARRIVEE}
     * @param influence  what the attacker really paid, given back if the war is called off
     * @param revanche   ticks that were left on the revenge right this war used up, 0 when it was paid instead
     */
    public record War(int attacker, int defender, long declaredAt, Etat etat, long arrivee, long influence, long revanche)
    {
        private long key()
        {
            return Wars.key(attacker, defender);
        }
    }

    private final Map<Long, War> wars = new HashMap<>();
    /** Wars put up by hand, with neither march nor battle: {@link Guerres} does not call them off. Not saved. */
    private final Set<Long> essais = new HashSet<>();
    /** Colonies that just lost a war, to the game time their shield ends: nobody may attack them before. */
    private final Map<Integer, Long> shields = new HashMap<>();
    /** What each war cost so far, for the end-of-war recap: see {@link #record}. */
    private final Map<Long, long[]> stats = new HashMap<>();

    /** Indices into a war's stats. */
    public static final int SENT = 0, LOST = 1, DESTROYED = 2, LOOT = 3, FALLEN = 4, STAT_COUNT = 5;

    public static Wars get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Wars::new, Wars::load, null), NAME);
    }

    private static long key(final int attacker, final int defender)
    {
        return (long) attacker << 32 | defender;
    }

    @Nullable
    public War war(final int attacker, final int defender)
    {
        return wars.get(key(attacker, defender));
    }

    public boolean declaredBy(final int attacker, final int defender)
    {
        return wars.containsKey(key(attacker, defender));
    }

    /**
     * Whether either colony is at war with the other.
     */
    public boolean between(final int a, final int b)
    {
        return declaredBy(a, b) || declaredBy(b, a);
    }

    /** The war between the two, whoever attacks, or null. */
    @Nullable
    public War entre(final int a, final int b)
    {
        final War war = war(a, b);
        return war != null ? war : war(b, a);
    }

    /** A war begins: its troops are on the road until {@code arrivee}. */
    public void ouvrir(final int attacker, final int defender, final long now, final long arrivee, final long influence, final long revanche)
    {
        final long key = key(attacker, defender);
        wars.put(key, new War(attacker, defender, now, Etat.MARCHE, arrivee, influence, revanche));
        essais.remove(key);
        stats.remove(key);
        setDirty();
        fr.kodistan.interregne.admin.AdminJournal.warDeclared(attacker, defender);
    }

    /** A war for the tests and the benches: free, without troops, and left alone until they end it. */
    public void declare(final int attacker, final int defender, final long now)
    {
        ouvrir(attacker, defender, now, SANS_ARRIVEE, 0, 0);
        essais.add(key(attacker, defender));
    }

    boolean essai(final War war)
    {
        return essais.contains(war.key());
    }

    /** The troops reach the defender at this game time. */
    public void arriver(final int attacker, final int defender, final long arrivee)
    {
        wars.computeIfPresent(key(attacker, defender), (k, w) -> new War(w.attacker, w.defender, w.declaredAt, w.etat, arrivee, w.influence, w.revanche));
        setDirty();
    }

    /** The troops are there: the march is over, they fight. */
    public void combattre(final int attacker, final int defender)
    {
        wars.computeIfPresent(key(attacker, defender), (k, w) -> new War(w.attacker, w.defender, w.declaredAt, Etat.BATAILLE, w.arrivee, w.influence, w.revanche));
        setDirty();
    }

    /** Every war, in no particular order. */
    public List<War> all()
    {
        return List.copyOf(wars.values());
    }

    /** Every town under a shield (possibly run out) to the game time it ends. */
    public Map<Integer, Long> shields()
    {
        return Map.copyOf(shields);
    }

    /** Takes the shield off; whether there was one. */
    public boolean unshield(final int colony)
    {
        final boolean had = shields.remove(colony) != null;
        if (had)
        {
            setDirty();
        }
        return had;
    }

    /**
     * The game is paused (admin/Pause): every shield ends {@code dt} ticks later, so the time left stays as it was. Only
     * ever forward: a negative {@code dt} changes nothing. The pause calls the wars off, none has a deadline to move.
     */
    public void slideGameTime(final long dt)
    {
        if (dt <= 0)
        {
            return;
        }
        shields.replaceAll((k, v) -> v + dt);
        setDirty();
    }

    /**
     * Adds the finished battle of this war to its tally: troops sent and lost, buildings destroyed, crowns looted and
     * defenders fallen. Ignored when there is no such war (an assault ended by the war itself).
     */
    public void record(final int attacker, final int defender, final int sent, final int lost, final int destroyed, final long loot, final int fallen)
    {
        final long key = key(attacker, defender);
        if (!wars.containsKey(key))
        {
            return;
        }
        final long[] tally = stats.computeIfAbsent(key, k -> new long[STAT_COUNT]);
        tally[SENT] += sent;
        tally[LOST] += lost;
        tally[DESTROYED] += destroyed;
        tally[LOOT] += loot;
        tally[FALLEN] += fallen;
        setDirty();
    }

    /**
     * A copy of this war's tally (zeros when its battle has not ended).
     */
    public long[] stats(final int attacker, final int defender)
    {
        final long[] tally = stats.get(key(attacker, defender));
        return tally == null ? new long[STAT_COUNT] : tally.clone();
    }

    /**
     * The game time the war began, or -1.
     */
    public long declaredAt(final int attacker, final int defender)
    {
        final War war = war(attacker, defender);
        return war == null ? -1 : war.declaredAt();
    }

    /**
     * Whether any colony attacks this one (march or battle).
     */
    public boolean defending(final int defender)
    {
        return wars.values().stream().anyMatch(w -> w.defender == defender);
    }

    /** Whether this colony attacks another one (march or battle). */
    public boolean attacking(final int attacker)
    {
        return wars.values().stream().anyMatch(w -> w.attacker == attacker);
    }

    public boolean end(final int attacker, final int defender)
    {
        final long key = key(attacker, defender);
        stats.remove(key);
        essais.remove(key);
        final boolean was = wars.remove(key) != null;
        if (was)
        {
            setDirty();
            fr.kodistan.interregne.admin.AdminJournal.warEnded(attacker, defender);
        }
        return was;
    }

    /** No effect: the lock between two assaults is gone with the wars of several assaults. Only EcoPurgeTests still names it. */
    @Deprecated
    public void startLock(final int attacker, final int defender, final long now, final long lockTicks)
    {
    }

    /** Always -1, see {@link #startLock}. */
    @Deprecated
    public int lockHolder(final int defender, final long now)
    {
        return -1;
    }

    /**
     * The colony is gone: every war it waged or suffered ends without winner, its shield and tallies with it.
     *
     * @return the colonies that were at war with it
     */
    public Set<Integer> removeColony(final int colony)
    {
        final Set<Integer> opponents = new HashSet<>();
        for (final War war : all())
        {
            if (war.attacker == colony || war.defender == colony)
            {
                opponents.add(war.attacker == colony ? war.defender : war.attacker);
                end(war.attacker, war.defender);
            }
        }
        if (shields.remove(colony) != null)
        {
            setDirty();
        }
        return opponents;
    }

    /** Every colony id this state mentions, for the purge of colonies that no longer exist. */
    public Set<Integer> colonyIds()
    {
        final Set<Integer> ids = new HashSet<>(shields.keySet());
        for (final War war : wars.values())
        {
            ids.add(war.attacker);
            ids.add(war.defender);
        }
        return ids;
    }

    public void shield(final int colony, final long until)
    {
        shields.put(colony, until);
        setDirty();
    }

    /**
     * Ticks left on the colony's shield, 0 when it has none.
     */
    public long shieldLeft(final int colony, final long now)
    {
        final Long until = shields.get(colony);
        return until == null ? 0 : Math.max(0, until - now);
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final War war : wars.values())
        {
            final CompoundTag each = new CompoundTag();
            each.putInt("attaquante", war.attacker);
            each.putInt("defenseure", war.defender);
            each.putLong("depart", war.declaredAt);
            each.putBoolean("bataille", war.etat == Etat.BATAILLE);
            each.putLong("arrivee", war.arrivee);
            each.putLong("influence", war.influence);
            each.putLong("revanche", war.revanche);
            final long[] tally = stats.get(war.key());
            if (tally != null)
            {
                each.putLongArray("bilan", tally);
            }
            list.add(each);
        }
        tag.put("guerres", list);
        tag.putIntArray("shieldIds", shields.keySet().stream().mapToInt(Integer::intValue).toArray());
        tag.putLongArray("shieldUntil", shields.values().stream().mapToLong(Long::longValue).toArray());
        return tag;
    }

    static Wars load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Wars out = new Wars();
        for (final Tag each : tag.getList("guerres", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) each;
            final War war = new War(t.getInt("attaquante"), t.getInt("defenseure"), t.getLong("depart"), t.getBoolean("bataille") ? Etat.BATAILLE : Etat.MARCHE,
              t.getLong("arrivee"), t.getLong("influence"), t.getLong("revanche"));
            out.wars.put(war.key(), war);
            final long[] tally = t.getLongArray("bilan");
            if (tally.length == STAT_COUNT)
            {
                out.stats.put(war.key(), tally);
            }
        }
        final int[] shieldIds = tag.getIntArray("shieldIds");
        final long[] shieldUntil = tag.getLongArray("shieldUntil");
        for (int i = 0; i < Math.min(shieldIds.length, shieldUntil.length); i++)
        {
            out.shields.put(shieldIds[i], shieldUntil[i]);
        }
        return out;
    }
}
