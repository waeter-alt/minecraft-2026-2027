package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: where the player stands with the tutorial's free horse ({@link PremierCheval}), and where the dealer is.
 */
public record PremierChevalPayload(int etape, BlockPos marchand) implements CustomPacketPayload
{
    public static final Type<PremierChevalPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "premier_cheval"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PremierChevalPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, PremierChevalPayload::etape, BlockPos.STREAM_CODEC, PremierChevalPayload::marchand, PremierChevalPayload::new);

    @Override
    public Type<PremierChevalPayload> type()
    {
        return TYPE;
    }
}
