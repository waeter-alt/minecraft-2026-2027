package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, every 5 ticks while the use key is held on an airdrop crate: the opening goes on. Without one for
 * 10 ticks the server cancels the opening (mod/docs/mode-pvp.md, 5.7).
 *
 * @param crate entity id of the crate
 */
public record ArenaCrateHoldPayload(int crate) implements CustomPacketPayload
{
    public static final Type<ArenaCrateHoldPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_crate_hold"));

    public static final StreamCodec<ByteBuf, ArenaCrateHoldPayload> STREAM_CODEC =
      StreamCodec.composite(ByteBufCodecs.VAR_INT, ArenaCrateHoldPayload::crate, ArenaCrateHoldPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
