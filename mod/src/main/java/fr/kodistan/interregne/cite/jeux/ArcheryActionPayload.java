package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the shooting master or the master archer whose entity id is {@code entity}: {@link #START} a paid game,
 * or {@link #SHOP} open the shop (bows and arrows). {@link #QUIT} needs no vendor: the shooter held Shift to give up their game.
 */
public record ArcheryActionPayload(int entity, int action) implements CustomPacketPayload
{
    public static final int START = 1;
    public static final int SHOP  = 2;
    public static final int QUIT  = 3;

    public static final Type<ArcheryActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_tir_action"));

    public static final StreamCodec<ByteBuf, ArcheryActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ArcheryActionPayload::entity,
      ByteBufCodecs.VAR_INT, ArcheryActionPayload::action,
      ArcheryActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
