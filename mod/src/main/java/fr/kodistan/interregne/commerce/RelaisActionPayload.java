package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: something done at a colony's Relais commercial. {@code colony} is the player's colony.
 * <ul>
 *   <li>{@link #OPEN}: send the current state;</li>
 *   <li>{@link #OFFER}: offer {@code quantity} crates of {@code crate} to colony {@code other} at {@code price} each, with escort tier {@code escort} (0 for none);</li>
 *   <li>{@link #ACCEPT}, {@link #CANCEL}: answer or withdraw contract {@code contract}.</li>
 * </ul>
 * {@code offre} is true when a {@link #BUY_IMPERIAL} asks for the crate the Empire offers: taken meanwhile by another member,
 * it is refused, never charged.
 */
public record RelaisActionPayload(int action, int colony, int other, long contract, int crate, int quantity, long price, int escort, boolean offre)
  implements CustomPacketPayload
{
    /** Any action but the offered crate. */
    public RelaisActionPayload(final int action, final int colony, final int other, final long contract, final int crate, final int quantity, final long price,
      final int escort)
    {
        this(action, colony, other, contract, crate, quantity, price, escort, false);
    }

    public static final int OPEN = 0;
    public static final int OFFER = 1;
    public static final int ACCEPT = 2;
    public static final int CANCEL = 3;
    /** Open the colony's road to the Entrepôts de la Couronne whose packed position is in {@code contract} (0 for the nearest). */
    public static final int OPEN_ROUTE = 4;
    /** Send a caravan of {@code quantity} crates of {@code crate} to the Empire, along the road to the Entrepôts at {@code contract}. */
    public static final int SELL_IMPERIAL = 5;
    /**
     * Buy {@code quantity} crates of {@code crate} from the Empire, fetched by a caravan along the road to the destination at
     * {@code contract}; {@code price} is the price the player saw (0 for none), refused if the Empire's is now higher.
     */
    public static final int BUY_IMPERIAL = 6;

    public static final Type<RelaisActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "relais_action"));

    public static final StreamCodec<ByteBuf, RelaisActionPayload> STREAM_CODEC = StreamCodec.of(RelaisActionPayload::write, RelaisActionPayload::read);

    private static void write(final ByteBuf buf, final RelaisActionPayload p)
    {
        ByteBufCodecs.VAR_INT.encode(buf, p.action);
        ByteBufCodecs.VAR_INT.encode(buf, p.colony);
        ByteBufCodecs.VAR_INT.encode(buf, p.other);
        ByteBufCodecs.VAR_LONG.encode(buf, p.contract);
        ByteBufCodecs.VAR_INT.encode(buf, p.crate);
        ByteBufCodecs.VAR_INT.encode(buf, p.quantity);
        ByteBufCodecs.VAR_LONG.encode(buf, p.price);
        ByteBufCodecs.VAR_INT.encode(buf, p.escort);
        ByteBufCodecs.BOOL.encode(buf, p.offre);
    }

    private static RelaisActionPayload read(final ByteBuf buf)
    {
        return new RelaisActionPayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
          ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
          ByteBufCodecs.BOOL.decode(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
