package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.commerce.ImperialMarketSeed;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The road to an ally as the Diplomatie tab sees it: which state shows, when the ends are too far for a road, what it
 * costs against the other roads, that the state survives the trip to the client, and when a world gets its first
 * Entrepôts de la Couronne.
 */
class AllianceRoadTest
{
    @BeforeAll
    static void config()
    {
        Defaults.load();
    }

    @Test
    void theRoadStateFollowsTheWorksThenTheRoad()
    {
        final int why = AllianceRoad.WHY_NO_PATH;
        assertEquals(DiplomacySyncPayload.ROAD_STUDYING, DiplomacySyncPayload.roadState(true, true, false, 0), "a study under way shows as such");
        assertEquals(DiplomacySyncPayload.ROAD_BUILDING, DiplomacySyncPayload.roadState(false, true, false, 0), "a site under way shows as such");
        assertEquals(DiplomacySyncPayload.ROAD_BUILDING, DiplomacySyncPayload.roadState(false, true, true, 0), "a war road laid again shows its site");
        assertEquals(DiplomacySyncPayload.ROAD_READY, DiplomacySyncPayload.roadState(false, false, true, why), "a road built hides an older failure");
        assertEquals(DiplomacySyncPayload.ROAD_IMPOSSIBLE, DiplomacySyncPayload.roadState(false, false, false, why), "a failure shows while there is no road");
        assertEquals(DiplomacySyncPayload.ROAD_NONE, DiplomacySyncPayload.roadState(false, false, false, AllianceRoad.WHY_NONE), "no road, nothing tried");
        assertEquals(DiplomacySyncPayload.ROAD_STUDYING, DiplomacySyncPayload.roadState(true, true, false, why), "a new study hides the last failure");
    }

    @Test
    void endsFurtherThanARoadMayRunAreTooFar()
    {
        final int max = RoutePlanning.MAX_DISTANCE;
        final RouteEnds.End home = new RouteEnds.End(BlockPos.ZERO, null, 1, -1, false);
        assertFalse(AllianceRoad.tooFar(home, new RouteEnds.End(new BlockPos(max, 0, 0), null, 2, -1, false)), "exactly the most a road runs is allowed");
        assertTrue(AllianceRoad.tooFar(home, new RouteEnds.End(new BlockPos(max + 1, 0, 0), null, 2, -1, false)), "one block more is too far");
        assertTrue(AllianceRoad.tooFar(home, new RouteEnds.End(new BlockPos(2000, 0, 2000), null, 2, -1, false)), "the distance is measured as the crow flies");
    }

    @Test
    void anAllyRoadCostsLessThanTheWarAndImperialRoads()
    {
        final long ally = Config.ALLIANCE_ROAD_COST.get();
        assertTrue(ally > 0, "tracing again is not free: the free one is the road the signing lays");
        assertTrue(ally < Config.WAR_ROAD_COST.get(), "a road both allies profit from costs less than a war road imposed on an enemy");
        assertTrue(ally < Config.IMPERIAL_ROAD_COST.get(), "and less than the road to the Empire's market");
        assertTrue(ally <= Config.FOUNDING_TREASURY.get() / 2, "a young colony can afford it and still build");
    }

    @Test
    void theRoadStateReachesTheClient()
    {
        final DiplomacySyncPayload.Entry ally = new DiplomacySyncPayload.Entry(7, "Haute-Garde", "Brenn", 31, -300, 260, DiplomacySyncPayload.Etat.ALLIEE, DiplomacySyncPayload.ROAD_READY)
          .route(3, AllianceRoad.WHY_NONE).aide(4, 5, -1, 6);
        final DiplomacySyncPayload.Entry failed = new DiplomacySyncPayload.Entry(8, "Rive-Noire", "Fenn", 12, 200, 700, DiplomacySyncPayload.Etat.PROTEGEE, DiplomacySyncPayload.ROAD_IMPOSSIBLE)
          .route(1, AllianceRoad.WHY_TOO_FAR).protegee(4800).prix(20, 300);
        final DiplomacySyncPayload.Entry enemy = new DiplomacySyncPayload.Entry(9, "Val-Gris", "Ines", 15, -7, 9, DiplomacySyncPayload.Etat.MARCHE, DiplomacySyncPayload.ROAD_NONE)
          .enGuerre(DiplomacySyncPayload.ATTEND_LE_JOUEUR, true, 9, 310);
        final DiplomacySyncPayload sent = new DiplomacySyncPayload(3, 6, 3, 1240L, 150L, 10, List.of(ally, failed, enemy), 250L, 47L);
        final RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        DiplomacySyncPayload.STREAM_CODEC.encode(buf, sent);
        final DiplomacySyncPayload got = DiplomacySyncPayload.STREAM_CODEC.decode(buf);
        assertEquals(sent, got);
        assertEquals(0, buf.readableBytes(), "nothing left unread");
    }

    @Test
    void aWorldGetsItsFirstMarketOnceAndOnlyWhenItHasNone()
    {
        assertTrue(ImperialMarketSeed.needsSeed(false, 0), "a new world gets one");
        assertFalse(ImperialMarketSeed.needsSeed(false, 1), "a world whose market was set by hand gets no other");
        assertFalse(ImperialMarketSeed.needsSeed(true, 0), "a market an Intendant removed stays removed");
        assertFalse(ImperialMarketSeed.needsSeed(true, 2), "done once");
    }
}
