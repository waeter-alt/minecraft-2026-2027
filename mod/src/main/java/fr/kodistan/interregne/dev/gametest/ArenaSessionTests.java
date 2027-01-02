package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaStash;
import fr.kodistan.interregne.arena.ArenaStashState;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

/**
 * Entering and leaving an arena (mod/docs/mode-pvp.md, 3.5): everything comes back as it was, nothing comes out of the
 * arena, each crash of the reconciliation table is settled, a death in the arena never happens and a real one gives the
 * survival inventory back.
 * <p>
 * Players are real ServerPlayers in the PlayerList, built like {@code GameTestHelper.makeMockServerPlayerInLevel}
 * (never a FakePlayer: invulnerable, no death event, not in the PlayerList, no file), with two differences: a chosen
 * profile, so a player can log out and back in, and no creative mode forced on them. Their connection is a NeoForge
 * mock ({@code NetworkRegistry.configureMockConnection}), without which our login sync packets throw.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaSessionTests
{
    private static final String BATCH = "arene_sessions";
    private static final AtomicInteger NEXT = new AtomicInteger();

    private ArenaSessionTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    static ServerPlayer join(final GameTestHelper helper, final GameProfile profile)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        // The test world's default mode is creative: the tests play in survival unless they say otherwise (a returning
        // player keeps the mode of their file)
        if (player.gameMode.getGameModeForPlayer() == GameType.CREATIVE)
        {
            player.setGameMode(GameType.SURVIVAL);
        }
        return player;
    }

    static GameProfile profile()
    {
        return new GameProfile(UUID.randomUUID(), "arene_" + NEXT.incrementAndGet());
    }

    /** A new player standing in the test's own space, in the Overworld. */
    static ServerPlayer player(final GameTestHelper helper)
    {
        final ServerPlayer player = join(helper, profile());
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    static void leave(final ServerPlayer player)
    {
        player.server.getPlayerList().remove(player);
    }

    /** Les Portes open (without placing it: autoImport is off here), a stone block under each spawn point standing on air. */
    static ArenaDefinition open(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
        ArenaRuntime.apply(server);
        final ArenaDefinition arena = Arenas.get("portes");
        if (arena == null || !"portes".equals(ArenaRuntime.open()))
        {
            throw new GameTestAssertException("Les Portes ne s'ouvrent pas");
        }
        final ServerLevel level = ArenaImporter.level(server, arena);
        for (final ArenaDefinition.Placement spawn : arena.spawns())
        {
            if (level.getBlockState(spawn.pos().below()).isAir())
            {
                level.setBlock(spawn.pos().below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        return arena;
    }

    /**
     * Les Portes open as the lots 1 to 4 tests knew them: without the fields of the lots 5 to 8 (no safe zone around the
     * spawns, no launchpad, no gimmick), so that their players hit and get hit right after appearing. Never cleared here:
     * the tests of a batch run side by side and all want it; a test that needs the file's layout clears it first
     * ({@link ArenaLayoutCheck}, {@link ArenaImportTests}), the others put their own.
     */
    static ArenaDefinition openPlain(final GameTestHelper helper)
    {
        // The frames of the return portals (real layout) must not stay over the spawns of a plain arena: they cap the Rage
        final ArenaDefinition portes = Arenas.get("portes");
        final ServerLevel level = portes == null ? null : ArenaImporter.level(helper.getLevel().getServer(), portes);
        if (level != null)
        {
            fr.kodistan.interregne.arena.ArenaSafeZones.removeReturnPortals(level, portes, true);
        }
        ArenaLayouts.override("portes", ArenaLayout.EMPTY);
        return open(helper);
    }

    static void enter(final GameTestHelper helper, final ServerPlayer player)
    {
        final String refusal = ArenaSessions.enter(player);
        helper.assertTrue(refusal == null, "entrée refusée : " + refusal);
        helper.assertTrue(ArenaDimensions.isArena(player.level()), "pas dans la dimension de l'arène");
        // What the client says once its new dimension is loaded; until then a player takes no damage
        player.hasChangedDimension();
    }

    private static ListTag inventory(final ServerPlayer player)
    {
        return player.getInventory().save(new ListTag());
    }

    static int count(final ServerPlayer player, final net.minecraft.world.item.Item item)
    {
        int count = player.getInventory().countItem(item);
        for (int slot = 0; slot < player.inventoryMenu.getCraftSlots().getContainerSize(); slot++)
        {
            if (player.inventoryMenu.getCraftSlots().getItem(slot).is(item))
            {
                count += player.inventoryMenu.getCraftSlots().getItem(slot).getCount();
            }
        }
        if (player.containerMenu.getCarried().is(item))
        {
            count += player.containerMenu.getCarried().getCount();
        }
        return count;
    }

    static void near(final GameTestHelper helper, final ServerPlayer player, final ResourceKeyPos expected, final String what)
    {
        helper.assertTrue(player.level().dimension().equals(expected.dimension()), what + " : dimension " + player.level().dimension().location());
        helper.assertTrue(player.position().distanceTo(expected.pos()) < 0.01, what + " : position " + player.position() + " au lieu de " + expected.pos());
    }

    record ResourceKeyPos(net.minecraft.resources.ResourceKey<Level> dimension, Vec3 pos)
    {
        static ResourceKeyPos of(final Player player)
        {
            return new ResourceKeyPos(player.level().dimension(), player.position());
        }
    }

    private static ItemStack named(final ItemStack stack, final String name)
    {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    /** A survival kit in every kind of slot: hotbar, bag, armour (worn), off hand, an accessory, XP, effects, life, food. */
    private static void kit(final GameTestHelper helper, final ServerPlayer player)
    {
        player.getInventory().setItem(0, named(new ItemStack(Items.DIAMOND_PICKAXE), "Pioche de famille"));
        player.getInventory().setItem(4, new ItemStack(Items.GOLD_INGOT, 37));
        player.getInventory().setItem(20, new ItemStack(Items.OAK_LOG, 64));
        final ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.setDamageValue(42);
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        helper.assertTrue(ArenaAccessories.present(), "Accessories absent du serveur de test (cible gametest de mod/env/mods.txt)");
        helper.assertTrue(ArenaAccessories.put(player, "ring", ring(player)), "emplacement Accessories « ring » introuvable");
        player.setExperienceLevels(7);
        player.experienceProgress = 0.25F;
        player.totalExperience = 123;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 6000, 0, false, false));
        player.setHealth(13);
        player.getFoodData().setFoodLevel(15);
        player.getFoodData().setSaturation(2.5F);
    }

    /**
     * An emerald Accessories accepts as a ring: on this server no item is in its ring tag, and an item a slot refuses is
     * thrown out of it when Accessories checks the slots again.
     */
    static ItemStack ring(final ServerPlayer player)
    {
        final String json = "{\"id\":\"minecraft:emerald\",\"count\":1,\"components\":{\"accessories:slot_validation\":"
          + "{\"valid_slots\":[\"ring\"],\"invalid_slots\":[]}}}";
        return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()), JsonParser.parseString(json))
          .getOrThrow(error -> new GameTestAssertException("bague d'essai : " + error));
    }

    private record Snapshot(ListTag inventory, ListTag accessories, int level, float progress, int total, ListTag effects, float health,
      int food, float saturation)
    {
        static Snapshot of(final ServerPlayer player)
        {
            final ListTag effects = new ListTag();
            player.getActiveEffects().stream().map(MobEffectInstance::save).sorted((a, b) -> a.toString().compareTo(b.toString())).forEach(effects::add);
            return new Snapshot(ArenaSessionTests.inventory(player), ArenaAccessories.save(player), player.experienceLevel, player.experienceProgress,
              player.totalExperience, effects, player.getHealth(), player.getFoodData().getFoodLevel(), player.getFoodData().getSaturationLevel());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Entry and exit

    /** A marked copy, which does not wear out: never the original. */
    private static boolean copied(final ItemStack stack, final net.minecraft.world.item.Item item)
    {
        return stack.is(item) && ArenaBuildItems.PERSO.equals(ArenaBuildItems.marque(stack)) && !stack.isDamageableItem();
    }

    /**
     * On them in the arena: marked copies of what they wore and of the tool of their hotbar, the base kit's weapons since
     * they had none, and not one of their own stacks.
     */
    private static void onlyCopies(final GameTestHelper helper, final ServerPlayer player, final Set<net.minecraft.world.item.Item> owned)
    {
        helper.assertTrue(count(player, Items.GOLD_INGOT) == 0 && count(player, Items.OAK_LOG) == 0, "l'inventaire de survie est resté sur lui");
        final Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            final ItemStack stack = inventory.getItem(slot);
            helper.assertFalse(owned.contains(stack.getItem()) && !ArenaBuildItems.pret(stack), "un objet à lui est resté, case " + slot + " : " + stack);
        }
        helper.assertTrue(copied(player.getItemBySlot(EquipmentSlot.HEAD), Items.IRON_HELMET) && copied(player.getItemBySlot(EquipmentSlot.FEET), Items.DIAMOND_BOOTS)
          && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && player.getItemBySlot(EquipmentSlot.LEGS).isEmpty(), "armure pas copiée : " + inventory.armor);
        helper.assertTrue(copied(player.getItemBySlot(EquipmentSlot.OFFHAND), Items.SHIELD), "bouclier pas copié : " + player.getItemBySlot(EquipmentSlot.OFFHAND));
        final ItemStack ring = ArenaAccessories.get(player, "ring");
        helper.assertTrue(ring.is(Items.EMERALD) && ArenaBuildItems.PERSO.equals(ArenaBuildItems.marque(ring)), "bague pas copiée : " + ring);
        helper.assertTrue(count(player, Items.DIAMOND_PICKAXE) == 1 && inventory.items.stream().anyMatch(stack -> copied(stack, Items.DIAMOND_PICKAXE)
          && stack.getHoverName().getString().equals("Pioche de famille")), "pioche pas copiée : " + inventory.items);
        helper.assertTrue(copied(inventory.getItem(0), Items.IRON_SWORD) && copied(inventory.getItem(1), Items.BOW),
          "pas les armes du kit de base : " + inventory.items.subList(0, 9));
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void everythingComesBackAsItWas(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        kit(helper, player);
        final Snapshot before = Snapshot.of(player);
        final Set<net.minecraft.world.item.Item> owned = new java.util.HashSet<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
        {
            owned.add(player.getInventory().getItem(slot).getItem());
        }
        owned.remove(Items.AIR);
        final ResourceKeyPos departure = ResourceKeyPos.of(player);

        enter(helper, player);
        helper.assertTrue(ArenaSessions.inGame(player), "pas de numéro de partie");
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas en Aventure");
        onlyCopies(helper, player, owned);
        helper.assertTrue(player.getActiveEffects().isEmpty() && player.experienceLevel == 0, "effets ou XP restés sur lui");
        helper.assertTrue(Files.exists(ArenaStash.file(player.server, player.getUUID())), "pas de sauvegarde sur le disque");
        helper.assertTrue(stage(player) == ArenaStashState.Stage.VALIDEE, "sauvegarde pas validée");

        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        near(helper, player, departure, "retour");
        final Snapshot after = Snapshot.of(player);
        helper.assertTrue(before.inventory().equals(after.inventory()), "inventaire différent :\n" + before.inventory() + "\n" + after.inventory());
        helper.assertTrue(before.accessories().equals(after.accessories()), "accessoires différents : " + before.accessories() + " / " + after.accessories());
        helper.assertTrue(before.equals(after), "XP, effets, vie ou faim différents :\n" + before + "\n" + after);
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode de jeu non rendu");
        helper.assertFalse(ArenaSessions.inGame(player), "numéro de partie resté");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée sur le disque");
        leave(player);
        helper.succeed();
    }

    /**
     * Nor does what is held in the arena earn any advancement of the game or of another mod; the same item held once out
     * earns it. An advancement of ours would still be earned there.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void noAdvancementIsEarnedInTheArena(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        final net.minecraft.advancements.AdvancementHolder fer =
          player.server.getAdvancements().get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("story/smelt_iron"));
        final net.minecraft.advancements.AdvancementHolder aNous = net.minecraft.advancements.Advancement.Builder.advancement()
          .addCriterion("essai", net.minecraft.advancements.CriteriaTriggers.IMPOSSIBLE.createCriterion(new net.minecraft.advancements.critereon.ImpossibleTrigger.TriggerInstance()))
          .build(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("interregne", "essai_arene"));
        final ItemStack lingot = new ItemStack(Items.IRON_INGOT);
        enter(helper, player);
        player.getInventory().setItem(20, lingot.copy());
        net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), lingot);
        helper.assertFalse(player.getAdvancements().getOrStartProgress(fer).isDone(), "progrès gagné en arène");
        helper.assertTrue(player.getAdvancements().award(aNous, "essai"), "un progrès de notre mod est refusé en arène");
        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        helper.assertFalse(player.getAdvancements().getOrStartProgress(fer).isDone(), "progrès gagné à la sortie, sans l'objet");
        player.getInventory().setItem(20, lingot.copy());
        net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), lingot);
        helper.assertTrue(player.getAdvancements().getOrStartProgress(fer).isDone(), "progrès refusé hors de l'arène");
        leave(player);
        helper.succeed();
    }

    /** Lent equipment unlocks no recipe during the match; the same advancement is earned as usual once out. */
    @GameTest(template = "empty", batch = BATCH)
    public static void noRecipeIsLearntInTheArena(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        final net.minecraft.advancements.AdvancementHolder recette = player.server.getAdvancements().getAllAdvancements().stream()
          .filter(a -> !a.value().rewards().recipes().isEmpty() && !player.getAdvancements().getOrStartProgress(a).isDone()).findFirst().orElseThrow();
        final String critere = recette.value().criteria().keySet().iterator().next();
        enter(helper, player);
        helper.assertFalse(player.getAdvancements().award(recette, critere), "recette apprise en arène : " + recette.id());
        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        helper.assertTrue(player.getAdvancements().award(recette, critere), "recette refusée hors de l'arène : " + recette.id());
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aCreativePlayerEntersAndGetsCreativeBack(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        player.setGameMode(GameType.CREATIVE);
        player.getInventory().setItem(12, new ItemStack(Items.LAPIS_LAZULI, 9));
        enter(helper, player);
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "le joueur créatif n'est pas passé en aventure");
        helper.assertTrue(player.getInventory().countItem(Items.LAPIS_LAZULI) == 0, "l'inventaire créatif est entré dans l'arène");
        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.CREATIVE, "le mode créatif n'est pas rendu");
        helper.assertTrue(player.getInventory().countItem(Items.LAPIS_LAZULI) == 9, "inventaire créatif perdu");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void essaiGivesTheGiantAndAnItemFromOutsideTheArena(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        final var commands = player.server.getCommands();
        final var source = player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        commands.performPrefixedCommand(source, "essai geant");
        player.hasChangedDimension();
        helper.assertTrue(ArenaSessions.inGame(player), "/essai geant n'a pas fait entrer le joueur");
        helper.assertTrue(ArenaBonuses.left(player, ArenaBonuses.RAGE) > 60 * 20, "pas de géant de test");
        commands.performPrefixedCommand(source, "essai grenade");
        helper.assertTrue(count(player, ArenaItemParts.GRENADE.get()) == 1, "pas de grenade");
        commands.performPrefixedCommand(source, "essai sortir");
        helper.assertFalse(ArenaSessions.inGame(player), "/essai sortir ne sort pas");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void anEntryThatBreaksBeforeTheStashMovesNothing(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        kit(helper, player);
        final Snapshot before = Snapshot.of(player);
        for (int slot = 0; slot < 4; slot++)
        {
            player.inventoryMenu.getCraftSlots().setItem(slot, new ItemStack(Items.REDSTONE, 10 + slot));
        }
        player.containerMenu.setCarried(new ItemStack(Items.LAPIS_LAZULI, 9));
        ArenaSessions.breakEntryAt(player.getUUID(), ArenaSessions.EntryStep.CAPTURE);
        final String refusal = ArenaSessions.enter(player);
        helper.assertTrue(refusal != null, "entrée acceptée malgré la panne");
        helper.assertFalse(ArenaSessions.inGame(player), "partie ouverte malgré la panne");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde écrite malgré la panne");
        // The grid and the carried item come back like a closed screen puts them: into the inventory
        final int put = player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.REDSTONE) || stack.is(Items.LAPIS_LAZULI), -1,
          player.inventoryMenu.getCraftSlots());
        helper.assertTrue(put == 46 + 9, "grille ou curseur perdus : " + put + " au lieu de 55");
        final Snapshot after = Snapshot.of(player);
        helper.assertTrue(before.equals(after), "le joueur a changé malgré la panne :\n" + before + "\n" + after);
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void anEntryThatBreaksWhileEmptyingGivesEverythingBack(final GameTestHelper helper)
    {
        brokenEntry(helper, ArenaSessions.EntryStep.EMPTYING);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void anEntryThatBreaksInTheArenaGivesEverythingBack(final GameTestHelper helper)
    {
        brokenEntry(helper, ArenaSessions.EntryStep.ARRIVAL);
    }

    /** An exception after the stash is on disk (Brigadier would catch it, the server goes on): everything comes back. */
    private static void brokenEntry(final GameTestHelper helper, final ArenaSessions.EntryStep step)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        kit(helper, player);
        final Snapshot before = Snapshot.of(player);
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        ArenaSessions.breakEntryAt(player.getUUID(), step);
        final String refusal = ArenaSessions.enter(player);
        helper.assertTrue(refusal != null, "entrée acceptée malgré la panne " + step);
        helper.assertFalse(ArenaSessions.inGame(player), "numéro de partie resté après la panne " + step);
        near(helper, player, departure, "après la panne " + step);
        final Snapshot after = Snapshot.of(player);
        helper.assertTrue(before.inventory().equals(after.inventory()), "inventaire différent après la panne " + step + " :\n" + before.inventory() + "\n"
          + after.inventory());
        helper.assertTrue(before.equals(after), "accessoires, XP, effets, vie ou faim différents après la panne " + step + " :\n" + before + "\n" + after);
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode de jeu non rendu après la panne " + step);
        helper.assertTrue(ArenaCamps.colonyOf(player) == null && ArenaSessions.arenaOf(player) == null, "session restée après la panne " + step);
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée après la panne " + step);
        helper.assertFalse(player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(ArenaSessions.RETURN), "position de retour restée");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void gridAndCursorAreStashedAndGivenBack(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        for (int slot = 0; slot < 4; slot++)
        {
            player.inventoryMenu.getCraftSlots().setItem(slot, new ItemStack(Items.REDSTONE, 10 + slot));
        }
        player.containerMenu.setCarried(new ItemStack(Items.LAPIS_LAZULI, 9));
        enter(helper, player);
        helper.assertTrue(count(player, Items.REDSTONE) == 0 && count(player, Items.LAPIS_LAZULI) == 0, "grille ou curseur emportés dans l'arène");
        ArenaSessions.exit(player, true);
        helper.assertTrue(count(player, Items.REDSTONE) == 46, "grille non rendue : " + count(player, Items.REDSTONE));
        helper.assertTrue(count(player, Items.LAPIS_LAZULI) == 9, "curseur non rendu : " + count(player, Items.LAPIS_LAZULI));
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void arenaGridAndCursorNeverComeOut(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(3, new ItemStack(Items.APPLE, 5));
        enter(helper, player);
        for (int slot = 0; slot < 4; slot++)
        {
            player.inventoryMenu.getCraftSlots().setItem(slot, new ItemStack(Items.NETHERITE_INGOT));
        }
        player.containerMenu.setCarried(new ItemStack(Items.NETHER_STAR));
        final ServerLevel arenaLevel = ArenaImporter.level(player.server, arena);
        final Set<UUID> before = itemIds(arenaLevel, arena);
        // Forced exit: an admin's /tp to the Overworld
        player.teleportTo(helper.getLevel(), 0, 200, 0, 0, 0);
        helper.assertFalse(ArenaSessions.inGame(player), "sortie non faite");
        helper.assertTrue(count(player, Items.NETHERITE_INGOT) == 0 && count(player, Items.NETHER_STAR) == 0, "un objet d'arène est sorti");
        helper.assertTrue(count(player, Items.IRON_SWORD) == 0, "le kit est sorti");
        helper.assertTrue(count(player, Items.APPLE) == 5, "inventaire de survie non rendu");
        helper.assertTrue(fallen(arenaLevel, arena, before).isEmpty(), "un objet est tombé au sol de l'arène : " + fallen(arenaLevel, arena, before));
        final List<ItemEntity> home = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16));
        helper.assertTrue(home.isEmpty(), "un objet est tombé au sol au retour : " + home);
        leave(player);
        helper.succeed();
    }

    /**
     * The items on the ground in the arena. Compared before and after rather than expected empty: the tests of the
     * import batch may have placed Les Portes, whose decorations can pop when a test lays its slabs.
     */
    private static Set<UUID> itemIds(final ServerLevel level, final ArenaDefinition arena)
    {
        return level.getEntitiesOfClass(ItemEntity.class, AABB.of(arena.box())).stream().map(Entity::getUUID).collect(Collectors.toSet());
    }

    private static List<ItemEntity> fallen(final ServerLevel level, final ArenaDefinition arena, final Set<UUID> before)
    {
        return level.getEntitiesOfClass(ItemEntity.class, AABB.of(arena.box()), item -> !before.contains(item.getUUID()));
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aForcedDimensionChangeSendsBackToTheDeparture(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().clearContent(); // le kit de départ contient aussi des vivres
        player.getInventory().setItem(8, new ItemStack(Items.COOKED_BEEF, 3));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        // Sent far away by another mod or a portal: they must land back where they entered, not there
        player.teleportTo(helper.getLevel(), 5000, 120, 5000, 0, 0);
        helper.assertFalse(ArenaSessions.inGame(player), "sortie non faite");
        near(helper, player, departure, "renvoi");
        helper.assertTrue(count(player, Items.COOKED_BEEF) == 3, "inventaire non rendu");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aLogoutExitsInPlaceAndTheLoginSendsHome(final GameTestHelper helper)
    {
        open(helper);
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getInventory().setItem(5, new ItemStack(Items.EMERALD, 11));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        final ResourceKeyPos inArena = ResourceKeyPos.of(player);
        leave(player);

        final CompoundTag saved = playerFile(helper, profile.getId());
        final CompoundTag persisted = saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG);
        helper.assertTrue(saved.getString("Dimension").equals(inArena.dimension().location().toString()), "téléporté pendant la déconnexion");
        helper.assertFalse(persisted.hasUUID(ArenaSessions.GAME), "partie enregistrée dans le fichier");
        helper.assertTrue(persisted.contains(ArenaSessions.RETURN), "position de retour absente du fichier");
        helper.assertTrue(saved.getList("Inventory", 10).toString().contains("emerald"), "inventaire de survie absent du fichier");
        helper.assertFalse(Files.exists(ArenaStash.file(helper.getLevel().getServer(), profile.getId())), "sauvegarde restée");

        final ServerPlayer back = join(helper, profile);
        near(helper, back, departure, "reconnexion");
        helper.assertTrue(count(back, Items.EMERALD) == 11, "inventaire perdu à la reconnexion");
        helper.assertFalse(back.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(ArenaSessions.RETURN), "position de retour restée");
        leave(back);
        helper.succeed();
    }

    private static CompoundTag playerFile(final GameTestHelper helper, final UUID player)
    {
        final Path file = helper.getLevel().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player + ".dat");
        try
        {
            return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichier du joueur illisible : " + e);
        }
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void noEntryRightAfterAHit(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().clearContent(); // le kit de départ contient aussi des vivres
        player.getInventory().setItem(0, new ItemStack(Items.BREAD, 2));
        final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        // The first 3 s after joining, a player takes no hit
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(player.hurt(player.damageSources().mobAttack(zombie), 1), "le coup n'a pas porté");
            final String refusal = ArenaSessions.enter(player);
            helper.assertTrue(refusal != null && refusal.contains("frappé"), "entrée acceptée juste après un coup : " + refusal);
            helper.assertFalse(ArenaSessions.inGame(player), "partie ouverte malgré le refus");
            helper.assertTrue(count(player, Items.BREAD) == 2, "inventaire touché malgré le refus");
            helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde écrite malgré le refus");
            zombie.discard();
            leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theArenaColonyIsTheOneTheyAreAMemberOf(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        final Rank friend = new Rank(IPermissions.FRIEND_RANK_ID, "Ami", false, true);
        final Rank neutral = new Rank(IPermissions.NEUTRAL_RANK_ID, "Neutre", false, true);
        final Rank hostile = new Rank(IPermissions.HOSTILE_RANK_ID, "Hostile", false, true);
        hostile.setHostile(true);
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        // Colonies where they are only on the permission list come first (isColonyMember says yes to all): none may win
        final List<IColony> colonies = List.of(colony(9_301, friend), colony(9_303, neutral), colony(9_304, hostile), colony(9_302, officer));
        ArenaCamps.setResolver(p -> p == player ? ArenaCamps.pick(p, null, colonies) : null);
        try
        {
            enter(helper, player);
        }
        finally
        {
            ArenaCamps.setResolver(null);
        }
        final Integer colony = ArenaCamps.colonyOf(player);
        helper.assertTrue(colony != null && colony == 9_302, "colonie d'arène : " + colony);
        ArenaSessions.exit(player, true);
        helper.assertTrue(ArenaCamps.colonyOf(player) == null, "colonie d'arène restée après la sortie");
        leave(player);
        helper.succeed();
    }

    /** A colony where the player holds this rank; like MineColonies 1.1.1041, isColonyMember says yes to any rank. */
    /**
     * The player alone in a colony of his own: since the arena pays the killer's colony (never a player), a test player
     * needs one to earn or spend Influence. Each player gets a different colony, so all are enemies, as without camps.
     */
    static IColony alone(final ServerPlayer player)
    {
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        return colony(aloneId(player), officer);
    }

    /** The id of {@link #alone}'s colony, known before the player enters. */
    static int aloneId(final ServerPlayer player)
    {
        return 800_000 + Math.floorMod(player.getUUID().hashCode(), 100_000);
    }

    static IColony colony(final int id, final Rank rank)
    {
        final IPermissions permissions = (IPermissions) Proxy.newProxyInstance(ArenaSessionTests.class.getClassLoader(), new Class<?>[] {IPermissions.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "isColonyMember" -> true;
              case "getRank" -> rank;
              // Membership.isMember reads the player's entry: every player is listed with this rank
              case "getPlayers" -> new java.util.HashMap<UUID, com.minecolonies.api.colony.permissions.ColonyPlayer>()
              {
                  @Override
                  public com.minecolonies.api.colony.permissions.ColonyPlayer get(final Object key)
                  {
                      return key instanceof final UUID uuid ? new com.minecolonies.api.colony.permissions.ColonyPlayer(uuid, "essai", rank) : null;
                  }

                  @Override
                  public boolean containsKey(final Object key)
                  {
                      return key instanceof UUID;
                  }
              };
              case "hasPermission" -> true;
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              case "toString" -> "permissions " + id;
              default -> throw new UnsupportedOperationException(method.getName());
          });
        return (IColony) Proxy.newProxyInstance(ArenaSessionTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "Colonie d'essai " + id;
            case "getCenter" -> BlockPos.ZERO;
            case "getPermissions" -> permissions;
            // ColonyColors.assign, for a colony MineColonies does not know of
            case "setColonyColor" -> null;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "toString" -> "colonie d'essai " + id;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Death

    @GameTest(template = "empty", batch = BATCH)
    public static void aDeathInTheArenaIsCancelledAndDropsNothing(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(2, new ItemStack(Items.DIAMOND, 4));
        enter(helper, player);
        final ServerLevel arenaLevel = ArenaImporter.level(player.server, arena);
        player.getInventory().setItem(7, new ItemStack(Items.GOLDEN_APPLE));
        final Set<UUID> before = itemIds(arenaLevel, arena);
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertFalse(player.isDeadOrDying(), "mort non annulée");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "vie pas remise au maximum");
        helper.assertTrue(ArenaSessions.inGame(player), "la mort a fait sortir de l'arène");
        helper.assertTrue(fallen(arenaLevel, arena, before).isEmpty(), "des objets sont tombés : " + fallen(arenaLevel, arena, before));
        // Waiting for the respawn, empty-handed (ArenaCombatTests follow the death state through)
        helper.assertTrue(ArenaDeath.isDead(player), "pas dans l'état de mort d'arène");
        helper.assertTrue(count(player, Items.GOLDEN_APPLE) == 0 && player.getInventory().isEmpty(), "le kit est resté sur le mort");
        ArenaSessions.exit(player, true);
        helper.assertFalse(ArenaDeath.isDead(player), "état de mort resté après la sortie");
        helper.assertTrue(count(player, Items.DIAMOND) == 4, "inventaire de survie non rendu après une mort d'arène");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aRealDeathKeepsTheGameAndGivesTheInventoryBack(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(6, new ItemStack(Items.ENDER_PEARL, 12));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        final UUID game = ArenaSessions.gameOf(player);
        final ServerLevel arenaLevel = ArenaImporter.level(player.server, arena);
        // Another mod that gets around the cancelling
        ArenaSessions.letDie(player.getUUID());
        final Set<UUID> before = itemIds(arenaLevel, arena);
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(player.isDeadOrDying(), "la mort n'a pas eu lieu");
        helper.assertTrue(fallen(arenaLevel, arena, before).isEmpty(), "le kit est tombé au sol : " + fallen(arenaLevel, arena, before));

        final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        // What the respawn button does once respawn() returns
        respawned.connection.player = respawned;
        helper.assertTrue(game != null && game.equals(ArenaSessions.gameOf(respawned)), "le numéro de partie n'a pas survécu au Clone");
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(ArenaSessions.inGame(respawned), "pas de sortie à la réapparition");
            helper.assertTrue(count(respawned, Items.ENDER_PEARL) == 12 && respawned.getItemBySlot(EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE),
              "inventaire de survie non rendu après une vraie mort");
            helper.assertTrue(count(respawned, Items.IRON_SWORD) == 0, "le kit est sorti");
            near(helper, respawned, departure, "réapparition");
            leave(respawned);
            helper.succeed();
        });
    }

    /** A real death, then the arena closes before the respawn: nothing is given to the corpse, the respawn does the exit. */
    @GameTest(template = "empty", batch = "arene_mort")
    public static void theArenaClosingOnACorpseWaitsForTheRespawn(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(6, new ItemStack(Items.ENDER_PEARL, 12));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        ArenaSessions.letDie(player.getUUID());
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(player.isDeadOrDying(), "la mort n'a pas eu lieu");
        ArenaSessions.closeArena(player.server, arena.id());
        helper.assertTrue(ArenaSessions.inGame(player), "sortie faite sur le cadavre");
        helper.assertTrue(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde supprimée sur le cadavre");
        respawnAndCheck(helper, player, departure);
    }

    /** A real death, then a logout before the respawn: saved dead in the game, the exit waits for the respawn after the login. */
    @GameTest(template = "empty", batch = "arene_mort", timeoutTicks = 200)
    public static void aLogoutOnTheDeathScreenWaitsForTheRespawn(final GameTestHelper helper)
    {
        open(helper);
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getInventory().setItem(6, new ItemStack(Items.ENDER_PEARL, 12));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        ArenaSessions.letDie(player.getUUID());
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(player.isDeadOrDying(), "la mort n'a pas eu lieu");
        leave(player);
        final CompoundTag persisted = playerFile(helper, profile.getId()).getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG);
        helper.assertTrue(persisted.hasUUID(ArenaSessions.GAME), "partie retirée du fichier d'un joueur mort");
        helper.assertTrue(Files.exists(ArenaStash.file(helper.getLevel().getServer(), profile.getId())), "sauvegarde supprimée à la déconnexion d'un mort");

        final ServerPlayer back = join(helper, profile);
        helper.assertTrue(back.isDeadOrDying(), "revenu vivant : vie " + back.getHealth());
        helper.assertTrue(ArenaSessions.inGame(back), "réconciliation faite sur le joueur revenu mort");
        respawnAndCheck(helper, back, departure);
    }

    private static void respawnAndCheck(final GameTestHelper helper, final ServerPlayer dead, final ResourceKeyPos departure)
    {
        final ServerPlayer respawned = dead.server.getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);
        // What the respawn button does once respawn() returns
        respawned.connection.player = respawned;
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(ArenaSessions.inGame(respawned), "pas de sortie à la réapparition");
            helper.assertTrue(count(respawned, Items.ENDER_PEARL) == 12, "inventaire de survie perdu : " + count(respawned, Items.ENDER_PEARL) + " perles");
            helper.assertTrue(count(respawned, Items.IRON_SWORD) == 0, "le kit est sorti");
            helper.assertFalse(Files.exists(ArenaStash.file(respawned.server, respawned.getUUID())), "sauvegarde restée");
            near(helper, respawned, departure, "réapparition");
            leave(respawned);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A stash that cannot be read or written, a cleanup step that throws

    /**
     * A stash on disk that cannot be read (held by an antivirus or a sync under Windows, damaged) is not an absent one:
     * taken for an orphan, the survival inventory was lost. Nothing moves until it reads again, and no new entry may
     * write over it.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void anUnreadableStashHoldsTheExitUntilItReads(final GameTestHelper helper)
    {
        open(helper);
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getInventory().setItem(5, new ItemStack(Items.EMERALD, 11));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        final Path file = ArenaStash.file(server, profile.getId());
        final byte[] good = bytes(file);
        final byte[] unreadable = "pas une sauvegarde".getBytes();
        write(file, unreadable);

        helper.assertFalse(ArenaSessions.exit(player, true), "sortie faite sur une sauvegarde illisible");
        helper.assertTrue(ArenaSessions.inGame(player) && ArenaDimensions.isArena(player.level()), "partie retirée sur une sauvegarde illisible");
        helper.assertTrue(count(player, Items.IRON_SWORD) == 1, "inventaire d'arène vidé sur une sauvegarde illisible");
        leave(player);
        helper.assertTrue(playerFile(helper, profile.getId()).getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).hasUUID(ArenaSessions.GAME),
          "partie retirée du fichier à la déconnexion");
        helper.assertTrue(Arrays.equals(bytes(file), unreadable), "sauvegarde touchée à la déconnexion");

        final ServerPlayer back = join(helper, profile);
        helper.assertTrue(ArenaSessions.inGame(back) && ArenaDimensions.isArena(back.level()), "partie retirée à la connexion sur une sauvegarde illisible");
        helper.assertTrue(Arrays.equals(bytes(file), unreadable), "sauvegarde touchée à la connexion");

        // Readable again (the other program let go): the next try gives everything back
        write(file, good);
        helper.assertTrue(ArenaSessions.exit(back, true), "sortie refusée une fois la sauvegarde lisible");
        near(helper, back, departure, "retour");
        helper.assertTrue(count(back, Items.EMERALD) == 11, "inventaire de survie perdu : " + count(back, Items.EMERALD));
        helper.assertFalse(Files.exists(file), "sauvegarde restée");

        // A stash still on disk, unreadable: an entry would write its own over the only copy
        write(file, unreadable);
        final String refusal = ArenaSessions.enter(back);
        helper.assertTrue(refusal != null, "entrée acceptée par-dessus une sauvegarde illisible");
        helper.assertFalse(ArenaSessions.inGame(back), "partie ouverte par-dessus une sauvegarde illisible");
        helper.assertTrue(Arrays.equals(bytes(file), unreadable), "sauvegarde écrasée par l'entrée");
        helper.assertTrue(count(back, Items.EMERALD) == 11, "inventaire touché par l'entrée refusée");
        try
        {
            Files.delete(file);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("suppression : " + e);
        }
        leave(back);
        helper.succeed();
    }

    /**
     * Marking the stash rendue fails (same file, same lock as its deletion): nothing moves. Going on left a validated
     * stash next to a player saved without the game when the deletion failed too.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void aStashThatCannotBeMarkedHoldsTheExit(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(4, new ItemStack(Items.GOLD_INGOT, 21));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        // A folder where the temporary file goes: the write fails
        final Path blocker = ArenaStash.file(player.server, player.getUUID()).resolveSibling(player.getUUID() + ".dat.tmp");
        try
        {
            Files.createDirectories(blocker);
            helper.assertFalse(ArenaSessions.exit(player, true), "sortie faite sans pouvoir marquer la sauvegarde");
            helper.assertTrue(ArenaSessions.inGame(player) && ArenaDimensions.isArena(player.level()), "partie retirée sans sauvegarde marquée");
            helper.assertTrue(count(player, Items.IRON_SWORD) == 1 && count(player, Items.GOLD_INGOT) == 0, "inventaire changé sans sauvegarde marquée");
            helper.assertTrue(stage(player) == ArenaStashState.Stage.VALIDEE, "sauvegarde changée : " + stage(player));
            Files.delete(blocker);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("dossier bloquant : " + e);
        }
        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée une fois l'écriture possible");
        near(helper, player, departure, "retour");
        helper.assertTrue(count(player, Items.GOLD_INGOT) == 21, "inventaire de survie non rendu");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée");
        leave(player);
        helper.succeed();
    }

    /**
     * An entry that breaks on another mod's effect listener: that listener throws again on the way out, which must not
     * keep the survival inventory from coming back.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void aBrokenEffectListenerStillGivesEverythingBackAtTheEntry(final GameTestHelper helper)
    {
        open(helper);
        final ServerPlayer player = player(helper);
        kit(helper, player);
        final Snapshot before = Snapshot.of(player);
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        breakEffectRemoval(player.getUUID());
        final String refusal;
        try
        {
            refusal = ArenaSessions.enter(player);
        }
        finally
        {
            BROKEN_EFFECT_REMOVAL.remove(player.getUUID());
        }
        helper.assertTrue(refusal != null, "entrée acceptée malgré la panne");
        helper.assertFalse(ArenaSessions.inGame(player), "numéro de partie resté : " + refusal);
        near(helper, player, departure, "après la panne");
        final Snapshot after = Snapshot.of(player);
        helper.assertTrue(before.inventory().equals(after.inventory()), "inventaire différent :\n" + before.inventory() + "\n" + after.inventory());
        helper.assertTrue(before.accessories().equals(after.accessories()), "accessoires différents : " + before.accessories() + " / " + after.accessories());
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "mode de jeu non rendu");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée");
        leave(player);
        helper.succeed();
    }

    /** The same listener at a logout: the exit throwing out of PlayerLoggedOutEvent left a ghost in the PlayerList. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aBrokenEffectListenerDoesNotBreakTheLogout(final GameTestHelper helper)
    {
        open(helper);
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getInventory().setItem(5, new ItemStack(Items.EMERALD, 11));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 2400));
        breakEffectRemoval(profile.getId());
        try
        {
            leave(player);
        }
        finally
        {
            BROKEN_EFFECT_REMOVAL.remove(profile.getId());
        }
        helper.assertTrue(server.getPlayerList().getPlayer(profile.getId()) == null, "joueur fantôme resté dans la liste");
        final CompoundTag saved = playerFile(helper, profile.getId());
        helper.assertFalse(saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).hasUUID(ArenaSessions.GAME), "partie restée dans le fichier");
        helper.assertTrue(saved.getList("Inventory", 10).toString().contains("emerald"), "inventaire de survie absent du fichier");
        helper.assertFalse(Files.exists(ArenaStash.file(server, profile.getId())), "sauvegarde restée");

        final ServerPlayer back = join(helper, profile);
        near(helper, back, departure, "reconnexion");
        helper.assertTrue(count(back, Items.EMERALD) == 11, "inventaire perdu à la reconnexion");
        leave(back);
        helper.succeed();
    }

    /** Players for whom another mod's listener on effect removal throws (the doc's example of an entry exception). */
    private static final Set<UUID> BROKEN_EFFECT_REMOVAL = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean EFFECT_LISTENER = new AtomicBoolean();

    private static void breakEffectRemoval(final UUID player)
    {
        if (EFFECT_LISTENER.compareAndSet(false, true))
        {
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Remove.class, event -> {
                if (BROKEN_EFFECT_REMOVAL.contains(event.getEntity().getUUID()))
                {
                    throw new IllegalStateException("écouteur d'effets d'un autre mod en panne (simulé)");
                }
            });
        }
        BROKEN_EFFECT_REMOVAL.add(player);
    }

    private static byte[] bytes(final Path file)
    {
        try
        {
            return Files.readAllBytes(file);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("lecture de " + file + " : " + e);
        }
    }

    private static void write(final Path file, final byte[] content)
    {
        try
        {
            Files.write(file, content);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("écriture de " + file + " : " + e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reconciliation: one row of the table per test

    /** A stash on disk, as an interrupted entry or exit would leave it: 5 diamonds put aside. */
    private static void stash(final ServerPlayer player, final UUID game, final ArenaStashState.Stage stage)
    {
        final ListTag before = inventory(player);
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        final CompoundTag stash = ArenaStash.capture(player, game, "portes", -1, List.of(), ItemStack.EMPTY);
        ArenaStash.setStage(stash, stage);
        player.getInventory().clearContent();
        player.getInventory().load(before);
        try
        {
            ArenaStash.write(player.server, player.getUUID(), stash);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("écriture de la sauvegarde : " + e);
        }
    }

    /** What the player's file holds after a crash inside the arena: the game number and the arena gear. */
    private static void inArena(final ServerPlayer player, final UUID game)
    {
        final CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putUUID(ArenaSessions.GAME, game);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        player.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
    }

    @Nullable
    private static ArenaStashState.Stage stage(final ServerPlayer player)
    {
        return stage(player.server, player.getUUID());
    }

    @Nullable
    private static ArenaStashState.Stage stage(final MinecraftServer server, final UUID player)
    {
        try
        {
            return ArenaStash.stage(ArenaStash.read(server, player));
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("lecture de la sauvegarde : " + e);
        }
    }

    private static void settled(final GameTestHelper helper, final ServerPlayer player, final ArenaStashState.Action expected, final int diamonds)
    {
        final ArenaStashState.Action action = ArenaSessions.reconcile(player);
        helper.assertTrue(action == expected, "réconciliation : " + action + " au lieu de " + expected);
        helper.assertTrue(count(player, Items.DIAMOND) == diamonds, diamonds + " diamant(s) attendu(s), " + count(player, Items.DIAMOND) + " trouvé(s)");
        helper.assertFalse(ArenaSessions.inGame(player), "numéro de partie resté");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée");
    }

    private static void done(final GameTestHelper helper, final ServerPlayer player)
    {
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileNoGameNoStashInAnArenaSendsHome(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer player = player(helper);
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        final CompoundTag back = ArenaStash.position(player);
        final CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(ArenaSessions.RETURN, back);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        final BlockPos spawn = arena.spawns().getFirst().pos();
        // Straight into the arena with no game (a /tp, a login there): the listener sends them back at once
        player.teleportTo(ArenaImporter.level(player.server, arena), spawn.getX(), spawn.getY(), spawn.getZ(), 0, 0);
        near(helper, player, departure, "renvoi d'un joueur sans partie");
        helper.assertTrue(ArenaSessions.reconcile(player) == ArenaStashState.Action.NOTHING, "réconciliation d'un joueur normal");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileNoGamePendingIsDiscarded(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        stash(player, UUID.randomUUID(), ArenaStashState.Stage.EN_ATTENTE);
        settled(helper, player, ArenaStashState.Action.DISCARD, 0);
        done(helper, player);
    }

    /** The game lost while in the arena, then a logout: the login finds them in the arena with a validated stash. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void reconcileNoGameValidatedInAnArenaIsAFullExit(final GameTestHelper helper)
    {
        open(helper);
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        final ResourceKeyPos departure = ResourceKeyPos.of(player);
        enter(helper, player);
        player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(ArenaSessions.GAME);
        leave(player);
        helper.assertTrue(stage(helper.getLevel().getServer(), profile.getId()) == ArenaStashState.Stage.VALIDEE, "sauvegarde validée absente");

        final ServerPlayer back = join(helper, profile);
        near(helper, back, departure, "sortie complète");
        helper.assertTrue(count(back, Items.DIAMOND) == 5, "inventaire de survie non rendu : " + count(back, Items.DIAMOND) + " diamant(s)");
        helper.assertTrue(count(back, Items.IRON_SWORD) == 0, "l'équipement d'arène est resté");
        helper.assertFalse(ArenaSessions.inGame(back), "numéro de partie resté");
        helper.assertFalse(Files.exists(ArenaStash.file(back.server, back.getUUID())), "sauvegarde restée");
        leave(back);
        helper.succeed();
    }

    /**
     * Out of the arenas, a validated stash without a game is most likely one already given back whose deletion failed:
     * giving it again wiped hours of play. Nothing moves, the stash goes aside for the admins.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileNoGameValidatedOutOfTheArenasIsSetAside(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        stash(player, UUID.randomUUID(), ArenaStashState.Stage.VALIDEE);
        player.getInventory().setItem(3, new ItemStack(Items.EMERALD, 3));
        final ArenaStashState.Action action = ArenaSessions.reconcile(player);
        helper.assertTrue(action == ArenaStashState.Action.SET_ASIDE, "réconciliation : " + action);
        helper.assertTrue(count(player, Items.EMERALD) == 3, "l'inventaire actuel a été effacé");
        helper.assertTrue(count(player, Items.DIAMOND) == 0, "une sauvegarde déjà rendue a été rendue une seconde fois");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), "sauvegarde restée à sa place");
        helper.assertTrue(removeSetAside(player.server, player.getUUID()) == 1, "sauvegarde pas mise de côté");
        done(helper, player);
    }

    private static int removeSetAside(final MinecraftServer server, final UUID player)
    {
        int removed = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(ArenaStash.folder(server), player + "-*.a_verifier"))
        {
            for (final Path file : files)
            {
                Files.delete(file);
                removed++;
            }
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("sauvegardes mises de côté : " + e);
        }
        return removed;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileNoGameGivenBackIsDiscarded(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        stash(player, UUID.randomUUID(), ArenaStashState.Stage.RENDUE);
        settled(helper, player, ArenaStashState.Action.DISCARD, 0);
        done(helper, player);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileSameGamePendingIsAnExit(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        final UUID game = UUID.randomUUID();
        stash(player, game, ArenaStashState.Stage.EN_ATTENTE);
        inArena(player, game);
        settled(helper, player, ArenaStashState.Action.EXIT, 5);
        helper.assertTrue(count(player, Items.IRON_SWORD) == 0, "l'équipement d'arène est resté");
        done(helper, player);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileSameGameValidatedIsAnExit(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        final UUID game = UUID.randomUUID();
        stash(player, game, ArenaStashState.Stage.VALIDEE);
        inArena(player, game);
        settled(helper, player, ArenaStashState.Action.EXIT, 5);
        helper.assertTrue(count(player, Items.IRON_SWORD) == 0, "l'équipement d'arène est resté");
        done(helper, player);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileSameGameGivenBackIsAnExitAgain(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        final UUID game = UUID.randomUUID();
        stash(player, game, ArenaStashState.Stage.RENDUE);
        inArena(player, game);
        settled(helper, player, ArenaStashState.Action.EXIT, 5);
        helper.assertTrue(count(player, Items.IRON_SWORD) == 0, "l'équipement d'arène est resté");
        done(helper, player);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void reconcileGameWithoutStashIsAnOrphan(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        inArena(player, UUID.randomUUID());
        settled(helper, player, ArenaStashState.Action.ORPHAN, 0);
        helper.assertTrue(count(player, Items.IRON_SWORD) == 0, "l'équipement d'arène est resté");
        done(helper, player);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Startup, players offline (a batch of its own: it reads every stash on disk, those of the tests above included)

    @GameTest(template = "empty", batch = "arene_demarrage")
    public static void atStartupOnlyTheLeftoverStashesGo(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer template = player(helper);
        final UUID pending = UUID.randomUUID();
        final UUID givenBack = UUID.randomUUID();
        final UUID crashed = UUID.randomUUID();
        final UUID game = UUID.randomUUID();
        offlineStash(template, pending, UUID.randomUUID(), ArenaStashState.Stage.EN_ATTENTE);
        offlineStash(template, givenBack, UUID.randomUUID(), ArenaStashState.Stage.RENDUE);
        // Killed in the middle of a game: the player's file was saved with the game at the entry
        offlineStash(template, crashed, game, ArenaStashState.Stage.VALIDEE);
        final CompoundTag file = new CompoundTag();
        final CompoundTag neoForge = new CompoundTag();
        final CompoundTag persisted = new CompoundTag();
        persisted.putUUID(ArenaSessions.GAME, game);
        neoForge.put(Player.PERSISTED_NBT_TAG, persisted);
        file.put("NeoForgeData", neoForge);
        final Path playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(crashed + ".dat");
        try
        {
            NbtIo.writeCompressed(file, playerFile);
            helper.assertTrue(game.equals(ArenaSessions.offlineGame(server, crashed)), "numéro de partie illisible dans le fichier du joueur");
            helper.assertTrue(ArenaSessions.settleOffline(server) >= 2, "sauvegardes périmées non jetées");
            helper.assertFalse(Files.exists(ArenaStash.file(server, pending)), "sauvegarde « en_attente » sans partie gardée");
            helper.assertFalse(Files.exists(ArenaStash.file(server, givenBack)), "sauvegarde « rendue » sans partie gardée");
            helper.assertTrue(Files.exists(ArenaStash.file(server, crashed)), "sauvegarde d'un joueur en partie jetée avant sa connexion");
            ArenaStash.delete(server, crashed);
            Files.deleteIfExists(playerFile);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichiers : " + e);
        }
        leave(template);
        helper.succeed();
    }

    /**
     * The host of a solo world is reloaded from level.dat, not playerdata: each save of the player writes it too, and
     * the startup reads the host's game there. A batch of its own: the host profile is the server's, and the startup
     * pass reads every stash on disk.
     */
    @GameTest(template = "empty", batch = "arene_solo")
    public static void theHostOfASoloWorldIsSavedInLevelDat(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        open(helper);
        final GameProfile profile = profile();
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        server.setSingleplayerProfile(profile);
        try
        {
            enter(helper, player);
            final UUID game = ArenaSessions.gameOf(player);
            helper.assertTrue(game != null && game.equals(hostGame(server)), "level.dat sans la partie après l'entrée : " + hostGame(server));
            ArenaSessions.exit(player, true);
            helper.assertTrue(hostGame(server) == null, "level.dat garde la partie après la sortie");

            // Killed between the two writes of an exit, after an autosave in the arena: level.dat (what the host
            // reloads) still holds the game, playerdata no longer does
            final UUID crashed = UUID.randomUUID();
            final CompoundTag host = player.saveWithoutId(new CompoundTag());
            final CompoundTag neoForge = host.getCompound("NeoForgeData");
            final CompoundTag persisted = neoForge.getCompound(Player.PERSISTED_NBT_TAG);
            persisted.putUUID(ArenaSessions.GAME, crashed);
            neoForge.put(Player.PERSISTED_NBT_TAG, persisted);
            host.put("NeoForgeData", neoForge);
            server.storageSource.saveDataTag(server.registryAccess(), server.getWorldData(), host);
            offlineStash(player, profile.getId(), crashed, ArenaStashState.Stage.RENDUE);
            helper.assertTrue(crashed.equals(ArenaSessions.offlineGame(server, profile.getId())), "numéro de partie de l'hôte pas lu dans level.dat");
            ArenaSessions.settleOffline(server);
            helper.assertTrue(Files.exists(ArenaStash.file(server, profile.getId())), "sauvegarde de l'hôte jetée alors que level.dat le dit en partie");
            ArenaStash.delete(server, profile.getId());
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichiers : " + e);
        }
        finally
        {
            server.setSingleplayerProfile(null);
            server.storageSource.saveDataTag(server.registryAccess(), server.getWorldData(), null);
        }
        leave(player);
        helper.succeed();
    }

    /** The game number in the Player tag of level.dat on disk. */
    @Nullable
    private static UUID hostGame(final MinecraftServer server)
    {
        try
        {
            final CompoundTag persisted = NbtIo.readCompressed(server.getWorldPath(LevelResource.LEVEL_DATA_FILE), NbtAccounter.unlimitedHeap())
              .getCompound("Data").getCompound("Player").getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG);
            return persisted.hasUUID(ArenaSessions.GAME) ? persisted.getUUID(ArenaSessions.GAME) : null;
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("level.dat illisible : " + e);
        }
    }

    private static void offlineStash(final ServerPlayer template, final UUID player, final UUID game, final ArenaStashState.Stage stage)
    {
        final CompoundTag stash = ArenaStash.capture(template, game, "portes", -1, List.of(), ItemStack.EMPTY);
        ArenaStash.setStage(stash, stage);
        try
        {
            ArenaStash.write(template.server, player, stash);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("écriture de la sauvegarde : " + e);
        }
    }
}
