package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the portal keeper whose entity id is {@code entity}: {@link #JOIN} the line of portal
 * {@code index}, {@link #LEAVE} the line you are in (index ignored), or {@link #ENTER} an active portal at once.
 */
public record PortalActionPayload(int entity, int action, int index) implements CustomPacketPayload
{
    public static final int JOIN  = 1;
    public static final int LEAVE = 2;
    public static final int ENTER = 3;

    public static final Type<PortalActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_portails_action"));

    public static final StreamCodec<ByteBuf, PortalActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, PortalActionPayload::entity,
      ByteBufCodecs.VAR_INT, PortalActionPayload::action,
      ByteBufCodecs.VAR_INT, PortalActionPayload::index,
      PortalActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
