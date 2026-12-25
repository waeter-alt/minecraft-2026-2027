package fr.kodistan.interregne.tutorial;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the tutorial remembers, per town and per player (overworld saved data). No migration of older saves: nothing is in
 * production, an older file simply starts empty.
 * <ul>
 *     <li>per town (key of the regional treasury, marked with the town's centre so a deleted town's reused id never inherits
 *     a state): actions done once, objectives paid, crates and items waiting for room, out of the tutorial (test tools),
 *     main course done, the objective it moved last;</li>
 *     <li>per player: building windows he opened, tips seen, skipped, end card read, the objective he moved last.</li>
 * </ul>
 * Buildings are never saved here: they are read on the town each time.
 */
public final class TutorialData extends SavedData
{
    public static final String NAME = "interregne_tuto";

    public static final class Colony
    {
        private final String repere;
        private final Set<String> actions = new LinkedHashSet<>();
        private final Set<String> payes = new LinkedHashSet<>();
        private final Map<String, Integer> caissesEnAttente = new LinkedHashMap<>();
        private final Map<String, Integer> objetsEnAttente = new LinkedHashMap<>();
        private boolean horsTuto;
        private boolean fini;
        private String dernierAvance = "";

        private Colony(final String repere)
        {
            this.repere = repere;
        }

        public String repere()
        {
            return repere;
        }

        public Set<String> actions()
        {
            return Collections.unmodifiableSet(actions);
        }

        public Set<String> payes()
        {
            return Collections.unmodifiableSet(payes);
        }

        public Map<String, Integer> caissesEnAttente()
        {
            return Collections.unmodifiableMap(caissesEnAttente);
        }

        public int caissesEnAttenteTotal()
        {
            return caissesEnAttente.values().stream().mapToInt(Integer::intValue).sum();
        }

        public Map<String, Integer> objetsEnAttente()
        {
            return Collections.unmodifiableMap(objetsEnAttente);
        }

        public boolean enAttente()
        {
            return !caissesEnAttente.isEmpty() || !objetsEnAttente.isEmpty();
        }

        public boolean horsTuto()
        {
            return horsTuto;
        }

        public boolean fini()
        {
            return fini;
        }

        public String dernierAvance()
        {
            return dernierAvance;
        }
    }

    public static final class Player
    {
        private final Set<String> ouverts = new LinkedHashSet<>();
        private final Set<String> vus = new LinkedHashSet<>();
        private boolean passe;
        private boolean finLue;
        private String dernierAvance = "";

        public Set<String> ouverts()
        {
            return Collections.unmodifiableSet(ouverts);
        }

        public Set<String> vus()
        {
            return Collections.unmodifiableSet(vus);
        }

        public boolean passe()
        {
            return passe;
        }

        public boolean finLue()
        {
            return finLue;
        }

        public String dernierAvance()
        {
            return dernierAvance;
        }
    }

    /** Tips a player can have seen: a forged packet cannot grow the file without end. */
    static final int MAX_VUS = 256;

    private final Map<String, Colony> colonies = new HashMap<>();
    private final Map<UUID, Player> players = new HashMap<>();

    public static TutorialData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(TutorialData::new, TutorialData::load, null), NAME);
    }

    // --- Towns ---

    @Nullable
    public Colony colonyIfPresent(final String key)
    {
        return colonies.get(key);
    }

    /**
     * The town's entry, a new one when the key is unknown or its mark differs (a reused id).
     */
    public Colony colony(final String key, final String repere)
    {
        final Colony entry = colonies.get(key);
        if (entry != null && entry.repere.equals(repere))
        {
            return entry;
        }
        return reset(key, repere);
    }

    public Colony reset(final String key, final String repere)
    {
        final Colony entry = new Colony(repere);
        colonies.put(key, entry);
        setDirty();
        return entry;
    }

    public void forget(final String key)
    {
        if (colonies.remove(key) != null)
        {
            setDirty();
        }
    }

    public boolean act(final Colony colony, final String actionId)
    {
        return changed(colony.actions.add(actionId));
    }

    /** Takes actions back: the war on the rival was lost, it is to declare again. */
    public boolean desact(final Colony colony, final java.util.Collection<String> actionIds)
    {
        return changed(colony.actions.removeAll(actionIds));
    }

    /**
     * Mark an objective paid. False when it already was: the reward must not be paid twice.
     */
    public boolean pay(final Colony colony, final String objectifId)
    {
        return changed(colony.payes.add(objectifId));
    }

    public void queueCrates(final Colony colony, final String crateId, final int count)
    {
        if (count > 0)
        {
            colony.caissesEnAttente.merge(crateId, count, Integer::sum);
            setDirty();
        }
    }

    public void unqueueCrates(final Colony colony, final String crateId, final int count)
    {
        unqueue(colony.caissesEnAttente, crateId, count);
    }

    public void queueItems(final Colony colony, final String itemId, final int count)
    {
        if (count > 0)
        {
            colony.objetsEnAttente.merge(itemId, count, Integer::sum);
            setDirty();
        }
    }

    public void unqueueItems(final Colony colony, final String itemId, final int count)
    {
        unqueue(colony.objetsEnAttente, itemId, count);
    }

    private void unqueue(final Map<String, Integer> queue, final String id, final int count)
    {
        final Integer left = queue.get(id);
        if (left == null || count <= 0)
        {
            return;
        }
        if (left <= count)
        {
            queue.remove(id);
        }
        else
        {
            queue.put(id, left - count);
        }
        setDirty();
    }

    public void setHorsTuto(final Colony colony, final boolean horsTuto)
    {
        if (colony.horsTuto != horsTuto)
        {
            colony.horsTuto = horsTuto;
            setDirty();
        }
    }

    public boolean setFini(final Colony colony, final boolean fini)
    {
        if (colony.fini == fini)
        {
            return false;
        }
        colony.fini = fini;
        setDirty();
        return true;
    }

    public void setDernierAvance(final Colony colony, final String objectifId)
    {
        if (!colony.dernierAvance.equals(objectifId))
        {
            colony.dernierAvance = objectifId;
            setDirty();
        }
    }

    // --- Players ---

    public Player player(final UUID id)
    {
        return players.computeIfAbsent(id, k -> {
            setDirty();
            return new Player();
        });
    }

    @Nullable
    public Player playerIfPresent(final UUID id)
    {
        return players.get(id);
    }

    public boolean open(final Player player, final String buildingType)
    {
        return changed(player.ouverts.add(buildingType));
    }

    public boolean see(final Player player, final String tipId)
    {
        return player.vus.size() < MAX_VUS && changed(player.vus.add(tipId));
    }

    public void setPasse(final Player player, final boolean passe)
    {
        if (player.passe != passe)
        {
            player.passe = passe;
            setDirty();
        }
    }

    public boolean setFinLue(final Player player, final boolean finLue)
    {
        if (player.finLue == finLue)
        {
            return false;
        }
        player.finLue = finLue;
        setDirty();
        return true;
    }

    public void setDernierAvance(final Player player, final String objectifId)
    {
        if (!player.dernierAvance.equals(objectifId))
        {
            player.dernierAvance = objectifId;
            setDirty();
        }
    }

    /**
     * « Revoir les conseils »: tips seen forgotten, the tutorial shown again. Windows opened stay opened (what is done stays
     * done).
     */
    public void replay(final Player player)
    {
        player.vus.clear();
        player.passe = false;
        setDirty();
    }

    private boolean changed(final boolean changed)
    {
        if (changed)
        {
            setDirty();
        }
        return changed;
    }

    // --- Saving ---

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag list = new CompoundTag();
        colonies.forEach((key, entry) -> {
            final CompoundTag one = new CompoundTag();
            one.putString("repere", entry.repere);
            one.put("actions", strings(entry.actions));
            one.put("payes", strings(entry.payes));
            final CompoundTag crates = new CompoundTag();
            entry.caissesEnAttente.forEach(crates::putInt);
            one.put("caisses", crates);
            final CompoundTag items = new CompoundTag();
            entry.objetsEnAttente.forEach(items::putInt);
            one.put("objets", items);
            one.putBoolean("horsTuto", entry.horsTuto);
            one.putBoolean("fini", entry.fini);
            one.putString("dernier", entry.dernierAvance);
            list.put(key, one);
        });
        tag.put("villes", list);

        final CompoundTag people = new CompoundTag();
        players.forEach((id, entry) -> {
            final CompoundTag one = new CompoundTag();
            one.put("ouverts", strings(entry.ouverts));
            one.put("vus", strings(entry.vus));
            one.putBoolean("passe", entry.passe);
            one.putBoolean("finLue", entry.finLue);
            one.putString("dernier", entry.dernierAvance);
            people.put(id.toString(), one);
        });
        tag.put("joueurs", people);
        return tag;
    }

    public static TutorialData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final TutorialData data = new TutorialData();
        final CompoundTag list = tag.getCompound("villes");
        for (final String key : list.getAllKeys())
        {
            final CompoundTag one = list.getCompound(key);
            final Colony entry = new Colony(one.getString("repere"));
            readStrings(one, "actions", entry.actions);
            readStrings(one, "payes", entry.payes);
            readCounts(one.getCompound("caisses"), entry.caissesEnAttente);
            readCounts(one.getCompound("objets"), entry.objetsEnAttente);
            entry.horsTuto = one.getBoolean("horsTuto");
            entry.fini = one.getBoolean("fini");
            entry.dernierAvance = one.getString("dernier");
            data.colonies.put(key, entry);
        }

        final CompoundTag people = tag.getCompound("joueurs");
        for (final String key : people.getAllKeys())
        {
            final UUID id;
            try
            {
                id = UUID.fromString(key);
            }
            catch (final IllegalArgumentException e)
            {
                continue;
            }
            final CompoundTag one = people.getCompound(key);
            final Player entry = new Player();
            readStrings(one, "ouverts", entry.ouverts);
            readStrings(one, "vus", entry.vus);
            entry.passe = one.getBoolean("passe");
            entry.finLue = one.getBoolean("finLue");
            entry.dernierAvance = one.getString("dernier");
            data.players.put(id, entry);
        }
        return data;
    }

    private static void readCounts(final CompoundTag tag, final Map<String, Integer> into)
    {
        for (final String id : tag.getAllKeys())
        {
            final int count = tag.getInt(id);
            if (count > 0)
            {
                into.put(id, count);
            }
        }
    }

    private static ListTag strings(final Set<String> values)
    {
        final ListTag list = new ListTag();
        values.forEach(v -> list.add(StringTag.valueOf(v)));
        return list;
    }

    private static void readStrings(final CompoundTag tag, final String name, final Set<String> into)
    {
        final ListTag list = tag.getList(name, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++)
        {
            into.add(list.getString(i));
        }
    }
}
