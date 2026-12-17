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
    /** A dungeon without a destination yet: it has a line to wait in. */
    public static final int SOON        = 1;
    /** Cannot be used, {@code why} says why: a dungeon's dimension missing, the arena of the day failed to be placed. */
    public static final int UNAVAILABLE = 2;
    /** The arena of the day is being placed: it opens in a moment. */
    public static final int PREPARING   = 3;
    /** No arena: none today, or closed by an admin ({@code why} says which). */
    public static final int CLOSED      = 4;

    /**
     * @param dungeon whether it is one of the three dungeons (else the arena);
     * @param status  {@link #ACTIVE}, {@link #SOON}, {@link #UNAVAILABLE}, {@link #PREPARING} or {@link #CLOSED};
     * @param queue   how many people wait for a dungeon; for the arena, how many play in it;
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
