package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;

import java.util.UUID;

/**
 * Client to server, at the vendor whose entity id is {@code entity} ({@link EcurieService#VILLE} at the town's Écurie): what the player does with a horse. {@code race} only counts
 * for a purchase, {@code style} for a purchase or a change of look, {@code cout} is the price the player saw.
 */
public record EcurieActionPayload(int entity, Action action, UUID monture, String race, Style style, int cout) implements CustomPacketPayload
{
    public enum Action
    {
        ACHETER, PARTIR, CHOISIR, STYLE, SOIGNER, REVENDRE,
        /** At the town's Écurie only: the active horse, which is out, goes back to its box and stays the mount. */
        RANGER,
        /**
         * Leaves in the saddle as {@link #PARTIR}, the horse hitched to a cart: {@code race} carries the cart's id
         * ({@link EcurieStatePayload.Charrette#id}), {@code cout} the price seen, 0 when the cart comes from the inventory.
         */
        ATTELER
    }

    private static final Style AUCUN = new Style("", "", "", false, false, "");

    public EcurieActionPayload(final int entity, final Action action, final UUID monture, final int cout)
    {
        this(entity, action, monture, "", AUCUN, cout);
    }

    /** {@link Action#ATTELER}: this horse leaves hitched to this cart, bought at {@code cout} unless the player carries one. */
    public static EcurieActionPayload atteler(final int entity, final UUID monture, final EcurieStatePayload.Charrette charrette, final int cout)
    {
        return new EcurieActionPayload(entity, Action.ATTELER, monture, charrette.id, AUCUN, cout);
    }

    public EcurieActionPayload(final int entity, final Action action)
    {
        this(entity, action, Util.NIL_UUID, 0);
    }

    public static final Type<EcurieActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ecurie_action"));

    public static final StreamCodec<ByteBuf, EcurieActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, EcurieActionPayload::entity,
      ByteBufCodecs.idMapper(i -> Action.values()[Math.floorMod(i, Action.values().length)], Action::ordinal), EcurieActionPayload::action,
      UUIDUtil.STREAM_CODEC, EcurieActionPayload::monture,
      ByteBufCodecs.stringUtf8(32), EcurieActionPayload::race,
      Style.STREAM_CODEC, EcurieActionPayload::style,
      ByteBufCodecs.VAR_INT, EcurieActionPayload::cout,
      EcurieActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
