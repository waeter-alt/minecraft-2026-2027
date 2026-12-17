package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * The bow and the arrows the range lends for a game: an unbreakable bow without enchantment and 64 arrows, both marked
 * {@code interregne_tir}. The bow goes in the selected slot of the hotbar; what was there moves to a free slot and comes back
 * at the end. They are taken back at every end of a game ({@link #takeBack}), and nets catch what could slip out anyway: a
 * marked item thrown away comes back, none is in the loot of a death, a player logging in (after a crash) loses any left in
 * their inventory, and no container opens during a game (CIT-08: a backpack opened by its key kept the bow and the arrows
 * past the game, and so did the 2 × 2 crafting grid, which the sweep did not look into).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TirKit
{
    public static final String MARK = "interregne_tir";

    /** Arrows lent for a game. */
    public static final int ARROWS = 64;

    private TirKit()
    {
    }

    /**
     * Where the kit went: the slot of the bow, and the slot the item that was there moved to (-1 when it was empty).
     */
    public record Slots(int bow, int movedTo)
    {
    }

    public static ItemStack bow()
    {
        final ItemStack bow = new ItemStack(Items.BOW);
        bow.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        bow.set(DataComponents.ITEM_NAME, Component.literal("Arc du stand de tir"));
        mark(bow);
        return bow;
    }

    public static ItemStack arrows()
    {
        final ItemStack arrows = new ItemStack(Items.ARROW, ARROWS);
        arrows.set(DataComponents.ITEM_NAME, Component.literal("Flèche du stand de tir"));
        mark(arrows);
        return arrows;
    }

    private static void mark(final ItemStack stack)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putBoolean(MARK, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static boolean marked(@Nullable final ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return false;
        }
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(MARK);
    }

    /** Whether this arrow was loosed from a lent bow: only those are judged. */
    public static boolean fromLentBow(final AbstractArrow arrow)
    {
        return marked(arrow.getWeaponItem());
    }

    /** Free slots of the main inventory (hotbar included). */
    public static int freeSlots(final Player player)
    {
        int free = 0;
        for (final ItemStack stack : player.getInventory().items)
        {
            if (stack.isEmpty())
            {
                free++;
            }
        }
        return free;
    }

    /**
     * Lends the kit: the bow in the selected slot (what was there moves to a free slot), the arrows in another free slot.
     * Null, and nothing changed, without two free slots.
     */
    @Nullable
    public static Slots lend(final Player player)
    {
        final Inventory inv = player.getInventory();
        if (freeSlots(player) < 2)
        {
            return null;
        }
        final int selected = inv.selected;
        int movedTo = -1;
        if (!inv.items.get(selected).isEmpty())
        {
            movedTo = freeSlotBut(inv, selected);
            inv.items.set(movedTo, inv.items.get(selected));
            inv.items.set(selected, ItemStack.EMPTY);
        }
        inv.items.set(selected, bow());
        inv.items.set(freeSlotBut(inv, selected), arrows());
        inv.setChanged();
        return new Slots(selected, movedTo);
    }

    private static int freeSlotBut(final Inventory inv, final int but)
    {
        for (int i = 0; i < inv.items.size(); i++)
        {
            if (i != but && inv.items.get(i).isEmpty())
            {
                return i;
            }
        }
        throw new IllegalStateException("no free slot left");
    }

    /**
     * Takes the kit back: every marked item of the inventory (main, offhand, armour) and of the cursor; then the item that
     * made room for the bow goes back to its slot, if it is still where it was put and the slot is free (otherwise it stays
     * where it is: nothing is ever destroyed).
     *
     * @return how many marked stacks were taken.
     */
    public static int takeBack(final Player player, @Nullable final Slots slots)
    {
        int taken = sweep(player);
        if (slots != null && slots.movedTo() >= 0)
        {
            final Inventory inv = player.getInventory();
            final ItemStack moved = inv.items.get(slots.movedTo());
            if (!moved.isEmpty() && !marked(moved) && inv.items.get(slots.bow()).isEmpty())
            {
                inv.items.set(slots.bow(), moved);
                inv.items.set(slots.movedTo(), ItemStack.EMPTY);
            }
        }
        player.getInventory().setChanged();
        return taken;
    }

    private static int sweep(final Player player)
    {
        int taken = 0;
        final Inventory inv = player.getInventory();
        for (final List<ItemStack> list : List.of(inv.items, inv.armor, inv.offhand))
        {
            for (int i = 0; i < list.size(); i++)
            {
                if (marked(list.get(i)))
                {
                    list.set(i, ItemStack.EMPTY);
                    taken++;
                }
            }
        }
        final CraftingContainer grid = player.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++)
        {
            if (marked(grid.getItem(i)))
            {
                grid.setItem(i, ItemStack.EMPTY);
                taken++;
            }
        }
        // A container open at the end (a backpack slipped past the net): what it shows of the kit goes too
        if (player.containerMenu != player.inventoryMenu)
        {
            for (final Slot slot : player.containerMenu.slots)
            {
                if (slot.container != inv && marked(slot.getItem()))
                {
                    slot.set(ItemStack.EMPTY);
                    taken++;
                }
            }
        }
        if (marked(player.containerMenu.getCarried()))
        {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            taken++;
        }
        if (taken > 0)
        {
            player.containerMenu.broadcastChanges();
        }
        return taken;
    }

    /**
     * The lent bow only ever shoots lent arrows. Vanilla takes the ammunition from the hands first, then from the first slot
     * holding some, which is often the player's own arrows (the maître archer sells them): those would be judged and
     * discarded with the game's, and lost. Fired on both sides, the inventories agree, so no desync.
     */
    @SubscribeEvent
    public static void onProjectile(final LivingGetProjectileEvent event)
    {
        if (!(event.getEntity() instanceof Player player))
        {
            return;
        }
        final ItemStack weapon = event.getProjectileWeaponItemStack();
        if (marked(weapon))
        {
            if (!marked(event.getProjectileItemStack()))
            {
                event.setProjectileItemStack(lentArrows(player));
            }
        }
        else if (marked(event.getProjectileItemStack()))
        {
            // SAB-C02: the player's own bow or crossbow drew the lent arrows (the first ones vanilla finds): shot from a
            // weapon that is not the range's, they were not judged, so not taken back, and could be picked up for good
            event.setProjectileItemStack(ownAmmunition(player, weapon));
        }
    }

    /** What vanilla would draw for this weapon if the lent arrows were not there: hands first, then the inventory. */
    private static ItemStack ownAmmunition(final Player player, final ItemStack weapon)
    {
        if (!(weapon.getItem() instanceof ProjectileWeaponItem item))
        {
            return ItemStack.EMPTY;
        }
        final Predicate<ItemStack> held = item.getSupportedHeldProjectiles(weapon);
        for (final InteractionHand hand : List.of(InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND))
        {
            final ItemStack stack = player.getItemInHand(hand);
            if (held.test(stack) && !marked(stack))
            {
                return stack;
            }
        }
        final Predicate<ItemStack> any = item.getAllSupportedProjectiles(weapon);
        final Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++)
        {
            final ItemStack stack = inv.getItem(i);
            if (any.test(stack) && !marked(stack))
            {
                return stack;
            }
        }
        return player.hasInfiniteMaterials() ? item.getDefaultCreativeAmmo(player, weapon) : ItemStack.EMPTY;
    }

    /** The lent arrows the bow draws from, hands first as vanilla does; empty once they are all shot. */
    private static ItemStack lentArrows(final Player player)
    {
        final Inventory inv = player.getInventory();
        for (final List<ItemStack> list : List.of(inv.offhand, inv.items))
        {
            for (final ItemStack stack : list)
            {
                if (stack.is(Items.ARROW) && marked(stack))
                {
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Net 1: a lent item thrown away comes back to the inventory during the game, and vanishes after it. */
    @SubscribeEvent
    public static void onToss(final ItemTossEvent event)
    {
        final ItemStack stack = event.getEntity().getItem();
        if (!marked(stack))
        {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer() instanceof ServerPlayer player && ArcheryGame.of(player.getUUID()) != null)
        {
            player.getInventory().add(stack.copy());
        }
    }

    /** Net 2: no lent item in the loot of a death. */
    @SubscribeEvent
    public static void onDrops(final LivingDropsEvent event)
    {
        event.getDrops().removeIf(item -> marked(item.getItem()));
    }

    /** Net 4: no container opens during a game, so no lent item is put away where the sweep cannot see it. */
    @SubscribeEvent
    public static void onContainerOpen(final PlayerContainerEvent.Open event)
    {
        if (event.getEntity() instanceof final ServerPlayer player && event.getContainer() != player.inventoryMenu
              && ArcheryGame.of(player.getUUID()) != null)
        {
            player.closeContainer();
            player.displayClientMessage(Component.literal("Pas de sac ni de coffre pendant une partie de tir."), true);
        }
    }

    /** Net 3: a player who logs in with lent items (the server stopped during a game) loses them. */
    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (ArcheryGame.of(event.getEntity().getUUID()) == null)
        {
            sweep(event.getEntity());
        }
    }
}
