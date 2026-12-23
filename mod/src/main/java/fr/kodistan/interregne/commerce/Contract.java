package fr.kodistan.interregne.commerce;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * One trade: a seller colony offers some crates at a price to an allied colony; once the buyer accepts, a caravan
 * carries them along the road between the two. The price is held from the buyer until the crates arrive.
 */
public final class Contract
{
    public static final int OFFER = 0;
    public static final int TRANSIT = 1;
    /** The caravan has arrived but the buyer's warehouse could not take everything yet. */
    public static final int WAITING = 2;

    /**
     * The "buyer" of a sale to the Empire: it accepts at once and pays on arrival, at the Entrepôts' price of that moment.
     * Such a contract goes straight to {@link #TRANSIT}; {@link #unitPrice} is only the estimate made at departure.
     */
    public static final int IMPERIAL = -1;

    /**
     * The {@link #crate} of a caravan of goods to the Hôtel des Ventes: it carries {@link #goods} instead of crates, and the
     * Empire pays {@link #fixedTotal}, the fixed price quoted at departure.
     */
    public static final String HOTEL_VENTES = "hotel_des_ventes";

    public final long id;
    public final int seller;
    public final int buyer;
    public final String crate;
    public final int quantity;
    public final long unitPrice;
    public int state = OFFER;
    /** What the buyer paid, kept until delivery. */
    public long escrow;
    /** The road, cell by cell, from the seller to the buyer. */
    public long[] path = new long[0];
    /** Index into the path, fractional between two cells. */
    public double progress;
    /** Crates not yet stored at the buyer's, once the caravan has arrived. */
    public int left;
    /** The mule. */
    @Nullable
    public UUID puppet;
    /** The man walking beside it. */
    @Nullable
    public UUID driver;
    /** The escort tier bought for this contract, 0 for none. */
    public int escort;
    /** What the seller paid for the escort, kept to refund an offer withdrawn before departure. */
    public long escortFromTreasury;
    public long escortFromPurse;
    /** Who paid {@link #escortFromPurse}: that part goes back to their purse, not to whoever withdraws the offer. */
    @Nullable
    public UUID escortPayer;
    /** Soldiers still alive: killed ones never come back, even when the caravan is hidden and shown again. */
    public int swordsmenLeft;
    public int archersLeft;
    /** The soldiers on the road now (not saved: they only exist while a player is near). */
    public final java.util.List<UUID> escorts = new java.util.ArrayList<>();
    /** A soldier is fighting: the caravan waits. Recomputed every tick. */
    public boolean engaged;
    /** Delivery checks in a row that found the buyer with no warehouse (not saved: a restart only waits a little longer). */
    public int noWarehouseChecks;
    /** What a caravan to the Hôtel des Ventes carries (saved by {@link Contracts}, which has the registries). */
    public final java.util.List<net.minecraft.world.item.ItemStack> goods = new java.util.ArrayList<>();
    /** What the Empire pays for {@link #goods} on arrival, fixed at departure. */
    public long fixedTotal;

    public Contract(final long id, final int seller, final int buyer, final String crate, final int quantity, final long unitPrice)
    {
        this.id = id;
        this.seller = seller;
        this.buyer = buyer;
        this.crate = crate;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public boolean imperial()
    {
        return buyer == IMPERIAL;
    }

    /** A caravan of goods to the Hôtel des Ventes, not of crates. */
    public boolean hotelVentes()
    {
        return HOTEL_VENTES.equals(crate);
    }

    public long escortPaid()
    {
        return escortFromTreasury + escortFromPurse;
    }

    public long total()
    {
        return hotelVentes() ? fixedTotal : unitPrice * quantity;
    }

    /**
     * The part of the escrow already earned by the seller: the price of the crates filed at the buyer's before the caravan
     * was lost or turned back.
     */
    public long escrowDelivered()
    {
        final int delivered = quantity - carried();
        return quantity <= 0 ? 0 : Math.round((double) escrow * delivered / quantity);
    }

    /** The crates still with the caravan: all of them until it waits at the buyer's door and starts filing them. */
    public int carried()
    {
        return state == WAITING ? Math.clamp(left, 0, quantity) : quantity;
    }

    public BlockPos cell(final int index)
    {
        return BlockPos.of(path[Math.clamp(index, 0, path.length - 1)]);
    }

    public CompoundTag save()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putLong("id", id);
        tag.putInt("seller", seller);
        tag.putInt("buyer", buyer);
        tag.putString("crate", crate);
        tag.putInt("quantity", quantity);
        tag.putLong("unitPrice", unitPrice);
        tag.putInt("state", state);
        tag.putLong("escrow", escrow);
        tag.putLongArray("path", path);
        tag.putDouble("progress", progress);
        tag.putInt("left", left);
        tag.putInt("escort", escort);
        tag.putLong("escortTreasury", escortFromTreasury);
        tag.putLong("escortPurse", escortFromPurse);
        if (escortPayer != null)
        {
            tag.putUUID("escortPayer", escortPayer);
        }
        tag.putInt("swordsmen", swordsmenLeft);
        tag.putInt("archers", archersLeft);
        tag.putLong("fixedTotal", fixedTotal);
        return tag;
    }

    public static Contract load(final CompoundTag tag)
    {
        final Contract contract = new Contract(tag.getLong("id"), tag.getInt("seller"), tag.getInt("buyer"), tag.getString("crate"), tag.getInt("quantity"), tag.getLong("unitPrice"));
        contract.state = tag.getInt("state");
        contract.escrow = tag.getLong("escrow");
        contract.path = tag.getLongArray("path");
        contract.progress = tag.getDouble("progress");
        contract.left = tag.getInt("left");
        // Saves from before the escort have none of these: tier 0
        contract.escort = tag.getInt("escort");
        contract.escortFromTreasury = tag.getLong("escortTreasury");
        contract.escortFromPurse = tag.getLong("escortPurse");
        contract.escortPayer = tag.hasUUID("escortPayer") ? tag.getUUID("escortPayer") : null;
        contract.swordsmenLeft = tag.getInt("swordsmen");
        contract.archersLeft = tag.getInt("archers");
        contract.fixedTotal = tag.getLong("fixedTotal");
        return contract;
    }
}
