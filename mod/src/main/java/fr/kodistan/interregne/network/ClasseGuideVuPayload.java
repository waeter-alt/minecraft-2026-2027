package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player dismissed one of the skill tree's bubbles for good, kept across logins and restarts.
 *
 * @param quoi {@link #TARD_COMPRIS} (« Compris » on the « Plus tard » bubble) or {@link #OUVERTE_VUE} (« Ta voie est ouverte » seen)
 */
public record ClasseGuideVuPayload(int quoi) implements CustomPacketPayload
{
    public static final int TARD_COMPRIS = 0;
    public static final int OUVERTE_VUE = 1;

    public static final Type<ClasseGuideVuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_guide_vu"));

    public static final StreamCodec<ByteBuf, ClasseGuideVuPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ClasseGuideVuPayload::quoi,
      ClasseGuideVuPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
