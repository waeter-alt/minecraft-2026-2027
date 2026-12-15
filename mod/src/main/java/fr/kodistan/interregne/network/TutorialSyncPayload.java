package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Server to client: where the player stands in the tutorial. Sent at login, when his reference colony changes, and on
 * every change of his state or his colony's.
 *
 * @param colonyKey   his reference colony ({@code RegionalTreasury.keyOf}), empty without one
 * @param actif       false when the tutorial is off (config) or his colony is out of it (test tools): show nothing
 * @param passe       he skipped the tutorial: show nothing, the colony keeps progressing
 * @param objectifs   the colony's objectives reached (step ids)
 * @param visites     his visits (step ids, {@code fin} once the end message is read)
 * @param vus         the first-open tutorials he has seen
 * @param accelerated the (building, level) still sped up for his colony, so every duration shown matches the real one
 * @param caisses     crates of the rewards still waiting for room in the warehouse
 */
public record TutorialSyncPayload(String colonyKey, boolean actif, boolean passe, Set<String> objectifs, Set<String> visites,
                                  Set<String> vus, List<Parcours.Cible> accelerated, int caisses) implements CustomPacketPayload
{
    public static final Type<TutorialSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_sync"));

    public static final StreamCodec<FriendlyByteBuf, TutorialSyncPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.colonyKey());
          buf.writeBoolean(p.actif());
          buf.writeBoolean(p.passe());
          writeStrings(buf, p.objectifs());
          writeStrings(buf, p.visites());
          writeStrings(buf, p.vus());
          buf.writeVarInt(p.accelerated().size());
          for (final Parcours.Cible cible : p.accelerated())
          {
              buf.writeUtf(cible.building());
              buf.writeVarInt(cible.level());
          }
          buf.writeVarInt(p.caisses());
      },
      buf -> {
          final String key = buf.readUtf();
          final boolean actif = buf.readBoolean();
          final boolean passe = buf.readBoolean();
          final Set<String> objectifs = readStrings(buf);
          final Set<String> visites = readStrings(buf);
          final Set<String> vus = readStrings(buf);
          final int count = buf.readVarInt();
          final List<Parcours.Cible> accelerated = new ArrayList<>(count);
          for (int i = 0; i < count; i++)
          {
              accelerated.add(new Parcours.Cible(buf.readUtf(), buf.readVarInt()));
          }
          return new TutorialSyncPayload(key, actif, passe, objectifs, visites, vus, accelerated, buf.readVarInt());
      });

    /**
     * Client side: who receives the payloads. The client tutorial sets it at startup; the registration only knows this
     * field, so a dedicated server never links a client class.
     */
    public static volatile Consumer<TutorialSyncPayload> clientSink = p -> {
    };

    /**
     * Client side: the last payload received, for whoever starts after it came.
     */
    @Nullable
    public static volatile TutorialSyncPayload lastReceived;

    public TutorialSyncPayload
    {
        objectifs = Set.copyOf(objectifs);
        visites = Set.copyOf(visites);
        vus = Set.copyOf(vus);
        accelerated = List.copyOf(accelerated);
    }

    /**
     * Client side, from the registration in {@code InterregneMod}.
     */
    public static void deliver(final TutorialSyncPayload payload)
    {
        lastReceived = payload;
        clientSink.accept(payload);
    }

    private static void writeStrings(final FriendlyByteBuf buf, final Set<String> values)
    {
        buf.writeVarInt(values.size());
        values.forEach(buf::writeUtf);
    }

    private static Set<String> readStrings(final FriendlyByteBuf buf)
    {
        final int count = buf.readVarInt();
        final List<String> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
        {
            values.add(buf.readUtf());
        }
        return Set.copyOf(values);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
