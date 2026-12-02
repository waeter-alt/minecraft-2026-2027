package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.garrison.BuildingCaserne;
import fr.kodistan.interregne.garrison.FlecheTourelle;
import fr.kodistan.interregne.garrison.Tourelle;
import fr.kodistan.interregne.garrison.TourelleTirs;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The turrets on a real colony ({@code scenario=tourelles}, about 12000 ticks): a guard tower (level 3) and a barracks (level
 * 5, its four towers merged in) are built for real from the Medieval Spruce plans next to the colony, then the server pass of
 * {@link TourelleTirs} is watched:
 * <ol>
 *   <li>the arrow starts are read from the real buildings: one on top of the tower, four for the barracks, on its towers;</li>
 *   <li>with no player around, nothing shoots (the turret sleeps);</li>
 *   <li>with {@code gardeRequise} on and no guard housed, nothing shoots;</li>
 *   <li>a crowd of husks all around: both buildings shoot, from every barracks tower, never more arrows in the air than the
 *       caps, the level 5 arrows set the husks on fire, no fire block appears;</li>
 *   <li>a real assault on the colony (troops spawned on the border ring by {@code WarAssaults.launch}): the troops are hit,
 *       a turret's kill counts for the garrison ({@code WarAssaults.garrisonKills}), no citizen nor player is ever hit;</li>
 *   <li>a tower left a ruin keeps its level and doesn't shoot.</li>
 * </ol>
 * A headless server has no player: the "players near" condition is lifted with {@link TourelleTirs#setJoueursIgnores} after
 * step 2, and the area is force-loaded. Attacking players need a second colony and a real player: not covered here.
 */
public class TourelleScenario implements Scenario
{
    private static final String PACK = "Medieval Spruce";
    private static final int TOWER_LEVEL = 3;
    private static final int BARRACKS_LEVEL = 5;

    private static final long SLEEP_END = 200;
    private static final long GUARD_END = 400;
    private static final long CROWD_END = 1400;
    private static final long ASSAULT_END = 11000;
    private static final long RUIN_END = 11600;
    /** The two building sites must be finished by then (the phases above count from that moment). */
    private static final long BUILD_TIMEOUT = 12000;

    /** The scenario being run, for the event listeners (registered once for the server's life). */
    private static TourelleScenario live;
    private static boolean listening;

    private IBuilding tower;
    private IBuilding barracks;
    private List<Vec3> barracksStarts = List.of();
    private final List<String> early = new ArrayList<>();
    private final List<Mob> crowd = new ArrayList<>();

    private int arrowsSleep;
    private int arrowsGuard;
    private int arrowsCrowd;
    private int arrowsRuin;
    private int maxColony;
    private final Map<BlockPos, Integer> maxBuilding = new HashMap<>();
    private final Map<BlockPos, Integer> shotsBuilding = new HashMap<>();
    private final Set<Integer> barracksStartsUsed = new HashSet<>();
    private final Set<Integer> seenArrows = new HashSet<>();
    private int huskHits;
    private final Set<Integer> burningHusks = new HashSet<>();
    private int credited;
    private int friendHits;
    private String friendHit = "";
    private int troopHits;
    private int turretKills;
    private int[] garrisonKills;
    private boolean assaultLaunched;
    private boolean assaultOver;
    private boolean repelledByGarrison;
    private boolean towerRuinedByAssault;
    private BlockPos ruinedTower;
    /** Tick at which both building sites were finished, -1 until then. */
    private long ready = -1;

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        live = this;
        if (!listening)
        {
            listening = true;
            NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, TourelleScenario::onDamage);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDeathEvent.class, TourelleScenario::onDeath);
        }
        final List<String> lines = new ArrayList<>();
        final BlockPos c = colony.getCenter();
        // No player on a test server: keep the colony and the assault's border ring loaded and ticking
        for (int cz = (c.getZ() - 200) >> 4; cz <= (c.getZ() + 200) >> 4; cz++)
        {
            for (int cx = (c.getX() - 200) >> 4; cx <= (c.getX() + 200) >> 4; cx++)
            {
                level.setChunkForced(cx, cz, true);
            }
        }
        TourelleTirs.setJoueursIgnores(false);
        Config.TOURELLE_GARDE_REQUISE.set(false);

        final List<AABB> taken = new ArrayList<>();
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            final Tuple<BlockPos, BlockPos> corners = b.getCorners();
            if (corners != null)
            {
                taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(3));
            }
        }
        barracks = build(level, colony, "barracks", BARRACKS_LEVEL, taken, lines);
        tower = build(level, colony, "guardtower", TOWER_LEVEL, taken, lines);
        return lines;
    }

    /** Once both sites are finished: the starts are read from the real buildings and the husks are put around them. */
    private void onReady(final ServerLevel level, final long tick)
    {
        ready = tick;
        final List<Vec3> towerStarts = startsOf(level, tower);
        barracksStarts = startsOf(level, barracks);
        early.add("INFO chantiers finis au tick " + tick + " : tour " + tower.getCorners().getA().toShortString() + " à " + tower.getCorners().getB().toShortString()
                    + ", caserne " + barracks.getCorners().getA().toShortString() + " à " + barracks.getCorners().getB().toShortString());
        early.add("INFO départs : tour " + fmt(towerStarts, tower) + ", caserne " + fmt(barracksStarts, barracks) + " ; gardes logés : tour "
                    + tower.getAllAssignedCitizen().size() + ", caserne " + barracks.getAllAssignedCitizen().size());
        // 1. The starts, from the real buildings
        early.add(checkStarts("tour de garde", level, tower, towerStarts, 1));
        early.add(checkStarts("caserne", level, barracks, barracksStarts, 4));
        early.add(barracks instanceof BuildingCaserne ? "PASS la caserne est un BuildingCaserne"
          : "FAIL la caserne n'est pas un BuildingCaserne : " + barracks.getClass().getSimpleName());
        // Targets for steps 2 to 4: husks (no sunburn) standing still in sight of both buildings
        crowdAround(level, tower, 3, 7);
        crowdAround(level, barracks, 12, 6);
    }

    /**
     * Puts the hut down beside the colony and asks for its construction, as a player does from the hut: the work order goes
     * through {@code InstantBuilder} and its building site, which writes the plan's data into the hut when it is finished.
     */
    private static IBuilding build(final ServerLevel level, final IColony colony, final String name, final int niveau, final List<AABB> taken,
      final List<String> lines)
    {
        final String path = "military/" + name + niveau + ".blueprint";
        final Blueprint blueprint = StructurePacks.getBlueprint(PACK, path, level.registryAccess());
        if (blueprint == null)
        {
            throw new IllegalStateException(PACK + " " + path + " does not load");
        }
        final BlockPos offset = blueprint.getPrimaryBlockOffset();
        final BlockPos c = colony.getCenter();
        for (int r = 16; r <= 90; r += 4)
        {
            for (int a = 0; a < 24; a++)
            {
                final double angle = a * Math.PI * 2 / 24;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                final int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                final BlockPos hut = new BlockPos(x, ground - 1 + offset.getY(), z);
                final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(hut, level, blueprint, RotationMirror.NONE);
                final AABB box = AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                if (taken.stream().anyMatch(box::intersects) || !inColony(level, colony, corners))
                {
                    continue;
                }
                final BlockState state = blueprint.getBlockState(offset);
                level.setBlock(hut, state, 3);
                if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
                {
                    be.setStructurePack(StructurePacks.getStructurePack(PACK));
                    be.setBlueprintPath(path);
                }
                final var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "tourelles-test"));
                state.getBlock().setPlacedBy(level, hut, state, player, ItemStack.EMPTY);
                final IBuilding building = colony.getBuildingManager().getBuilding(hut);
                if (building == null)
                {
                    throw new IllegalStateException(name + " hut put at " + hut.toShortString() + " but not registered (" + level.getBlockState(hut) + ")");
                }
                // The work order builds the level after the current one; a building never outgrows the town hall
                building.setBuildingLevel(niveau - 1);
                final var townHall = colony.getBuildingManager().getTownHall();
                if (townHall != null && townHall.getBuildingLevel() < niveau)
                {
                    townHall.setBuildingLevel(niveau);
                }
                building.requestUpgrade(player, BlockPos.ZERO);
                taken.add(box.inflate(3));
                lines.add(name + " " + niveau + " requested at " + hut.toShortString() + ", plan " + corners.getA().toShortString() + " to " + corners.getB().toShortString());
                return building;
            }
        }
        throw new IllegalStateException("no room in the colony for a " + name);
    }

    private static boolean built(final IBuilding building, final int niveau)
    {
        return building.getBuildingLevel() >= niveau && ConstructionManager.siteLevel(building) == null;
    }

    private static boolean inColony(final ServerLevel level, final IColony colony, final Tuple<BlockPos, BlockPos> corners)
    {
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        return colony.isCoordInColony(level, a) && colony.isCoordInColony(level, b) && colony.isCoordInColony(level, new BlockPos(a.getX(), a.getY(), b.getZ()))
                 && colony.isCoordInColony(level, new BlockPos(b.getX(), a.getY(), a.getZ()));
    }

    private static List<Vec3> startsOf(final ServerLevel level, final IBuilding building)
    {
        return TourelleTirs.origines(level, building.getPosition(), building.getCorners(), fr.kodistan.interregne.garrison.Caserne.is(building));
    }

    private static String checkStarts(final String what, final ServerLevel level, final IBuilding building, final List<Vec3> starts, final int expected)
    {
        if (starts.size() != expected)
        {
            return "FAIL " + what + " : " + starts.size() + " départ(s) de flèches au lieu de " + expected;
        }
        for (final Vec3 start : starts)
        {
            final BlockPos below = BlockPos.containing(start.x, start.y - 1.2D, start.z).below();
            if (level.getBlockState(below).isAir() || start.y - building.getPosition().getY() < Tourelle.HAUTEUR_MIN_TOUR)
            {
                return "FAIL " + what + " : un départ ne repose pas sur le haut d'une tour (" + below.toShortString() + ", " + level.getBlockState(below) + ")";
            }
        }
        return "PASS " + what + " : " + expected + " départ(s) sur le haut de ses tours, lus sur le vrai plan";
    }

    private static String fmt(final List<Vec3> starts, final IBuilding building)
    {
        return starts.stream().map(v -> String.format(Locale.ROOT, "(%.0f %+.0f %.0f)", v.x, v.y - building.getPosition().getY(), v.z)).toList().toString();
    }

    /** Husks in a ring around the building's plan, outside it, at its ground. */
    private void crowdAround(final ServerLevel level, final IBuilding building, final int count, final int margin)
    {
        final Tuple<BlockPos, BlockPos> corners = building.getCorners();
        final double cx = (corners.getA().getX() + corners.getB().getX()) / 2.0D;
        final double cz = (corners.getA().getZ() + corners.getB().getZ()) / 2.0D;
        final double radius = Math.max(Math.abs(corners.getB().getX() - corners.getA().getX()), Math.abs(corners.getB().getZ() - corners.getA().getZ())) / 2.0D + margin;
        for (int i = 0; i < count; i++)
        {
            final double angle = i * Math.PI * 2 / count;
            final int x = (int) Math.floor(cx + Math.cos(angle) * radius);
            final int z = (int) Math.floor(cz + Math.sin(angle) * radius);
            final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            final Mob husk = EntityType.HUSK.create(level);
            if (husk == null)
            {
                continue;
            }
            husk.moveTo(x + 0.5D, y, z + 0.5D, 0, 0);
            husk.setNoAi(true);
            husk.setPersistenceRequired();
            husk.finalizeSpawn(level, level.getCurrentDifficultyAt(husk.blockPosition()), MobSpawnType.COMMAND, null);
            husk.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            level.addFreshEntity(husk);
            crowd.add(husk);
        }
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long now)
    {
        if (ready < 0)
        {
            if (built(tower, TOWER_LEVEL) && built(barracks, BARRACKS_LEVEL))
            {
                onReady(level, now);
            }
            else if (now == BUILD_TIMEOUT)
            {
                early.add("FAIL chantiers pas finis après " + BUILD_TIMEOUT + " ticks : tour niveau " + tower.getBuildingLevel() + ", caserne niveau "
                            + barracks.getBuildingLevel());
            }
            return;
        }
        final long tick = now - ready;
        if (tick == SLEEP_END)
        {
            TourelleTirs.setJoueursIgnores(true);
            Config.TOURELLE_GARDE_REQUISE.set(true);
        }
        else if (tick == GUARD_END)
        {
            Config.TOURELLE_GARDE_REQUISE.set(false);
        }
        else if (tick == CROWD_END)
        {
            crowd.forEach(Entity::discard);
            crowd.clear();
            final String refusal = WarAssaults.launch(level, colony, colony, null, 6, 3);
            assaultLaunched = refusal == null;
            if (refusal != null)
            {
                early.add("FAIL assaut refusé : " + refusal);
            }
        }
        if (tick > CROWD_END && tick < ASSAULT_END && assaultLaunched && !assaultOver)
        {
            final int[] kills = WarAssaults.garrisonKills(colony);
            if (kills != null)
            {
                garrisonKills = kills;
            }
            else
            {
                assaultOver = true;
                repelledByGarrison = WarAssaults.repelledByGarrison(colony);
            }
        }
        if (tick == ASSAULT_END)
        {
            if (WarAssaults.hasAssault(colony))
            {
                WarAssaults.recall(colony, colony.getID());
            }
            towerRuinedByAssault = WarAssaults.isRuined(level, tower.getPosition());
            ruinedTower = tower.getPosition();
            WarAssaults.debugMarkRuined(level, ruinedTower);
            crowdAround(level, tower, 4, 4);
        }
        if (tick == RUIN_END)
        {
            crowd.forEach(Entity::discard);
            crowd.clear();
        }
        countArrows(level, tick);
    }

    private void countArrows(final ServerLevel level, final long tick)
    {
        int total = 0;
        final Map<BlockPos, Integer> perBuilding = new HashMap<>();
        for (final FlecheTourelle arrow : level.getEntities(EntityTypeTest.forClass(FlecheTourelle.class), a -> true))
        {
            total++;
            final BlockPos from = arrow.batiment();
            if (from != null)
            {
                perBuilding.merge(from, 1, Integer::sum);
            }
            if (!seenArrows.add(arrow.getId()))
            {
                continue;
            }
            if (from != null)
            {
                shotsBuilding.merge(from, 1, Integer::sum);
            }
            if (barracks != null && barracks.getPosition().equals(from))
            {
                for (int i = 0; i < barracksStarts.size(); i++)
                {
                    if (barracksStarts.get(i).distanceTo(arrow.position()) < 4)
                    {
                        barracksStartsUsed.add(i);
                    }
                }
            }
            if (tick < SLEEP_END)
            {
                arrowsSleep++;
            }
            else if (tick > SLEEP_END + Tourelle.PAS_TICKS && tick < GUARD_END)
            {
                arrowsGuard++;
            }
            else if (tick < CROWD_END)
            {
                arrowsCrowd++;
            }
            else if (tick > ASSAULT_END && tick < RUIN_END && ruinedTower != null && ruinedTower.equals(from))
            {
                arrowsRuin++;
            }
        }
        maxColony = Math.max(maxColony, total);
        perBuilding.forEach((pos, n) -> maxBuilding.merge(pos, n, Math::max));
    }

    private static void onDamage(final LivingDamageEvent.Post event)
    {
        final TourelleScenario scenario = live;
        if (scenario == null || !(event.getSource().getDirectEntity() instanceof FlecheTourelle))
        {
            return;
        }
        final LivingEntity victim = event.getEntity();
        if (victim instanceof AbstractEntityCitizen || victim instanceof Player)
        {
            scenario.friendHits++;
            scenario.friendHit = victim.getName().getString() + " (" + victim.getClass().getSimpleName() + ")";
        }
        else if (victim instanceof AssaultTroop)
        {
            scenario.troopHits++;
        }
        else if (victim.getType() == EntityType.HUSK)
        {
            scenario.huskHits++;
            // A flaming arrow sets its target on fire just before it hurts it
            if (event.getSource().getDirectEntity().isOnFire() && victim.getRemainingFireTicks() > 0)
            {
                scenario.burningHusks.add(victim.getId());
            }
        }
    }

    private static void onDeath(final LivingDeathEvent event)
    {
        final TourelleScenario scenario = live;
        if (scenario != null && event.getEntity() instanceof AssaultTroop troop && troop.getColony() != null
              && TourelleTirs.tueeParTourelle(troop, event.getSource(), troop.getColony().getID()))
        {
            scenario.turretKills++;
            // Run after WarAssaults.onDeath (lowest priority): read what the assault has just counted. The last death ends the
            // assault, whose counts are then gone: "repelled by the garrison alone" means every death was credited to it.
            final int[] kills = WarAssaults.garrisonKills(troop.getColony());
            if (kills != null)
            {
                scenario.credited = kills[0];
            }
            else if (WarAssaults.repelledByGarrison(troop.getColony()))
            {
                scenario.credited = Math.max(scenario.credited, scenario.turretKills);
            }
        }
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "arrows sleep/guard/crowd/ruin " + arrowsSleep + "/" + arrowsGuard + "/" + arrowsCrowd + "/" + arrowsRuin + ", max in the air " + maxColony
                 + ", husk hits " + huskHits + ", troop hits " + troopHits + ", turret kills " + turretKills + ", garrison kills/dead "
                 + (garrisonKills == null ? "-" : garrisonKills[0] + "/" + garrisonKills[1]) + ", friend hits " + friendHits
                 + (WarAssaults.hasAssault(colony) ? ", assault running" : "");
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        live = null;
        TourelleTirs.setJoueursIgnores(false);
        Config.TOURELLE_GARDE_REQUISE.set(false);
        final List<String> lines = new ArrayList<>(early);
        if (ready < 0)
        {
            lines.add("FAIL les deux bâtiments n'ont jamais été finis : rien d'autre n'est vérifié");
            return lines;
        }
        lines.add(arrowsSleep == 0 ? "PASS aucun joueur à proximité : les tourelles dorment" : "FAIL " + arrowsSleep + " flèche(s) sans joueur à proximité");
        lines.add(arrowsGuard == 0 ? "PASS gardeRequise et aucun garde logé : aucune flèche" : "FAIL " + arrowsGuard + " flèche(s) avec gardeRequise et sans garde");
        final int fromTower = shotsBuilding.getOrDefault(tower.getPosition(), 0);
        final int fromBarracks = shotsBuilding.getOrDefault(barracks.getPosition(), 0);
        lines.add(arrowsCrowd > 0 && fromTower > 0 && fromBarracks > 0 && huskHits > 0
          ? "PASS la tour (" + fromTower + " flèches) et la caserne (" + fromBarracks + ") tirent sur les husks, " + huskHits + " touche(s)"
          : "FAIL tirs sur la foule : " + arrowsCrowd + " flèche(s), tour " + fromTower + ", caserne " + fromBarracks + ", touches " + huskHits);
        lines.add(barracksStartsUsed.size() == barracksStarts.size()
          ? "PASS la caserne a tiré depuis ses " + barracksStarts.size() + " tours"
          : "FAIL la caserne n'a tiré que depuis " + barracksStartsUsed.size() + " tour(s) sur " + barracksStarts.size());
        final int towerCap = Tourelle.MAX_FLECHES_TOUR;
        final int barracksCap = Tourelle.MAX_FLECHES_TOUR * barracksStarts.size();
        final int towerMax = maxBuilding.getOrDefault(tower.getPosition(), 0);
        final int barracksMax = maxBuilding.getOrDefault(barracks.getPosition(), 0);
        lines.add(towerMax <= towerCap && barracksMax <= barracksCap && maxColony <= Tourelle.MAX_FLECHES_COLONIE
          ? "PASS plafonds tenus : au plus " + towerMax + "/" + towerCap + " (tour), " + barracksMax + "/" + barracksCap + " (caserne), " + maxColony + "/"
            + Tourelle.MAX_FLECHES_COLONIE + " (colonie) flèches en l'air"
          : "FAIL plafond dépassé : tour " + towerMax + "/" + towerCap + ", caserne " + barracksMax + "/" + barracksCap + ", colonie " + maxColony);
        lines.add(!burningHusks.isEmpty() ? "PASS flèches enflammées de la caserne niveau 5 : " + burningHusks.size() + " husk(s) mis en feu"
          : "FAIL aucun husk en feu sous la caserne niveau 5");
        lines.add(noFire(level) ? "PASS aucun bloc de feu autour des tourelles" : "FAIL un bloc de feu est apparu autour des tourelles");
        if (!assaultLaunched)
        {
            lines.add("FAIL pas d'assaut lancé : le ciblage des troupes n'est pas vérifié");
        }
        else
        {
            lines.add(troopHits > 0 ? "PASS assaut réel : " + troopHits + " touche(s) de tourelle sur les troupes"
              : "FAIL assaut réel : aucune troupe touchée par une tourelle");
            lines.add(turretKills > 0 && credited >= turretKills
              ? "PASS " + turretKills + " troupe(s) tuée(s) par les tourelles, toutes comptées par l'assaut comme tuées par la garnison"
              : turretKills == 0 ? "FAIL aucune troupe tuée par une tourelle : l'attribution n'est pas vérifiée"
              : "FAIL " + turretKills + " troupe(s) tuée(s) par les tourelles, mais l'assaut n'en compte que " + credited + " pour la garnison");
            lines.add(assaultOver ? (repelledByGarrison ? "PASS l'assaut est repoussé par la garnison seule (tourelles comprises)"
              : "INFO l'assaut est fini sans être repoussé par la garnison seule") : "INFO l'assaut n'était pas fini, rappelé à " + ASSAULT_END + " ticks");
        }
        lines.add(friendHits == 0 ? "PASS aucun citoyen, garde ni joueur touché par une tourelle" : "FAIL " + friendHits + " allié(s) touché(s), dont " + friendHit);
        lines.add(towerRuinedByAssault ? "INFO la tour a été ruinée par l'assaut lui-même"
          : "INFO l'assaut n'a pas ruiné la tour : marquée ruine à la main (niveau gardé : " + tower.getBuildingLevel() + ")");
        lines.add(arrowsRuin == 0 ? "PASS la tour en ruine ne tire plus" : "FAIL la tour en ruine a tiré " + arrowsRuin + " flèche(s)");
        lines.add("INFO joueurs assaillants : non couverts (il faut une seconde colonie et un vrai joueur connecté)");
        return lines;
    }

    private boolean noFire(final ServerLevel level)
    {
        for (final IBuilding b : new IBuilding[] {tower, barracks})
        {
            final BlockPos p = b.getPosition();
            final int r = Tourelle.portee(b.getBuildingLevel());
            for (final BlockPos pos : BlockPos.betweenClosed(p.offset(-r, -4, -r), p.offset(r, 24, r)))
            {
                if (level.getBlockState(pos).is(Blocks.FIRE))
                {
                    return false;
                }
            }
        }
        return true;
    }
}
