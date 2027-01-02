package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaCurios;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaStash;
import fr.kodistan.interregne.cite.services.Appraisal;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * « Mon équipement » in the arena: marked copies ({@link ArenaBuildItems#PERSO}) of what the player wore when entering
 * (docs/oneshot/arenes-combat-conception.md, 5.4). Their stash is read once per session and never written: out of the
 * arena it alone gives items back, and everything worn inside is destroyed at the exit, so a copy can neither be lost
 * nor doubled. That only holds for stacks that carry all they hold, hence the list of what is copied, slot by slot:
 * a Sophisticated backpack copied would open the player's real one.
 */
public final class ArenaOwnGear
{
    /**
     * Jewels, spell book, scroll and relic ({@code spell_trinket}), the names read in the jars of Curios 9.5.1, Jewelry,
     * Spell Engine and Accessories. Never {@code back} (backpacks), nor a slot not listed here.
     */
    private static final Set<String> EMPLACEMENTS =
      Set.of("ring", "necklace", "bracelet", "wrist", "anklet", "spell_book", "spell_scroll", "spell_trinket");
    /** The stash's own keys ({@code ArenaStash.capture}): read here, never written. */
    private static final String INVENTAIRE = "Inventaire";
    private static final String CURIOS = "Curios";
    private static final String ACCESSOIRES = "Accessoires";
    private static final EquipmentSlot[] ARMURE = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** What is copied of one game's stash, unmarked originals of the copies to give. {@code barre} by hotbar index. */
    private record Prets(UUID partie, Map<EquipmentSlot, ItemStack> armure, Map<Integer, ItemStack> barre, ItemStack gauche, ListTag curios, ListTag accessoires)
    {
        /** Neither weapon nor armour: tools, a shield, a ring alone do not make an equipment to fight with. */
        boolean vide()
        {
            return armure.isEmpty() && barre.values().stream().noneMatch(ArenaOwnGear::combat);
        }

        /** Nothing to fight with in either hand. */
        boolean desarme()
        {
            return !combat(gauche) && barre.values().stream().noneMatch(ArenaOwnGear::combat);
        }

        /** The first weapon of the hotbar, else what is there. */
        ItemStack main()
        {
            return barre.values().stream().filter(ArenaOwnGear::combat).findFirst()
              .orElse(barre.isEmpty() ? ItemStack.EMPTY : barre.values().iterator().next());
        }
    }

    private static final Map<UUID, Prets> LUS = new ConcurrentHashMap<>();
    /** Players already told that their stash cannot be read. */
    private static final Set<UUID> PREVENUS = ConcurrentHashMap.newKeySet();
    /** Lent stacks found on players out of the arena since the start: 0, or something leaks. */
    private static volatile int fuites;

    private ArenaOwnGear()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Giving and taking back

    /**
     * Gives the copies to a player without a build.
     *
     * @param armer gives the base kit's weapons; called when none is copied, before the hotbar, so that they come to hand
     *   and the tools go beside them
     * @return false when there is neither weapon nor armour to copy: the caller gives the base kit instead
     */
    public static boolean give(final ServerPlayer player, final Runnable armer)
    {
        clear(player);
        final Prets prets = lire(player);
        if (prets == null || prets.vide())
        {
            return false;
        }
        prets.armure().forEach((slot, stack) -> porter(player, slot, copie(stack)));
        if (!prets.gauche().isEmpty())
        {
            porter(player, EquipmentSlot.OFFHAND, copie(prets.gauche()));
        }
        if (prets.desarme())
        {
            armer.run();
        }
        final Set<Integer> reserves = reserves(player);
        final Inventory inventory = player.getInventory();
        prets.barre().forEach((index, stack) -> {
            final int place = placeLibre(inventory, index, reserves);
            if (place >= 0)
            {
                inventory.setItem(place, copie(stack));
            }
            else
            {
                inventory.placeItemBackInInventory(copie(stack));
            }
        });
        // What finds no slot (the arena lent something there) is dropped: only a copy
        ArenaCurios.restore(player, copies(player, prets.curios()));
        ArenaAccessories.restore(player, copies(player, prets.accessoires()));
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    /** Takes the copies back (a build is put on), the base kit given in their place too; harmless without any. */
    public static void clear(final ServerPlayer player)
    {
        if (retirer(player, ArenaBuildItems.PERSO::equals) > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
    }

    /** At the exit: what was read of the stash is forgotten. */
    public static void forget(final ServerPlayer player)
    {
        LUS.remove(player.getUUID());
        PREVENUS.remove(player.getUUID());
    }

    /** At the server stop: in solo, the next world must not inherit it. */
    public static void reset()
    {
        LUS.clear();
        PREVENUS.clear();
        fuites = 0;
    }

    /** Head, chest, legs, feet, main hand, off hand, for the screen's character; empty when there is nothing to show. */
    public static List<ItemStack> apercu(final ServerPlayer player)
    {
        final Prets prets = lire(player);
        if (prets == null || prets.vide())
        {
            return List.of();
        }
        final List<ItemStack> piles = new ArrayList<>();
        for (final EquipmentSlot slot : ARMURE)
        {
            piles.add(prets.armure().getOrDefault(slot, ItemStack.EMPTY).copy());
        }
        piles.add(prets.main().copy());
        piles.add(prets.gauche().copy());
        return piles;
    }

    /** Whether the copies come with the base kit's weapons, for want of one of the player's own. */
    public static boolean desarme(final ServerPlayer player)
    {
        final Prets prets = lire(player);
        return prets != null && prets.desarme();
    }

    private static void porter(final ServerPlayer player, final EquipmentSlot slot, final ItemStack stack)
    {
        if (player.getItemBySlot(slot).isEmpty())
        {
            player.setItemSlot(slot, stack);
        }
        else
        {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    /** The hotbar places of the arena's own equipment (grapple…), which may come after the copies. */
    private static Set<Integer> reserves(final ServerPlayer player)
    {
        final Set<Integer> reserves = new HashSet<>();
        final String arena = ArenaSessions.arenaOf(player);
        if (arena != null)
        {
            for (final ArenaLayout.Equipment entry : ArenaLayouts.get(arena).equipment())
            {
                if (entry.where().equals("barre"))
                {
                    reserves.add(entry.index());
                }
            }
        }
        return reserves;
    }

    /** The stack's own place, else the first free one of the hotbar, -1 when it is full. */
    private static int placeLibre(final Inventory inventory, final int index, final Set<Integer> reserves)
    {
        if (!reserves.contains(index) && inventory.getItem(index).isEmpty())
        {
            return index;
        }
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            if (!reserves.contains(i) && inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }
        return -1;
    }

    private static ItemStack copie(final ItemStack original)
    {
        final ItemStack copie = original.copy();
        ArenaBuildItems.marquer(copie, ArenaBuildItems.PERSO);
        if (copie.has(DataComponents.MAX_DAMAGE))
        {
            copie.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        }
        if (copie.has(DataComponents.CHARGED_PROJECTILES))
        {
            // A rocket loaded before the entry would come back loaded at every respawn
            copie.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        }
        return copie;
    }

    private static ListTag copies(final ServerPlayer player, final ListTag sauves)
    {
        final ListTag copies = sauves.copy();
        for (int i = 0; i < copies.size(); i++)
        {
            final CompoundTag entree = copies.getCompound(i);
            entree.put("Item", copie(ItemStack.parseOptional(player.registryAccess(), entree.getCompound("Item"))).save(player.registryAccess()));
        }
        return copies;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What is copied

    /** What is lent of the player's stash, read at the first need; null when it cannot be read (said once). */
    @Nullable
    private static Prets lire(final ServerPlayer player)
    {
        final UUID partie = ArenaSessions.gameOf(player);
        if (partie == null)
        {
            return null;
        }
        final Prets connus = LUS.get(player.getUUID());
        if (connus != null && connus.partie().equals(partie))
        {
            return connus;
        }
        try
        {
            final CompoundTag sauvegarde = ArenaStash.read(player.server, player.getUUID());
            if (sauvegarde == null || !partie.equals(ArenaStash.game(sauvegarde)))
            {
                throw new IOException(sauvegarde == null ? "pas de sauvegarde" : "sauvegarde d'une autre partie");
            }
            final Prets prets = trier(player, partie, sauvegarde);
            LUS.put(player.getUUID(), prets);
            return prets;
        }
        catch (final IOException | RuntimeException e)
        {
            if (PREVENUS.add(player.getUUID()))
            {
                InterregneMod.LOGGER.error("Arène : équipement de {} illisible dans sa sauvegarde, il reçoit le kit de base",
                  player.getGameProfile().getName(), e);
                player.sendSystemMessage(Component.translatable("interregne.arena.builds.own.unreadable").withStyle(ChatFormatting.RED));
            }
            return null;
        }
    }

    private static Prets trier(final ServerPlayer player, final UUID partie, final CompoundTag sauvegarde)
    {
        final Map<EquipmentSlot, ItemStack> armure = new EnumMap<>(EquipmentSlot.class);
        final Map<Integer, ItemStack> barre = new TreeMap<>();
        ItemStack gauche = ItemStack.EMPTY;
        final ListTag cases = sauvegarde.getList(INVENTAIRE, Tag.TAG_COMPOUND);
        for (int i = 0; i < cases.size(); i++)
        {
            final CompoundTag entree = cases.getCompound(i);
            final int index = entree.getInt("Slot");
            final EquipmentSlot piece = armure(index);
            if (piece == null && index != Inventory.SLOT_OFFHAND && !Inventory.isHotbarSlot(index))
            {
                continue;
            }
            final ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entree.getCompound("Item"));
            if (piece != null)
            {
                if (stack.getItem() instanceof ArmorItem && !refuse(stack))
                {
                    armure.put(piece, stack);
                }
            }
            else if (arme(stack))
            {
                if (index == Inventory.SLOT_OFFHAND)
                {
                    gauche = stack;
                }
                else
                {
                    barre.put(index, stack);
                }
            }
        }
        return new Prets(partie, armure, barre, gauche, portes(player, sauvegarde.getList(CURIOS, Tag.TAG_COMPOUND)),
          portes(player, sauvegarde.getList(ACCESSOIRES, Tag.TAG_COMPOUND)));
    }

    /** The armour slot of an inventory index (36 feet to 39 head), null for any other. */
    @Nullable
    private static EquipmentSlot armure(final int index)
    {
        for (final EquipmentSlot slot : ARMURE)
        {
            if (slot.getIndex(Inventory.INVENTORY_SIZE) == index)
            {
                return slot;
            }
        }
        return null;
    }

    private static ListTag portes(final ServerPlayer player, final ListTag sauves)
    {
        final ListTag gardes = new ListTag();
        for (int i = 0; i < sauves.size(); i++)
        {
            final CompoundTag entree = sauves.getCompound(i);
            if (EMPLACEMENTS.contains(entree.getString("Slot")) && !entree.getBoolean("Cosmetic")
                  && !refuse(ItemStack.parseOptional(player.registryAccess(), entree.getCompound("Item"))))
            {
                gardes.add(entree.copy());
            }
        }
        return gardes;
    }

    /**
     * A weapon, a bow, a shield or a tool: wears out, does not stack, and is not worn on the body (an elytra, a spare
     * helmet). Neither a totem nor golden apples, which would come back new at every respawn.
     */
    private static boolean arme(final ItemStack stack)
    {
        final Equipable porte = Equipable.get(stack);
        return stack.has(DataComponents.MAX_DAMAGE) && stack.getMaxStackSize() == 1 && !refuse(stack)
          && (porte == null || !porte.getEquipmentSlot().isArmor());
    }

    /**
     * Something to fight with. Neither a pickaxe, a shovel or a hoe, nor the wooden and stone weapons: every player gets
     * those at their first login (StarterKit), and who has nothing better fights with the base kit.
     */
    public static boolean combat(final ItemStack stack)
    {
        if (stack.getItem() instanceof DiggerItem && !(stack.getItem() instanceof AxeItem)
              || stack.getItem() instanceof TieredItem outil && (outil.getTier() == Tiers.WOOD || outil.getTier() == Tiers.STONE)
                   && BuiltInRegistries.ITEM.getKey(outil).getNamespace().equals("minecraft"))
        {
            return false;
        }
        return stack.getItem() instanceof ProjectileWeaponItem
          || stack.getAttributeModifiers().modifiers().stream().anyMatch(entry -> entry.attribute().is(Attributes.ATTACK_DAMAGE));
    }

    /** Never copied, whatever the slot: what holds or points to a storage, the totem, and the movement items each arena lends itself. */
    private static boolean refuse(final ItemStack stack)
    {
        if (stack.isEmpty() || stack.is(Items.TOTEM_OF_UNDYING) || Appraisal.isBackpack(stack) || Appraisal.hasContents(stack))
        {
            return true;
        }
        final String mod = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
        return mod.equals("sophisticatedcore") || mod.equals("donjon") || stack.getCapability(Capabilities.ItemHandler.ITEM) != null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nothing lent leaves the arena

    /**
     * Takes away what does not belong to what the player wears now: the weapon of a build they took off that came back
     * from the ground or from under the bat, which would otherwise mix the spells of two builds.
     */
    public static void accorder(final ServerPlayer player)
    {
        final ArenaBuildLoan.Porte porte = ArenaBuildLoan.worn(player);
        final String attendue = porte == null ? ArenaBuildItems.PERSO : porte.build().id();
        if (retirer(player, marque -> !marque.equals(attendue)) > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
    }

    /**
     * Last resort, on a player out of the arena (login, return): whatever is lent is destroyed and logged. Should never
     * find anything.
     *
     * @return how many were found
     */
    public static int fouiller(final ServerPlayer player)
    {
        if (ArenaSessions.inGame(player))
        {
            return 0;
        }
        int trouves = retirer(player, marque -> true);
        final PlayerEnderChestContainer coffre = player.getEnderChestInventory();
        for (int i = 0; i < coffre.getContainerSize(); i++)
        {
            if (ArenaBuildItems.pret(coffre.getItem(i)))
            {
                trouves += coffre.removeItemNoUpdate(i).getCount();
            }
        }
        if (trouves > 0)
        {
            fuites += trouves;
            InterregneMod.LOGGER.error("Arène : {} objet(s) prêté(s) trouvé(s) sur {} hors de l'arène, détruit(s)", trouves,
              player.getGameProfile().getName());
            player.inventoryMenu.broadcastChanges();
        }
        return trouves;
    }

    /** For the GameTests: how many lent items the last resort found since the start. */
    public static int fuites()
    {
        return fuites;
    }

    /** Lent stacks whose mark passes, everywhere on the player: inventory, hands, cursor, grid, Curios and Accessories. */
    private static int retirer(final ServerPlayer player, final Predicate<String> marques)
    {
        int retires = ArenaBuildItems.retirer(player, marques);
        final ListTag curios = ArenaCurios.save(player);
        final int portes = enlever(player, curios, marques);
        if (portes > 0)
        {
            retires += portes;
            ArenaCurios.clear(player);
            ArenaCurios.restore(player, curios);
        }
        final ListTag accessoires = ArenaAccessories.save(player);
        final int mis = enlever(player, accessoires, marques);
        if (mis > 0)
        {
            retires += mis;
            ArenaAccessories.clear(player);
            ArenaAccessories.restore(player, accessoires);
        }
        return retires;
    }

    /** Takes the lent entries out of a saved list. */
    private static int enlever(final ServerPlayer player, final ListTag portes, final Predicate<String> marques)
    {
        int enleves = 0;
        for (int i = portes.size() - 1; i >= 0; i--)
        {
            final String marque = ArenaBuildItems.marque(ItemStack.parseOptional(player.registryAccess(), portes.getCompound(i).getCompound("Item")));
            if (!marque.isEmpty() && marques.test(marque))
            {
                portes.remove(i);
                enleves++;
            }
        }
        return enleves;
    }
}
