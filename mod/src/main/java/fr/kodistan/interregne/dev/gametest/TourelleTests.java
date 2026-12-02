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
                case "getID" -> 9302;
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
        final FlecheTourelle arrow = TourelleTirs.tirer(helper.getLevel(), origine, 1, ennemi());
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
        check(helper, TourelleTirs.tirer(helper.getLevel(), origine, 5, ennemi()) == null, "a villager or a free troop must never be shot at");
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
        check(helper, TourelleTirs.tirer(helper.getLevel(), origine, 1, ennemi()) == null, "a husk " + far + " blocks away is out of a level 1 reach");
        helper.succeed();
    }

    /** A level 5 arrow sets the target on fire, and no fire block appears anywhere around. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "tourelle4")
    public static void levelFiveSetsTheTargetOnFire(final GameTestHelper helper)
    {
        final Vec3 origine = range(helper);
        final LivingEntity husk = still(helper, EntityType.HUSK, 4.5D);
        final FlecheTourelle arrow = TourelleTirs.tirer(helper.getLevel(), origine, 5, ennemi());
        check(helper, arrow != null && arrow.isOnFire(), "a level 5 arrow is on fire");
        helper.succeedWhen(() -> {
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth() && husk.isOnFire(), "the husk is not hit and burning yet");
            final AABB box = new AABB(helper.absolutePos(new BlockPos(-2, 0, -2)).getCenter(), helper.absolutePos(new BlockPos(7, 5, 3)).getCenter());
            helper.assertTrue(BlockPos.betweenClosedStream(box).noneMatch(pos -> helper.getLevel().getBlockState(pos).is(Blocks.FIRE)), "a fire block appeared");
        });
    }
}
