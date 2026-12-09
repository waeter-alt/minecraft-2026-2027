package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: the portal keeper's list as this player sees it. Opens the window, or refreshes it after an
 * action with {@code notice} (empty for none; {@code ok} false for a refusal).
 */
public record PortalStatePayload(int entity, List<Row> rows, String notice, boolean ok) implements CustomPacketPayload
{
    /**
     * @param dungeon whether it is one of the three dungeons (else an arena);
     * @param active  whether it has a destination, so stepping in takes you there;
     * @param queue   how many people wait for it;
     * @param mine    this player's place in its line (1 = next), 0 when not waiting for it.
     */
    public record Row(int index, String name, boolean dungeon, boolean active, int queue, int mine)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, Row::index,
          ByteBufCodecs.STRING_UTF8, Row::name,
          ByteBufCodecs.BOOL, Row::dungeon,
          ByteBufCodecs.BOOL, Row::active,
          ByteBufCodecs.VAR_INT, Row::queue,
          ByteBufCodecs.VAR_INT, Row::mine,
          Row::new);
    }

    public static final Type<PortalStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_portails_etat"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PortalStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, PortalStatePayload::entity,
      Row.STREAM_CODEC.apply(ByteBufCodecs.list()), PortalStatePayload::rows,
      ByteBufCodecs.STRING_UTF8, PortalStatePayload::notice,
      ByteBufCodecs.BOOL, PortalStatePayload::ok,
      PortalStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
