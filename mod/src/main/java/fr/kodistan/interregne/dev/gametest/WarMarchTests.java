package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * GUE-05: the soldiers that show a war march on the road ("puppets") never outlive their march. A puppet left in a chunk
 * that unloaded before the march hid it (a player leaving, a crash) came back with the chunk, stood on the road for good,
 * and could be killed again and again for a raider's XP.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class WarMarchTests
{
    /** The tag a march puts on its puppets ({@code WarMarches.NAME_TAG}). */
    private static final String PUPPET = "interregne_war_march";

    private WarMarchTests()
    {
    }

    private static AssaultTroop puppet(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final AssaultTroop troop = WarEntities.LEGIONNAIRE.get().create(level);
        final Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        troop.setPos(at.x, at.y, at.z);
        troop.setNoAi(true);
        troop.setSilent(true);
        troop.setInvulnerable(true);
        troop.addTag(PUPPET);
        return troop;
    }

    /** A puppet no march owns (read back from a chunk) never comes into the world, and none is ever written into a chunk. */
    @GameTest(template = "empty")
    public static void anOrphanMarchPuppetNeverComesBack(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final AssaultTroop troop = puppet(helper);
        if (troop.shouldBeSaved())
        {
            helper.fail("a march puppet must never be saved with its chunk");
            return;
        }
        level.addFreshEntity(troop);
        final boolean inWorld = level.getEntity(troop.getUUID()) != null && !troop.isRemoved();
        troop.discard();
        if (inWorld)
        {
            helper.fail("a march puppet that no march owns must be refused when it joins the world");
            return;
        }
        helper.succeed();
    }

    /** A puppet in the world stays invulnerable while it lives: no XP farm on a march. */
    @GameTest(template = "empty")
    public static void aMarchPuppetCannotBeHurt(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final AssaultTroop troop = WarEntities.LEGIONNAIRE.get().create(level);
        final Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        troop.setPos(at.x, at.y, at.z);
        troop.setNoAi(true);
        troop.setInvulnerable(true);
        level.addFreshEntity(troop);
        // Tagged once in the world, as a march's own puppet (the join check is the other test's)
        troop.addTag(PUPPET);
        helper.runAfterDelay(10, () -> {
            final boolean invulnerable = troop.isInvulnerable();
            final float before = troop.getHealth();
            // A player's blow: the raider base shrugs off most damage without an attacker, a sword is what farms XP
            troop.hurt(level.damageSources().playerAttack(FakePlayerFactory.getMinecraft(level)), 5.0F);
            final float after = troop.getHealth();
            troop.discard();
            if (!invulnerable || after < before)
            {
                helper.fail("a march puppet must stay invulnerable (invulnerable " + invulnerable + ", health " + before + " -> " + after + ")");
                return;
            }
            helper.succeed();
        });
    }
}
