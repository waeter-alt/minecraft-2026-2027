package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Boost pedestal shortens or clears the player's cooldowns (arenes-retours-2, 7.3; the arena has no ammunition since
 * 2026-12-11), as do the series rewards and the Frenzy: the skills' cooldowns of Spell Engine and the items' vanilla ones. Neither has an API to read what is left: both are read by
 * reflection, kept here alone, as {@link ArenaAccessories} does for Accessories. When Spell Engine's inside does not
 * match (another version), only the vanilla cooldowns are shortened, with one warning in the log.
 */
public final class ArenaCooldowns
{
    private static final String SPELL_MANAGER = "net.spell_engine.internals.cost.SpellCooldownManager";

    @Nullable
    private static Field itemCooldowns;
    @Nullable
    private static Field itemTick;
    @Nullable
    private static Field itemEnd;
    private static boolean itemTried;
    private static boolean itemWarned;

    @Nullable
    private static SpellAccess spells;
    private static boolean spellTried;
    private static boolean spellWarned;

    private record SpellAccess(Method manager, Method onCooldown, Field entries, Field tick, Method endTick, Method setLeft, Method remove,
      Method sync)
    {
    }

    private ArenaCooldowns()
    {
    }

    /** A cooldown of {@code remaining} ticks once {@code fraction} of it was taken off (0: nothing, 1: all of it). Pure. */
    public static int reducedCooldown(final int remaining, final double fraction)
    {
        if (remaining <= 0)
        {
            return 0;
        }
        final double kept = 1 - Math.max(0, Math.min(1, fraction));
        return Math.max(0, (int) Math.round(remaining * kept));
    }

    /**
     * Takes {@code fraction} of what is left off every cooldown of the player (0.25: a quarter, 1: all of it).
     *
     * @return how many cooldowns were shortened
     */
    public static int reduce(final ServerPlayer player, final double fraction)
    {
        return reduceItems(player, fraction) + reduceSpells(player, fraction);
    }

    /**
     * Whether any cooldown of the player is running: without one, a crystal would be spent for nothing and stays where
     * it is. Unreadable cooldowns count as running (a crystal taken for nothing beats one never taken).
     */
    public static boolean anyRunning(final ServerPlayer player)
    {
        final Map<Item, Integer> items = itemCooldownsLeft(player);
        if (items == null ? anyVisibleItem(player) : items.values().stream().anyMatch(left -> left > 0))
        {
            return true;
        }
        return spellsRunning(player);
    }

    private static boolean anyVisibleItem(final ServerPlayer player)
    {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
        {
            if (player.getCooldowns().isOnCooldown(player.getInventory().getItem(slot).getItem()))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean spellsRunning(final ServerPlayer player)
    {
        final SpellAccess access = spellAccess();
        if (access == null)
        {
            return false;
        }
        try
        {
            final Object manager = access.manager().invoke(player);
            return manager != null && !((List<?>) access.onCooldown().invoke(manager)).isEmpty();
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            warnSpells(e);
            return true;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Vanilla item cooldowns (ender pearl, shield, a mod's item)

    /** Ticks left of an item's vanilla cooldown, -1 when unreadable (the GameTests). */
    public static int itemLeft(final ServerPlayer player, final Item item)
    {
        final Map<Item, Integer> left = itemCooldownsLeft(player);
        return left == null ? -1 : left.getOrDefault(item, 0);
    }

    @Nullable
    private static Map<Item, Integer> itemCooldownsLeft(final ServerPlayer player)
    {
        if (!itemReady())
        {
            return null;
        }
        try
        {
            final ItemCooldowns cooldowns = player.getCooldowns();
            final Map<?, ?> map = (Map<?, ?>) itemCooldowns.get(cooldowns);
            final int now = itemTick.getInt(cooldowns);
            final Map<Item, Integer> left = new HashMap<>();
            for (final Map.Entry<?, ?> entry : map.entrySet())
            {
                if (entry.getKey() instanceof Item item)
                {
                    left.put(item, Math.max(0, itemEnd.getInt(entry.getValue()) - now));
                }
            }
            return left;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            warnItems(e);
            return null;
        }
    }

    private static int reduceItems(final ServerPlayer player, final double fraction)
    {
        final Map<Item, Integer> left = itemCooldownsLeft(player);
        if (left == null)
        {
            // Unreadable: a whole cooldown can still go, a part of one cannot
            return fraction >= 1 ? clearVisibleItems(player) : 0;
        }
        int shortened = 0;
        for (final Map.Entry<Item, Integer> entry : left.entrySet())
        {
            final int after = reducedCooldown(entry.getValue(), fraction);
            if (after == entry.getValue())
            {
                continue;
            }
            if (after <= 0)
            {
                player.getCooldowns().removeCooldown(entry.getKey());
            }
            else
            {
                player.getCooldowns().addCooldown(entry.getKey(), after);
            }
            shortened++;
        }
        return shortened;
    }

    private static int clearVisibleItems(final ServerPlayer player)
    {
        int cleared = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
        {
            final Item item = player.getInventory().getItem(slot).getItem();
            if (player.getCooldowns().isOnCooldown(item))
            {
                player.getCooldowns().removeCooldown(item);
                cleared++;
            }
        }
        return cleared;
    }

    private static boolean itemReady()
    {
        if (!itemTried)
        {
            itemTried = true;
            try
            {
                itemCooldowns = ObfuscationReflectionHelper.findField(ItemCooldowns.class, "cooldowns");
                itemTick = ObfuscationReflectionHelper.findField(ItemCooldowns.class, "tickCount");
                final Class<?> instance = Class.forName(ItemCooldowns.class.getName() + "$CooldownInstance");
                itemEnd = ObfuscationReflectionHelper.findField(instance, "endTime");
            }
            catch (final ClassNotFoundException | RuntimeException e)
            {
                itemCooldowns = null;
                warnItems(e);
            }
        }
        return itemCooldowns != null && itemTick != null && itemEnd != null;
    }

    private static void warnItems(final Exception e)
    {
        if (!itemWarned)
        {
            itemWarned = true;
            InterregneMod.LOGGER.warn("Arène : recharges des objets illisibles, un cristal ne les raccourcit qu'en entier", e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Spell Engine's skill cooldowns

    private static int reduceSpells(final ServerPlayer player, final double fraction)
    {
        final SpellAccess access = spellAccess();
        if (access == null)
        {
            return 0;
        }
        try
        {
            final Object manager = access.manager().invoke(player);
            if (manager == null)
            {
                return 0;
            }
            final Map<?, ?> entries = (Map<?, ?>) access.entries().get(manager);
            final int now = access.tick().getInt(manager);
            int shortened = 0;
            for (final Object id : List.copyOf((List<?>) access.onCooldown().invoke(manager)))
            {
                final Object entry = entries.get(id);
                if (!(id instanceof ResourceLocation spell) || entry == null)
                {
                    continue;
                }
                final int left = Math.max(0, (int) access.endTick().invoke(entry) - now);
                final int after = reducedCooldown(left, fraction);
                if (after == left)
                {
                    continue;
                }
                if (after <= 0)
                {
                    access.remove().invoke(manager, spell);
                }
                else
                {
                    access.setLeft().invoke(manager, spell, after);
                }
                shortened++;
            }
            if (shortened > 0)
            {
                access.sync().invoke(manager);
            }
            return shortened;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            warnSpells(e);
            spells = null;
            return 0;
        }
    }

    @Nullable
    private static SpellAccess spellAccess()
    {
        if (!spellTried)
        {
            spellTried = true;
            try
            {
                final Class<?> manager = Class.forName(SPELL_MANAGER);
                final Class<?> entry = Class.forName(SPELL_MANAGER + "$Entry");
                final Method setLeft = manager.getDeclaredMethod("setDurationLeft", ResourceLocation.class, int.class);
                setLeft.setAccessible(true);
                final Field entries = manager.getDeclaredField("entries");
                entries.setAccessible(true);
                final Field tick = manager.getDeclaredField("tick");
                tick.setAccessible(true);
                final Method endTick = entry.getDeclaredMethod("endTick");
                endTick.setAccessible(true);
                final Class<?> caster = Class.forName("net.spell_engine.internals.casting.SpellCaster$Player");
                spells = new SpellAccess(caster.getMethod("getCooldownManager"), manager.getMethod("spellsOnCooldown"), entries, tick, endTick,
                  setLeft, manager.getMethod("remove", ResourceLocation.class), manager.getMethod("pushSync"));
            }
            catch (final ClassNotFoundException e)
            {
                // Spell Engine is not on this server: nothing to shorten
                spells = null;
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                spells = null;
                warnSpells(e);
            }
        }
        return spells;
    }

    private static void warnSpells(final Exception e)
    {
        if (!spellWarned)
        {
            spellWarned = true;
            InterregneMod.LOGGER.warn("Arène : recharges de Spell Engine illisibles (version différente ?), un cristal ne raccourcit que les recharges vanilla", e);
        }
    }

    /** Whether Spell Engine's cooldowns can be shortened on this server (said by the GameTests). */
    public static boolean spellsReadable()
    {
        return spellAccess() != null;
    }
}
