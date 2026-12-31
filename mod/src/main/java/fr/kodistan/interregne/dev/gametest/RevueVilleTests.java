package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.DemolitionSite;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.pvp.VueAerienne;
import fr.kodistan.interregne.terrain.AncreSol;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Tutorial review, the town's side: coming back to life at home (G1), the view from above (T16), a demolished building (T14). */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RevueVilleTests
{
    private RevueVilleTests()
    {
    }

    /** G10: the plan as the game reads it (BlueprintUtilMixin) has its sign in French. */
    @GameTest(template = "empty", batch = "revue_ville_plans")
    public static void theWarehousesSignIsInFrench(final GameTestHelper helper)
    {
        final Blueprint plan = StructurePacks.getBlueprint("Fortress", "craftsmanship/storage/altwarehouse1.blueprint", helper.getLevel().registryAccess());
        helper.assertTrue(plan != null, "plan de l'entrepôt introuvable");
        // MineColonies' racks carry an « inWarehouse » tag, which is no sign
        final String blocs = java.util.Arrays.deepToString(plan.getTileEntities()).replace("inWarehouse", "");
        helper.assertTrue(blocs.contains("Entrepôt"), "le panneau de l'entrepôt n'est pas traduit");
        helper.assertFalse(blocs.contains("Warehouse"), "un panneau « Warehouse » est resté");
        helper.succeed();
    }

    /** T14: after a demolition the plan's ground layer is earth again, and nothing is put above it. In the air, clear of the other tests. */
    @GameTest(template = "empty", batch = "revue_ville_plans")
    public static void aDemolishedBuildingLeavesNoPit(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Blueprint plan = StructurePacks.getBlueprint("Minecolonies Original", "fundamentals/residence1.blueprint", level.registryAccess());
        helper.assertTrue(plan != null, "plan de l'habitation introuvable");
        final BlockPos ancre = helper.absolutePos(new BlockPos(6, 90, 6));
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        final BlockPos fin = origine.offset(plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1);
        final int sol = ancre.getY() - AncreSol.decalage(plan);
        int combles = 0;
        int auDessus = 0;
        try
        {
            DemolitionSite.reboucher(level, ancre, plan);
        }
        finally
        {
            for (final BlockPos pos : BlockPos.betweenClosed(origine, fin))
            {
                if (!level.getBlockState(pos).isAir())
                {
                    combles += pos.getY() == sol ? 1 : 0;
                    auDessus += pos.getY() > sol ? 1 : 0;
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        helper.assertTrue(combles > plan.getSizeX() * plan.getSizeZ() / 2, "le sol du plan n'est pas rebouché : " + combles + " blocs");
        helper.assertTrue(auDessus == 0, auDessus + " blocs posés au-dessus du sol");
        helper.succeed();
    }

    /** A plan with its own water (the barracks of Athens) left a pond where it stood: its basin is earth again too. */
    @GameTest(template = "empty", batch = "revue_ville_plans")
    public static void aDemolishedBuildingLeavesNoPond(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Blueprint plan = StructurePacks.getBlueprint("Ancient Athens", "military/barracks2.blueprint", level.registryAccess());
        helper.assertTrue(plan != null, "plan de la caserne introuvable");
        final BlockPos ancre = helper.absolutePos(new BlockPos(20, 90, 20));
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        final BlockPos fin = origine.offset(plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1);
        int bassin = 0;
        int reste = 0;
        try
        {
            // What a demolition leaves: everything gone but the water
            for (final BlockPos pos : BlockPos.betweenClosed(origine, fin))
            {
                final BlockPos la = pos.subtract(origine);
                if (plan.getPalette()[plan.getStructure()[la.getY()][la.getZ()][la.getX()]].getFluidState().isSource())
                {
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    bassin++;
                }
            }
            DemolitionSite.reboucher(level, ancre, plan);
        }
        finally
        {
            for (final BlockPos pos : BlockPos.betweenClosed(origine, fin))
            {
                reste += level.getFluidState(pos).isEmpty() ? 0 : 1;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        helper.assertTrue(bassin > 0, "ce plan n'a plus d'eau : le test ne vérifie rien");
        helper.assertTrue(reste == 0, reste + " blocs d'eau restent sur " + bassin);
        helper.succeed();
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name));
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static void drop(final GameTestHelper helper, final IColony town, final ServerPlayer player)
    {
        if (town != null)
        {
            Wars.get(helper.getLevel().getServer()).removeColony(town.getID());
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
        }
        ArenaSessionTests.leave(player);
    }

    private static Vec3 reveil(final ServerPlayer player)
    {
        final DimensionTransition cite = new DimensionTransition(player.serverLevel(), new Vec3(5000, 80, 5000), Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING);
        return NeoForge.EVENT_BUS.post(new PlayerRespawnPositionEvent(player, cite, false)).getDimensionTransition().pos();
    }

    @GameTest(template = "empty", batch = "revue_ville_reveil")
    public static void theDeadComeBackToTheirTownOnceFounded(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "revue_reveil");
        IColony town = null;
        try
        {
            helper.assertTrue(reveil(player).x == 5000, "sans ville, on renaît à la cité");
            town = AdminTests.town(helper, player, "Réveil", new BlockPos(2, 1, 6));
            final Vec3 at = reveil(player);
            helper.assertTrue(at.distanceTo(Vec3.atCenterOf(town.getCenter())) < 20, "ville fondée : on renaît près de l'hôtel de ville, pas en " + at);
            final var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(player.server.overworld());
            zombie.moveTo(at.x + 3, at.y, at.z);
            player.server.overworld().addFreshEntity(zombie);
            reveil(player);
            helper.assertTrue(zombie.isRemoved(), "un zombie attend le joueur là où il renaît");
        }
        finally
        {
            drop(helper, town, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "revue_ville_vue")
    public static void monstersLeaveAloneWhoLooksFromAboveButNotAtWar(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "revue_vue");
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, player, "Vue", new BlockPos(2, 1, 6));
            helper.assertFalse(VueAerienne.protege(player), "protégé sans vue aérienne");
            VueAerienne.signaler(player, true);
            helper.assertTrue(VueAerienne.protege(player), "pas protégé en vue aérienne");
            VueAerienne.signaler(player, false);
            player.setHealth(player.getMaxHealth() - 4);
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(player,
              new net.neoforged.neoforge.common.damagesource.DamageContainer(player.damageSources().mobAttack(net.minecraft.world.entity.EntityType.ZOMBIE.create(player.serverLevel())), 4)));
            VueAerienne.signaler(player, true);
            helper.assertTrue(VueAerienne.protege(player), "pas protégé juste après un coup");
            final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
            zombie.setTarget(player);
            helper.assertTrue(zombie.getTarget() == null, "le zombie prend pour cible un joueur en vue aérienne");
            Wars.get(player.server).declare(town.getID(), 987_654, helper.getLevel().getGameTime());
            helper.assertFalse(VueAerienne.protege(player), "protégé pendant une guerre");
            zombie.discard();
        }
        finally
        {
            VueAerienne.signaler(player, false);
            drop(helper, town, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "revue_ville_demolition")
    public static void aDemolishedBuildingLeavesTheTown(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "revue_demol");
        final ServerLevel level = helper.getLevel();
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, player, "Démolition", new BlockPos(2, 1, 6));
            final BlockPos at = helper.absolutePos(new BlockPos(6, 2, 6));
            final BlockState state = ModBlocks.blockHutHome.defaultBlockState();
            level.setBlock(at, state, Block.UPDATE_ALL);
            ModBlocks.blockHutHome.setPlacedBy(level, at, state, null, ItemStack.EMPTY);
            if (!(level.getBlockEntity(at) instanceof AbstractTileEntityColonyBuilding hut))
            {
                throw new GameTestAssertException("pas d'entité de hutte");
            }
            hut.setStructurePack(StructurePacks.getStructurePack("Minecolonies Original"));
            hut.setBlueprintPath("fundamentals/residence1.blueprint");
            // Placing the hut already added it: adding it twice gives null
            town.getBuildingManager().addNewBuilding(hut, level);
            final IBuilding home = town.getBuildingManager().getBuilding(at);
            home.setStructurePack("Minecolonies Original");
            home.setBlueprintPath("fundamentals/residence1.blueprint");
            home.setBuildingLevel(1);

            InstantBuilder.completeDemolition(town, WorkOrderBuilding.create(WorkOrderType.REMOVE, home), home);

            helper.assertTrue(town.getBuildingManager().getBuilding(at) == null, "le bâtiment démoli compte encore dans la ville");
            helper.assertTrue(level.getBlockState(at).isAir(), "le bloc de hutte est resté");
            helper.assertTrue(InstantBuilder.refusDemolition(town, town.getBuildingManager().getTownHall()) != null, "l'hôtel de ville peut être démoli");
        }
        finally
        {
            drop(helper, town, player);
        }
        helper.succeed();
    }
}
