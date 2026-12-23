package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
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
 * @param phase {@link #AUCUNE}, {@link #APPROCHE}, {@link #ASSAUT}, {@link #RECONSTRUIRE}, {@link #VENGEANCE}, {@link #DETRUITE}
 */
public record RivaleSyncPayload(String nom, long pos, int phase) implements CustomPacketPayload
{
    /** No rival (yet, or the town is out of the tutorial). */
    public static final int AUCUNE = 0;
    /** The rival stands and its troops are about to attack. */
    public static final int APPROCHE = 1;
    /** Its troops assault the player's town. */
    public static final int ASSAUT = 2;
    /** The player lost: its town has ruins to rebuild before the rival attacks again. */
    public static final int RECONSTRUIRE = 3;
    /** The assault repelled: the player's turn (declare, launch, take its town hall). */
    public static final int VENGEANCE = 4;
    /** Its town hall taken: only ruins are left. */
    public static final int DETRUITE = 5;

    public static final RivaleSyncPayload VIDE = new RivaleSyncPayload("", 0L, AUCUNE);

    public static final Type<RivaleSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_rivale"));

    public static final StreamCodec<FriendlyByteBuf, RivaleSyncPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.nom(), 128);
          buf.writeLong(p.pos());
          buf.writeVarInt(p.phase());
      },
      buf -> new RivaleSyncPayload(buf.readUtf(128), buf.readLong(), buf.readVarInt()));

    /** Client side: who keeps it (client/tutorial); a dedicated server never links a client class. */
    public static volatile Consumer<RivaleSyncPayload> clientSink = p -> {
    };

    /** Client side: the last one received. */
    public static volatile RivaleSyncPayload lastReceived = VIDE;

    public RivaleSyncPayload
    {
        nom = nom == null ? "" : nom;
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
