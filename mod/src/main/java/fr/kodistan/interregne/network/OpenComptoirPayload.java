package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: open (or refresh) a Comptoir régional's window.
 *
 * @param region      the colony's crate id, empty while unassigned.
 * @param nextSeconds seconds per crate at the next level, 0 at the top level.
 * @param upgradeCost Couronnes for the next level, -1 at the top level.
 * @param reserve     crates the reserve holds at this level; production stops when full.
 * @param nextReserve the reserve at the next level, -1 at the top level.
 * @param warehouse   {@link #WAREHOUSE_NONE}, {@link #WAREHOUSE_UNLOADED} or {@link #WAREHOUSE_READY}.
 * @param room        crates the warehouse racks can still take, 0 unless ready.
 * @param carryMilli  thousandths of a crate carried over to the next collection.
 * @param spoils      pillaged crates kept outside the cap, indexed by crate ordinal.
 * @param assault     an assault on the colony is under way: no game, no cashing.
 * @param secondsLeft seconds until the next crate.
 */
public record OpenComptoirPayload(BlockPos comptoir, String colonyName, String region, int level, int seconds, int nextSeconds, long upgradeCost,
                                  int stock, int reserve, int nextReserve, byte warehouse, int room, int carryMilli, int[] spoils, boolean assault,
                                  int secondsLeft, long purse) implements CustomPacketPayload
{
    public static final byte WAREHOUSE_NONE = 0;

    public static final byte WAREHOUSE_UNLOADED = 1;

    public static final byte WAREHOUSE_READY = 2;

    /**
     * Guards the client against a corrupt length; there are far fewer crate types than this.
     */
    private static final int MAX_SPOIL_TYPES = 64;

    public static final Type<OpenComptoirPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "open_comptoir"));

    public static final StreamCodec<FriendlyByteBuf, OpenComptoirPayload> STREAM_CODEC = StreamCodec.ofMember(OpenComptoirPayload::write, OpenComptoirPayload::read);

    private static OpenComptoirPayload read(final FriendlyByteBuf buf)
    {
        final BlockPos comptoir = buf.readBlockPos();
        final String colonyName = buf.readUtf();
        final String region = buf.readUtf();
        final int level = buf.readVarInt();
        final int seconds = buf.readVarInt();
        final int nextSeconds = buf.readVarInt();
        final long upgradeCost = buf.readVarLong();
        final int stock = buf.readVarInt();
        final int reserve = buf.readVarInt();
        final int nextReserve = buf.readVarInt();
        final byte warehouse = buf.readByte();
        final int room = buf.readVarInt();
        final int carryMilli = buf.readVarInt();
        final int count = buf.readVarInt();
        if (count < 0 || count > MAX_SPOIL_TYPES)
        {
            throw new IllegalArgumentException("open_comptoir: " + count + " spoil types");
        }
        final int[] spoils = new int[count];
        for (int i = 0; i < count; i++)
        {
            spoils[i] = buf.readVarInt();
        }
        final boolean assault = buf.readBoolean();
        final int secondsLeft = buf.readVarInt();
        final long purse = buf.readVarLong();
        return new OpenComptoirPayload(comptoir, colonyName, region, level, seconds, nextSeconds, upgradeCost, stock, reserve, nextReserve, warehouse, room,
          carryMilli, spoils, assault, secondsLeft, purse);
    }

    private void write(final FriendlyByteBuf buf)
    {
        buf.writeBlockPos(comptoir);
        buf.writeUtf(colonyName);
        buf.writeUtf(region);
        buf.writeVarInt(level);
        buf.writeVarInt(seconds);
        buf.writeVarInt(nextSeconds);
        buf.writeVarLong(upgradeCost);
        buf.writeVarInt(stock);
        buf.writeVarInt(reserve);
        buf.writeVarInt(nextReserve);
        buf.writeByte(warehouse);
        buf.writeVarInt(room);
        buf.writeVarInt(carryMilli);
        buf.writeVarInt(spoils.length);
        for (final int spoil : spoils)
        {
            buf.writeVarInt(spoil);
        }
        buf.writeBoolean(assault);
        buf.writeVarInt(secondsLeft);
        buf.writeVarLong(purse);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
