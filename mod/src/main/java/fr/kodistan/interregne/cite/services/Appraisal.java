package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.cite.jeux.Jetons;
import fr.kodistan.interregne.economy.CoinItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;

/**
 * What the Empire pays for an item and asks when it sells it back. The same stack always gets the same answer, and
 * the resale price of a unit is always above what the Empire paid for it, so buying back what you sold never makes
 * money.
 */
public final class Appraisal
{
    private Appraisal()
    {
    }

    /**
     * Why the Empire will not buy this stack, or null when it will.
     */
    @Nullable
    public static String refusal(final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return "Il n'y a rien à vendre ici.";
        }
        if (stack.getItem() instanceof CoinItem)
        {
            return "L'Empire ne rachète pas sa propre monnaie.";
        }
        if (stack.is(Jetons.JETON.get()))
        {
            return "L'Empire ne rachète pas les jetons : encaissez-les chez le changeur.";
        }
        if (isBackpack(stack))
        {
            return "L'Empire ne rachète pas les sacs : videz-le et revendez-le au bazar.";
        }
        if (hasContents(stack))
        {
            return "Videz-le d'abord : l'Empire ne rachète pas ce qu'il y a dedans.";
        }
        return unit(stack) <= 0 ? "Cela ne vaut rien aux yeux de l'Empire." : null;
    }

    /**
     * Couronnes paid for one unit, 0 when the Empire refuses it.
     */
    public static long unit(final ItemStack stack)
    {
        final ServiceData.Buyback table = ServiceData.buyback();
        if (stack.isEmpty() || stack.getItem() instanceof CoinItem || stack.is(Jetons.JETON.get()) || isBackpack(stack)
          || table.refused().contains(stack.getItem()))
        {
            return 0;
        }
        long base = -1;
        final Long listed = table.prices().get(stack.getItem());
        if (listed != null)
        {
            base = listed;
        }
        else
        {
            for (final var tag : table.tags().entrySet())
            {
                if (stack.is(tag.getKey()))
                {
                    base = tag.getValue();
                    break;
                }
            }
        }
        if (base < 0)
        {
            base = stack.isDamageableItem() ? Math.max(table.base(), Math.round(stack.getMaxDamage() * table.perDurability())) : table.base();
        }
        if (base == 0)
        {
            return 0;
        }
        double value = base;
        if (stack.isDamageableItem() && stack.getMaxDamage() > 0)
        {
            value *= (double) (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
        }
        value += table.perEnchantLevel() * enchantLevels(stack);
        return Math.max(1, Math.round(value));
    }

    /**
     * Couronnes paid for the whole stack.
     */
    public static long total(final ItemStack stack)
    {
        return unit(stack) * stack.getCount();
    }

    /**
     * Couronnes asked for one unit of this stack out of the resale catalogue: always more than the Empire paid.
     */
    public static long resale(final ItemStack stack)
    {
        final long paid = unit(stack);
        return Math.max(paid + 1, (long) Math.ceil(paid * ServiceData.buyback().margin()));
    }

    private static int enchantLevels(final ItemStack stack)
    {
        int levels = 0;
        for (final var type : new ItemEnchantments[] {stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY),
          stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)})
        {
            for (final var entry : type.entrySet())
            {
                levels += entry.getIntValue();
            }
        }
        return levels;
    }

    /**
     * A Sophisticated Backpacks bag keeps its contents in the mod's own storage, out of sight of {@link #hasContents}: bought
     * as empty, it would be resold full. Every item of that mod is refused rather than guessing which ones hold things.
     */
    private static boolean isBackpack(final ItemStack stack)
    {
        return "sophisticatedbackpacks".equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    private static boolean hasContents(final ItemStack stack)
    {
        final var container = stack.get(DataComponents.CONTAINER);
        if (container != null && container.nonEmptyItems().iterator().hasNext())
        {
            return true;
        }
        final var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && !bundle.isEmpty();
    }
}
