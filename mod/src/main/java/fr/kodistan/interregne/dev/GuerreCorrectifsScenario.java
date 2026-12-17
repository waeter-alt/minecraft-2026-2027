package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.network.WallDemolishPayload;
import fr.kodistan.interregne.network.WarRebuildPayload;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The war's fixes of the pre-test review on a real colony ({@code scenario=guerre-correctifs}, on {@code runServer}, about
 * 3000 ticks):
 * <ul>
 *   <li>GUE-02: « Tout reconstruire » clicked again while the repair sites run pays nothing more and starts no second site;</li>
 *   <li>GUE-03: a ruined building upgraded instead of repaired is no longer a ruin once the upgrade is done;</li>
 *   <li>GUE-07: during an assault the defender's wall can be neither demolished nor retraced, nor « Tout reconstruire »
 *       clicked; once the assault is over the rebuild works again.</li>
 * </ul>
 */
public class GuerreCorrectifsScenario implements ScenarioRunner.WithoutColony
{
    /** At the latest: the sites should be running long before. */
    private static final long SECOND_CLICK = 2000;
    private static final long TIMEOUT = 20000;

    private ServerPlayer officer;
    private IBuilding a;
    private IBuilding b;
    private IBuilding c;
    private long treasuryStart;
    private long secondClick = -1;
    private int sitesAfterSecondClick = -1;
    private long treasuryAfterSecondClick;
    private boolean warPhaseDone;
    private long afterWarTick = -1;
    private long treasuryBeforeAfterWar;
    private final List<String> lines = new ArrayList<>();

    @Override
    public boolean needsColony()
    {
        return true;
    }

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final BlockPos centre = colony.getCenter();
        for (int cz = (centre.getZ() - 160) >> 4; cz <= (centre.getZ() + 160) >> 4; cz++)
        {
            for (int cx = (centre.getX() - 160) >> 4; cx <= (centre.getX() + 160) >> 4; cx++)
            {
                level.setChunkForced(cx, cz, true);
            }
        }
        officer = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("gue-officier".getBytes()), "gue-officier"));
        final ServerPlayer creator = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("gue-createur".getBytes()), "gue-createur"));
        creator.setGameMode(GameType.CREATIVE);
        colony.getPermissions().addPlayer(officer.getGameProfile(), colony.getPermissions().getRankOfficer());
        colony.getPermissions().addPlayer(creator.getGameProfile(), colony.getPermissions().getRankOfficer());
        RegionalTreasury.get(level.getServer()).credit(colony, 1_000_000);

        final List<IBuilding> plain = new ArrayList<>();
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final String id = Huts.id(building);
            if (building.getBuildingLevel() > 0 && !building.getID().equals(colony.getBuildingManager().getTownHall().getID())
                  && !Huts.FARMER.equals(id) && !"barracks".equals(building.getBuildingType().getRegistryName().getPath()))
            {
                plain.add(building);
            }
        }
        c = plain.stream().filter(x -> x.getBuildingLevel() < x.getMaxBuildingLevel()).findFirst().orElse(null);
        plain.remove(c);
        if (c == null || plain.size() < 2)
        {
            throw new IllegalStateException("needs three ordinary buildings, one of them below its max level");
        }
        a = plain.get(0);
        b = plain.get(1);
        final var townHall = colony.getBuildingManager().getTownHall();
        if (townHall.getBuildingLevel() <= c.getBuildingLevel())
        {
            townHall.setBuildingLevel(Math.min(5, c.getBuildingLevel() + 1));
        }
        lines.add("A " + name(a) + ", B " + name(b) + ", C " + name(c) + " lvl " + c.getBuildingLevel());

        // GUE-02: two ruins, « Tout reconstruire » now and again once the sites run
        WarAssaults.debugMarkRuined(level, a.getID());
        WarAssaults.debugMarkRuined(level, b.getID());
        treasuryStart = balance(colony);
        WarAssaults.onRebuildAll(new WarRebuildPayload(colony.getID()), context(officer));

        // GUE-03: a ruin upgraded instead of repaired
        WarAssaults.debugMarkRuined(level, c.getID());
        BuildContext.begin(creator);
        try
        {
            c.requestUpgrade(creator, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
        lines.add("treasury " + treasuryStart + ", repair price " + BuildCosts.forRepair());
        return lines;
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        // The second click comes as a player's does: the town hall reopened while both repair sites run
        if (secondClick < 0 && (sitesOn(colony, a) > 0 && sitesOn(colony, b) > 0 || tick == SECOND_CLICK))
        {
            secondClick = tick;
            WarAssaults.onRebuildAll(new WarRebuildPayload(colony.getID()), context(officer));
            treasuryAfterSecondClick = balance(colony);
        }
        if (secondClick >= 0 && tick == secondClick + 100)
        {
            sitesAfterSecondClick = sitesOn(colony, a) + sitesOn(colony, b);
        }
        if (!warPhaseDone && sitesAfterSecondClick >= 0 && sitesOn(colony, a) + sitesOn(colony, b) + sitesOn(colony, c) == 0)
        {
            warPhaseDone = true;
            judgeRebuild(colony, level);
            duringAssault(colony, level);
            afterWarTick = tick;
        }
    }

    private void judgeRebuild(final IColony colony, final ServerLevel level)
    {
        final long paid = treasuryStart - balance(colony);
        final long once = 2L * BuildCosts.forRepair();
        lines.add((sitesAfterSecondClick == 2 ? "PASS" : "FAIL") + " GUE-02 un seul chantier par ruine après le 2e clic : " + sitesAfterSecondClick + " chantier(s) pour 2 ruines");
        lines.add((paid == once ? "PASS" : "FAIL") + " GUE-02 « Tout reconstruire » payé une fois : " + paid + " payé, attendu " + once
          + " (après le 2e clic : " + (treasuryStart - treasuryAfterSecondClick) + ")");
        lines.add((!WarAssaults.isRuined(level, a.getID()) && !WarAssaults.isRuined(level, b.getID()) ? "PASS" : "FAIL")
          + " GUE-02 les deux ruines réparées");
        lines.add((!WarAssaults.isRuined(level, c.getID()) ? "PASS" : "FAIL") + " GUE-03 ruine améliorée au lieu d'être réparée : plus en ruines (niveau "
          + c.getBuildingLevel() + ")");
    }

    /** GUE-07: a dev assault on the colony, a wall on record; every change to the wall and every rebuild is refused. */
    private void duringAssault(final IColony colony, final ServerLevel level)
    {
        final WallRegistry walls = WallRegistry.get(level.getServer());
        final BlockPos centre = colony.getCenter();
        final List<WallTrace.Point> points = List.of(new WallTrace.Point(centre.getX() + 20, centre.getZ() + 20), new WallTrace.Point(centre.getX() + 30, centre.getZ() + 20));
        final WallRegistry.Wall wall = new WallRegistry.Wall(points, List.of(), false, 1, Map.of(), new long[0], 1000);
        walls.put(colony, wall);
        final String refusal = WarAssaults.launch(level, colony, colony, null, 1);
        if (refusal != null)
        {
            lines.add("FAIL GUE-07 assaut de test refusé : " + refusal);
            walls.remove(colony);
            return;
        }
        final long before = balance(colony);
        Walls.onDemolish(new WallDemolishPayload(colony.getID()), context(officer));
        final boolean demolishing = Walls.building(colony) || walls.of(colony) == null;
        Walls.onBuild(new WallBuildPayload(colony.getID(), WallTrace.flat(points), List.of(), false, 1), context(officer));
        final boolean building = Walls.building(colony);
        WarAssaults.debugMarkRuined(level, a.getID());
        WarAssaults.onRebuildAll(new WarRebuildPayload(colony.getID()), context(officer));
        final boolean repairing = sitesOn(colony, a) > 0 || balance(colony) != before;
        WarAssaults.recall(colony, colony.getID());
        lines.add((!demolishing ? "PASS" : "FAIL") + " GUE-07 muraille non démolie pendant l'assaut");
        lines.add((!building ? "PASS" : "FAIL") + " GUE-07 muraille non retracée pendant l'assaut");
        lines.add((!repairing ? "PASS" : "FAIL") + " GUE-07 « Tout reconstruire » refusé pendant l'assaut (trésor " + before + " -> " + balance(colony) + ")");
        if (WarAssaults.hasAssault(colony))
        {
            lines.add("FAIL assaut de test toujours en cours après le rappel");
        }
        // The wall of the test has no block: once the assault is over it goes, so the rebuild below repairs only A
        if (!Walls.building(colony))
        {
            walls.remove(colony);
        }
        treasuryBeforeAfterWar = balance(colony);
        WarAssaults.onRebuildAll(new WarRebuildPayload(colony.getID()), context(officer));
    }

    private static int sitesOn(final IColony colony, final IBuilding building)
    {
        int count = 0;
        for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(colony))
        {
            if (site.building() == building)
            {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return tick > TIMEOUT || afterWarTick >= 0 && tick > afterWarTick + 100;
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "sites A/B/C " + sitesOn(colony, a) + "/" + sitesOn(colony, b) + "/" + sitesOn(colony, c) + ", treasury " + balance(colony);
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        if (!warPhaseDone)
        {
            lines.add("FAIL les chantiers ne se sont jamais terminés (A/B/C " + sitesOn(colony, a) + "/" + sitesOn(colony, b) + "/" + sitesOn(colony, c) + ")");
            return lines;
        }
        final long paid = treasuryBeforeAfterWar - balance(colony);
        final boolean repaired = !WarAssaults.isRuined(level, a.getID()) || sitesOn(colony, a) > 0;
        lines.add((paid == BuildCosts.forRepair() && repaired ? "PASS" : "FAIL") + " GUE-07 après l'assaut, la reconstruction repart : " + paid
          + " payé, chantier " + (repaired ? "lancé" : "absent"));
        return lines;
    }

    private static String name(final IBuilding building)
    {
        return building.getBuildingType().getRegistryName().getPath() + "@" + building.getID().toShortString();
    }

    private static long balance(final IColony colony)
    {
        return RegionalTreasury.get(((ServerLevel) colony.getWorld()).getServer()).balance(colony);
    }

    private static IPayloadContext context(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) ->
          switch (method.getName())
          {
              case "player" -> player;
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }
}
