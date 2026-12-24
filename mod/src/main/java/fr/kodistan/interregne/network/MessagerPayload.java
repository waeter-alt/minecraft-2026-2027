package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the player spoke to the messenger of his town's rival (tutorial.Messager).
 *
 * @param rivale  the rival's name
 * @param soldats soldiers alive in the player's town: without one, « Je suis prêt » stays grey
 */
public record MessagerPayload(String rivale, int soldats) implements CustomPacketPayload
{
    public static final Type<MessagerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_messager"));

    public static final StreamCodec<FriendlyByteBuf, MessagerPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.rivale(), 128);
          buf.writeVarInt(p.soldats());
      },
      buf -> new MessagerPayload(buf.readUtf(128), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
