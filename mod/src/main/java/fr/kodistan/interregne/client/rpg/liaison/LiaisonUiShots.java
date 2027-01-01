package fr.kodistan.interregne.client.rpg.liaison;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.rpg.niveau.NiveauUiShots;
import fr.kodistan.interregne.rpg.RpgCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * UiShot targets whose name starts with {@code liaison} (docs/outils-de-test.md, docs/rpg-liaison.md), delegated from
 * UiScenarios:
 * <ul>
 * <li>{@code liaison}: a school wand, empty purse (prices in red, « 0/200 »);</li>
 * <li>{@code liaison-riche}: the same with 500 000 Couronnes (prices in green);</li>
 * <li>{@code liaison-pleine}: both slots taken (bound spells framed in gold, the others faded);</li>
 * <li>{@code liaison-conflit}: a staff with a rank II spell and 600 Couronnes (rank III payable, rank IV
 * « 600/1 200 »);</li>
 * <li>{@code liaison-banque}: 60 carried and 1 000 at the Imperial Bank: rows the bank completes, rows out of reach;</li>
 * <li>{@code liaison-choix}: a staff whose own spell is still to be chosen;</li>
 * <li>{@code liaison-ecoles}: the same staff, choice done: three schools, six spells a rank, two rows a rank and
 * paging;</li>
 * <li>{@code liaison-melee}: an iron dagger, its rogue pool, one rogue spell already bound, 500 Couronnes;</li>
 * <li>{@code liaison-vide}: no weapon; {@code liaison-livre}: a vanilla book;</li>
 * <li>{@code liaison-origine}, {@code liaison-origine-vide}: Spell Engine's own screen, with and without a weapon,
 * as the model ours follows;</li>
 * <li>{@code liaison-hotbar}: no screen, the HUD with a netherite wand of 5 spells in hand; {@code -lance} (no place),
 * {@code -moitie} (staff, 2 of 3 bound), {@code -epee} (iron sword, nothing bound), {@code -bouclier} (full netherite
 * sword and a shield), {@code -arc}, {@code -hache} (a tool: its skill alone).</li>
 * </ul>
 * The menu is built on the client with fake offers; nothing is sent to the server.
 */
public final class LiaisonUiShots
{
    public static final List<String> CIBLES = List.of("liaison", "liaison-riche", "liaison-pleine", "liaison-conflit", "liaison-choix", "liaison-melee", "liaison-vide",
      "liaison-livre", "liaison-hotbar", "liaison-hotbar-lance", "liaison-hotbar-moitie", "liaison-hotbar-epee",
      "liaison-hotbar-bouclier", "liaison-hotbar-arc", "liaison-hotbar-hache", "liaison-origine", "liaison-origine-vide", "liaison-ecoles", "liaison-banque");

    private LiaisonUiShots()
    {
    }

    /**
     * @param spec the whole spec as typed, lower case ({@code liaison}, {@code liaison-...}, {@code liaison:all})
     */
    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
        if (!RpgCompat.spellEngine())
        {
            InterregneMod.LOGGER.warn("UiShot : {} demande Spell Engine, absent", spec);
            return;
        }
        if (spec.equals("liaison:all"))
        {
            for (final String cible : CIBLES)
            {
                Cibles.add(targets, cible);
            }
            return;
        }
        Cibles.add(targets, spec);
    }

    /**
     * Names Spell Engine types: only loaded once {@link RpgCompat#spellEngine()} said yes.
     */
    private static final class Cibles
    {
        private Cibles()
        {
        }

        static void add(final List<UiScenarios.Target> targets, final String cible)
        {
            final Runnable open = switch (cible)
            {
                case "liaison" -> () -> table("wizards:wand_arcane", 0L, stack -> {});
                case "liaison-riche" -> () -> table("wizards:wand_arcane", 500_000L, stack -> {});
                case "liaison-pleine" -> () -> table("wizards:wand_arcane", 500_000L, stack -> bind(stack, 2, 3));
                case "liaison-conflit" -> () -> table("wizards:staff_arcane", 600L, stack -> bind(stack, 2));
                case "liaison-choix" -> () -> table("wizards:staff_wizard", 500_000L, stack -> {});
                case "liaison-melee" -> () -> table("rogues:iron_dagger", 500L, stack -> bind(stack, 2));
                case "liaison-banque" -> () -> {
                    table("wizards:staff_arcane", 60L, stack -> {});
                    DevOverrides.bank = 1_000L;
                };
                case "liaison-vide" -> () -> table(null, 0L, stack -> {});
                case "liaison-livre" -> () -> table("minecraft:book", 500_000L, stack -> {});
                case "liaison-hotbar" -> () -> hotbar(cible, "wizards:wand_netherite_arcane", 4, false);
                case "liaison-hotbar-lance" -> () -> hotbar(cible, "archers:iron_spear", 0, false);
                case "liaison-hotbar-moitie" -> () -> hotbar(cible, "wizards:staff_arcane", 2, false);
                case "liaison-hotbar-epee" -> () -> hotbar(cible, "minecraft:iron_sword", 0, false);
                case "liaison-hotbar-bouclier" -> () -> hotbar(cible, "minecraft:netherite_sword", 4, true);
                case "liaison-hotbar-arc" -> () -> hotbar(cible, "minecraft:bow", 0, false);
                case "liaison-hotbar-hache" -> () -> hotbar(cible, "minecraft:iron_axe", 0, false);
                case "liaison-origine" -> () -> origine("wizards:wand_arcane", stack -> bind(stack, 2));
                case "liaison-ecoles" -> () -> table("wizards:staff_wizard", 500_000L, stack -> stack.remove(net.spell_engine.api.spell.SpellDataComponents.SPELL_CHOICE));
                case "liaison-origine-vide" -> () -> origine(null, stack -> {});
                default -> null;
            };
            if (open == null)
            {
                InterregneMod.LOGGER.warn("UiShot : cible {} inconnue ({})", cible, String.join(", ", CIBLES));
                return;
            }
            targets.add(new UiScenarios.Target(cible, 10, open));
        }

        private static ItemStack stack(final String id)
        {
            final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
            if (item == Items.AIR)
            {
                InterregneMod.LOGGER.warn("UiShot : {} absent du jeu", id);
            }
            return new ItemStack(item);
        }

        /**
         * The spells of the item's pool, as the table offers them: learnable ones from tier 1, by tier then id.
         */
        private static List<Holder<Spell>> pool(final ItemStack stack)
        {
            final Minecraft mc = Minecraft.getInstance();
            final SpellContainer container = SpellContainerHelper.containerFromItemStack(stack);
            if (mc.level == null || container == null)
            {
                return List.of();
            }
            final List<Holder<Spell>> spells = new ArrayList<>(SpellRegistry.entries(mc.level, container.pool()));
            spells.removeIf(spell -> spell.value().learn == null || spell.value().tier <= 0);
            spells.sort(Comparator.<Holder<Spell>>comparingInt(spell -> spell.value().tier).thenComparing(spell -> key(spell).toString()));
            return spells;
        }

        private static ResourceLocation key(final Holder<Spell> spell)
        {
            return spell.unwrapKey().map(ResourceKey::location).orElse(ResourceLocation.withDefaultNamespace("missing"));
        }

        /**
         * Binds the first pool spell of each of these tiers, as a real binding would.
         */
        private static void bind(final ItemStack stack, final int... tiers)
        {
            final Minecraft mc = Minecraft.getInstance();
            final List<Holder<Spell>> pool = pool(stack);
            for (final int tier : tiers)
            {
                pool.stream().filter(spell -> spell.value().tier == tier).findFirst()
                  .ifPresent(spell -> SpellContainerHelper.addSpell(mc.level, key(spell), stack));
            }
        }

        private static void origine(@Nullable final String weapon, final Consumer<ItemStack> prepare)
        {
            final Minecraft mc = Minecraft.getInstance();
            final SpellBindingScreenHandler menu = menu(weapon, 0L, prepare);
            TableLiaisonClient.garderOrigine = true;
            try
            {
                mc.setScreen(new net.spell_engine.spellbinding.SpellBindingScreen(menu, mc.player.getInventory(), TableLiaisonScreen.TITRE));
            }
            finally
            {
                TableLiaisonClient.garderOrigine = false;
            }
        }

        private static void table(@Nullable final String weapon, final long purse, final Consumer<ItemStack> prepare)
        {
            final Minecraft mc = Minecraft.getInstance();
            final SpellBindingScreenHandler menu = menu(weapon, purse, prepare);
            mc.setScreen(TableLiaisonScreen.pourUiShot(menu, mc.player.getInventory()));
            if (!(mc.screen instanceof TableLiaisonScreen))
            {
                throw new IllegalStateException("UiShot liaison : écran inattendu " + (mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName())
                  + " au lieu de la Table de Liaison");
            }
        }

        private static SpellBindingScreenHandler menu(@Nullable final String weapon, final long purse, final Consumer<ItemStack> prepare)
        {
            final Minecraft mc = Minecraft.getInstance();
            final LocalPlayer player = mc.player;
            if (player == null || mc.level == null)
            {
                throw new IllegalStateException("UiShot liaison : aucun joueur en jeu");
            }
            if (player.isDeadOrDying())
            {
                throw new IllegalStateException("UiShot liaison : joueur mort, le monde de test le fait mourir");
            }
            DevOverrides.purse = purse;
            final SpellBindingScreenHandler menu = new SpellBindingScreenHandler(Integer.MAX_VALUE - 7, player.getInventory());
            if (weapon != null)
            {
                final ItemStack stack = stack(weapon);
                prepare.accept(stack);
                // No level access on a client-built menu: setting the slot computes no offers, they are written below
                menu.getSlot(0).set(stack);
                if (stack.is(Items.BOOK))
                {
                    menu.mode[0] = SpellBinding.Mode.BOOK.ordinal();
                }
                else
                {
                    menu.mode[0] = SpellBinding.Mode.SPELL.ordinal();
                    offers(menu, stack);
                }
            }
            return menu;
        }

        private static void offers(final SpellBindingScreenHandler menu, final ItemStack stack)
        {
            final Minecraft mc = Minecraft.getInstance();
            Arrays.fill(menu.spellId, -1);
            if (SpellContainerHelper.containerFromItemStack(stack) == null || stack.has(net.spell_engine.api.spell.SpellDataComponents.SPELL_CHOICE)
              && !stack.get(net.spell_engine.api.spell.SpellDataComponents.SPELL_CHOICE).isEmpty())
            {
                return;
            }
            final List<Holder<Spell>> pool = pool(stack);
            for (int i = 0; i < pool.size() && i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT; i++)
            {
                // As our offers mixin leaves them: no levels, no lapis, always powered
                menu.spellId[i] = SpellRegistry.from(mc.level).getId(pool.get(i).value());
                menu.spellLevelCost[i] = 0;
                menu.spellLevelRequirement[i] = 0;
                menu.spellLapisCost[i] = 0;
                menu.spellPoweredByLib[i] = 1;
            }
        }

        /**
         * The HUD with this weapon in hand and {@code lies} spells of its pool bound to it, a shield in the other hand or not.
         */
        private static void hotbar(final String cible, final String arme, final int lies, final boolean bouclier)
        {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            NiveauUiShots.exigerHudLibre(cible);
            final ItemStack enMain = stack(arme);
            final List<Holder<Spell>> pool = pool(enMain);
            for (int i = 0; i < pool.size() && i < lies; i++)
            {
                SpellContainerHelper.addSpell(mc.level, key(pool.get(i)), enMain);
            }
            mc.player.getInventory().setItem(mc.player.getInventory().selected, enMain);
            mc.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, bouclier ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        }
    }
}
