package fr.kodistan.interregne.rpg.liaison;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellChoice;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the spell bar shows of the weapon in hand (docs/rpg-liaison.md, « Barre de sorts en jeu »), read from its spell
 * container. Names Spell Engine types.
 *
 * @param arme   a weapon: its four places show, empty and locked ones included; false for a tool that only has a skill
 * @param choix  its own spell is still to be chosen, right click in hand
 * @param places how many spells can be bound to it, 0 to {@link #CASES}
 * @param natifs ids of the weapon's own spells
 * @param lies   ids of the bound spells, in the order of their places
 */
public record PlacesArme(boolean arme, boolean choix, int places, Set<String> natifs, List<String> lies)
{
    public static final int CASES = 4;
    private static final PlacesArme RIEN = new PlacesArme(false, false, 0, Set.of(), List.of());

    public static PlacesArme de(final ItemStack stack)
    {
        final SpellContainer conteneur = SpellContainerHelper.containerFromItemStack(stack);
        if (stack.isEmpty() || conteneur == null || !conteneur.isResolver())
        {
            return estArme(stack.getItem(), stack) ? new PlacesArme(true, false, 0, Set.of(), List.of()) : RIEN;
        }
        if (conteneur.pool().isEmpty())
        {
            final Set<String> natifs = Set.copyOf(conteneur.spell_ids());
            return new PlacesArme(estArme(stack.getItem(), stack), false, 0, natifs, List.of());
        }
        final DataComponentMap defaut = stack.getItem().components();
        final SpellContainer origine = defaut.get(SpellDataComponents.SPELL_CONTAINER);
        final Set<String> natifs = new LinkedHashSet<>(origine == null ? Set.of() : origine.spell_ids());
        final boolean aChoix = aChoisir(defaut.get(SpellDataComponents.SPELL_CHOICE));
        final int prises = ArmesLiees.natifs(natifs.size(), aChoix);
        final boolean reste = aChoix && aChoisir(stack.get(SpellDataComponents.SPELL_CHOICE));
        if (aChoix && !reste)
        {
            // The spell chosen in hand: the container sorts by tier, and it is under every spell of the pools
            conteneur.spell_ids().stream().filter(id -> !natifs.contains(id)).findFirst().ifPresent(natifs::add);
        }
        return new PlacesArme(true, reste, places(conteneur.max_spell_count(), prises), Set.copyOf(natifs),
          conteneur.spell_ids().stream().filter(id -> !natifs.contains(id)).limit(CASES).toList());
    }

    /** Places for bound spells in a container of {@code max} spells, {@code natifs} of them the weapon's own. */
    static int places(final int max, final int natifs)
    {
        return Math.clamp(max - natifs, 0, CASES);
    }

    private static boolean aChoisir(final SpellChoice choix)
    {
        return choix != null && !choix.isEmpty();
    }

    /** Axes stay tools, as pickaxes: only the double axes, bindable, are weapons. */
    private static boolean estArme(final Item item, final ItemStack stack)
    {
        return !(item instanceof DiggerItem)
          && (item instanceof SwordItem || item instanceof MaceItem || item instanceof TridentItem || item instanceof ProjectileWeaponItem || stack.is(ItemTags.SWORDS));
    }
}
