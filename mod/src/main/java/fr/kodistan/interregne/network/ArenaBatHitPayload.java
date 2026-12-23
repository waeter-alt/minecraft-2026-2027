package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, to the batter and the victim: the freeze frame of a bat hit (mod/docs/mode-pvp.md, 5.5). Both
 * freeze camera and inputs for {@code freezeTicks}; the server throws the victim afterwards.
 *
 * @param freezeTicks length of the freeze
 * @param batter      entity id of the batter
 * @param victim      entity id of the victim
 */
public record ArenaBatHitPayload(int freezeTicks, int batter, int victim) implements CustomPacketPayload
{
    public static final Type<ArenaBatHitPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_bat_hit"));

    public static final StreamCodec<ByteBuf, ArenaBatHitPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ArenaBatHitPayload::freezeTicks,
      ByteBufCodecs.VAR_INT, ArenaBatHitPayload::batter,
      ByteBufCodecs.VAR_INT, ArenaBatHitPayload::victim,
      ArenaBatHitPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
