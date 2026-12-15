package fr.kodistan.interregne.rpg.liaison;

import net.minecraft.world.item.ItemStack;
import net.spell_engine.api.tags.SpellEngineItemTags;
import net.spell_engine.item.ScrollItem;

import java.util.List;

/**
 * No free spell from a worn scroll or spell book (docs/rpg-liaison.md, « Pas de sort porté »): Spell Engine merges the
 * spells of every Curios item into the weapon in hand, so a scroll worn in the spell book slot gave its spell without
 * the table. A spell is bound to a weapon, against Couronnes; the scroll stays loot to bind. Trinkets, rings and
 * necklaces keep their spells. Only loaded from the Spell Engine mixins.
 */
public final class SortsPortes
{
    private SortsPortes()
    {
    }

    /**
     * The worn stacks Spell Engine may read spells from: the same list without scrolls and spell books.
     */
    public static List<ItemStack> sansParcheminsNiLivres(final List<ItemStack> portes)
    {
        if (portes.stream().noneMatch(SortsPortes::retire))
        {
            return portes;
        }
        return portes.stream().filter(stack -> !retire(stack)).toList();
    }

    public static boolean retire(final ItemStack stack)
    {
        // The Curios versions of the scroll and the book are matched by name: naming their classes would load Curios
        // types, absent from the runs without Curios
        return stack.getItem() instanceof ScrollItem
          || stack.is(SpellEngineItemTags.SPELL_BOOK_MERGEABLE)
          || stack.is(SpellEngineItemTags.SPELL_BOOK)
          || stack.getItem().getClass().getName().endsWith(".SpellBookCurioItem")
          || stack.getItem().getClass().getName().endsWith(".SpellScrollCurioItem");
    }
}
