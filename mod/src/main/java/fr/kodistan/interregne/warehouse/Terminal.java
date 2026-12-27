package fr.kodistan.interregne.warehouse;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.core.tileentities.TileEntityWareHouse;
import fr.kodistan.interregne.economy.CoinItem;
import fr.kodistan.interregne.network.TerminalDepositPayload;
import fr.kodistan.interregne.network.TerminalWithdrawPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of the warehouse register: withdraw and deposit at the warehouse, for colony members only. The warehouse
 * stays the place to go: the register works for a player inside it or around it, up to {@link #PORTEE} blocks from its
 * walls, which is where a right click on them opens it (naif-1: 5 clicks for nothing from just outside).
 */
public final class Terminal
{
    /**
     * Main inventory slots, the hotbar (0-8) is never emptied.
     */
    private static final int FIRST_MAIN_SLOT = 9;
    private static final int LAST_MAIN_SLOT  = 35;
    /** How far from the warehouse's walls the register still answers, in blocks. */
    public static final int PORTEE = 8;
    /** Beyond this from the hut block, the player is too far whatever the warehouse's size: more than half the widest one, plus {@link #PORTEE}. */
    static final int LOIN_SANS_COINS = 48;

    private Terminal()
    {
    }

    public static void onWithdraw(final TerminalWithdrawPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final BuildingWareHouse warehouse = access(player, payload.warehouse());
        final IItemHandler storage = warehouse == null ? null : warehouse.getItemHandlerCap();
        if (storage == null)
        {
            return;
        }

        int left = Math.clamp(payload.amount(), 1, payload.item().getMaxStackSize());
        int taken = 0;
        for (int slot = 0; slot < storage.getSlots() && left > 0; slot++)
        {
            if (!ItemStack.isSameItemSameComponents(storage.getStackInSlot(slot), payload.item()))
            {
                continue;
            }
            final ItemStack out = storage.extractItem(slot, left, false);
            left -= out.getCount();
            taken += out.getCount();
            if (!player.getInventory().add(out))
            {
                player.drop(out, false);
            }
        }
        if (taken > 0)
        {
            player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.3F, 1.2F);
        }
    }

    public static void onDeposit(final TerminalDepositPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final BuildingWareHouse warehouse = access(player, payload.warehouse());
        if (warehouse == null || !(warehouse.getTileEntity() instanceof TileEntityWareHouse tile))
        {
            return;
        }

        final Inventory inventory = player.getInventory();
        int stored = 0;
        boolean full = false;
        for (int slot = FIRST_MAIN_SLOT; slot <= LAST_MAIN_SLOT; slot++)
        {
            final ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || stack.getItem() instanceof CoinItem)
            {
                // Couronnes go to the Imperial Bank, not the warehouse
                continue;
            }
            final AbstractTileEntityRack rack = tile.getRackForStack(stack);
            if (rack == null)
            {
                full = true;
                break;
            }
            final ItemStack rest = ItemHandlerHelper.insertItemStacked(rack.getItemHandlerCap(), stack.copy(), false);
            stored += stack.getCount() - rest.getCount();
            inventory.setItem(slot, rest);
        }
        inventory.setChanged();

        player.sendSystemMessage(Component.literal(stored + " objets rangés dans l'entrepôt" + (full ? " — il est plein !" : "."))
                                   .withStyle(full ? ChatFormatting.RED : ChatFormatting.GREEN));
        if (stored > 0)
        {
            player.playNotifySound(SoundEvents.BARREL_CLOSE, SoundSource.PLAYERS, 0.6F, 1.1F);
        }
    }

    /**
     * The warehouse at this position, if the player is a member of its colony standing inside it.
     */
    @Nullable
    private static BuildingWareHouse access(final ServerPlayer player, final BlockPos pos)
    {
        // Never the claim lookup, which reads the chunk at a position the client sent, a million blocks away if it likes (CIT-05)
        IColony colony = null;
        for (final IColony candidate : IColonyManager.getInstance().getColonies(player.level()))
        {
            if (candidate.getBuildingManager().getBuilding(pos) != null)
            {
                colony = candidate;
                break;
            }
        }
        if (colony == null || !(colony.getBuildingManager().getBuilding(pos) instanceof BuildingWareHouse warehouse))
        {
            return null;
        }
        if (!colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
        {
            player.sendSystemMessage(Component.literal("Cet entrepôt appartient à une autre ville.").withStyle(ChatFormatting.RED));
            return null;
        }
        if (!aPortee(warehouse.getCorners().getA(), warehouse.getCorners().getB(), player.position()))
        {
            player.sendSystemMessage(Component.literal("Approche-toi de l'entrepôt.").withStyle(ChatFormatting.RED));
            return null;
        }
        return warehouse;
    }

    /**
     * Whether a player standing at {@code at} may use the register of the warehouse with these corners: inside it or within
     * {@link #PORTEE} blocks of it.
     */
    public static boolean aPortee(final BlockPos cornerA, final BlockPos cornerB, final Vec3 at)
    {
        return AABB.encapsulatingFullBlocks(cornerA, cornerB).inflate(PORTEE).contains(at);
    }

    /**
     * The same rule as a client can tell it. It may not know the corners yet (hut block not received: null; received without
     * its blueprint: both on the hut block): a player near the hut is then believed at the warehouse, never told he is too
     * far while standing in it; the server still decides.
     */
    public static boolean aPorteeClient(final BlockPos hutte, @Nullable final BlockPos cornerA, @Nullable final BlockPos cornerB, final Vec3 at)
    {
        if (cornerA == null || cornerB == null || cornerA.equals(hutte) && cornerB.equals(hutte))
        {
            return Vec3.atCenterOf(hutte).distanceToSqr(at) <= LOIN_SANS_COINS * LOIN_SANS_COINS;
        }
        return aPortee(cornerA, cornerB, at);
    }
}
