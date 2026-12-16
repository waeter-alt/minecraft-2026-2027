package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.arena.ArenaScoring;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKit;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.politics.Influence;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Kits at the respawn and at the counter (mod/docs/mode-pvp.md, 4.2), with kits of vanilla items: the RPG mods are not
 * on the GameTest server (mod/env/mods.txt), so the real kits would all be out of the game here; their files are
 * covered by ArenaKitTest (JUnit) and by the test with two accounts.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaKitTests
{
    private static final String BATCH = "arene_kits";
    private static final String ARCHER = "archer_test";
    private static final String MELEE = "melee_test";
    private static final String THROWER = "lanceur_test";

    /** The tests of a batch run together: the test kits stay until the last one is done. */
    private static final AtomicInteger USERS = new AtomicInteger();

    private ArenaKitTests()
    {
    }

    private static void useTestKits()
    {
        if (USERS.getAndIncrement() == 0)
        {
            ArenaKits.overrideForTest(List.of(
              ArenaKits.parseForTest(ArenaKit.BASE, """
                {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0,
                 "objets": [{"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}}, {"case": "barre:1", "pile": {"id": "minecraft:bow"}},
                   {"case": "tete", "pile": {"id": "minecraft:leather_helmet"}},
                   {"case": "torse", "pile": {"id": "minecraft:leather_chestplate"}}, {"case": "jambes", "pile": {"id": "minecraft:leather_leggings"}},
                   {"case": "pieds", "pile": {"id": "minecraft:leather_boots"}}]}"""),
              ArenaKits.parseForTest(ARCHER, """
                {"nom": "Archer de test", "icone": "minecraft:crossbow", "prix": 30, "ordre": 1,
                 "objets": [{"case": "barre:0", "pile": {"id": "minecraft:crossbow"}}, {"case": "torse", "pile": {"id": "minecraft:chainmail_chestplate"}}]}"""),
              ArenaKits.parseForTest(MELEE, """
                {"nom": "Mêlée de test", "icone": "minecraft:diamond_sword", "prix": 60, "ordre": 2,
                 "objets": [{"case": "barre:0", "pile": {"id": "minecraft:diamond_sword"}}]}"""),
              ArenaKits.parseForTest(THROWER, """
                {"nom": "Lanceur de test", "icone": "minecraft:snowball", "prix": 0, "ordre": 3,
                 "objets": [{"case": "barre:0", "pile": {"id": "minecraft:stick"}}]}""")));
        }
    }

    private static void releaseTestKits()
    {
        // A failed step already gave them back: never below zero
        if (USERS.updateAndGet(users -> Math.max(0, users - 1)) == 0)
        {
            ArenaKits.resetForTest();
        }
    }

    private static int respawnTicks()
    {
        return Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10;
    }

    private static void kill(final GameTestHelper helper, final ServerPlayer player)
    {
        // A mock player never ticks: the hurt cooldown of the last death would still swallow this one
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(ArenaDeath.isDead(player), "pas en mort d'arène");
    }

    private static ArenaVendor vendorAt(final ServerPlayer player)
    {
        final ArenaVendor vendor = new ArenaVendor(ArenaKitParts.VENDOR.get(), player.serverLevel());
        vendor.moveTo(player.getX() + 1, player.getY(), player.getZ(), 0, 0);
        return vendor;
    }

    private static long influence(final ServerPlayer player)
    {
        return ArenaScoring.colonyInfluence(player);
    }

    private static void finish(final GameTestHelper helper, final ServerPlayer player)
    {
        ArenaSessions.exit(player, true);
        ArenaSessionTests.leave(player);
        releaseTestKits();
        helper.succeed();
    }

    /** Runs a step of a test; a failure there still takes the player out and gives the kits back. */
    private static void step(final GameTestHelper helper, final ServerPlayer player, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            ArenaSessions.exit(player, true);
            ArenaSessionTests.leave(player);
            releaseTestKits();
            throw e;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Bought on the respawn screen: paid once, given at the respawn, given again free after the next real arena death:
     * a death does not forget the kits of the session.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void aBoughtKitComesBackAfterADeathWithoutPayingAgain(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 40, "test");
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.IRON_SWORD), "pas de kit de base à l'entrée");
            kill(helper, player);
            final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.RESPAWN);
            helper.assertTrue(refusal == null, "achat refusé : " + refusal);
            helper.assertTrue(influence(player) == 10, "débit : " + influence(player) + " au lieu de 10");
        });
        helper.runAfterDelay(respawnTicks(), () -> step(helper, player, () -> {
            helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu");
            helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit acheté pas donné à la réapparition");
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit donne des flèches : " + ArenaSessionTests.count(player, Items.ARROW));
            helper.assertTrue(ArenaSessionTests.count(player, Items.IRON_SWORD) == 0, "le kit de base est resté");
            kill(helper, player);
            helper.runAfterDelay(respawnTicks(), () -> step(helper, player, () -> {
                helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu la seconde fois");
                helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit acheté oublié à la mort");
                helper.assertTrue(influence(player) == 10, "repayé à la seconde réapparition : " + influence(player));
                helper.assertTrue(ArenaLoadout.owned(player).contains(ARCHER), "plus dans les kits de la session");
                finish(helper, player);
            }));
        }));
    }

    /** Free kits (/arene freekit): taken without paying nor owning, and lost once they cost again. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aFreeKitIsNotPaidAndNotKept(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            ArenaSessionTests.enter(helper, player);
            kill(helper, player);
            ArenaLoadout.setFreeKits(player.server, true);
            try
            {
                final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.RESPAWN);
                helper.assertTrue(refusal == null, "kit gratuit refusé : " + refusal);
                helper.assertTrue(influence(player) == 0, "solde touché : " + influence(player));
                helper.assertFalse(ArenaLoadout.owned(player).contains(ARCHER), "kit gratuit compté comme acheté");
                helper.assertTrue(ARCHER.equals(ArenaLoadout.current(player).id()), "kit gratuit pas pris");
            }
            finally
            {
                ArenaLoadout.setFreeKits(player.server, false);
            }
            helper.assertTrue(ArenaKit.BASE.equals(ArenaLoadout.current(player).id()), "kit gratuit gardé une fois les kits payants");
        });
        finish(helper, player);
    }

    /** Not enough Influence: refused, the balance untouched, the kit unchanged. */
    @GameTest(template = "empty", batch = BATCH)
    public static void notEnoughInfluenceIsRefused(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 5, "test");
            ArenaSessionTests.enter(helper, player);
            kill(helper, player);
            final String refusal = ArenaLoadout.choose(player, MELEE, ArenaKitsPayload.Context.RESPAWN);
            helper.assertTrue("interregne.arena.kit.refused.influence".equals(refusal), "refus attendu, obtenu : " + refusal);
            helper.assertTrue(influence(player) == 5, "solde touché : " + influence(player));
            helper.assertTrue(ArenaKit.BASE.equals(ArenaLoadout.current(player).id()), "kit changé malgré le refus");
            helper.assertFalse(ArenaLoadout.owned(player).contains(MELEE), "kit compté comme acheté");
        });
        finish(helper, player);
    }

    /** A choice from the respawn screen that arrives once the player is back: refused, nothing paid, nothing kept for later. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aRespawnChoiceWhileAliveIsRefused(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 40, "test");
            ArenaSessionTests.enter(helper, player);
            final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.RESPAWN);
            helper.assertTrue("interregne.arena.kit.refused.alive".equals(refusal), "refus attendu, obtenu : " + refusal);
            helper.assertTrue(influence(player) == 40, "débité vivant : " + influence(player));
            helper.assertTrue(ArenaKit.BASE.equals(ArenaLoadout.current(player).id()), "choix reporté à la mort suivante");
        });
        finish(helper, player);
    }

    /**
     * At the counter, just after appearing (the entry counts): the kit's items are swapped, what is not of the kit stays.
     * Once the protection is over, a click on the clerk opens nothing and a choice is refused.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theCounterSwapsTheKit(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 40, "test");
            ArenaSessionTests.enter(helper, player);
            final ItemStack rare = new ItemStack(Items.TOTEM_OF_UNDYING);
            player.getInventory().setItem(5, rare.copy());
            helper.assertTrue(ArenaLoadout.openCounter(player, vendorAt(player)) == null, "guichet fermé juste après l'entrée");
            final String refusal = ArenaLoadout.choose(player, THROWER, ArenaKitsPayload.Context.VENDOR);
            helper.assertTrue(refusal == null, "changement refusé : " + refusal);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.STICK), "objets du nouveau kit absents");
            helper.assertTrue(ArenaSessionTests.count(player, Items.IRON_SWORD) == 0 && ArenaSessionTests.count(player, Items.BOW) == 0
              && player.getInventory().armor.stream().allMatch(ItemStack::isEmpty), "objets de l'ancien kit restés");
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0 && ArenaSessionTests.count(player, Items.SNOWBALL) == 0,
              "le changement de kit donne des munitions");
            helper.assertTrue(player.getInventory().getItem(5).is(Items.TOTEM_OF_UNDYING), "un objet hors kit a disparu au changement");
            helper.assertTrue(influence(player) == 40, "un kit gratuit a coûté : " + influence(player));
            final String again = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.VENDOR);
            helper.assertTrue("interregne.arena.kit.refused.window".equals(again), "jeton du guichet pas consommé : " + again);
        });
        helper.runAfterDelay(Config.ARENA_SPAWN_PROTECTION_TICKS.get() + 10, () -> step(helper, player, () -> {
            final String closed = ArenaLoadout.openCounter(player, vendorAt(player));
            helper.assertTrue("interregne.arena.kit.refused.protection".equals(closed), "guichet ouvert hors protection : " + closed);
            final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.VENDOR);
            helper.assertTrue("interregne.arena.kit.refused.window".equals(refusal), "choix accepté sans jeton : " + refusal);
            helper.assertTrue(influence(player) == 40, "débité sur un refus : " + influence(player));
            finish(helper, player);
        }));
    }

    /**
     * The click on the clerk during the protection opens a window that outlives it: a choice 5 s later is taken. A second
     * change less than 30 s later is refused.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void theCounterWindowOutlivesTheProtectionAndTheCooldownHolds(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 40, "test");
            ArenaSessionTests.enter(helper, player);
            kill(helper, player);
        });
        helper.runAfterDelay(respawnTicks(), () -> step(helper, player, () -> {
            helper.assertTrue(ArenaDeath.isProtected(player), "pas protégé à la réapparition");
            helper.assertTrue(ArenaLoadout.openCounter(player, vendorAt(player)) == null, "guichet fermé pendant la protection");
        }));
        helper.runAfterDelay(respawnTicks() + 100, () -> step(helper, player, () -> {
            helper.assertFalse(ArenaDeath.isProtected(player), "encore protégé : le test ne prouve rien");
            final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.VENDOR);
            helper.assertTrue(refusal == null, "choix refusé alors que le jeton vit : " + refusal);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit pas changé");
            helper.assertTrue(influence(player) == 10, "débit : " + influence(player));
            kill(helper, player);
        }));
        helper.runAfterDelay(2 * respawnTicks() + 100, () -> step(helper, player, () -> {
            helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit choisi au guichet pas redonné à la réapparition");
            helper.assertTrue(ArenaLoadout.openCounter(player, vendorAt(player)) == null, "guichet fermé pendant la protection");
            final String refusal = ArenaLoadout.choose(player, THROWER, ArenaKitsPayload.Context.VENDOR);
            helper.assertTrue("interregne.arena.kit.refused.cooldown".equals(refusal), "second changement en moins de 30 s : " + refusal);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit changé malgré le délai");
            finish(helper, player);
        }));
    }

    /**
     * The exit gives back the survival inventory as it was and forgets the kits bought: at the next entry the base kit
     * comes back and the bought kit must be paid again.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theExitForgetsTheKitsAndLosesNothing(final GameTestHelper helper)
    {
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.getInventory().setItem(4, new ItemStack(Items.GOLD_INGOT, 37));
        player.getInventory().setItem(20, new ItemStack(Items.OAK_LOG, 64));
        final ListTag before = player.getInventory().save(new ListTag());
        step(helper, player, () -> {
            fr.kodistan.interregne.arena.ArenaCamps.setResolver(ArenaSessionTests::alone);
            Influence.add(player.server, ArenaSessionTests.aloneId(player), 40, "test");
            ArenaSessionTests.enter(helper, player);
            kill(helper, player);
            helper.assertTrue(ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.RESPAWN) == null, "achat refusé");
        });
        helper.runAfterDelay(respawnTicks(), () -> step(helper, player, () -> {
            helper.assertTrue(player.getInventory().getItem(0).is(Items.CROSSBOW), "kit acheté pas donné");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            final ListTag after = player.getInventory().save(new ListTag());
            helper.assertTrue(before.equals(after), "inventaire différent :\n" + before + "\n" + after);
            helper.assertTrue(ArenaLoadout.owned(player).equals(Set.of(ArenaKit.BASE)), "kits achetés pas oubliés : " + ArenaLoadout.owned(player));

            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(player.getInventory().getItem(0).is(Items.IRON_SWORD), "pas le kit de base à la nouvelle entrée");
            kill(helper, player);
            final String refusal = ArenaLoadout.choose(player, ARCHER, ArenaKitsPayload.Context.RESPAWN);
            helper.assertTrue("interregne.arena.kit.refused.influence".equals(refusal), "kit pas à repayer après la sortie : " + refusal);
            finish(helper, player);
        }));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Class spells

    /**
     * The RPG kits and where each carries its class spells: the off hand or the chestplate, never the Curios spell_book
     * slot (Curios is in the pack, but the arena stashes and empties every Curios slot: see {@link ArenaCuriosTests}).
     */
    private static final Map<String, ArenaKit.Where> SPELL_CARRIERS = Map.of("mage_feu", ArenaKit.Where.OFFHAND, "mage_givre", ArenaKit.Where.OFFHAND,
      "archere", ArenaKit.Where.OFFHAND, "guerrier", ArenaKit.Where.OFFHAND, "elementaliste", ArenaKit.Where.OFFHAND,
      "paladin", ArenaKit.Where.CHEST, "voleur", ArenaKit.Where.CHEST);
    private static final String CONTAINER = "spell_engine:spell_container";
    private static final String WHIRLWIND = "rpg_series:whirlwind";

    private static JsonObject kitFile(final String id)
    {
        try (InputStream in = ArenaKitTests.class.getResourceAsStream("/data/interregne/arene_kit/" + id + ".json"))
        {
            if (in == null)
            {
                throw new IllegalStateException("arene_kit/" + id + ".json introuvable");
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private static ItemStack stack(final ServerPlayer player, final String pile)
    {
        return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()), JsonParser.parseString(pile))
          .getOrThrow(IllegalArgumentException::new);
    }

    private static boolean hasContainer(final ItemStack stack)
    {
        final DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse(CONTAINER));
        return type != null && stack.has(type);
    }

    /** The active spells Spell Engine finds on the player now, recomputed from the hands and the armor. */
    private static List<String> activeSpells(final ServerPlayer player)
    {
        try
        {
            final Class<?> source = Class.forName("net.spell_engine.internals.container.SpellContainerSource");
            for (final String name : List.of("main_hand", "off_hand", "armor"))
            {
                source.getMethod("setDirty", Player.class, String.class).invoke(null, player, name);
            }
            source.getMethod("update", Player.class).invoke(null, player);
            final List<?> actives = (List<?>) source.getMethod("activeSpellsOf", Player.class).invoke(null, player);
            return actives.stream().map(holder -> ((Holder<?>) holder).unwrapKey().map(key -> key.location().toString()).orElse("?")).toList();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Spell Engine : sorts actifs illisibles", e);
        }
    }

    /**
     * Each RPG kit carries the six spells of its class book (mod/docs/mode-pvp.md, 4.3). The kits never use the Curios
     * spell_book slot (the arena empties it): a book only counts in the off hand when its container says
     * {@code offhand}, and armor always counts. Checked here with a vanilla sword and a spell of Spell Engine itself
     * (the RPG mods are not on this server): the off-hand book of the kits gives its spell, the same book without
     * {@code offhand} gives nothing, a chestplate carrying the spells gives them. Then every kit file: one carrier, in
     * the expected place, six spells, and a book that reads.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void theKitsCarryTheirClassSpells(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        try
        {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            player.setItemSlot(EquipmentSlot.OFFHAND, stack(player,
              "{\"id\": \"spell_engine:spell_book\", \"components\": {\"" + CONTAINER + "\": {\"slot\": \"offhand\", \"spell_ids\": [\"" + WHIRLWIND + "\"]}}}"));
            helper.assertTrue(activeSpells(player).contains(WHIRLWIND), "grimoire en main gauche ignoré : " + activeSpells(player));
            player.setItemSlot(EquipmentSlot.OFFHAND, stack(player,
              "{\"id\": \"spell_engine:spell_book\", \"components\": {\"" + CONTAINER + "\": {\"spell_ids\": [\"" + WHIRLWIND + "\"]}}}"));
            helper.assertFalse(activeSpells(player).contains(WHIRLWIND), "grimoire sans « offhand » compté : la vérification ne prouve rien");
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, stack(player,
              "{\"id\": \"minecraft:iron_chestplate\", \"components\": {\"" + CONTAINER + "\": {\"spell_ids\": [\"" + WHIRLWIND + "\"]}}}"));
            helper.assertTrue(activeSpells(player).contains(WHIRLWIND), "sorts du plastron ignorés : " + activeSpells(player));

            for (final Map.Entry<String, ArenaKit.Where> expected : SPELL_CARRIERS.entrySet())
            {
                final String id = expected.getKey();
                final ArenaKit kit = ArenaKit.parse(id, kitFile(id), item -> true, item -> false);
                final List<ArenaKit.Entry> carriers = kit.items().stream()
                  .filter(entry -> entry.pile().has("components") && entry.pile().getAsJsonObject("components").has(CONTAINER)).toList();
                helper.assertTrue(carriers.size() == 1, id + " : " + carriers.size() + " porteurs de sorts au lieu d'un");
                final ArenaKit.Entry carrier = carriers.getFirst();
                helper.assertTrue(carrier.slot().where() == expected.getValue(), id + " : sorts en " + carrier.slot().where());
                final JsonObject container = carrier.pile().getAsJsonObject("components").getAsJsonObject(CONTAINER);
                helper.assertTrue(container.getAsJsonArray("spell_ids").size() == 6, id + " : pas les six sorts du grimoire");
                final JsonObject pile = carrier.pile().deepCopy();
                if (expected.getValue() == ArenaKit.Where.OFFHAND)
                {
                    helper.assertTrue("spell_engine:spell_book".equals(carrier.item()), id + " : pas un grimoire en main gauche");
                    helper.assertTrue("offhand".equals(container.get("slot").getAsString()), id + " : grimoire sans « offhand », ignoré en main gauche");
                }
                else
                {
                    // The RPG armor is not on this server: the container is read on a vanilla chestplate
                    pile.addProperty("id", "minecraft:iron_chestplate");
                }
                helper.assertTrue(hasContainer(stack(player, pile.toString())), id + " : sorts perdus à la lecture de la pile");
            }
        }
        finally
        {
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /**
     * No ammunition any more (Duncan, 2026-12-11): every kit file reads without it and gives no arrow (the files' items
     * are checked one by one by the JUnit ArenaKitTest), and in a game a bow or a crossbow finds an intangible arrow all
     * the same (ArenaInfiniteArrows), which it does not outside a game.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void noKitGivesAmmunitionAndTheBowShootsWithout(final GameTestHelper helper)
    {
        for (final String id : List.of(ArenaKit.BASE, "archere", "mage_feu", "mage_givre", "paladin", "voleur", "guerrier", "elementaliste"))
        {
            final ArenaKit kit = ArenaKit.parse(id, kitFile(id), item -> true, item -> false);
            helper.assertTrue(kit.items().stream().noneMatch(entry -> entry.item().equals("minecraft:arrow")), id + " donne encore des flèches");
        }
        useTestKits();
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(helper, player, () -> {
            helper.assertTrue(player.getProjectile(new ItemStack(Items.BOW)).isEmpty(), "une flèche hors partie : le test ne prouve rien");
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit de base donne des flèches");
            for (final ItemStack weapon : List.of(new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW)))
            {
                final ItemStack arrow = player.getProjectile(weapon);
                helper.assertFalse(arrow.isEmpty(), weapon.getItem() + " : pas de flèche en partie");
                helper.assertTrue(arrow.has(net.minecraft.core.component.DataComponents.INTANGIBLE_PROJECTILE),
                  weapon.getItem() + " : la flèche donnée n'est pas intangible");
            }
        });
        finish(helper, player);
    }

    /**
     * A clerk at each of the four counters of Les Portes, put by the fixtures without doubling, put back once taken away
     * (what an unloaded chunk does to an entity that is never saved), and taken away at the closing. A batch of its own:
     * it closes the arena.
     */
    @GameTest(template = "empty", batch = "arene_kits_guichetiers", timeoutTicks = 400)
    public static void theClerksArePutBackAndTakenAwayAtTheClosing(final GameTestHelper helper)
    {
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerLevel level = ArenaImporter.level(server, arena);
        final Set<ChunkPos> chunks = new HashSet<>();
        arena.counters().forEach(counter -> chunks.add(new ChunkPos(counter.pos())));
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        whenLoaded(helper, level, chunks, 300, () -> {
            try
            {
                helper.assertTrue(arena.counters().size() == 4, "Les Portes ont " + arena.counters().size() + " guichets");
                helper.assertFalse(ArenaKitParts.VENDOR.get().canSerialize(), "le guichetier serait sauvé : il survivrait à un redémarrage");
                ArenaRuntime.ensureFixtures(level, arena);
                ArenaRuntime.ensureFixtures(level, arena);
                for (final ArenaDefinition.Placement counter : arena.counters())
                {
                    helper.assertTrue(near(level, counter).size() == 1, "guichetiers au guichet " + counter.side() + " : " + near(level, counter).size());
                }
                helper.assertTrue(all(level, arena).size() == 4, "guichetiers dans l'arène : " + all(level, arena).size());

                near(level, arena.counters().getFirst()).forEach(Entity::discard);
                ArenaRuntime.ensureFixtures(level, arena);
                helper.assertTrue(near(level, arena.counters().getFirst()).size() == 1, "guichetier pas reposé après son retrait");
                helper.assertTrue(all(level, arena).size() == 4, "guichetiers après la repose : " + all(level, arena).size());

                ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
                ArenaRuntime.apply(server);
                helper.assertTrue(all(level, arena).isEmpty(), "guichetiers restés après la fermeture : " + all(level, arena).size());
            }
            finally
            {
                all(level, arena).forEach(Entity::discard);
                chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
                ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
                ArenaRuntime.apply(server);
            }
            helper.succeed();
        });
    }

    private static void whenLoaded(final GameTestHelper helper, final ServerLevel level, final Set<ChunkPos> chunks, final int ticksLeft,
      final Runnable then)
    {
        if (chunks.stream().allMatch(chunk -> level.areEntitiesLoaded(chunk.toLong())))
        {
            then.run();
            return;
        }
        if (ticksLeft <= 0)
        {
            chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
            helper.fail("les entités des chunks des guichets ne se chargent pas");
            return;
        }
        helper.runAfterDelay(1, () -> whenLoaded(helper, level, chunks, ticksLeft - 1, then));
    }

    private static List<ArenaVendor> near(final ServerLevel level, final ArenaDefinition.Placement counter)
    {
        return level.getEntities(ArenaKitParts.VENDOR.get(), new AABB(counter.pos()).inflate(1), vendor -> true);
    }

    private static List<ArenaVendor> all(final ServerLevel level, final ArenaDefinition arena)
    {
        return level.getEntities(ArenaKitParts.VENDOR.get(), AABB.of(arena.box()).inflate(4), vendor -> true);
    }
}
