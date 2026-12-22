package fr.kodistan.interregne.mines;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: a mine's state for its hut window, as {@link MinesDesk#state} writes it.
 */
public record MineStatePayload(CompoundTag state) implements CustomPacketPayload
{
    public static final Type<MineStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "mines_etat"));

    public static final StreamCodec<ByteBuf, MineStatePayload> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(MineStatePayload::new, MineStatePayload::state);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
