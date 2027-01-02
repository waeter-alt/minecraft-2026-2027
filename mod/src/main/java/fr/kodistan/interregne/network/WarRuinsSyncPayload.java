package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: one colony's buildings in ruins (their hut blocks) and the price to rebuild all of them, plus whether its wall has a
 * war breach open and the flat price to fix it, and how many blocks of players' walls the troops pierced and the
 * price to put them back, so the town hall screen can show the "Tout reconstruire" button
 * (key as RegionalTreasury.keyOf) covering both.
 */
public record WarRuinsSyncPayload(String colony, List<BlockPos> ruines, long price, boolean wallDamaged, long wallPrice, int pierced, long piercedPrice) implements CustomPacketPayload
{
    public static final Type<WarRuinsSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "war_ruins_sync"));

    private static final StreamCodec<ByteBuf, List<BlockPos>> HUTTES = BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<ByteBuf, WarRuinsSyncPayload> STREAM_CODEC = StreamCodec.of((buf, payload) -> {
        ByteBufCodecs.STRING_UTF8.encode(buf, payload.colony());
        HUTTES.encode(buf, payload.ruines());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.price());
        ByteBufCodecs.BOOL.encode(buf, payload.wallDamaged());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.wallPrice());
        ByteBufCodecs.VAR_INT.encode(buf, payload.pierced());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.piercedPrice());
    }, buf -> new WarRuinsSyncPayload(ByteBufCodecs.STRING_UTF8.decode(buf), HUTTES.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf),
      ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf)));

    public int count()
    {
        return ruines.size();
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
