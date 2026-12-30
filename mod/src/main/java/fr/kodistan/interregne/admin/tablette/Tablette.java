package fr.kodistan.interregne.admin.tablette;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.admin.AdminJournal;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The admin tablet (mod/docs/admin.md, « Tablette »): {@code /admin} hands one to an operator, bound to his UUID. It never
 * lies on the ground, never stays in a container, a frame or a dead man's drops, and vanishes from the inventory of
 * anyone who is not its operator (deop included). It is only a key: every action behind it is checked again by
 * {@link fr.kodistan.interregne.admin.AdminActions}.
 */
public final class Tablette
{
    private static final String OWNER = "interregne_tablette";
    private static final String OWNER_NAME = "interregne_tablette_nom";
    /** Inventories are swept this often; open containers every tick. */
    private static final int SWEEP_TICKS = 20;

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    public static final DeferredItem<TabletteItem> TABLETTE = ITEMS.register("tablette_admin",
      () -> new TabletteItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    public static final Supplier<EntityType<SiegeEstrade>> SIEGE_ESTRADE = ENTITIES.register("siege_estrade",
      () -> EntityType.Builder.<SiegeEstrade>of(SiegeEstrade::new, MobCategory.MISC).sized(0.0001F, 0.0001F).passengerAttachments(SiegeEstrade.SEAT_HEIGHT)
        .noSave().noSummon().fireImmune().clientTrackingRange(10).build("siege_estrade"));

    /** Operators who died with their tablet: they get it back at the respawn. */
    private static final Set<UUID> DIED_WITH = new HashSet<>();

    private Tablette()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.addListener(ItemTossEvent.class, Tablette::onToss);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, Tablette::onJoin);
        NeoForge.EVENT_BUS.addListener(LivingDropsEvent.class, Tablette::onDrops);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, Tablette::onClone);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p)
            {
                sweep(p);
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, Tablette::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteractSpecific.class, Tablette::onEntityInteractSpecific);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, Tablette::onRightClickBlock);
        PublicAssis.register();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The stack

    public static boolean is(final ItemStack stack)
    {
        return !stack.isEmpty() && stack.is(TABLETTE.get());
    }

    public static ItemStack create(final ServerPlayer owner)
    {
        final ItemStack stack = new ItemStack(TABLETTE.get());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putUUID(OWNER, owner.getUUID());
            tag.putString(OWNER_NAME, owner.getGameProfile().getName());
        });
        return stack;
    }

    @Nullable
    public static UUID owner(final ItemStack stack)
    {
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null)
        {
            return null;
        }
        final CompoundTag tag = data.copyTag();
        return tag.hasUUID(OWNER) ? tag.getUUID(OWNER) : null;
    }

    static String ownerName(final ItemStack stack)
    {
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(OWNER_NAME);
    }

    /** An operator holding his own tablet. Anything else is confiscated. */
    public static boolean mayHold(final ServerPlayer player, final ItemStack stack)
    {
        return Admin.isAdmin(player) && player.getUUID().equals(owner(stack));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Giving and taking back

    /** Whether this player carries a tablet anywhere in his inventory (or under his cursor). */
    public static boolean carries(final ServerPlayer player)
    {
        final Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            if (is(inventory.getItem(i)))
            {
                return true;
            }
        }
        return is(player.containerMenu.getCarried());
    }

    /**
     * Gives this operator his tablet, unless he has one already.
     *
     * @return what to tell him
     */
    public static String give(final ServerPlayer player)
    {
        if (!Admin.isAdmin(player))
        {
            return Admin.REFUS;
        }
        if (carries(player))
        {
            return "Tu as déjà ta tablette.";
        }
        // In the hotbar if it has room, its first slot too: he asked for it, tutorial.CaseUne is for what comes unasked
        final Inventory inventory = player.getInventory();
        int place = 0;
        while (place < Inventory.getSelectionSize() && !inventory.getItem(place).isEmpty())
        {
            place++;
        }
        if (place < Inventory.getSelectionSize())
        {
            inventory.setItem(place, create(player));
        }
        else if (!inventory.add(create(player)))
        {
            return "Inventaire plein : libère une case pour recevoir la tablette.";
        }
        AdminJournal.admin(player.server, player.getGameProfile().getName(), "tablette reçue");
        return "Tablette d'administration dans ton inventaire : clic droit pour ouvrir.";
    }

    /** Takes every tablet off this player, as he asked (« Ranger la tablette »). Returns how many were removed. */
    public static int putAway(final ServerPlayer player)
    {
        int removed = 0;
        final Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            if (is(inventory.getItem(i)))
            {
                inventory.setItem(i, ItemStack.EMPTY);
                removed++;
            }
        }
        if (is(player.containerMenu.getCarried()))
        {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            removed++;
        }
        if (removed > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
        return removed;
    }

    /** A tablet taken away by a guard: told to the server log and to the admin journal. */
    static void confiscate(final ServerPlayer player, final ItemStack stack, final String why)
    {
        final String owner = ownerName(stack);
        InterregneMod.LOGGER.warn("[admin] tablette{} supprimée chez {} : {}", owner.isEmpty() ? "" : " de " + owner, player.getGameProfile().getName(), why);
        AdminJournal.admin(player.server, player.getGameProfile().getName(), "tablette supprimée" + (owner.isEmpty() ? "" : " (de " + owner + ")") + " · " + why);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sweeps

    private static int ticks;

    private static void tick(final MinecraftServer server)
    {
        final boolean full = ++ticks % SWEEP_TICKS == 0;
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (player.containerMenu != player.inventoryMenu)
            {
                sweepMenu(player);
            }
            if (full)
            {
                sweep(player);
            }
        }
    }

    /**
     * The inventory of this player: tablets he may not hold vanish (not an operator any more, someone else's), and a second
     * one of his own too.
     *
     * @return how many were removed
     */
    public static int sweep(final ServerPlayer player)
    {
        int removed = 0;
        boolean kept = false;
        final Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            final ItemStack stack = inventory.getItem(i);
            if (!is(stack))
            {
                continue;
            }
            if (!mayHold(player, stack))
            {
                confiscate(player, stack, Admin.isAdmin(player) ? "pas la sienne" : "pas opérateur");
                inventory.setItem(i, ItemStack.EMPTY);
                removed++;
            }
            else if (kept)
            {
                inventory.setItem(i, ItemStack.EMPTY);
                removed++;
            }
            else
            {
                kept = true;
            }
        }
        final ItemStack carried = player.containerMenu.getCarried();
        if (is(carried) && (!mayHold(player, carried) || kept))
        {
            if (!mayHold(player, carried))
            {
                confiscate(player, carried, "pas opérateur");
            }
            player.containerMenu.setCarried(ItemStack.EMPTY);
            removed++;
        }
        if (removed > 0)
        {
            player.containerMenu.broadcastChanges();
        }
        return removed;
    }

    /**
     * The container this player has open: a tablet in it goes back to its operator's inventory (deleted if full), anyone
     * else's is deleted. Run every tick, before hoppers move anything.
     *
     * @return how many were taken out
     */
    public static int sweepMenu(final ServerPlayer player)
    {
        final AbstractContainerMenu menu = player.containerMenu;
        int taken = 0;
        for (final Slot slot : menu.slots)
        {
            if (slot.container == player.getInventory() || !is(slot.getItem()))
            {
                continue;
            }
            final ItemStack stack = slot.getItem().copy();
            slot.set(ItemStack.EMPTY);
            taken++;
            if (mayHold(player, stack))
            {
                final boolean back = player.getInventory().add(stack);
                player.displayClientMessage(Component.literal(back ? "La tablette ne se range pas : elle reste sur toi." : "La tablette ne se range pas ; "
                                                                                                                              + "inventaire plein, elle est rangée. /admin pour la reprendre.")
                  .withStyle(ChatFormatting.GOLD), true);
            }
            else
            {
                confiscate(player, stack, "trouvée dans un conteneur");
            }
        }
        if (taken > 0)
        {
            menu.broadcastChanges();
        }
        return taken;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Guards

    /** Never thrown: back in the inventory of its operator, gone from anyone else's. */
    static void onToss(final ItemTossEvent event)
    {
        final ItemStack stack = event.getEntity().getItem();
        if (!is(stack))
        {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer() instanceof ServerPlayer player)
        {
            if (mayHold(player, stack) && player.getInventory().add(stack.copy()))
            {
                player.displayClientMessage(Component.literal("La tablette ne se jette pas. « Ranger la tablette » dans l'administration pour t'en défaire.")
                  .withStyle(ChatFormatting.GOLD), true);
            }
            else
            {
                confiscate(player, stack, "jetée");
            }
            player.containerMenu.broadcastChanges();
        }
    }

    /** No tablet ever lies on the ground, however it got there. */
    static void onJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && is(item.getItem()))
        {
            event.setCanceled(true);
        }
    }

    static void onDrops(final LivingDropsEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && event.getDrops().removeIf(drop -> is(drop.getItem())))
        {
            DIED_WITH.add(player.getUUID());
        }
    }

    static void onClone(final PlayerEvent.Clone event)
    {
        if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player && DIED_WITH.remove(player.getUUID()) && Admin.isAdmin(player)
            && !carries(player))
        {
            player.getInventory().add(create(player));
        }
    }

    static void onEntityInteract(final PlayerInteractEvent.EntityInteract event)
    {
        if (is(event.getItemStack()))
        {
            event.setCanceled(true);
        }
    }

    static void onEntityInteractSpecific(final PlayerInteractEvent.EntityInteractSpecific event)
    {
        if (is(event.getItemStack()))
        {
            event.setCanceled(true);
        }
    }

    /** Tablet in hand, a block with an inventory (a pot, a lectern, a shelf) never takes it: the click opens the window instead. */
    static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event)
    {
        if (is(event.getItemStack()) && event.getLevel().getBlockEntity(event.getPos()) != null)
        {
            event.setUseBlock(TriState.FALSE);
        }
    }
}
