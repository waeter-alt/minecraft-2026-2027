package fr.kodistan.interregne.walls;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;

public final class WallsNetwork
{
    /**
     * Server to client, just before a {@link WallSyncPayload}: the player's own drawing of that town's wall (trace and
     * gates, flat x, z pairs), which the planner loads back. The sync payload carries the wall as it stands, with the
     * towers moved and the gates added for the roads; empty lists when the wall is gone.
     */
    public record DessinPayload(String colony, List<Integer> trace, List<Integer> userGates) implements CustomPacketPayload
    {
        public static final Type<DessinPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "wall_dessin"));

        private static final StreamCodec<ByteBuf, List<Integer>> FLAT = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(512));

        public static final StreamCodec<ByteBuf, DessinPayload> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.STRING_UTF8, DessinPayload::colony,
          FLAT, DessinPayload::trace,
          FLAT, DessinPayload::userGates,
          DessinPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** Client to server: how many blocks this town's wall misses ({@link Walls#manque}). Asked when the planner loads it. */
    public record EtatDemandePayload(int colony, int trous) implements CustomPacketPayload
    {
        public static final Type<EtatDemandePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "wall_etat_demande"));

        public static final StreamCodec<ByteBuf, EtatDemandePayload> STREAM_CODEC =
          StreamCodec.composite(ByteBufCodecs.VAR_INT, EtatDemandePayload::colony, ByteBufCodecs.VAR_INT, EtatDemandePayload::trous, EtatDemandePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** Server to client: the answer, by the town's key. */
    public record EtatPayload(String colony, int manque, int trous) implements CustomPacketPayload
    {
        public static final Type<EtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "wall_etat"));

        public static final StreamCodec<ByteBuf, EtatPayload> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.STRING_UTF8, EtatPayload::colony,
          ByteBufCodecs.VAR_INT, EtatPayload::manque,
          ByteBufCodecs.VAR_INT, EtatPayload::trous,
          EtatPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** Server to client, to the members of a town whose gates have just shut: the name of the town it is at war with. */
    public record HerseGuerrePayload(String ennemi) implements CustomPacketPayload
    {
        public static final Type<HerseGuerrePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "herse_guerre"));

        public static final StreamCodec<ByteBuf, HerseGuerrePayload> STREAM_CODEC =
          StreamCodec.composite(ByteBufCodecs.STRING_UTF8, HerseGuerrePayload::ennemi, HerseGuerrePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** Client to server: a member's right click on a gate past the hand's reach. */
    public record HerseClicPayload(net.minecraft.world.phys.BlockHitResult vise) implements CustomPacketPayload
    {
        public static final Type<HerseClicPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "herse_clic"));

        public static final StreamCodec<net.minecraft.network.FriendlyByteBuf, HerseClicPayload> STREAM_CODEC =
          StreamCodec.of((buf, payload) -> buf.writeBlockHitResult(payload.vise()), buf -> new HerseClicPayload(buf.readBlockHitResult()));

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(HerseClicPayload.TYPE, HerseClicPayload.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player)
            {
                Herses.deLoin(player, p.vise());
            }
        });
        Net.toClient(r, HersePayload.TYPE, HersePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.HerseAnimation.recevoir(p));
        Net.toClient(r, HerseGuerrePayload.TYPE, HerseGuerrePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.HerseBandeau.montrer(p.ennemi()));
        r.playToServer(EtatDemandePayload.TYPE, EtatDemandePayload.STREAM_CODEC, Walls::onEtat);
        Net.toClient(r, EtatPayload.TYPE, EtatPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientWalls.etat(p));
        r.playToServer(WallBuildPayload.TYPE, WallBuildPayload.STREAM_CODEC, Walls::onBuild);
        r.playToServer(WallDemolishPayload.TYPE, WallDemolishPayload.STREAM_CODEC, Walls::onDemolish);
        Net.toClient(r, DessinPayload.TYPE, DessinPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.WallPlannerScreen.dessin(p));
        Net.toClient(r, WallSyncPayload.TYPE, WallSyncPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientWalls.put(p));
        Net.toClient(r, WallOfferPayload.TYPE, WallOfferPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientWalls.offers(p));
        Net.toClient(r, WallRefusPayload.TYPE, WallRefusPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientWalls.refus(p));
    }

    private WallsNetwork()
    {
    }
}
