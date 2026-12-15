package fr.kodistan.interregne.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, the answer to every {@link PnjEditPayload}: whether the player is in the editor mode now, the NPC the
 * action was about (-1 for none), whether it went through, and a short line to show.
 */
public record PnjEditStatePayload(boolean actif, int entity, boolean ok, String message) implements CustomPacketPayload
{
    public static final Type<PnjEditStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_pnj_edit_etat"));

    public static final StreamCodec<ByteBuf, PnjEditStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, PnjEditStatePayload::actif,
      ByteBufCodecs.VAR_INT, PnjEditStatePayload::entity,
      ByteBufCodecs.BOOL, PnjEditStatePayload::ok,
      ByteBufCodecs.STRING_UTF8, PnjEditStatePayload::message,
      PnjEditStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
