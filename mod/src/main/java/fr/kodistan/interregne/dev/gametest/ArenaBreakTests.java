package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaKit;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaRewards;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.gear.DamagedGear;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Nothing is heard breaking in an arena: what the arena hands out cannot wear out, and the server plays no breaking
 * sound to a player in a game. The sounds vanilla plays by itself on the client are dropped there (ArenaBreakSoundFilter,
 * with its own JUnit).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBreakTests
{
    private static final String BATCH = "arene_casse";

    private ArenaBreakTests()
    {
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void nothingTheArenaHandsOutWearsOut(final GameTestHelper helper)
    {
        for (final String id : ArenaRewards.ids())
        {
            helper.assertFalse(ArenaRewards.get(id).isDamageableItem(), "récompense qui s'use : " + id);
        }

        // A reward with durability, registered and taken back within this tick: no other test can draw it
        final String worn = "zz_essai_casse";
        ArenaRewards.register(worn, () -> new ItemStack(Items.IRON_SWORD));
        try
        {
            final ItemStack sword = ArenaRewards.get(worn);
            helper.assertTrue(!sword.isDamageableItem() && sword.has(DataComponents.UNBREAKABLE), "récompense pas rendue incassable");
            final RandomSource random = RandomSource.create(1);
            for (int i = 0; i < 100; i++)
            {
                helper.assertFalse(ArenaRewards.draw(random).isDamageableItem(), "tirage d'une récompense qui s'use");
            }
        }
        finally
        {
            ArenaRewards.unregister(worn);
        }

        for (final ArenaKit kit : ArenaKits.all())
        {
            for (final ArenaKit.Entry entry : kit.items())
            {
                final ItemStack stack = ArenaKits.stack(entry, helper.getLevel().registryAccess());
                helper.assertFalse(stack.isDamageableItem(), "kit " + kit.id() + " : " + entry.item() + " s'use");
            }
        }

        // Whatever a kit file may name, and every object of the arenas themselves (gadgets, bat, banner, relic…)
        int checked = 0;
        for (final Item item : BuiltInRegistries.ITEM)
        {
            final ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals(InterregneMod.MODID) && id.getPath().startsWith("arena_"))
            {
                helper.assertFalse(new ItemStack(item).isDamageableItem(), "objet d'arène qui s'use : " + id);
            }
            if (!new ItemStack(item).isDamageableItem())
            {
                continue;
            }
            final ArenaKit kit = ArenaKits.parseForTest("essai", "{\"nom\": \"Essai\", \"icone\": \"minecraft:stick\", \"prix\": 1, "
              + "\"objets\": [{\"case\": \"barre:0\", \"pile\": {\"id\": \"" + id + "\"}}]}");
            helper.assertFalse(ArenaKits.stack(kit.items().getFirst(), helper.getLevel().registryAccess()).isDamageableItem(),
              "objet de kit qui s'use : " + id);
            checked++;
        }
        helper.assertTrue(checked > 40, "trop peu d'objets à durabilité contrôlés : " + checked);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void theServerPlaysNoBreakingSoundInAGame(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer outside = player(helper);
        final ServerPlayer fighter = player(helper);
        enter(helper, fighter);

        final List<Heard> heard = new ArrayList<>();
        final Consumer<PlayLevelSoundEvent.AtPosition> ear = event -> {
            if (event.getSound() != null && event.getSound().value() == SoundEvents.ITEM_BREAK && event.getLevel() instanceof ServerLevel level)
            {
                heard.add(new Heard(level, event.getPosition()));
            }
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, ear);
        final Runnable done = () -> {
            NeoForge.EVENT_BUS.unregister(ear);
            ArenaSessions.exit(fighter, true);
            leave(fighter);
            leave(outside);
        };

        try
        {
            // Out of the arenas, a piece worn to its last point is heard: the ear works
            wearOut(helper, outside);
            helper.assertTrue(near(heard, outside), "son d'usure pas entendu hors arène : le test n'écoute rien");
            wearOut(helper, fighter);
            helper.assertFalse(near(heard, fighter), "son d'usure joué en partie d'arène");
            helper.assertTrue(ArenaBat.give(fighter), "pas de batte");
            ArenaBat.expireIn(fighter, 1);
        }
        catch (final RuntimeException e)
        {
            done.run();
            throw e;
        }
        helper.runAfterDelay(3, () -> {
            try
            {
                helper.assertFalse(ArenaBat.carries(fighter), "batte toujours là après son temps");
                helper.assertFalse(near(heard, fighter), "la batte qui se brise fait un bruit de casse");
            }
            finally
            {
                done.run();
            }
            helper.succeed();
        });
    }

    private record Heard(ServerLevel level, Vec3 at)
    {
    }

    private static boolean near(final List<Heard> heard, final ServerPlayer player)
    {
        return heard.stream().anyMatch(sound -> sound.level() == player.level() && sound.at().distanceTo(player.position()) < 2);
    }

    /** A sword hit far past its durability: it stays at its last point, the way every player's gear does. */
    private static void wearOut(final GameTestHelper helper, final ServerPlayer player)
    {
        // The test server starts its players in creative, where nothing wears out
        player.setGameMode(GameType.SURVIVAL);
        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        sword.hurtAndBreak(sword.getMaxDamage() * 2, player.serverLevel(), player, item -> { });
        helper.assertTrue(DamagedGear.isDamaged(sword), "l'épée n'est pas abîmée : " + sword + " " + sword.getDamageValue());
    }
}
