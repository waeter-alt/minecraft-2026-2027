package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, from the town's Écurie hut sheet: open the boxes of the Écurie whose hut block is at {@code hutte}. The
 * server opens them only to a member of its town standing at it ({@link EcurieService#ouvrir}).
 */
public record EcurieOuvrirPayload(BlockPos hutte) implements CustomPacketPayload
{
    public static final Type<EcurieOuvrirPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ecurie_ouvrir"));

    public static final StreamCodec<ByteBuf, EcurieOuvrirPayload> STREAM_CODEC = BlockPos.STREAM_CODEC.map(EcurieOuvrirPayload::new, EcurieOuvrirPayload::hutte);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
