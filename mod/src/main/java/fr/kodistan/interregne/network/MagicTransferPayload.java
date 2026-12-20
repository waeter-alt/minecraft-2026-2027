package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to the players around: goods went from one building to the other through the magic network. One of these per
 * transfer is all the server sends, the client plays the whole animation ({@code client/warehouse/MagicCircles}).
 *
 * @param colony the city, whose color the circles take
 * @param from  hut block the goods left
 * @param to    hut block they reached
 * @param heart which end is the warehouse: {@link #FROM}, {@link #TO} or {@link #NONE}
 * @param delay ticks before the animation starts (goods coming back from a hut that just received its ingredients)
 * @param goods a few kinds of the goods moved, with their quantities; empty when they are not known
 */
public record MagicTransferPayload(int colony, BlockPos from, BlockPos to, int heart, int delay, List<ItemStack> goods) implements CustomPacketPayload
{
    public static final int NONE = 0;
    public static final int FROM = 1;
    public static final int TO = 2;

    /** Kinds of goods named in one transfer, at most. */
    public static final int MAX_KINDS = 4;

    public static final Type<MagicTransferPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "magic_transfer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MagicTransferPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, MagicTransferPayload::colony,
      BlockPos.STREAM_CODEC, MagicTransferPayload::from,
      BlockPos.STREAM_CODEC, MagicTransferPayload::to,
      ByteBufCodecs.VAR_INT, MagicTransferPayload::heart,
      ByteBufCodecs.VAR_INT, MagicTransferPayload::delay,
      ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_KINDS)), MagicTransferPayload::goods,
      MagicTransferPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
