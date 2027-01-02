package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to one player, once per call: the guards of an attacked town draw up, or fall back on its town hall
 * (war.SignalDefense). The horn, the light in the world and the banner are all the client's: nothing else is sent.
 *
 * @param ville  the attacked town's name
 * @param ou     where the light goes: the middle of the ranks, or the town hall
 * @param gardes entity ids of the guards called
 */
public record SignalDefensePayload(Genre genre, Camp camp, String ville, BlockPos ou, List<Integer> gardes) implements CustomPacketPayload
{
    public enum Genre
    {
        FORMATION, REPLI
    }

    /** The guards, for the one who reads: his own town's, an ally's, the enemy's. */
    public enum Camp
    {
        SIEN, ALLIE, ENNEMI
    }

    public static final Type<SignalDefensePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "signal_defense"));

    public static final StreamCodec<FriendlyByteBuf, SignalDefensePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeEnum(p.genre());
        buf.writeEnum(p.camp());
        buf.writeUtf(p.ville());
        buf.writeBlockPos(p.ou());
        buf.writeCollection(p.gardes(), FriendlyByteBuf::writeVarInt);
    }, buf -> new SignalDefensePayload(buf.readEnum(Genre.class), buf.readEnum(Camp.class), buf.readUtf(), buf.readBlockPos(), buf.readList(FriendlyByteBuf::readVarInt)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
