package fr.kodistan.interregne.politics.membres;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.Net;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * The abandoned town's packets (lot 4 of tuto-suite). The client half is set by {@code client/hut/membres/AbandonClient}
 * through {@link Net#onClient}: this class never names a client class.
 */
public final class AbandonPaquets
{
    private static final int TEXTE = 256;

    private AbandonPaquets()
    {
    }

    private static ResourceLocation id(final String path)
    {
        return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, path);
    }

    /** S→C: every abandoned town's id, at login and after each change (the client stops its town hall click). */
    public record Liste(List<Integer> villes) implements CustomPacketPayload
    {
        public static final Type<Liste> TYPE = new Type<>(id("abandon_liste"));
        public static final StreamCodec<FriendlyByteBuf, Liste> STREAM_CODEC = StreamCodec.of(
          (buf, p) -> {
              buf.writeVarInt(p.villes().size());
              p.villes().forEach(buf::writeVarInt);
          },
          buf -> {
              final int n = Math.min(buf.readVarInt(), 4096);
              final List<Integer> l = new ArrayList<>(n);
              for (int i = 0; i < n; i++)
              {
                  l.add(buf.readVarInt());
              }
              return new Liste(List.copyOf(l));
          });

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /**
     * S→C: opens the abandoned town's screen (its town hall was clicked).
     *
     * @param refus why this player may not claim it, "" if he may
     */
    public record Ouvrir(int ville, String nom, int niveau, int habitants, long tresor, String refus) implements CustomPacketPayload
    {
        public static final Type<Ouvrir> TYPE = new Type<>(id("abandon_ouvrir"));
        public static final StreamCodec<FriendlyByteBuf, Ouvrir> STREAM_CODEC = StreamCodec.of(
          (buf, p) -> {
              buf.writeVarInt(p.ville());
              buf.writeUtf(p.nom(), TEXTE);
              buf.writeVarInt(p.niveau());
              buf.writeVarInt(p.habitants());
              buf.writeVarLong(p.tresor());
              buf.writeUtf(p.refus(), TEXTE);
          },
          buf -> new Ouvrir(buf.readVarInt(), buf.readUtf(TEXTE), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readUtf(TEXTE)));

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** C→S: claim this abandoned town. */
    public record Revendiquer(int ville) implements CustomPacketPayload
    {
        public static final Type<Revendiquer> TYPE = new Type<>(id("abandon_revendiquer"));
        public static final StreamCodec<FriendlyByteBuf, Revendiquer> STREAM_CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.ville()),
          buf -> new Revendiquer(buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /** S→C: the answer to a claim (ok: the screen closes, the notice tells the rest). */
    public record Reponse(boolean ok, String refus) implements CustomPacketPayload
    {
        public static final Type<Reponse> TYPE = new Type<>(id("abandon_reponse"));
        public static final StreamCodec<FriendlyByteBuf, Reponse> STREAM_CODEC = StreamCodec.of(
          (buf, p) -> {
              buf.writeBoolean(p.ok());
              buf.writeUtf(p.refus(), TEXTE);
          },
          buf -> new Reponse(buf.readBoolean(), buf.readUtf(TEXTE)));

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(Revendiquer.TYPE, Revendiquer.STREAM_CODEC, Abandon::onRevendiquer);
        Net.toClientDelegated(r, Liste.TYPE, Liste.STREAM_CODEC);
        Net.toClientDelegated(r, Ouvrir.TYPE, Ouvrir.STREAM_CODEC);
        Net.toClientDelegated(r, Reponse.TYPE, Reponse.STREAM_CODEC);
    }
}
