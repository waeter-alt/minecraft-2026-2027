package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The guards a colony bought, by citizen: their kind and troop level. They stay out of the population count, and their
 * model and level come from here. An entry whose citizen died (or whose id went to someone else) is dropped when read.
 */
public final class GarrisonRoster extends SavedData
{
    private static final String NAME = "interregne_garrison";

    public record Guard(UUID uuid, int kind, int level)
    {
    }

    /**
     * A bought guard away at war (see {@link Garrison#depart}): it is no longer a citizen, only this says it must come back.
     * Kept in the same file as the roster, so the guard leaving the roster and entering the campaign are saved together.
     */
    public record Campaigner(int citizen, UUID uuid, int kind, int level)
    {
    }

    private final Map<Integer, Map<Integer, Guard>> colonies = new HashMap<>();

    /** Guards at war, by colony: on the road, in an assault, or on their way back. */
    private final Map<Integer, List<Campaigner>> campaigns = new HashMap<>();

    /**
     * Guards that were at war when the server last went down without bringing them home (a crash): sent back to their
     * garrison a little after the start ({@link Garrison#bringBackStranded}).
     */
    private final Map<Integer, List<Campaigner>> stranded = new HashMap<>();

    public static GarrisonRoster get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(GarrisonRoster::new, GarrisonRoster::load, null), NAME);
    }

    @Nullable
    public static GarrisonRoster current()
    {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : get(server);
    }

    public void add(final IColony colony, final ICitizenData citizen, final int kind, final int level)
    {
        colonies.computeIfAbsent(colony.getID(), k -> new HashMap<>()).put(citizen.getId(), new Guard(citizen.getUUID(), kind, level));
        setDirty();
    }

    public void setLevel(final IColony colony, final ICitizenData citizen, final int level)
    {
        final Guard guard = of(colony, citizen);
        if (guard != null && guard.level() != level)
        {
            colonies.get(colony.getID()).put(citizen.getId(), new Guard(guard.uuid(), guard.kind(), level));
            setDirty();
        }
    }

    public void remove(final IColony colony, final ICitizenData citizen)
    {
        final Map<Integer, Guard> guards = colonies.get(colony.getID());
        if (guards != null && guards.remove(citizen.getId()) != null)
        {
            setDirty();
        }
    }

    /** This guard leaves the roster for a war. */
    public void leave(final IColony colony, final int citizen, final Guard guard)
    {
        final Map<Integer, Guard> guards = colonies.get(colony.getID());
        if (guards != null)
        {
            guards.remove(citizen);
        }
        campaigns.computeIfAbsent(colony.getID(), k -> new ArrayList<>()).add(new Campaigner(citizen, guard.uuid(), guard.kind(), guard.level()));
        setDirty();
    }

    /**
     * One guard of this kind and level is done with the war: home again, or fallen. The soldiers of one colony are
     * interchangeable once out (the war only keeps their kind and level): a guard of the same level is forgotten first.
     */
    public void settle(final int colony, final int kind, final int level)
    {
        final List<Campaigner> out = campaigns.get(colony);
        if (out == null)
        {
            return;
        }
        Campaigner match = null;
        for (final Campaigner campaigner : out)
        {
            if (campaigner.kind() == kind && (match == null || campaigner.level() == level && match.level() != level))
            {
                match = campaigner;
            }
        }
        if (match != null)
        {
            out.remove(match);
            if (out.isEmpty())
            {
                campaigns.remove(colony);
            }
            setDirty();
        }
    }

    /** Guards of this colony at war right now. */
    public int atWar(final int colony)
    {
        final List<Campaigner> out = campaigns.get(colony);
        return out == null ? 0 : out.size();
    }

    /** The colony is gone: its guards at war have nowhere to come back to. */
    public void forgetCampaigns(final int colony)
    {
        if (campaigns.remove(colony) != null | stranded.remove(colony) != null)
        {
            setDirty();
        }
    }

    /**
     * At server start: nothing of the last run is on the road any more, so every guard still at war was cut off by a crash.
     */
    void strandCampaigns()
    {
        if (campaigns.isEmpty())
        {
            return;
        }
        campaigns.forEach((colony, out) -> stranded.computeIfAbsent(colony, k -> new ArrayList<>()).addAll(out));
        campaigns.clear();
        setDirty();
    }

    /** The guards cut off by a crash, taken out of the record (the caller brings them back). */
    Map<Integer, List<Campaigner>> takeStranded()
    {
        final Map<Integer, List<Campaigner>> taken = new HashMap<>(stranded);
        if (!stranded.isEmpty())
        {
            stranded.clear();
            setDirty();
        }
        return taken;
    }

    /** Bought guards of this colony, by citizen id (entries of dead citizens are pruned first). */
    public Map<Integer, Guard> guardsOf(final IColony colony)
    {
        count(colony);
        final Map<Integer, Guard> guards = colonies.get(colony.getID());
        return guards == null ? Map.of() : new HashMap<>(guards);
    }

    @Nullable
    public Guard of(final IColony colony, final ICitizenData citizen)
    {
        final Map<Integer, Guard> guards = colonies.get(colony.getID());
        final Guard guard = guards == null ? null : guards.get(citizen.getId());
        return guard != null && guard.uuid().equals(citizen.getUUID()) ? guard : null;
    }

    /**
     * Bought guards still alive in this colony.
     */
    public int count(final IColony colony)
    {
        final Map<Integer, Guard> guards = colonies.get(colony.getID());
        if (guards == null)
        {
            return 0;
        }
        final Iterator<Map.Entry<Integer, Guard>> it = guards.entrySet().iterator();
        while (it.hasNext())
        {
            final Map.Entry<Integer, Guard> entry = it.next();
            final ICitizenData citizen = colony.getCitizenManager().getCivilian(entry.getKey());
            if (citizen == null || !citizen.getUUID().equals(entry.getValue().uuid()))
            {
                it.remove();
                setDirty();
            }
        }
        return guards.size();
    }

    /**
     * Bought guards of this colony, for the population checks; 0 on the client or without a server.
     */
    public static int countIn(final IColony colony)
    {
        if (colony.getWorld() == null || colony.getWorld().isClientSide)
        {
            return 0;
        }
        final GarrisonRoster roster = current();
        return roster == null ? 0 : roster.count(colony);
    }

    /** A deleted colony's bought guards are forgotten: a town founded under the same id has none. */
    public void forget(final int colony)
    {
        if (colonies.remove(colony) != null)
        {
            setDirty();
        }
    }

    /** The colonies with bought guards on record. */
    public java.util.Set<Integer> colonyIds()
    {
        return new java.util.HashSet<>(colonies.keySet());
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        colonies.forEach((colony, guards) -> guards.forEach((id, guard) -> {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("colony", colony);
            entry.putInt("citizen", id);
            entry.putUUID("uuid", guard.uuid());
            entry.putInt("kind", guard.kind());
            entry.putInt("level", guard.level());
            list.add(entry);
        }));
        tag.put("guards", list);
        tag.put("campaigns", saveCampaigners(campaigns));
        tag.put("stranded", saveCampaigners(stranded));
        return tag;
    }

    private static ListTag saveCampaigners(final Map<Integer, List<Campaigner>> byColony)
    {
        final ListTag list = new ListTag();
        byColony.forEach((colony, out) -> out.forEach(campaigner -> {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("colony", colony);
            entry.putInt("citizen", campaigner.citizen());
            entry.putUUID("uuid", campaigner.uuid());
            entry.putInt("kind", campaigner.kind());
            entry.putInt("level", campaigner.level());
            list.add(entry);
        }));
        return list;
    }

    private static void loadCampaigners(final ListTag list, final Map<Integer, List<Campaigner>> into)
    {
        for (final Tag t : list)
        {
            final CompoundTag entry = (CompoundTag) t;
            into.computeIfAbsent(entry.getInt("colony"), k -> new ArrayList<>())
              .add(new Campaigner(entry.getInt("citizen"), entry.getUUID("uuid"), entry.getInt("kind"), entry.getInt("level")));
        }
    }

    static GarrisonRoster load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final GarrisonRoster data = new GarrisonRoster();
        for (final Tag t : tag.getList("guards", Tag.TAG_COMPOUND))
        {
            final CompoundTag entry = (CompoundTag) t;
            data.colonies.computeIfAbsent(entry.getInt("colony"), k -> new HashMap<>())
              .put(entry.getInt("citizen"), new Guard(entry.getUUID("uuid"), entry.getInt("kind"), entry.getInt("level")));
        }
        loadCampaigners(tag.getList("campaigns", Tag.TAG_COMPOUND), data.campaigns);
        loadCampaigners(tag.getList("stranded", Tag.TAG_COMPOUND), data.stranded);
        return data;
    }
}
