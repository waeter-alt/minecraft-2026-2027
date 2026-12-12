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
    /** Stepping in takes you there now. */
    public static final int ACTIVE      = 0;
    /** No destination yet: a dungeon has a line to wait in, the arena only says it opens soon. */
    public static final int SOON        = 1;
    /** A destination is set but its dimension does not exist on this server: {@code why} says so. */
    public static final int UNAVAILABLE = 2;

    /**
     * @param dungeon whether it is one of the three dungeons (else an arena);
     * @param status  {@link #ACTIVE}, {@link #SOON} or {@link #UNAVAILABLE};
     * @param queue   how many people wait for it;
     * @param mine    this player's place in its line (1 = next), 0 when not waiting for it;
     * @param why     what the server answers when it cannot be used (empty when it can, or when its line is open).
     */
    public record Row(int index, String name, boolean dungeon, int status, int queue, int mine, String why)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.of((buf, row) -> {
            buf.writeVarInt(row.index());
            buf.writeUtf(row.name());
            buf.writeBoolean(row.dungeon());
            buf.writeVarInt(row.status());
            buf.writeVarInt(row.queue());
            buf.writeVarInt(row.mine());
            buf.writeUtf(row.why());
        }, buf -> new Row(buf.readVarInt(), buf.readUtf(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf()));

        public boolean active()
        {
            return status == ACTIVE;
        }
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
