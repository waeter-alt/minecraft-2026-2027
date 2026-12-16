package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Two ways out of the arena that gave more than they should (review of the arenas): the life given back was capped at
 * the maximum of the moment, before the armour given back raised it (40 max, back at 20/40); /arene rejoindre in the
 * middle of a fall reset the fall and the exit brought the player back to their departure, a free rescue.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaReturnTests
{
    private static final String BATCH = "arene_retour";

    private ArenaReturnTests()
    {
    }

    /** A chestplate giving 20 more life, as the RPG armours of the pack do. */
    private static ItemStack sturdy()
    {
        final ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        chest.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
          .add(Attributes.MAX_HEALTH, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "test_vie"), 20,
            AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.CHEST)
          .build());
        return chest;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theLifeGivenBackIsNotCappedByTheMaximumBeforeTheArmour(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.setItemSlot(EquipmentSlot.CHEST, sturdy());
        helper.runAfterDelay(2, () -> {
            player.doTick();
            helper.assertTrue(player.getMaxHealth() >= 40, "l'armure d'essai ne monte pas la vie maximum : " + player.getMaxHealth());
            player.setHealth(33);
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        });
        helper.runAfterDelay(8, () -> {
            try
            {
                // Players of a mock connection are not ticked by the server: their next ticks, where the armour applies
                for (int i = 0; i < 3; i++)
                {
                    player.doTick();
                }
                helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "l'armure n'est pas revenue");
                helper.assertTrue(Math.abs(player.getHealth() - 33) < 0.01, "vie rendue " + player.getHealth() + "/" + player.getMaxHealth() + " au lieu de 33");
            }
            finally
            {
                ArenaSessionTests.leave(player);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void noRescueFromAFallByJoiningTheArena(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        try
        {
            player.setOnGround(false);
            player.fallDistance = 25;
            final String refusal = ArenaSessions.enter(player);
            helper.assertTrue(ArenaSessions.FALLING.equals(refusal), "entrée en pleine chute : " + refusal);
            helper.assertFalse(ArenaSessions.inGame(player), "entré en pleine chute");
            helper.assertTrue(player.fallDistance == 25, "la chute a été effacée");

            player.setOnGround(true);
            player.fallDistance = 0;
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        }
        finally
        {
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }
}
