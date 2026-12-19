package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client: the answer to a {@link MembresActionPayload}; {@code refus} is the reason shown, "" when ok. */
public record MembresReponsePayload(MembresActionPayload.Action action, boolean ok, String refus) implements CustomPacketPayload
{
    public static final Type<MembresReponsePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_reponse"));

    public static final StreamCodec<FriendlyByteBuf, MembresReponsePayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.action().ordinal());
          buf.writeBoolean(p.ok());
          buf.writeUtf(p.refus(), MembresCodec.TEXTE);
      },
      buf -> new MembresReponsePayload(MembresActionPayload.Action.of(buf.readVarInt()), buf.readBoolean(), buf.readUtf(MembresCodec.TEXTE)));

    public MembresReponsePayload
    {
        refus = MembresCodec.texte(refus);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
