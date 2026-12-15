package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the vendor whose entity id is {@code entity}: one click on a service line. {@code index} names
 * the line (a resale lot, an inventory slot, a horse) and {@code quote} is the price the player saw: the server
 * answers with a fresh window instead of charging when the price is no longer that one.
 */
public record ServiceActionPayload(int entity, int action, int index, long quote) implements CustomPacketPayload
{
    /** Buy one unit of a resale lot. */
    public static final int BUY_LOT   = 1;
    /** Sell the stack in an inventory slot to the Empire. */
    public static final int SELL_SLOT = 2;
    /** Repair the item in an inventory slot, or every damaged item with index {@link #ALL}. */
    public static final int REPAIR    = 3;
    /** Buy horse number {@code index} of the stables. */
    public static final int BUY_HORSE = 4;
    /**
     * Sell at once every bag stack (hotbar and held item excluded) the Empire lists by name or tag; {@code quote} is the
     * total shown on the button.
     */
    public static final int SELL_ALL  = 5;
    /** Buy back recent sale {@code index} (its stable id) for {@code quote}, the price received. */
    public static final int BUY_BACK  = 6;

    public static final int ALL = -1;

    public static final Type<ServiceActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_service_action"));

    public static final StreamCodec<ByteBuf, ServiceActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ServiceActionPayload::entity,
      ByteBufCodecs.VAR_INT, ServiceActionPayload::action,
      ByteBufCodecs.VAR_INT, ServiceActionPayload::index,
      ByteBufCodecs.VAR_LONG, ServiceActionPayload::quote,
      ServiceActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
