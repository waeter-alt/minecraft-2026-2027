package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.fml.ModList;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The stacks of a lent build, made here only: for the loan, for the figures of its sheet and for the character of the
 * screen. Every lent stack carries {@link #MARQUE}, and is taken back by that mark, never by its item type: what the
 * player picked up in the arena stays.
 */
public final class ArenaBuildItems
{
    /** Key of the stack's custom data: the build's id, or {@link #PERSO}. */
    public static final String MARQUE = "interregne_arene_pret";
    /** The mark of a copy of the player's own equipment. */
    public static final String PERSO = "perso";

    private ArenaBuildItems()
    {
    }

    /** A whole outfit; {@code gauche} only for the rogue, {@code fleches} only for the archer, empty otherwise. */
    public record Tenue(ItemStack tete, ItemStack torse, ItemStack jambes, ItemStack pieds, ItemStack main, ItemStack gauche, ItemStack fleches)
    {
        /** Head to feet. */
        public List<ItemStack> armure()
        {
            return List.of(tete, torse, jambes, pieds);
        }

        public Stream<ItemStack> piles()
        {
            return Stream.of(tete, torse, jambes, pieds, main, gauche, fleches).filter(stack -> !stack.isEmpty());
        }
    }

    /**
     * The look alone: the class's diamond outfit at level 1, netherite at level 2. Needs no build file, so a client can
     * call it for its character. An item whose mod is missing comes back empty.
     */
    public static Tenue apparence(final ClasseRpg classe, final int niveau)
    {
        final ClasseRpg.Tenue tenue = classe.tenues.get(Math.clamp(niveau, 1, ArenaBuild.NIVEAU_MAX));
        return new Tenue(pile(tenue.armure() + "_head", 1), pile(tenue.armure() + "_chest", 1), pile(tenue.armure() + "_legs", 1),
          pile(tenue.armure() + "_feet", 1), pile(tenue.arme(), 1), classe.nbArmes > 1 ? pile(tenue.arme(), 1) : ItemStack.EMPTY,
          classe.fleches > 0 ? pile("minecraft:arrow", classe.fleches) : ItemStack.EMPTY);
    }

    /** What is lent: new stacks, marked, unbreakable, the weapon (both daggers of the rogue) carrying the build's spells. */
    public static Tenue tenue(final ArenaBuild build, final int niveau)
    {
        final Tenue tenue = apparence(build.classe(), niveau);
        tenue.piles().forEach(stack -> {
            marquer(stack, build.id());
            if (stack.isDamageableItem())
            {
                stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            }
        });
        if (ModList.get().isLoaded("spell_engine"))
        {
            Sorts.poser(tenue.main(), build);
            Sorts.poser(tenue.gauche(), build);
        }
        return tenue;
    }

    public static void marquer(final ItemStack stack, final String marque)
    {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(MARQUE, marque));
    }

    /** What the stack is lent for (a build's id, {@link #PERSO}), empty when it is not lent. */
    public static String marque(final ItemStack stack)
    {
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(MARQUE))
        {
            return "";
        }
        final CompoundTag tag = data.copyTag();
        return tag.getString(MARQUE);
    }

    public static boolean pret(final ItemStack stack)
    {
        return !marque(stack).isEmpty();
    }

    /**
     * Takes back the lent stacks whose mark passes: bag, armour, off hand, crafting grid and the stack held by the mouse.
     *
     * @return how many items were taken
     */
    public static int retirer(final ServerPlayer player, final Predicate<String> marques)
    {
        return player.getInventory().clearOrCountMatchingItems(stack -> {
            final String marque = marque(stack);
            return !marque.isEmpty() && marques.test(marque);
        }, -1, player.inventoryMenu.getCraftSlots());
    }

    /** The class's spell book, as a tag of spells. */
    public static ResourceLocation livre(final ClasseRpg classe)
    {
        return ResourceLocation.parse(switch (classe)
        {
            case ARCANE -> "wizards:spell_book/arcane";
            case FEU -> "wizards:spell_book/fire";
            case GIVRE -> "wizards:spell_book/frost";
            case ARCHER -> "archers:spell_book/archer";
            case PALADIN -> "paladins:spell_book/paladin";
            case PRETRE -> "paladins:spell_book/priest";
            case VOLEUR -> "rogues:spell_book/rogue";
            case GUERRIER -> "rogues:spell_book/warrior";
        });
    }

    private static ItemStack pile(final String id, final int nombre)
    {
        final Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR);
        return new ItemStack(item, nombre);
    }

    /** Names Spell Engine types: only loaded when the mod is there. */
    private static final class Sorts
    {
        /**
         * The spells in the order of the build, over the weapon's own container (its access stays). The pool is never
         * empty and the count is exact: with an empty pool the spell bar takes every spell for the weapon's own and shows
         * one only ({@code PlacesArme}), which is how a bow comes by default.
         */
        static void poser(final ItemStack arme, final ArenaBuild build)
        {
            if (arme.isEmpty())
            {
                return;
            }
            SpellContainer origine = arme.get(SpellDataComponents.SPELL_CONTAINER);
            if (origine == null)
            {
                origine = build.classe() == ClasseRpg.ARCHER ? SpellContainers.forRangedWeapon() : SpellContainers.forMeleeWeapon();
            }
            arme.set(SpellDataComponents.SPELL_CONTAINER, new SpellContainer(origine.access(), origine.access_param(), livre(build.classe()).toString(),
              origine.slot(), build.sorts().size(), build.sorts(), origine.extra_tier_binding()));
        }
    }
}
