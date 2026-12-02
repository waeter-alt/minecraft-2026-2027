package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the croupier whose entity id is {@code entity}: one spin of {@code game} ({@link CasinoService#SLOTS}
 * or {@link CasinoService#ROULETTE}) at stake number {@code stake} of {@link CasinoService#STAKES}; for the roulette,
 * {@code bet} is the {@link Roulette.Bet} ordinal and {@code pick} the number of a single-number bet.
 */
public record CasinoActionPayload(int entity, int game, int stake, int bet, int pick) implements CustomPacketPayload
{
    public static final Type<CasinoActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_casino_action"));

    public static final StreamCodec<ByteBuf, CasinoActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, CasinoActionPayload::entity,
      ByteBufCodecs.VAR_INT, CasinoActionPayload::game,
      ByteBufCodecs.VAR_INT, CasinoActionPayload::stake,
      ByteBufCodecs.VAR_INT, CasinoActionPayload::bet,
      ByteBufCodecs.VAR_INT, CasinoActionPayload::pick,
      CasinoActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
