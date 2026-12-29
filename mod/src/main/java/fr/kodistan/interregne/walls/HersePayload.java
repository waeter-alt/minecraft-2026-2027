package fr.kodistan.interregne.walls;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, to the players in sight of it: a town wall's portcullis starts to fall, or to rise. The client draws
 * the panel moving; the blocks themselves change at the impact, or at once on the way up.
 *
 * @param pied   its lowest middle block
 * @param selonX the wall runs along x there
 */
public record HersePayload(BlockPos pied, boolean selonX, int hauteur, boolean bois, boolean fermeture) implements CustomPacketPayload
{
    public static final Type<HersePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "herse"));

    public static final StreamCodec<ByteBuf, HersePayload> STREAM_CODEC = StreamCodec.composite(
      BlockPos.STREAM_CODEC, HersePayload::pied,
      ByteBufCodecs.BOOL, HersePayload::selonX,
      ByteBufCodecs.VAR_INT, HersePayload::hauteur,
      ByteBufCodecs.BOOL, HersePayload::bois,
      ByteBufCodecs.BOOL, HersePayload::fermeture,
      HersePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
