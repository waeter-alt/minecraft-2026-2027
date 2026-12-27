package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Server to client: where the player and his town stand in the tutorial. Sent at login, when his reference town changes,
 * and on every change of his state or his town's.
 *
 * @param colonyKey his reference town ({@code RegionalTreasury.keyOf}), empty without one
 * @param nomVille  its name, empty without one
 * @param actif     false when the tutorial is off (config) or his town is out of it (test tools): show nothing
 * @param passe     he skipped the tutorial: show nothing, the town keeps progressing
 * @param suivi     the objective he (or his town) moved last, empty if none
 * @param caisses   crates of the rewards still waiting for room in the warehouse
 * @param region    the crate his town produces ({@code Crate.id}), empty while it has no region
 */
public record TutorialSyncPayload(String colonyKey, String nomVille, boolean actif, boolean passe, boolean fini,
                                  Map<String, List<Integer>> batiments, Set<String> actions, Set<String> ouverts, Set<String> payes,
                                  Set<String> vus, String suivi, int caisses, String region) implements CustomPacketPayload
{
    public static final Type<TutorialSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_sync"));

    public static final StreamCodec<FriendlyByteBuf, TutorialSyncPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.colonyKey());
          buf.writeUtf(p.nomVille());
          buf.writeBoolean(p.actif());
          buf.writeBoolean(p.passe());
          buf.writeBoolean(p.fini());
          buf.writeVarInt(p.batiments().size());
          p.batiments().forEach((type, levels) -> {
              buf.writeUtf(type);
              buf.writeVarInt(levels.size());
              levels.forEach(buf::writeVarInt);
          });
          writeStrings(buf, p.actions());
          writeStrings(buf, p.ouverts());
          writeStrings(buf, p.payes());
          writeStrings(buf, p.vus());
          buf.writeUtf(p.suivi());
          buf.writeVarInt(p.caisses());
          buf.writeUtf(p.region());
      },
      buf -> {
          final String key = buf.readUtf();
          final String nom = buf.readUtf();
          final boolean actif = buf.readBoolean();
          final boolean passe = buf.readBoolean();
          final boolean fini = buf.readBoolean();
          final int types = buf.readVarInt();
          final Map<String, List<Integer>> batiments = new LinkedHashMap<>();
          for (int i = 0; i < types; i++)
          {
              final String type = buf.readUtf();
              final int count = buf.readVarInt();
              final List<Integer> levels = new ArrayList<>(count);
              for (int j = 0; j < count; j++)
              {
                  levels.add(buf.readVarInt());
              }
              batiments.put(type, levels);
          }
          final Set<String> actions = readStrings(buf);
          final Set<String> ouverts = readStrings(buf);
          final Set<String> payes = readStrings(buf);
          final Set<String> vus = readStrings(buf);
          return new TutorialSyncPayload(key, nom, actif, passe, fini, batiments, actions, ouverts, payes, vus, buf.readUtf(), buf.readVarInt(), buf.readUtf());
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
        final Map<String, List<Integer>> copy = new LinkedHashMap<>();
        batiments.forEach((type, levels) -> copy.put(type, List.copyOf(levels)));
        batiments = Map.copyOf(copy);
        actions = Set.copyOf(actions);
        ouverts = Set.copyOf(ouverts);
        payes = Set.copyOf(payes);
        vus = Set.copyOf(vus);
        nomVille = nomVille == null ? "" : nomVille;
        suivi = suivi == null ? "" : suivi;
        region = region == null ? "" : region;
    }

    /** Without a region: the made-up states of the captures and tests. */
    public TutorialSyncPayload(final String colonyKey, final String nomVille, final boolean actif, final boolean passe, final boolean fini,
      final Map<String, List<Integer>> batiments, final Set<String> actions, final Set<String> ouverts, final Set<String> payes, final Set<String> vus,
      final String suivi, final int caisses)
    {
        this(colonyKey, nomVille, actif, passe, fini, batiments, actions, ouverts, payes, vus, suivi, caisses, "");
    }

    /**
     * The pure state the rules read.
     */
    public Parcours.Etat etat()
    {
        return new Parcours.Etat(batiments, actions, ouverts, payes, vus, passe, fini);
    }

    /**
     * The same state, skipped or not: shown at once on the client before the server answers.
     */
    public TutorialSyncPayload withPasse(final boolean value)
    {
        return new TutorialSyncPayload(colonyKey, nomVille, actif, value, fini, batiments, actions, ouverts, payes, vus, suivi, caisses, region);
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
