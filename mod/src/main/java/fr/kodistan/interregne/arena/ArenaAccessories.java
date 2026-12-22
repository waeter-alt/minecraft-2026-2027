package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Accessories slots (rings, necklace, spell book of the RPG Series kits), saved, emptied and given back with the
 * rest of the inventory. Read by reflection: Accessories is a mod of the pack, not a dependency of ours, and its API is
 * a beta (checked in accessories-neoforge-1.1.0-beta.52: AccessoriesCapability.getOptionally(LivingEntity),
 * getContainers() by slot name, each with getAccessories() and getCosmeticAccessories(), plain SimpleContainers).
 * <p>
 * When Accessories is there but this no longer matches its API, {@link #usable()} is false and nobody may enter an
 * arena: their accessories could neither be stashed nor emptied.
 */
public final class ArenaAccessories
{
    private static final String CAPABILITY = "io.wispforest.accessories.api.AccessoriesCapability";

    @Nullable
    private static Api api;
    private static boolean resolved;

    private record Api(Method getOptionally, Method getContainers, Method accessories, Method cosmetics) {}

    /** One slot of one container: where an item goes back. */
    private record Slot(String name, boolean cosmetic, int index, Container container) {}

    private ArenaAccessories()
    {
    }

    public static boolean present()
    {
        return ModList.get() != null && ModList.get().isLoaded("accessories");
    }

    /** False only when Accessories is loaded and its API could not be read. */
    public static boolean usable()
    {
        return !present() || api() != null;
    }

    @Nullable
    private static synchronized Api api()
    {
        if (!resolved)
        {
            resolved = true;
            try
            {
                final Class<?> capability = Class.forName(CAPABILITY);
                final Class<?> container = Class.forName("io.wispforest.accessories.api.AccessoriesContainer");
                api = new Api(capability.getMethod("getOptionally", LivingEntity.class), capability.getMethod("getContainers"),
                  container.getMethod("getAccessories"), container.getMethod("getCosmeticAccessories"));
            }
            catch (final ReflectiveOperationException | LinkageError e)
            {
                InterregneMod.LOGGER.error("Arène : API d'Accessories illisible, entrée dans l'arène refusée à tous", e);
            }
        }
        return api;
    }

    private static List<Slot> slots(final ServerPlayer player)
    {
        final List<Slot> slots = new ArrayList<>();
        final Api api = present() ? api() : null;
        if (api == null)
        {
            return slots;
        }
        try
        {
            final Optional<?> capability = (Optional<?>) api.getOptionally().invoke(null, player);
            if (capability.isEmpty())
            {
                return slots;
            }
            for (final Map.Entry<?, ?> entry : ((Map<?, ?>) api.getContainers().invoke(capability.get())).entrySet())
            {
                final String name = String.valueOf(entry.getKey());
                for (final boolean cosmetic : new boolean[] {false, true})
                {
                    final Container container = (Container) (cosmetic ? api.cosmetics() : api.accessories()).invoke(entry.getValue());
                    if (container == null)
                    {
                        continue;
                    }
                    for (int i = 0; i < container.getContainerSize(); i++)
                    {
                        slots.add(new Slot(name, cosmetic, i, container));
                    }
                }
            }
        }
        catch (final ReflectiveOperationException | ClassCastException e)
        {
            throw new IllegalStateException("Accessories : lecture des emplacements impossible", e);
        }
        return slots;
    }

    /** Every worn accessory, cosmetic ones included, by slot name and index. */
    public static ListTag save(final ServerPlayer player)
    {
        final ListTag list = new ListTag();
        for (final Slot slot : slots(player))
        {
            final ItemStack stack = slot.container().getItem(slot.index());
            if (stack.isEmpty())
            {
                continue;
            }
            final CompoundTag entry = new CompoundTag();
            entry.putString("Slot", slot.name());
            entry.putBoolean("Cosmetic", slot.cosmetic());
            entry.putInt("Index", slot.index());
            entry.put("Item", stack.save(player.registryAccess()));
            list.add(entry);
        }
        return list;
    }

    public static void clear(final ServerPlayer player)
    {
        for (final Slot slot : slots(player))
        {
            if (!slot.container().getItem(slot.index()).isEmpty())
            {
                slot.container().setItem(slot.index(), ItemStack.EMPTY);
            }
        }
    }

    /**
     * Puts the saved accessories back in their slots.
     *
     * @return what found no slot (a slot gone, or taken), for the caller to place elsewhere
     */
    public static List<ItemStack> restore(final ServerPlayer player, final ListTag saved)
    {
        final List<ItemStack> leftover = new ArrayList<>();
        final List<Slot> slots = slots(player);
        for (int i = 0; i < saved.size(); i++)
        {
            final CompoundTag entry = saved.getCompound(i);
            final ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("Item"));
            if (stack.isEmpty())
            {
                continue;
            }
            final Slot slot = slots.stream()
              .filter(s -> s.name().equals(entry.getString("Slot")) && s.cosmetic() == entry.getBoolean("Cosmetic") && s.index() == entry.getInt("Index"))
              .findFirst().orElse(null);
            if (slot != null && slot.container().getItem(slot.index()).isEmpty())
            {
                slot.container().setItem(slot.index(), stack);
            }
            else
            {
                leftover.add(stack);
            }
        }
        return leftover;
    }

    /** Test helper: puts one item in a named slot (index 0, not cosmetic). */
    public static boolean put(final ServerPlayer player, final String name, final ItemStack stack)
    {
        for (final Slot slot : slots(player))
        {
            if (slot.name().equals(name) && !slot.cosmetic() && slot.index() == 0)
            {
                slot.container().setItem(0, stack);
                return true;
            }
        }
        return false;
    }

    /** Test helper: the item in a named slot (index 0, not cosmetic). */
    public static ItemStack get(final ServerPlayer player, final String name)
    {
        for (final Slot slot : slots(player))
        {
            if (slot.name().equals(name) && !slot.cosmetic() && slot.index() == 0)
            {
                return slot.container().getItem(0);
            }
        }
        return ItemStack.EMPTY;
    }
}
