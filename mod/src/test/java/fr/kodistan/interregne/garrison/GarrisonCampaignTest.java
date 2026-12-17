package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.IColony;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * GUE-01: the guards away at war are written in the garrison's save, so a server that crashes meanwhile brings them home
 * at the next start, and only those that neither came back nor fell.
 */
class GarrisonCampaignTest
{
    private static IColony colony(final int id)
    {
        return (IColony) Proxy.newProxyInstance(GarrisonCampaignTest.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) ->
          switch (method.getName())
          {
              case "getID" -> id;
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    private static GarrisonRoster reload(final GarrisonRoster roster)
    {
        return GarrisonRoster.load(roster.save(new CompoundTag(), null), null);
    }

    @Test
    void guardsAtWarSurviveASaveAndComeBackOnce()
    {
        final IColony colony = colony(7);
        GarrisonRoster roster = new GarrisonRoster();
        roster.leave(colony, 11, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.LEGIONNAIRE, 3));
        roster.leave(colony, 12, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.LEGIONNAIRE, 2));
        roster.leave(colony, 13, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.ARCHERE, 3));
        roster = reload(roster);
        assertEquals(3, roster.atWar(7), "the three guards at war are in the save");

        roster.settle(7, Garrison.LEGIONNAIRE, 2);
        roster.settle(7, Garrison.ARCHERE, 3);
        assertEquals(1, roster.atWar(7), "one légionnaire of level 2 and the archère are home");

        roster.strandCampaigns();
        assertEquals(0, roster.atWar(7), "at start, whoever is still at war is cut off");
        roster = reload(roster);
        final Map<Integer, List<GarrisonRoster.Campaigner>> stranded = roster.takeStranded();
        assertEquals(1, stranded.get(7).size());
        assertEquals(3, stranded.get(7).get(0).level(), "the level-3 légionnaire is the one still out");
        assertEquals(11, stranded.get(7).get(0).citizen());
        assertTrue(reload(roster).takeStranded().isEmpty(), "brought back once, never twice");
    }

    @Test
    void aGuardOfAnotherLevelIsSettledWhenNoneMatches()
    {
        final GarrisonRoster roster = new GarrisonRoster();
        roster.leave(colony(4), 1, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.LEGIONNAIRE, 2));
        roster.settle(4, Garrison.ARCHERE, 2);
        assertEquals(1, roster.atWar(4), "an archère never settles a légionnaire");
        roster.settle(4, Garrison.LEGIONNAIRE, 5);
        assertEquals(0, roster.atWar(4));
    }

    @Test
    void aGoneColonyLeavesNoSoldierToBringBack()
    {
        final GarrisonRoster roster = new GarrisonRoster();
        roster.leave(colony(9), 1, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.LEGIONNAIRE, 1));
        roster.strandCampaigns();
        roster.leave(colony(9), 2, new GarrisonRoster.Guard(UUID.randomUUID(), Garrison.LEGIONNAIRE, 1));
        roster.forgetCampaigns(9);
        assertEquals(0, roster.atWar(9));
        assertTrue(roster.takeStranded().isEmpty());
    }
}
