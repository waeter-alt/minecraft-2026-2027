package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, from a giant (the Rage, docs/oneshot/arenes-geant-conception.md, 3): only intentions, the server
 * decides everything and ignores a player who is not a giant.
 *
 * @param action {@link #SWEEP} at the attack key's press, {@link #CHARGE} when the use key goes down, {@link #RELEASE}
 *               when it goes up after a CHARGE
 */
public record ArenaGiantInputPayload(int action) implements CustomPacketPayload
{
    public static final int SWEEP = 0;
    public static final int CHARGE = 1;
    public static final int RELEASE = 2;

    public static final Type<ArenaGiantInputPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_giant_input"));

    public static final StreamCodec<ByteBuf, ArenaGiantInputPayload> STREAM_CODEC =
      StreamCodec.composite(ByteBufCodecs.VAR_INT, ArenaGiantInputPayload::action, ArenaGiantInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
