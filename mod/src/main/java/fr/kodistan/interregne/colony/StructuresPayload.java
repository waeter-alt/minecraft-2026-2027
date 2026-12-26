package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the ground the structures of the world take around a player without a town, {@code {x0, z0, x1, z1}} each,
 * so the tutorial never leads him to found inside one ({@link StructuresProches}). The client cannot know them.
 */
public record StructuresPayload(List<int[]> emprises) implements CustomPacketPayload
{
    public static final Type<StructuresPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "structures_proches"));

    public static final StreamCodec<FriendlyByteBuf, StructuresPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.emprises().size());
        for (final int[] each : p.emprises())
        {
            for (final int v : each)
            {
                buf.writeInt(v);
            }
        }
    }, buf -> {
        final int n = buf.readVarInt();
        final List<int[]> emprises = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            emprises.add(new int[] {buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()});
        }
        return new StructuresPayload(List.copyOf(emprises));
    });

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
