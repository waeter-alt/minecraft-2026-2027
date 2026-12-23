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
 * Server to client: open the Trône impérial window. Intendants get the edict controls; everyone sees the tithe and the
 * ranking of the colonies.
 *
 * @param weight      the tithe's weight, as a TitheWeight ordinal.
 * @param secondsLeft seconds before the current tithe is due; meaningless when none is running.
 * @param autopilot   no Intendant is online, the Empire runs itself.
 * @param colonyName  the player's colony, empty when they have none.
 * @param basket      what the colony's tithe asks, by crate ordinal; owed what it still has to deliver.
 * @param ownColony   the id of the colony whose Influence the player shares, -1 without one.
 * @param standings   every Overworld colony, highest Influence first: the ranking shows the top, the edicts may aim at any.
 */
public record OpenThronePayload(BlockPos throne, boolean intendant, int weight, boolean titheActive, long secondsLeft, boolean autopilot, String colonyName,
                                int[] basket, int[] owed, long treasury, int ownColony, List<Standing> standings) implements CustomPacketPayload
{
    /**
     * One colony of the ranking.
     */
    public record Standing(int id, String name, long influence)
    {
    }

    public static final Type<OpenThronePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "open_throne"));

    public static final StreamCodec<FriendlyByteBuf, OpenThronePayload> STREAM_CODEC = StreamCodec.ofMember(OpenThronePayload::write, OpenThronePayload::read);

    private static OpenThronePayload read(final FriendlyByteBuf buf)
    {
        final BlockPos throne = buf.readBlockPos();
        final boolean intendant = buf.readBoolean();
        final int weight = buf.readVarInt();
        final boolean titheActive = buf.readBoolean();
        final long secondsLeft = buf.readVarLong();
        final boolean autopilot = buf.readBoolean();
        final String colonyName = buf.readUtf();
        final int[] basket = buf.readVarIntArray();
        final int[] owed = buf.readVarIntArray();
        final long treasury = buf.readVarLong();
        final int ownColony = buf.readVarInt();
        final List<Standing> standings = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            standings.add(new Standing(buf.readVarInt(), buf.readUtf(), buf.readVarLong()));
        }
        return new OpenThronePayload(throne, intendant, weight, titheActive, secondsLeft, autopilot, colonyName, basket, owed, treasury, ownColony, standings);
    }

    private void write(final FriendlyByteBuf buf)
    {
        buf.writeBlockPos(throne);
        buf.writeBoolean(intendant);
        buf.writeVarInt(weight);
        buf.writeBoolean(titheActive);
        buf.writeVarLong(secondsLeft);
        buf.writeBoolean(autopilot);
        buf.writeUtf(colonyName);
        buf.writeVarIntArray(basket);
        buf.writeVarIntArray(owed);
        buf.writeVarLong(treasury);
        buf.writeVarInt(ownColony);
        buf.writeVarInt(standings.size());
        for (final Standing standing : standings)
        {
            buf.writeVarInt(standing.id());
            buf.writeUtf(standing.name());
            buf.writeVarLong(standing.influence());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
