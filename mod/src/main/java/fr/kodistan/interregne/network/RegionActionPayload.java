package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: an operation at a Dépôt Régional or at the Entrepôts de la Couronne.
 * The crate (ordinal) and amount only matter at the market and for {@link #COMPTOIR_CASH_BONUS}.
 */
public record RegionActionPayload(BlockPos block, int action, int crate, int amount) implements CustomPacketPayload
{
    /**
     * Ask for the Dépôt's window state (sent when its hut sheet opens, from anywhere).
     */
    public static final int COMPTOIR_OPEN = 0;

    /**
     * Take the reserve, then the pillaged spoils, into the inventory (within reach of the hut).
     */
    public static final int COMPTOIR_TAKE = 1;

    public static final int MARKET_BUY = 2;

    public static final int MARKET_SELL = 3;

    /**
     * Start a game of La récolte: the server records when it began.
     */
    public static final int COMPTOIR_GAME_START = 4;

    /**
     * Send the reserve to the warehouse without playing.
     */
    public static final int COMPTOIR_CASH = 5;

    /**
     * Send the reserve to the warehouse after a game: amount = catches, crate = resources missed.
     */
    public static final int COMPTOIR_CASH_BONUS = 6;

    public static final Type<RegionActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "region_action"));

    public static final StreamCodec<ByteBuf, RegionActionPayload> STREAM_CODEC = StreamCodec.composite(
      BlockPos.STREAM_CODEC, RegionActionPayload::block,
      ByteBufCodecs.VAR_INT, RegionActionPayload::action,
      ByteBufCodecs.VAR_INT, RegionActionPayload::crate,
      ByteBufCodecs.VAR_INT, RegionActionPayload::amount,
      RegionActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
