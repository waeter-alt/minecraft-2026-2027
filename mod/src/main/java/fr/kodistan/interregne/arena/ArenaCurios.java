package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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
 * The Curios slots (the backpack worn on the back, Jewelry's ring and necklace, Spell Engine's spell book, scroll,
 * quiver and trinket, relics), stashed, emptied and given back like {@link ArenaAccessories}. Without it, kit items
 * slipped into a Curios slot (or into a backpack worn on the back) came out of the arena, and survival items worn there
 * went in. A Sophisticated backpack keeps its content in the world's data under the id its stack carries: stashed and
 * given back as a stack, it comes back whole, and nobody can open it in between.
 * <p>
 * Read by reflection, Curios being a mod of the pack and not a dependency (Curios API 9.5.1:
 * CuriosApi.getCuriosInventory(LivingEntity), ICuriosItemHandler.getCurios() by slot type, each ICurioStacksHandler with
 * getStacks() and getCosmeticStacks(), IDynamicStackHandler getSlots/getStackInSlot/setStackInSlot). When Curios is
 * there but this no longer matches its API, {@link #usable()} is false and nobody may enter an arena.
 */
public final class ArenaCurios
{
    @Nullable
    private static Api api;
    private static boolean resolved;

    private record Api(Method inventory, Method curios, Method stacks, Method cosmetics, Method size, Method get, Method set) {}

    /** One slot: where an item goes back. */
    private record Slot(String name, boolean cosmetic, int index, Object handler) {}

    private ArenaCurios()
    {
    }

    public static boolean present()
    {
        return ModList.get() != null && ModList.get().isLoaded("curios");
    }

    /** False only when Curios is loaded and its API could not be read. */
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
                final Class<?> curiosApi = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                final Class<?> handler = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
                final Class<?> stacksHandler = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
                final Class<?> dynamic = Class.forName("top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler");
                api = new Api(curiosApi.getMethod("getCuriosInventory", LivingEntity.class), handler.getMethod("getCurios"),
                  stacksHandler.getMethod("getStacks"), stacksHandler.getMethod("getCosmeticStacks"), dynamic.getMethod("getSlots"),
                  dynamic.getMethod("getStackInSlot", int.class), dynamic.getMethod("setStackInSlot", int.class, ItemStack.class));
            }
            catch (final ReflectiveOperationException | LinkageError e)
            {
                InterregneMod.LOGGER.error("Arène : API de Curios illisible, entrée dans l'arène refusée à tous", e);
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
            final Optional<?> inventory = (Optional<?>) api.inventory().invoke(null, player);
            if (inventory.isEmpty())
            {
                return slots;
            }
            for (final Map.Entry<?, ?> entry : ((Map<?, ?>) api.curios().invoke(inventory.get())).entrySet())
            {
                final String name = String.valueOf(entry.getKey());
                for (final boolean cosmetic : new boolean[] {false, true})
                {
                    final Object handler = (cosmetic ? api.cosmetics() : api.stacks()).invoke(entry.getValue());
                    if (handler == null)
                    {
                        continue;
                    }
                    final int size = (int) api.size().invoke(handler);
                    for (int i = 0; i < size; i++)
                    {
                        slots.add(new Slot(name, cosmetic, i, handler));
                    }
                }
            }
        }
        catch (final ReflectiveOperationException | ClassCastException e)
        {
            throw new IllegalStateException("Curios : lecture des emplacements impossible", e);
        }
        return slots;
    }

    private static ItemStack item(final Slot slot)
    {
        try
        {
            return (ItemStack) api.get().invoke(slot.handler(), slot.index());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Curios : lecture d'un emplacement impossible", e);
        }
    }

    private static void set(final Slot slot, final ItemStack stack)
    {
        try
        {
            api.set().invoke(slot.handler(), slot.index(), stack);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Curios : écriture d'un emplacement impossible", e);
        }
    }

    /** Every worn curio, cosmetic ones included, by slot type and index. */
    public static ListTag save(final ServerPlayer player)
    {
        final ListTag list = new ListTag();
        for (final Slot slot : slots(player))
        {
            final ItemStack stack = item(slot);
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
            if (!item(slot).isEmpty())
            {
                set(slot, ItemStack.EMPTY);
            }
        }
    }

    /**
     * Puts the saved curios back in their slots.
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
            if (slot != null && item(slot).isEmpty())
            {
                set(slot, stack);
            }
            else
            {
                leftover.add(stack);
            }
        }
        return leftover;
    }

    /** Test helper: puts one item in the first slot of a slot type (not cosmetic). */
    public static boolean put(final ServerPlayer player, final String name, final ItemStack stack)
    {
        for (final Slot slot : slots(player))
        {
            if (slot.name().equals(name) && !slot.cosmetic() && slot.index() == 0)
            {
                set(slot, stack);
                return true;
            }
        }
        return false;
    }

    /** Test helper: the item in the first slot of a slot type (not cosmetic). */
    public static ItemStack get(final ServerPlayer player, final String name)
    {
        for (final Slot slot : slots(player))
        {
            if (slot.name().equals(name) && !slot.cosmetic() && slot.index() == 0)
            {
                return item(slot);
            }
        }
        return ItemStack.EMPTY;
    }
}
