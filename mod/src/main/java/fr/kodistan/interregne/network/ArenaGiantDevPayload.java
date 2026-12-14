package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, dev only ({@code /arene dev geant}, for the RouteShot captures, docs/oneshot/arenes-geant-
 * conception.md 4.8): a giant puppet drawn by the client alone at this place, in this state.
 *
 * @param state     {@code repos}, {@code marche}, {@code charge-blanc}, {@code charge-jaune}, {@code charge-rouge},
 *                  {@code onde}, {@code balayage}, {@code souffle}, {@code normal} or {@code retirer}
 * @param skin      {@code controle} (the control skin), {@code local} (the local player's), {@code test-large} /
 *                  {@code test-fin} (our test skins, wide and slim arms) or a default skin of the game, {@code <name>-large}
 *                  / {@code <name>-fin} ({@code steve-large}, {@code efe-fin}...)
 */
public record ArenaGiantDevPayload(double x, double y, double z, float yaw, String state, String skin) implements CustomPacketPayload
{
    public static final Type<ArenaGiantDevPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_giant_dev"));

    public static final StreamCodec<ByteBuf, ArenaGiantDevPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.DOUBLE, ArenaGiantDevPayload::x,
      ByteBufCodecs.DOUBLE, ArenaGiantDevPayload::y,
      ByteBufCodecs.DOUBLE, ArenaGiantDevPayload::z,
      ByteBufCodecs.FLOAT, ArenaGiantDevPayload::yaw,
      ByteBufCodecs.STRING_UTF8, ArenaGiantDevPayload::state,
      ByteBufCodecs.STRING_UTF8, ArenaGiantDevPayload::skin,
      ArenaGiantDevPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
