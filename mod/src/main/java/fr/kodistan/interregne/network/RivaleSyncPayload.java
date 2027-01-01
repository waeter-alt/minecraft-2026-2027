package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.tutorial.Butin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/**
 * Server to client: the rival town of the player's town in the tutorial's war act (tutorial.Rivale), for the card and the
 * world arrow. Sent to the town's members when it changes, at login and every few seconds.
 *
 * @param nom   its name, empty without a rival
 * @param pos   its town hall ({@code BlockPos.asLong}), 0 without a rival
 * @param phase {@link #AUCUNE}, {@link #APPROCHE}, {@link #ASSAUT}, {@link #RECONSTRUIRE}, {@link #VENGEANCE}, {@link #DETRUITE}, {@link #SANS_SOLDAT}
 * @param messager where its messenger stands ({@code BlockPos.asLong}), 0 without one
 * @param depot its crates are in a Dépôt still to destroy; without one they come with the victory
 * @param couronnes what the town may still take from it, and {@code caisses}: an attack that failed may have taken some
 */
public record RivaleSyncPayload(String nom, long pos, int phase, long messager, boolean depot, int couronnes, int caisses) implements CustomPacketPayload
{
    /** No rival (yet, or the town is out of the tutorial). */
    public static final int AUCUNE = 0;
    /** Its messenger waits in the player's town: the assault starts on « Je suis prêt ». */
    public static final int APPROCHE = 1;
    /** Its troops assault the player's town. */
    public static final int ASSAUT = 2;
    /** Its town has ruins, which rise again by themselves and for free. */
    public static final int RECONSTRUIRE = 3;
    /** The assault repelled: the player's turn (attack it, take its town hall). */
    public static final int VENGEANCE = 4;
    /** Its town hall taken: only ruins are left. */
    public static final int DETRUITE = 5;
    /** As {@link #APPROCHE}, and the player's town has no soldier. */
    public static final int SANS_SOLDAT = 6;
    /** The rival is being built, or its troops are on their way: nothing to do. */
    public static final int EN_ROUTE = 7;

    public static final RivaleSyncPayload VIDE = new RivaleSyncPayload("", 0L, AUCUNE, 0L, true, Butin.COURONNES, Butin.CAISSES);

    public static final Type<RivaleSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_rivale"));

    public static final StreamCodec<FriendlyByteBuf, RivaleSyncPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.nom(), 128);
          buf.writeLong(p.pos());
          buf.writeVarInt(p.phase());
          buf.writeLong(p.messager());
          buf.writeBoolean(p.depot());
          buf.writeVarInt(p.couronnes());
          buf.writeVarInt(p.caisses());
      },
      buf -> new RivaleSyncPayload(buf.readUtf(128), buf.readLong(), buf.readVarInt(), buf.readLong(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt()));

    /** Client side: who keeps it (client/tutorial); a dedicated server never links a client class. */
    public static volatile Consumer<RivaleSyncPayload> clientSink = p -> {
    };

    /** Client side: the last one received. */
    public static volatile RivaleSyncPayload lastReceived = VIDE;

    public RivaleSyncPayload
    {
        nom = nom == null ? "" : nom;
    }

    /**
     * Whether a town of the diplomacy page is this rival: same town hall column (or same name), in every phase. It is
     * {@link #AUCUNE} as well while the rival stands and no member is near the town.
     */
    public boolean designe(final int x, final int z, final String ville)
    {
        return pos != 0L && (x == BlockPos.getX(pos) && z == BlockPos.getZ(pos) || !nom.isEmpty() && nom.equals(ville));
    }

    public static void deliver(final RivaleSyncPayload payload)
    {
        lastReceived = payload;
        clientSink.accept(payload);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
