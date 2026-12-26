package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.FlecheTourelle;
import fr.kodistan.interregne.garrison.Tourelle;
import fr.kodistan.interregne.garrison.TourelleTirs;
import fr.kodistan.interregne.war.WarEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Predicate;

/**
 * The turret's shot ({@link TourelleTirs#tirer}) with its real targeting rule, for a colony stand-in (no member, no assault):
 * a monster in range is shot and hit, a friend standing in the line is flown through, a free troop, a villager and a visiting
 * player are never aimed at, and a level 5 arrow sets the target on fire without a fire block. Not covered here (the GameTest
 * server has no colony): the pass over a real colony's guard towers, the tops of the towers found from the blueprint, the
 * players near, the caps, and a real assault's troops and players. Those go to a playtest.
 *
 * <p>Each test has a batch of its own: a turret reaches 24 blocks, farther than the gap between tests run side by side.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TourelleTests
{
    private static final int COLONIE = 9302;

    private TourelleTests()
    {
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type)
    {
        return (T) Proxy.newProxyInstance(TourelleTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> COLONIE;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-tourelle";
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of()
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned) : null;
            };
        });
    }

    private static Predicate<Entity> ennemi()
    {
        return TourelleTirs.ennemi(stub(IColony.class), null);
    }

    /** A floor along x at y 1, the turret's arrow leaving above its first block. */
    private static Vec3 range(final GameTestHelper helper)
    {
        for (int x = 0; x < 5; x++)
        {
            helper.setBlock(new BlockPos(x, 1, 0), Blocks.STONE);
        }
        return helper.absoluteVec(new Vec3(0.5D, 3.0D, 0.5D));
    }

    private static <T extends net.minecraft.world.entity.Mob> T still(final GameTestHelper helper, final EntityType<T> type, final double x)
    {
        final T entity = helper.spawnWithNoFreeWill(type, new Vec3(x, 2.0D, 0.5D));
        entity.setNoGravity(true);
        return entity;
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    /** A husk (no sunburn) in range is shot, hit, and loses health; a villager in the line is flown through. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "tourelle1")
    public static void monsterIsShotThroughAFriend(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        final LivingEntity villager = still(helper, EntityType.VILLAGER, 2.5D);
        final LivingEntity husk = still(helper, EntityType.HUSK, 4.5D);
        final FlecheTourelle arrow = TourelleTirs.tirer(helper.getLevel(), origine, 1, ennemi(), COLONIE, null);
        check(helper, arrow != null, "a husk in range must be shot at");
        check(helper, arrow.pickup == net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED, "a turret's arrow can't be picked up");
        check(helper, !arrow.isOnFire(), "no flame below level 5");
        helper.succeedWhen(() -> {
            helper.assertTrue(villager.getHealth() == villager.getMaxHealth(), "the villager in the line was hit");
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth(), "the husk is not hit yet");
        });
    }

    /** Nobody but foes is aimed at: a villager, a free assault troop and a visiting player at peace. */
    @GameTest(template = "empty", batch = "tourelle2")
    public static void friendsAreNeverAimedAt(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        still(helper, EntityType.VILLAGER, 2.5D);
        still(helper, WarEntities.ARCHER.get(), 4.5D);
        check(helper, TourelleTirs.tirer(helper.getLevel(), origine, 5, ennemi(), COLONIE, null) == null, "a villager or a free troop must never be shot at");
        final Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        check(helper, !ennemi().test(visitor), "a visiting player is never a foe while no assault runs");
        check(helper, TourelleTirs.cible(visitor, stub(IColony.class), null) == Tourelle.Cible.VISITEUR, "a stranger at peace is a visitor");
        helper.succeed();
    }

    /** Out of range: nothing is shot. */
    @GameTest(template = "empty", batch = "tourelle3")
    public static void outOfRangeIsLeftAlone(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        final double far = Tourelle.portee(1) + 4;
        final LivingEntity husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(0.5D + far, 2.0D, 0.5D));
        husk.setNoGravity(true);
        check(helper, TourelleTirs.tirer(helper.getLevel(), origine, 1, ennemi(), COLONIE, null) == null, "a husk " + far + " blocks away is out of a level 1 reach");
        helper.succeed();
    }

    /** A level 5 arrow sets the target on fire, and no fire block appears anywhere around. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "tourelle4")
    public static void levelFiveSetsTheTargetOnFire(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        final LivingEntity husk = still(helper, EntityType.HUSK, 4.5D);
        final FlecheTourelle arrow = TourelleTirs.tirer(helper.getLevel(), origine, 5, ennemi(), COLONIE, null);
        check(helper, arrow != null && arrow.isOnFire(), "a level 5 arrow is on fire");
        helper.succeedWhen(() -> {
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth() && husk.isOnFire(), "the husk is not hit and burning yet");
            final AABB box = new AABB(helper.absolutePos(new BlockPos(-2, 0, -2)).getCenter(), helper.absolutePos(new BlockPos(7, 5, 3)).getCenter());
            helper.assertTrue(BlockPos.betweenClosedStream(box).noneMatch(pos -> helper.getLevel().getBlockState(pos).is(Blocks.FIRE)), "a fire block appeared");
            // The burn it lit is the turret's kill, for its own colony only
            final var fire = helper.getLevel().damageSources().onFire();
            helper.assertTrue(TourelleTirs.tueeParTourelle(husk, fire, COLONIE), "a burn after a turret's hit must be credited to its colony");
            helper.assertTrue(!TourelleTirs.tueeParTourelle(husk, fire, COLONIE + 1), "never to another colony");
        });
    }

    /**
     * A kill by a turret's arrow counts for the garrison of the colony that shot it ({@code WarAssaults.onDeath}), although the
     * arrow has no owner; a vanilla arrow, a burn with no turret hit before, or another colony's turret don't.
     */
    @GameTest(template = "empty", batch = "tourelle5")
    public static void killsAreCreditedToTheTurretsColony(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        final LivingEntity husk = still(helper, EntityType.HUSK, 4.5D);
        final var sources = helper.getLevel().damageSources();
        final FlecheTourelle turret = new FlecheTourelle(helper.getLevel(), origine.x, origine.y, origine.z, entity -> true, COLONIE, null);
        check(helper, turret.getOwner() == null, "a turret's arrow has no owner");
        check(helper, TourelleTirs.tueeParTourelle(husk, sources.arrow(turret, null), COLONIE), "a turret's arrow kill is its colony's");
        check(helper, !TourelleTirs.tueeParTourelle(husk, sources.arrow(turret, null), COLONIE + 1), "not another colony's");
        final var vanilla = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), origine.x, origine.y, origine.z,
          new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
        check(helper, !TourelleTirs.tueeParTourelle(husk, sources.arrow(vanilla, null), COLONIE), "a plain arrow is nobody's turret");
        check(helper, !TourelleTirs.tueeParTourelle(husk, sources.onFire(), COLONIE), "a burn with no turret hit before is not the turret's");
        helper.succeed();
    }

    /** Every style's guard tower (level 1 and 5) and barracks (level 1 and 5, towers merged in), as Structurize places them. */
    private static final String[][] STYLES = {
      {"Urban Savanna", ""}, {"Ancient Athens", ""}, {"Urban Birch", ""}, {"Caledonia", ""}, {"Cavern", "default/"}, {"Colonial", ""},
      {"Dark Oak Treehouse", ""}, {"Fortress", ""}, {"Incan", ""}, {"Jungle Treehouse", ""}, {"Lost Mesa City", ""}, {"Medieval Birch", ""},
      {"Medieval Dark Oak", ""}, {"Medieval Oak", ""}, {"Medieval Spruce", ""}, {"Nordic Spruce", ""}, {"Minecolonies Original", ""},
      {"Pagoda", ""}, {"Desert Oasis", ""}, {"Shire", ""}, {"Space Wars", ""}, {"Stalactite Caves", ""}, {"Warped Netherlands", ""}};

    /**
     * The arrow starts read from the real plans, placed for real in an empty world: a guard tower shoots from above its hut, a
     * barracks from four starts, one per quarter of its plan, each standing on a block of the building. Placed far apart, one
     * every 96 blocks, so no plan sees another.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "tourelle6")
    public static void startsAreOnTopOfTheRealTowers(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        com.ldtteam.structurize.storage.StructurePacks.waitUntilFinishedLoading();
        final List<String> problems = new java.util.ArrayList<>();
        final List<String> seen = new java.util.ArrayList<>();
        // They stay in the test world: from 480 blocks on, past the widest tests built around their own spot. The tutorial's rival
        // town stands 300 blocks from the player's; the 64 point wall, up to 180 blocks east of the first column, took the dirt under a
        // tower hanging over it for its ground
        int slot = 5;
        for (final String[] style : STYLES)
        {
            for (final String building : new String[] {"guardtower", "barracks"})
            {
                for (final int niveau : new int[] {1, 5})
                {
                    final String path = "military/" + style[1] + building + niveau + ".blueprint";
                    final var blueprint = com.ldtteam.structurize.storage.StructurePacks.getBlueprint(style[0], path, level.registryAccess());
                    if (blueprint == null)
                    {
                        problems.add(style[0] + " " + path + " does not load");
                        continue;
                    }
                    final BlockPos hut = helper.absolutePos(new BlockPos(96 * slot++, 30, 64)).offset(blueprint.getPrimaryBlockOffset());
                    final var operation = new com.ldtteam.structurize.operations.PlaceStructureOperation(new com.ldtteam.structurize.placement.StructurePlacer(
                      new com.ldtteam.structurize.placement.structure.CreativeStructureHandler(level, hut, blueprint, com.ldtteam.structurize.api.RotationMirror.NONE, true)),
                      null);
                    int calls = 0;
                    while (!operation.apply(level) && ++calls < 1_000_000)
                    {
                        // placed a few blocks per call
                    }
                    final var corners = com.minecolonies.api.util.ColonyUtils.calculateCorners(hut, level, blueprint, com.ldtteam.structurize.api.RotationMirror.NONE);
                    final boolean caserne = building.equals("barracks");
                    final List<Vec3> starts = TourelleTirs.origines(level, hut, corners, caserne);
                    final String what = style[0] + " " + building + niveau;
                    seen.add(what + " " + starts.stream().map(v -> String.format(java.util.Locale.ROOT, "%+.0f", v.y - hut.getY())).toList());
                    // A barracks shoots from each of its towers: four, or two in the styles whose level 1 has only two standing
                    if (caserne ? starts.size() < 2 || niveau == 5 && starts.size() != 4 : starts.size() != 1)
                    {
                        problems.add(what + ": " + starts.size() + " starts");
                        continue;
                    }
                    for (final Vec3 start : starts)
                    {
                        final BlockPos below = BlockPos.containing(start.x, start.y - 1.2D, start.z).below();
                        if (level.getBlockState(below).isAir())
                        {
                            problems.add(what + ": a start in the air at " + below.toShortString());
                        }
                        else if (start.y - hut.getY() < 3)
                        {
                            problems.add(what + ": a start " + String.format(java.util.Locale.ROOT, "%.1f", start.y - hut.getY()) + " above the hut only");
                        }
                    }
                }
            }
        }
        InterregneMod.LOGGER.info("[tourelle] departs au-dessus de la hutte : {}", seen);
        if (!problems.isEmpty())
        {
            helper.fail(problems.size() + " problem(s): " + String.join(" | ", problems));
            return;
        }
        helper.succeed();
    }
}
