package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.deplacement.RemappageMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What each mine, quarry and Nether mine remembers of its own: the choices made in its hut window, the Nether
 * expedition under way and the last one's log, and the goods it produced while its hut was not loaded, which wait here
 * until it is.
 */
public final class MinesData extends SavedData
{
    private static final String NAME = "interregne_mines";
    /** Goods kept for an unloaded hut, at most: a mine forgotten for days does not pile up forever. */
    public static final int PENDING_CAP = 2000;

    public static final class HutSettings
    {
        static final HutSettings DEFAULT = new HutSettings();

        public OreTarget ore = OreTarget.ALL;
        /** Mine: keep its stone. Nether: keep its rock. Off by default (Duncan, 2026-12-22). */
        public boolean keepWaste;
        /** Quarry: the items it throws away, by registry name; empty keeps everything. */
        public final Set<String> discarded = new HashSet<>();
        public NetherDestination destination = NetherDestination.FORET_CARMIN;
        /** Game time the expedition under way comes back at, 0 when none is. */
        public long returnAt;
        public long departedAt;
        public NetherDestination away = NetherDestination.FORET_CARMIN;
        /** The last expedition's log: where, what came back and whether the worker was wounded. */
        public final List<ItemStack> lastLoot = new ArrayList<>();
        @Nullable
        public NetherDestination lastDestination;
        public boolean lastWounded;
        /** Goods produced while the hut was unloaded. */
        public final List<ItemStack> pending = new ArrayList<>();

        public int pendingCount()
        {
            int total = 0;
            for (final ItemStack stack : pending)
            {
                total += stack.getCount();
            }
            return total;
        }

        public void addPending(final ItemStack stack)
        {
            if (stack.isEmpty() || pendingCount() >= PENDING_CAP)
            {
                return;
            }
            for (final ItemStack held : pending)
            {
                if (ItemStack.isSameItemSameComponents(held, stack) && held.getCount() < held.getMaxStackSize())
                {
                    final int moved = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
                    held.grow(moved);
                    stack.shrink(moved);
                    if (stack.isEmpty())
                    {
                        return;
                    }
                }
            }
            pending.add(stack.copy());
        }

        CompoundTag save(final HolderLookup.Provider provider)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt("ore", ore.ordinal());
            tag.putBoolean("keep", keepWaste);
            final ListTag out = new ListTag();
            for (final String item : discarded)
            {
                out.add(StringTag.valueOf(item));
            }
            tag.put("discarded", out);
            tag.putInt("destination", destination.ordinal());
            tag.putLong("returnAt", returnAt);
            tag.putLong("departedAt", departedAt);
            tag.putInt("away", away.ordinal());
            tag.put("lastLoot", stacks(lastLoot, provider));
            tag.putInt("lastDestination", lastDestination == null ? -1 : lastDestination.ordinal());
            tag.putBoolean("lastWounded", lastWounded);
            tag.put("pending", stacks(pending, provider));
            return tag;
        }

        static HutSettings load(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final HutSettings settings = new HutSettings();
            settings.ore = OreTarget.of(tag.getInt("ore"));
            settings.keepWaste = tag.getBoolean("keep");
            for (final Tag item : tag.getList("discarded", Tag.TAG_STRING))
            {
                settings.discarded.add(item.getAsString());
            }
            settings.destination = NetherDestination.of(tag.getInt("destination"));
            settings.returnAt = tag.getLong("returnAt");
            settings.departedAt = tag.getLong("departedAt");
            settings.away = NetherDestination.of(tag.getInt("away"));
            settings.lastLoot.addAll(stacks(tag.getList("lastLoot", Tag.TAG_COMPOUND), provider));
            final int last = tag.getInt("lastDestination");
            settings.lastDestination = last < 0 ? null : NetherDestination.of(last);
            settings.lastWounded = tag.getBoolean("lastWounded");
            settings.pending.addAll(stacks(tag.getList("pending", Tag.TAG_COMPOUND), provider));
            return settings;
        }
    }

    private final Map<String, HutSettings> huts = new HashMap<>();

    private MinesData()
    {
    }

    @Nullable
    private static MinesData of()
    {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : of(server);
    }

    public static MinesData of(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(MinesData::new, MinesData::load, null), NAME);
    }

    static String key(final IBuilding building)
    {
        return building.getColony().getID() + ":" + building.getPosition().asLong();
    }

    /**
     * The hut's settings, made on first use; mark the data dirty after changing them.
     */
    public static HutSettings get(final IBuilding building)
    {
        final MinesData data = of();
        return data == null ? new HutSettings() : data.huts.computeIfAbsent(key(building), k -> new HutSettings());
    }

    /**
     * The hut's settings if it has any yet (null: the defaults).
     */
    @Nullable
    public static HutSettings peek(final IBuilding building)
    {
        final MinesData data = of();
        return data == null ? null : data.huts.get(key(building));
    }

    public static void changed()
    {
        final MinesData data = of();
        if (data != null)
        {
            data.setDirty();
        }
    }

    /** A moved hut keeps its settings, the goods waiting for it and its expedition under way. */
    public static void transferer(final MinecraftServer server, final int colony, final BlockPos before, final BlockPos after)
    {
        final MinesData data = of(server);
        if (RemappageMod.transferer(data.huts, colony + ":" + before.asLong(), colony + ":" + after.asLong()))
        {
            data.setDirty();
        }
    }

    public static void forget(final IBuilding building)
    {
        final MinesData data = of();
        if (data != null && data.huts.remove(key(building)) != null)
        {
            data.setDirty();
        }
    }

    private static MinesData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final MinesData data = new MinesData();
        final CompoundTag huts = tag.getCompound("huts");
        for (final String key : huts.getAllKeys())
        {
            data.huts.put(key, HutSettings.load(huts.getCompound(key), provider));
        }
        return data;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag out = new CompoundTag();
        huts.forEach((key, settings) -> out.put(key, settings.save(provider)));
        tag.put("huts", out);
        return tag;
    }

    private static ListTag stacks(final List<ItemStack> stacks, final HolderLookup.Provider provider)
    {
        final ListTag list = new ListTag();
        for (final ItemStack stack : stacks)
        {
            if (!stack.isEmpty())
            {
                list.add(stack.save(provider));
            }
        }
        return list;
    }

    private static List<ItemStack> stacks(final ListTag list, final HolderLookup.Provider provider)
    {
        final List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < list.size(); i++)
        {
            final ItemStack stack = ItemStack.parseOptional(provider, list.getCompound(i));
            if (!stack.isEmpty())
            {
                stacks.add(stack);
            }
        }
        return stacks;
    }
}
