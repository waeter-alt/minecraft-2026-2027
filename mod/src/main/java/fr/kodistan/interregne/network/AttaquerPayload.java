package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: {@code ville} attacks {@code cible} with these soldiers, at the prices its page showed. A real price
 * above them is refused: nobody pays more than what he saw.
 */
public record AttaquerPayload(int ville, int cible, int legionnaires, int archeres, long influenceVue, long routeVue) implements CustomPacketPayload
{
    public static final Type<AttaquerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "attaquer"));

    public static final StreamCodec<ByteBuf, AttaquerPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, AttaquerPayload::ville,
      ByteBufCodecs.VAR_INT, AttaquerPayload::cible,
      ByteBufCodecs.VAR_INT, AttaquerPayload::legionnaires,
      ByteBufCodecs.VAR_INT, AttaquerPayload::archeres,
      ByteBufCodecs.VAR_LONG, AttaquerPayload::influenceVue,
      ByteBufCodecs.VAR_LONG, AttaquerPayload::routeVue,
      AttaquerPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
