package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: every other colony of the dimension with what stands between it and {@code colony}, for the town hall's
 * Diplomatie page. Also the soldiers {@code colony} can send and its treasury. Aide de clan: the price of one soldier of a
 * contingent and the most a contingent holds. {@code roadCost}: what tracing the road to an ally costs (« Tracer la route »).
 * {@code influence}: what {@code colony} holds, for a page showing a colony other than the player's own (the HUD has the live
 * value of his own).
 */
public record DiplomacySyncPayload(int colony, int legionAvailable, int archersAvailable, long treasury, long aidPrice, int aidMax, List<Entry> entries, long roadCost,
                                   long influence) implements CustomPacketPayload
{
    /** What stands between the two towns. */
    public enum Etat
    {
        NEUTRE,
        /** This colony proposed an alliance and waits for the answer. */
        PROPOSEE,
        /** The other colony proposed one. */
        RECUE,
        ALLIEE,
        /** The other colony is under a shield: it cannot be attacked. */
        PROTEGEE,
        MARCHE,
        BATAILLE;

        public boolean guerre()
        {
            return this == MARCHE || this == BATAILLE;
        }
    }

    public static final int ROAD_NONE = 0;
    public static final int ROAD_BUILDING = 1;
    public static final int ROAD_READY = 2;
    public static final int ROAD_IMPOSSIBLE = 3;
    /** The road's way is being worked out (before its site starts). */
    public static final int ROAD_STUDYING = 4;

    /** {@link Entry#arrivee}: the troops wait for the player (the tutorial's war). */
    public static final int ATTEND_LE_JOUEUR = -1;

    /**
     * What the Diplomatie tab shows of the road between two colonies. A site under way wins over a road already there
     * (a war road turned trade road is laid again), and a failed attempt only shows while there is no road.
     *
     * @param studying its study is under way (the site has not started)
     * @param building a study or a site is under way
     * @param ready    a road joins the two
     * @param why      why the last attempt failed, 0 when none did
     */
    public static int roadState(final boolean studying, final boolean building, final boolean ready, final int why)
    {
        return studying ? ROAD_STUDYING : building ? ROAD_BUILDING : ready ? ROAD_READY : why != 0 ? ROAD_IMPOSSIBLE : ROAD_NONE;
    }

    /**
     * @param bouclierSecondes seconds left on that colony's shield, 0 without one
     * @param arrivee          on the march: seconds before the troops arrive, or {@link #ATTEND_LE_JOUEUR}
     * @param attaquante       at war: {@code colony} is the one that attacks
     * @param troupes          at war: soldiers on the road, or still standing in the battle
     * @param revancheSecondes seconds left to attack that colony for free, 0 without that right
     * @param tributSiPerdu    couronnes {@code colony} pays if it loses a war between the two now (surrender or repelled assault)
     * @param prixInfluence    Influence an attack on that colony costs
     * @param prixRoute        couronnes it costs on top, for the road when it is missing
     * @param roadLevel        the level of the road joining the two when {@code roadState} is {@link #ROAD_READY}
     * @param roadWhy          when it is {@link #ROAD_IMPOSSIBLE}, why ({@code AllianceRoad.WHY_*})
     * @param aidOut           soldiers this colony keeps in reserve for that one; {@code aidIn}: the other way round
     * @param banniere         its banner: a client only knows by itself the towns it has come close to
     * @param engagedOut       soldiers of that contingent still standing while it is out, -1 when it is not; {@code engagedIn}: the other way round
     */
    public record Entry(int id, String name, String owner, int citizens, int x, int z, Etat etat, int bouclierSecondes, int arrivee, boolean attaquante, int troupes,
                        int revancheSecondes, long tributSiPerdu, long prixInfluence, long prixRoute, int roadState, int roadLevel, int roadWhy, int aidOut, int aidIn,
                        int engagedOut, int engagedIn, BannerPatternLayers banniere)
    {
        /** A town with no war, shield nor aid. */
        public Entry(final int id, final String name, final String owner, final int citizens, final int x, final int z, final Etat etat, final int roadState)
        {
            this(id, name, owner, citizens, x, z, etat, 0, 0, false, 0, 0, 0, 20, roadState == ROAD_READY || roadState == ROAD_BUILDING ? 0 : 300, roadState, 1, 0, 0, 0, -1, -1,
              BannerPatternLayers.EMPTY);
        }

        public Entry enGuerre(final int arrivee, final boolean attaquante, final int troupes, final long tributSiPerdu)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, bouclierSecondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, prixInfluence, prixRoute,
              roadState, roadLevel, roadWhy, aidOut, aidIn, engagedOut, engagedIn, banniere);
        }

        public Entry protegee(final int secondes)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, secondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, prixInfluence, prixRoute,
              roadState, roadLevel, roadWhy, aidOut, aidIn, engagedOut, engagedIn, banniere);
        }

        public Entry prix(final long influence, final long route)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, bouclierSecondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, influence, route,
              roadState, roadLevel, roadWhy, aidOut, aidIn, engagedOut, engagedIn, banniere);
        }

        public Entry route(final int niveau, final int why)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, bouclierSecondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, prixInfluence, prixRoute,
              roadState, niveau, why, aidOut, aidIn, engagedOut, engagedIn, banniere);
        }

        public Entry aide(final int out, final int in, final int dehors, final int ici)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, bouclierSecondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, prixInfluence, prixRoute,
              roadState, roadLevel, roadWhy, out, in, dehors, ici, banniere);
        }

        public Entry banniere(final BannerPatternLayers motifs)
        {
            return new Entry(id, name, owner, citizens, x, z, etat, bouclierSecondes, arrivee, attaquante, troupes, revancheSecondes, tributSiPerdu, prixInfluence, prixRoute,
              roadState, roadLevel, roadWhy, aidOut, aidIn, engagedOut, engagedIn, motifs);
        }

        private static void write(final RegistryFriendlyByteBuf buf, final Entry e)
        {
            ByteBufCodecs.VAR_INT.encode(buf, e.id);
            ByteBufCodecs.STRING_UTF8.encode(buf, e.name);
            ByteBufCodecs.STRING_UTF8.encode(buf, e.owner);
            ByteBufCodecs.VAR_INT.encode(buf, e.citizens);
            ByteBufCodecs.INT.encode(buf, e.x);
            ByteBufCodecs.INT.encode(buf, e.z);
            ByteBufCodecs.VAR_INT.encode(buf, e.etat.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, e.bouclierSecondes);
            ByteBufCodecs.INT.encode(buf, e.arrivee);
            ByteBufCodecs.BOOL.encode(buf, e.attaquante);
            ByteBufCodecs.VAR_INT.encode(buf, e.troupes);
            ByteBufCodecs.VAR_INT.encode(buf, e.revancheSecondes);
            ByteBufCodecs.VAR_LONG.encode(buf, e.tributSiPerdu);
            ByteBufCodecs.VAR_LONG.encode(buf, e.prixInfluence);
            ByteBufCodecs.VAR_LONG.encode(buf, e.prixRoute);
            ByteBufCodecs.VAR_INT.encode(buf, e.roadState);
            ByteBufCodecs.VAR_INT.encode(buf, e.roadLevel);
            ByteBufCodecs.VAR_INT.encode(buf, e.roadWhy);
            ByteBufCodecs.VAR_INT.encode(buf, e.aidOut);
            ByteBufCodecs.VAR_INT.encode(buf, e.aidIn);
            ByteBufCodecs.INT.encode(buf, e.engagedOut);
            ByteBufCodecs.INT.encode(buf, e.engagedIn);
            BannerPatternLayers.STREAM_CODEC.encode(buf, e.banniere);
        }

        private static Entry read(final RegistryFriendlyByteBuf buf)
        {
            return new Entry(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
              ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.INT.decode(buf), ByteBufCodecs.INT.decode(buf), Etat.values()[ByteBufCodecs.VAR_INT.decode(buf)],
              ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.INT.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
              ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf),
              ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
              ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.INT.decode(buf), ByteBufCodecs.INT.decode(buf), BannerPatternLayers.STREAM_CODEC.decode(buf));
        }
    }

    public static final Type<DiplomacySyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "diplomacy_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DiplomacySyncPayload> STREAM_CODEC = StreamCodec.of((buf, payload) -> {
        ByteBufCodecs.VAR_INT.encode(buf, payload.colony());
        ByteBufCodecs.VAR_INT.encode(buf, payload.legionAvailable());
        ByteBufCodecs.VAR_INT.encode(buf, payload.archersAvailable());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.treasury());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.aidPrice());
        ByteBufCodecs.VAR_INT.encode(buf, payload.aidMax());
        ByteBufCodecs.VAR_INT.encode(buf, payload.entries().size());
        payload.entries().forEach(entry -> Entry.write(buf, entry));
        ByteBufCodecs.VAR_LONG.encode(buf, payload.roadCost());
        ByteBufCodecs.VAR_LONG.encode(buf, payload.influence());
    }, buf -> {
        final int colony = ByteBufCodecs.VAR_INT.decode(buf);
        final int legion = ByteBufCodecs.VAR_INT.decode(buf);
        final int archers = ByteBufCodecs.VAR_INT.decode(buf);
        final long treasury = ByteBufCodecs.VAR_LONG.decode(buf);
        final long aidPrice = ByteBufCodecs.VAR_LONG.decode(buf);
        final int aidMax = ByteBufCodecs.VAR_INT.decode(buf);
        final int count = ByteBufCodecs.VAR_INT.decode(buf);
        final List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
        {
            entries.add(Entry.read(buf));
        }
        return new DiplomacySyncPayload(colony, legion, archers, treasury, aidPrice, aidMax, entries, ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf));
    });

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
