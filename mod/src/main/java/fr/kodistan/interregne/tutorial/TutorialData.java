package fr.kodistan.interregne.tutorial;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Where everyone stands in the tutorial, saved with the world (overworld, like the regional treasuries).
 * <ul>
 *     <li>per colony, keyed like {@code RegionalTreasury.keyOf}: the objectives reached, the steps already rewarded, the
 *     crates and items the warehouse refused, whether the colony is out of the tutorial (test tools), whether its course is done;</li>
 *     <li>per player: his visits, the first-open tutorials he has seen, whether he skipped the tutorial, whether he read
 *     the end message.</li>
 * </ul>
 * MineColonies gives back the id of a deleted colony: each colony entry keeps a mark of the colony's creation, and an entry
 * whose mark no longer matches is reset ({@link #colony(String, String)}). Written on the server thread only.
 */
public final class TutorialData extends SavedData
{
    public static final String NAME = "interregne_tutorial";

    /**
     * One colony's state.
     */
    public static final class Colony
    {
        private String repere;
        private final Set<String> objectifs = new LinkedHashSet<>();
        private final Set<String> recompensees = new LinkedHashSet<>();
        private final Map<String, Integer> caissesEnAttente = new LinkedHashMap<>();
        private final Map<String, Integer> objetsEnAttente = new LinkedHashMap<>();
        private boolean horsTuto;
        private boolean fini;

        private Colony(final String repere)
        {
            this.repere = repere;
        }

        public String repere()
        {
            return repere;
        }

        /**
         * Objectives reached (step ids). Read-only view.
         */
        public Set<String> objectifs()
        {
            return Collections.unmodifiableSet(objectifs);
        }

        public Set<String> recompensees()
        {
            return Collections.unmodifiableSet(recompensees);
        }

        /**
         * Crates waiting for room in the warehouse: crate id ("bois"…) to count. Read-only view.
         */
        public Map<String, Integer> caissesEnAttente()
        {
            return Collections.unmodifiableMap(caissesEnAttente);
        }

        public int caissesEnAttenteTotal()
        {
            return caissesEnAttente.values().stream().mapToInt(Integer::intValue).sum();
        }

        /**
         * Items (registry id to count) waiting for room in the warehouse racks: the warehouse's starting stock when it did
         * not fit. Read-only view.
         */
        public Map<String, Integer> objetsEnAttente()
        {
            return Collections.unmodifiableMap(objetsEnAttente);
        }

        /**
         * Whether anything (crates or items) still waits to be stored.
         */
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
    }

    /**
     * One player's state.
     */
    public static final class Player
    {
        private final Set<String> visites = new LinkedHashSet<>();
        private final Set<String> vus = new LinkedHashSet<>();
        private boolean passe;
        private boolean finLue;

        /**
         * Visits made (step ids). The end message read counts as the visit of {@link Parcours#FIN}. Read-only view.
         */
        public Set<String> visites()
        {
            if (!finLue)
            {
                return Collections.unmodifiableSet(visites);
            }
            final Set<String> all = new LinkedHashSet<>(visites);
            all.add(Parcours.FIN);
            return Collections.unmodifiableSet(all);
        }

        /**
         * First-open tutorials seen ({@link FirstOpen} ids). Read-only view.
         */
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
    }

    private final Map<String, Colony> colonies = new HashMap<>();
    private final Map<UUID, Player> players = new HashMap<>();

    public static TutorialData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(TutorialData::new, TutorialData::load, null), NAME);
    }

    // --- Colonies ---

    /**
     * The colony's entry, without creating it.
     */
    @Nullable
    public Colony colonyIfPresent(final String key)
    {
        return colonies.get(key);
    }

    /**
     * The colony's entry, created on first use. An entry left by another colony under the same id (mark different) is reset.
     *
     * @param repere the colony's creation mark, chosen by the caller (stable for one colony, different for the next one)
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

    /**
     * A fresh entry for a colony just created under this key: nothing is inherited.
     */
    public Colony reset(final String key, final String repere)
    {
        final Colony entry = new Colony(repere);
        colonies.put(key, entry);
        setDirty();
        return entry;
    }

    /**
     * Forget a deleted colony.
     */
    public void forget(final String key)
    {
        if (colonies.remove(key) != null)
        {
            setDirty();
        }
    }

    /**
     * @return true if the objective was not reached yet.
     */
    public boolean reach(final Colony colony, final String stepId)
    {
        return changed(colony.objectifs.add(stepId));
    }

    public boolean reachAll(final Colony colony, final Collection<String> stepIds)
    {
        return changed(colony.objectifs.addAll(stepIds));
    }

    /**
     * Mark a step rewarded for the colony.
     *
     * @return true the first time only: the caller pays the reward then, never again.
     */
    public boolean reward(final Colony colony, final String stepId)
    {
        return changed(colony.recompensees.add(stepId));
    }

    public void queueCrates(final Colony colony, final String crateId, final int count)
    {
        if (count > 0)
        {
            colony.caissesEnAttente.merge(crateId, count, Integer::sum);
            setDirty();
        }
    }

    /**
     * Take crates off the waiting list once stored.
     */
    public void unqueueCrates(final Colony colony, final String crateId, final int count)
    {
        final Integer left = colony.caissesEnAttente.get(crateId);
        if (left == null || count <= 0)
        {
            return;
        }
        if (left <= count)
        {
            colony.caissesEnAttente.remove(crateId);
        }
        else
        {
            colony.caissesEnAttente.put(crateId, left - count);
        }
        setDirty();
    }

    public void queueItems(final Colony colony, final String itemId, final int count)
    {
        if (count > 0)
        {
            colony.objetsEnAttente.merge(itemId, count, Integer::sum);
            setDirty();
        }
    }

    /**
     * Take items off the waiting list once stored (or dropped as unknown).
     */
    public void unqueueItems(final Colony colony, final String itemId, final int count)
    {
        final Integer left = colony.objetsEnAttente.get(itemId);
        if (left == null || count <= 0)
        {
            return;
        }
        if (left <= count)
        {
            colony.objetsEnAttente.remove(itemId);
        }
        else
        {
            colony.objetsEnAttente.put(itemId, left - count);
        }
        setDirty();
    }

    /**
     * A colony made by a test tool: no speed-up, no reward, no message.
     */
    public void setHorsTuto(final Colony colony, final boolean horsTuto)
    {
        if (colony.horsTuto != horsTuto)
        {
            colony.horsTuto = horsTuto;
            setDirty();
        }
    }

    public void setFini(final Colony colony, final boolean fini)
    {
        if (colony.fini != fini)
        {
            colony.fini = fini;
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

    /**
     * @return true if the visit was not made yet.
     */
    public boolean visit(final Player player, final String stepId)
    {
        if (Parcours.FIN.equals(stepId))
        {
            return setFinLue(player, true);
        }
        return changed(player.visites.add(stepId));
    }

    /**
     * @return true the first time this first-open tutorial is seen.
     */
    public boolean see(final Player player, final String firstOpenId)
    {
        return changed(player.vus.add(firstOpenId));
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

    /**
     * "Rejouer les visites guidées": the player's visits and first-open tutorials are forgotten and the tutorial shows
     * again. The colony's objectives stay: nothing is demolished.
     */
    public void replay(final Player player)
    {
        player.visites.clear();
        player.vus.clear();
        player.passe = false;
        player.finLue = false;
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
            one.put("objectifs", strings(entry.objectifs));
            one.put("recompensees", strings(entry.recompensees));
            final CompoundTag crates = new CompoundTag();
            entry.caissesEnAttente.forEach(crates::putInt);
            one.put("caissesEnAttente", crates);
            final CompoundTag items = new CompoundTag();
            entry.objetsEnAttente.forEach(items::putInt);
            one.put("objetsEnAttente", items);
            one.putBoolean("horsTuto", entry.horsTuto);
            one.putBoolean("fini", entry.fini);
            list.put(key, one);
        });
        tag.put("colonies", list);

        final CompoundTag people = new CompoundTag();
        players.forEach((id, entry) -> {
            final CompoundTag one = new CompoundTag();
            one.put("visites", strings(entry.visites));
            one.put("vus", strings(entry.vus));
            one.putBoolean("passe", entry.passe);
            one.putBoolean("fin_lue", entry.finLue);
            people.put(id.toString(), one);
        });
        tag.put("players", people);
        return tag;
    }

    public static TutorialData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final TutorialData data = new TutorialData();
        final CompoundTag list = tag.getCompound("colonies");
        for (final String key : list.getAllKeys())
        {
            final CompoundTag one = list.getCompound(key);
            final Colony entry = new Colony(one.getString("repere"));
            readStrings(one, "objectifs", entry.objectifs);
            readStrings(one, "recompensees", entry.recompensees);
            final CompoundTag crates = one.getCompound("caissesEnAttente");
            for (final String crate : crates.getAllKeys())
            {
                final int count = crates.getInt(crate);
                if (count > 0)
                {
                    entry.caissesEnAttente.put(crate, count);
                }
            }
            final CompoundTag items = one.getCompound("objetsEnAttente");
            for (final String item : items.getAllKeys())
            {
                final int count = items.getInt(item);
                if (count > 0)
                {
                    entry.objetsEnAttente.put(item, count);
                }
            }
            entry.horsTuto = one.getBoolean("horsTuto");
            entry.fini = one.getBoolean("fini");
            data.colonies.put(key, entry);
        }

        final CompoundTag people = tag.getCompound("players");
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
            readStrings(one, "visites", entry.visites);
            readStrings(one, "vus", entry.vus);
            entry.passe = one.getBoolean("passe");
            entry.finLue = one.getBoolean("fin_lue");
            data.players.put(id, entry);
        }
        return data;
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
