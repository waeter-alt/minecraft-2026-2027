package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCurios;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Curios slots go through the arena like the inventory (review ARE-01): a survival item worn there is stashed at
 * the entry and given back in its slot at the exit; an arena item slipped into one (the kit's spell book in the
 * spell_book slot, or into a backpack worn on the back) is destroyed at the death and at the exit, never taken out.
 * Curios and Spell Engine are in run/gametest/mods (gametest lines of mod/env/mods.txt); Sophisticated Backpacks is not,
 * so the back slot is not tested here: it goes through the same code as any other slot type.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaCuriosTests
{
    private static final String BATCH = "arene_curios";
    private static final String SLOT = "spell_book";
    private static final String SURVIVAL = "Livre de survie";
    private static final String ARENA = "Livre d'arène";

    private ArenaCuriosTests()
    {
    }

    private static ItemStack book(final String name)
    {
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("spell_engine:spell_book"));
        final ItemStack stack = new ItemStack(item == Items.AIR ? Items.BOOK : item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static boolean named(final ItemStack stack, final String name)
    {
        return !stack.isEmpty() && Component.literal(name).equals(stack.get(DataComponents.CUSTOM_NAME));
    }

    /** Anywhere on the player: inventory slots (armour and off hand included) or the Curios slot. */
    private static boolean carries(final ServerPlayer player, final String name)
    {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (named(player.getInventory().getItem(i), name))
            {
                return true;
            }
        }
        return named(ArenaCurios.get(player, SLOT), name) || named(player.containerMenu.getCarried(), name);
    }

    private static ServerPlayer wearing(final GameTestHelper helper)
    {
        helper.assertTrue(ArenaCurios.present(), "Curios absent du serveur de test (cible gametest de mod/env/mods.txt)");
        helper.assertTrue(ArenaCurios.usable(), "API de Curios illisible");
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        helper.assertTrue(ArenaCurios.put(player, SLOT, book(SURVIVAL)), "pas d'emplacement Curios « " + SLOT + " »");
        helper.assertTrue(named(ArenaCurios.get(player, SLOT), SURVIVAL), "le livre n'est pas porté");
        return player;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aCurioGoesAsideAtTheEntryAndAnArenaOneNeverComesOut(final GameTestHelper helper)
    {
        final ServerPlayer player = wearing(helper);
        try
        {
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaCurios.get(player, SLOT).isEmpty(), "le curio de survie est entré dans l'arène");

            helper.assertTrue(ArenaCurios.put(player, SLOT, book(ARENA)), "emplacement Curios perdu dans l'arène");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            helper.assertFalse(carries(player, ARENA), "le livre d'arène est sorti dans un emplacement Curios");
            helper.assertTrue(named(ArenaCurios.get(player, SLOT), SURVIVAL), "le curio de survie n'est pas revenu à sa place : "
              + ArenaCurios.get(player, SLOT));
        }
        finally
        {
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void anArenaDeathEmptiesTheCuriosSlots(final GameTestHelper helper)
    {
        final ServerPlayer player = wearing(helper);
        try
        {
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaCurios.put(player, SLOT, book(ARENA)), "emplacement Curios perdu dans l'arène");
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(player), "pas dans l'état de mort d'arène");
            helper.assertTrue(ArenaCurios.get(player, SLOT).isEmpty(), "le livre d'arène est resté porté à la mort");
            ArenaSessions.exit(player, true);
            helper.assertFalse(carries(player, ARENA), "le livre d'arène est sorti");
            helper.assertTrue(named(ArenaCurios.get(player, SLOT), SURVIVAL), "le curio de survie n'est pas revenu après une mort d'arène");
        }
        finally
        {
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }
}
