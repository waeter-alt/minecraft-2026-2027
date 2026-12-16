package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the founding rules and every town's centre, so the build mode greys a town hall the server would refuse
 * and says how far to go (the client only knows the towns it is subscribed to). Sent at login and whenever a town is founded
 * or deleted.
 */
public record FondationPayload(FondationLimites.Limites limites, List<FondationLimites.Centre> villes) implements CustomPacketPayload
{
    public static final Type<FondationPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "fondation_limites"));

    public static final StreamCodec<FriendlyByteBuf, FondationPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeVarInt(p.limites().citeExclusion());
        buf.writeVarInt(p.limites().espacementVilles());
        buf.writeVarInt(p.limites().rayonRoyaume());
        buf.writeVarInt(p.villes().size());
        for (final FondationLimites.Centre c : p.villes())
        {
            buf.writeUtf(c.dimension());
            buf.writeInt(c.x());
            buf.writeInt(c.z());
        }
    }, buf -> {
        final FondationLimites.Limites limites = new FondationLimites.Limites(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        final int n = buf.readVarInt();
        final List<FondationLimites.Centre> villes = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
        {
            villes.add(new FondationLimites.Centre(buf.readUtf(), buf.readInt(), buf.readInt()));
        }
        return new FondationPayload(limites, List.copyOf(villes));
    });

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
