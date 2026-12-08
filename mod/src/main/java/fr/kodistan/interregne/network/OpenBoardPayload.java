package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the Intendants' dashboard, a live picture of the Empire. The ranking of the colonies and their banks is
 * for every reader; what the players carry on them is sent to the Intendants only (the list is empty for the others).
 */
public record OpenBoardPayload(BlockPos board, boolean intendant, long empireTreasury, int online, List<ColonyRow> colonies, List<CarrierRow> carriers)
  implements CustomPacketPayload
{
    /**
     * One colony: who rules it, how big it is, the Influence its owner holds and what its regional bank keeps.
     */
    public record ColonyRow(String name, String owner, int citizens, int buildings, long influence, long bank, long capacity)
    {
    }

    /**
     * One online player and the Couronnes they carry (the colony's name, empty when they have none).
     */
    public record CarrierRow(String player, String colony, long carried)
    {
    }

    public static final Type<OpenBoardPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "open_board"));

    public static final StreamCodec<FriendlyByteBuf, OpenBoardPayload> STREAM_CODEC = StreamCodec.ofMember(OpenBoardPayload::write, OpenBoardPayload::read);

    private static OpenBoardPayload read(final FriendlyByteBuf buf)
    {
        final BlockPos board = buf.readBlockPos();
        final boolean intendant = buf.readBoolean();
        final long treasury = buf.readVarLong();
        final int online = buf.readVarInt();
        final List<ColonyRow> colonies = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            colonies.add(new ColonyRow(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong()));
        }
        final List<CarrierRow> carriers = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            carriers.add(new CarrierRow(buf.readUtf(), buf.readUtf(), buf.readVarLong()));
        }
        return new OpenBoardPayload(board, intendant, treasury, online, colonies, carriers);
    }

    private void write(final FriendlyByteBuf buf)
    {
        buf.writeBlockPos(board);
        buf.writeBoolean(intendant);
        buf.writeVarLong(empireTreasury);
        buf.writeVarInt(online);
        buf.writeVarInt(colonies.size());
        for (final ColonyRow row : colonies)
        {
            buf.writeUtf(row.name());
            buf.writeUtf(row.owner());
            buf.writeVarInt(row.citizens());
            buf.writeVarInt(row.buildings());
            buf.writeVarLong(row.influence());
            buf.writeVarLong(row.bank());
            buf.writeVarLong(row.capacity());
        }
        buf.writeVarInt(carriers.size());
        for (final CarrierRow row : carriers)
        {
            buf.writeUtf(row.player());
            buf.writeUtf(row.colony());
            buf.writeVarLong(row.carried());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
