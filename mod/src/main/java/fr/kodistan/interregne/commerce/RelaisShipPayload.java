package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Client to server: send a caravan of warehouse goods to the Hôtel des Ventes along the road to the Entrepôts at {@code dock}
 * (packed position). {@code goods} holds each good once with the count wanted; {@code quote} is the total the player saw.
 */
public record RelaisShipPayload(int colony, long dock, List<ItemStack> goods, long quote) implements CustomPacketPayload
{
    /** Kinds of goods one request may name. */
    public static final int MAX_KINDS = 64;

    public static final Type<RelaisShipPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "relais_ship"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RelaisShipPayload> STREAM_CODEC = StreamCodec.of(RelaisShipPayload::write, RelaisShipPayload::read);

    private static void write(final RegistryFriendlyByteBuf buf, final RelaisShipPayload p)
    {
        buf.writeVarInt(p.colony);
        buf.writeVarLong(p.dock);
        buf.writeVarInt(p.goods.size());
        for (final ItemStack good : p.goods)
        {
            ItemStack.STREAM_CODEC.encode(buf, good.copyWithCount(1));
            buf.writeVarInt(good.getCount());
        }
        buf.writeVarLong(p.quote);
    }

    private static RelaisShipPayload read(final RegistryFriendlyByteBuf buf)
    {
        final int colony = buf.readVarInt();
        final long dock = buf.readVarLong();
        final int size = Math.min(buf.readVarInt(), MAX_KINDS);
        final List<ItemStack> goods = new ArrayList<>();
        for (int i = 0; i < size; i++)
        {
            final ItemStack one = ItemStack.STREAM_CODEC.decode(buf);
            goods.add(one.copyWithCount(Math.max(0, buf.readVarInt())));
        }
        return new RelaisShipPayload(colony, dock, goods, buf.readVarLong());
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
