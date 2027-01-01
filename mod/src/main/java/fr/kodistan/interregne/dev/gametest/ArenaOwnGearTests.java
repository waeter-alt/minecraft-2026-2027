package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaCurios;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaStash;
import fr.kodistan.interregne.arena.ArenaStashState;
import fr.kodistan.interregne.arena.ArenaWorldGuard;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuildsData;
import fr.kodistan.interregne.arena.build.ArenaOwnGear;
import fr.kodistan.interregne.network.ArenaBuildActionPayload.Action;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * « Mon équipement » (docs/oneshot/arenes-combat-conception.md, 5.4): what is copied and what never is, and above all
 * that the player's belongings come back exactly as they were, whatever they wore in the arena and however they left it:
 * the full data is compared (inventory, Accessories, Curios, ender chest), and the last resort guard
 * ({@link ArenaOwnGear#fuites}) must have found nothing.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaOwnGearTests
{
    private static final String BATCH = "arene_mon_equipement";
    private static final String BACKPACK = "sophisticatedbackpacks:backpack";
    private static final String CORE = "net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper";

    private ArenaOwnGearTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    /** Everything a player owns, as their file would hold it. */
    private record Affaires(ListTag inventaire, ListTag accessoires, ListTag curios, ListTag coffre)
    {
        static Affaires de(final ServerPlayer player)
        {
            return new Affaires(player.getInventory().save(new ListTag()), ArenaAccessories.save(player), ArenaCurios.save(player),
              player.getEnderChestInventory().createTag(player.registryAccess()));
        }

        void same(final GameTestHelper helper, final ServerPlayer player, final String when)
        {
            final Affaires now = de(player);
            helper.assertTrue(inventaire.equals(now.inventaire), when + " : inventaire différent\n" + inventaire + "\n" + now.inventaire);
            helper.assertTrue(accessoires.equals(now.accessoires), when + " : accessoires différents\n" + accessoires + "\n" + now.accessoires);
            helper.assertTrue(curios.equals(now.curios), when + " : curios différents\n" + curios + "\n" + now.curios);
            helper.assertTrue(coffre.equals(now.coffre), when + " : coffre de l'Ender différent\n" + coffre + "\n" + now.coffre);
        }
    }

    private static ItemStack enchanted(final ServerPlayer player, final Item item, final int damage)
    {
        final ItemStack stack = new ItemStack(item);
        stack.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 2);
        stack.setDamageValue(damage);
        return stack;
    }

    /**
     * A full survival inventory: worn and enchanted armour, a weapon, a tool, a shield, jewels, a spell book, consumables,
     * full containers, something in the bag and in the ender chest.
     */
    private static void survival(final GameTestHelper helper, final ServerPlayer player)
    {
        final Inventory inventory = player.getInventory();
        inventory.clearContent();
        inventory.setItem(0, enchanted(player, Items.DIAMOND_SWORD, 77));
        inventory.setItem(1, enchanted(player, Items.BOW, 5));
        inventory.setItem(2, new ItemStack(Items.GOLDEN_APPLE, 16));
        final ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 30))));
        inventory.setItem(3, shulker);
        final ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.EMERALD, 9))));
        inventory.setItem(4, bundle);
        inventory.setItem(5, new ItemStack(Items.IRON_PICKAXE));
        inventory.setItem(6, new ItemStack(Items.ELYTRA));
        inventory.setItem(7, new ItemStack(Items.ENDER_PEARL, 12));
        inventory.setItem(20, enchanted(player, Items.NETHERITE_SWORD, 1));
        player.setItemSlot(EquipmentSlot.HEAD, enchanted(player, Items.DIAMOND_HELMET, 42));
        player.setItemSlot(EquipmentSlot.CHEST, enchanted(player, Items.NETHERITE_CHESTPLATE, 8));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        player.setItemSlot(EquipmentSlot.OFFHAND, enchanted(player, Items.SHIELD, 12));
        player.getEnderChestInventory().setItem(3, new ItemStack(Items.GOLD_INGOT, 40));
        helper.assertTrue(ArenaAccessories.put(player, "ring", ArenaSessionTests.ring(player)), "emplacement Accessories « ring » introuvable");
        helper.assertTrue(ArenaCurios.put(player, ArenaCuriosTests.SLOT, ArenaCuriosTests.book("Grimoire de survie")), "emplacement Curios introuvable");
    }

    private static void enter(final GameTestHelper helper, final ServerPlayer player)
    {
        ArenaBuildTests.enterWith(helper, player, 0);
    }

    private static ServerPlayer joined(final GameTestHelper helper, final GameProfile profile)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static boolean lent(final ItemStack stack, final Item item)
    {
        return stack.is(item) && ArenaBuildItems.PERSO.equals(ArenaBuildItems.marque(stack));
    }

    private static int count(final ServerPlayer player, final Item item)
    {
        return ArenaSessionTests.count(player, item);
    }

    /** The copies, all of them and nothing else. */
    private static void wearsOwn(final GameTestHelper helper, final ServerPlayer player, final String when)
    {
        final Inventory inventory = player.getInventory();
        helper.assertTrue(ArenaBuildLoan.worn(player) == null, when + " : un build est encore porté");
        helper.assertTrue(lent(inventory.getItem(0), Items.DIAMOND_SWORD) && lent(inventory.getItem(1), Items.BOW) && lent(inventory.getItem(5), Items.IRON_PICKAXE),
          when + " : barre " + inventory.items.subList(0, 9));
        helper.assertTrue(lent(player.getItemBySlot(EquipmentSlot.HEAD), Items.DIAMOND_HELMET) && lent(player.getItemBySlot(EquipmentSlot.CHEST), Items.NETHERITE_CHESTPLATE)
          && player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && lent(player.getItemBySlot(EquipmentSlot.FEET), Items.DIAMOND_BOOTS), when + " : armure " + inventory.armor);
        helper.assertTrue(lent(player.getItemBySlot(EquipmentSlot.OFFHAND), Items.SHIELD), when + " : bouclier pas copié");
        helper.assertTrue(lent(ArenaAccessories.get(player, "ring"), Items.EMERALD), when + " : bague pas copiée");
        final ItemStack livre = ArenaCurios.get(player, ArenaCuriosTests.SLOT);
        helper.assertTrue(ArenaCuriosTests.named(livre, "Grimoire de survie") && ArenaBuildItems.pret(livre), when + " : grimoire pas copié : " + livre);
        helper.assertFalse(inventory.getItem(0).isDamageableItem(), when + " : la copie s'use");
        helper.assertTrue(inventory.getItem(0).isEnchanted(), when + " : enchantements perdus");
        for (final Item item : List.of(Items.GOLDEN_APPLE, Items.SHULKER_BOX, Items.BUNDLE, Items.ELYTRA, Items.ENDER_PEARL, Items.NETHERITE_SWORD, Items.IRON_SWORD))
        {
            helper.assertTrue(count(player, item) == 0, when + " : copié à tort, " + item);
        }
    }

    private static ArenaBuild owned(final ServerPlayer player)
    {
        final ArenaBuild build = ArenaBuildTests.build(ClasseRpg.GUERRIER, 0);
        ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), build.id(), 1);
        return build;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Coming back as it was

    /** Entry, death, build put on, death, build taken off, another death, exit: one long session, then everything is back. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 800)
    public static void aWholeSessionGivesEverythingBack(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        final int respawn = ArenaBuildTests.respawnTicks();
        ArenaBuildTests.steps(helper, player, respawn, () -> {
            enter(helper, player);
            wearsOwn(helper, player, "entrée");
            helper.assertTrue(ArenaLoadout.etat(player).perso().isEmpty(), "pièces envoyées alors qu'il les porte");
            player.getInventory().setItem(0, ItemStack.EMPTY);
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            wearsOwn(helper, player, "réapparition");
            ArenaLoadout.openCounterForDev(player);
            final List<ItemStack> perso = ArenaBuildTests.ok(player, Action.EQUIPER, build).perso();
            helper.assertTrue(perso.size() == 6 && perso.get(0).is(Items.DIAMOND_HELMET) && perso.get(2).isEmpty() && perso.get(4).is(Items.DIAMOND_SWORD)
              && perso.get(5).is(Items.SHIELD), "pièces de « Mon équipement » pour l'écran : " + perso);
            helper.assertTrue(ArenaBuildTests.wears(player, build, 1), "build pas porté");
            helper.assertTrue(count(player, Items.DIAMOND_SWORD) == 0 && count(player, Items.IRON_PICKAXE) == 0 && ArenaAccessories.get(player, "ring").isEmpty()
              && !ArenaBuildItems.PERSO.equals(ArenaBuildItems.marque(ArenaCurios.get(player, ArenaCuriosTests.SLOT))), "copies restées sous le build");
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            helper.assertTrue(ArenaBuildTests.wears(player, build, 1), "build pas redonné à la réapparition");
            ArenaBuildTests.ok(player, Action.RETIRER, null);
            wearsOwn(helper, player, "retrait");
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            wearsOwn(helper, player, "réapparition après le retrait");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    /** The exit with a build on, straight from the fight. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void leavingWithABuildOnGivesEverythingBack(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        ArenaBuildTests.steps(helper, player, 1, () -> {
            enter(helper, player);
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    /** « Quitter l'arène » at the counter with a kit on: refused just after a hit, then the kit goes by itself and everything is back. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void theLeaveButtonWithABuildOnGivesEverythingBack(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        // Longer than the seconds without a hit at the entry, and than those without a way out after one
        ArenaBuildTests.steps(helper, player, 210, () -> {
            enter(helper, player);
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
            helper.assertTrue(ArenaLoadout.etat(player).sortieTicks() == 0, "sortie grisée par le kit");
        }, () -> {
            helper.assertTrue(player.hurt(player.damageSources().mobAttack(zombie), 1), "le coup n'a pas porté");
            zombie.discard();
            final int attente = ArenaLoadout.etat(player).sortieTicks();
            helper.assertTrue(attente > 0 && attente < 210, "sortie dans " + attente + " ticks juste après un coup");
            ArenaKitParts.onLeave(new ArenaLeavePayload(), PortalArenaTests.from(player));
            helper.assertTrue(ArenaSessions.inGame(player) && ArenaBuildTests.wears(player, build, 1), "sorti, ou kit perdu, juste après un coup");
        }, () -> {
            ArenaKitParts.onLeave(new ArenaLeavePayload(), PortalArenaTests.from(player));
            helper.assertFalse(ArenaSessions.inGame(player), "le bouton ne fait pas sortir avec un kit");
            helper.assertTrue(ArenaBuildLoan.worn(player) == null, "kit encore porté dehors");
            avant.same(helper, player, "sortie par le bouton");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void loggingOutGivesEverythingBack(final GameTestHelper helper)
    {
        logout(helper, false, false);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void loggingOutWithABuildOnGivesEverythingBack(final GameTestHelper helper)
    {
        logout(helper, true, false);
    }

    /** The server stopped in the middle of a game whose number was lost: the file holds the lent items, the login settles it. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theReconciliationGivesEverythingBack(final GameTestHelper helper)
    {
        logout(helper, false, true);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theReconciliationWithABuildOnGivesEverythingBack(final GameTestHelper helper)
    {
        logout(helper, true, true);
    }

    private static void logout(final GameTestHelper helper, final boolean withBuild, final boolean gameLost)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = joined(helper, profile);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        enter(helper, player);
        if (withBuild)
        {
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
        }
        if (gameLost)
        {
            player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(ArenaSessions.GAME);
        }
        ArenaSessionTests.leave(player);

        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        helper.assertFalse(ArenaSessions.inGame(back), "encore en partie à la reconnexion");
        avant.same(helper, back, "reconnexion");
        helper.assertTrue(ArenaBuildLoan.worn(back) == null, "build encore prêté à la reconnexion");
        helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés à la connexion");
        ArenaSessionTests.leave(back);
        helper.succeed();
    }

    /** An entry that breaks once in the arena: nothing of the loan stays, everything is back. */
    @GameTest(template = "empty", batch = BATCH)
    public static void anInterruptedEntryGivesEverythingBack(final GameTestHelper helper)
    {
        final int fuites = ArenaOwnGear.fuites();
        for (final ArenaSessions.EntryStep step : ArenaSessions.EntryStep.values())
        {
            final ServerPlayer player = ArenaSessionTests.player(helper);
            survival(helper, player);
            final Affaires avant = Affaires.de(player);
            ArenaSessionTests.openPlain(helper);
            ArenaCamps.setResolver(ArenaSessionTests::alone);
            ArenaSessions.breakEntryAt(player.getUUID(), step);
            helper.assertTrue(ArenaSessions.enter(player) != null, "entrée acceptée malgré la panne " + step);
            avant.same(helper, player, "panne " + step);
            ArenaSessionTests.leave(player);
        }
        helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
        helper.succeed();
    }

    /** Nothing lent is left on the player but what is marked for this. */
    private static void onlyLent(final GameTestHelper helper, final ServerPlayer player, final String marque, final String when)
    {
        final Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            final String vue = ArenaBuildItems.marque(inventory.getItem(i));
            helper.assertTrue(vue.isEmpty() || vue.equals(marque), when + " : " + inventory.getItem(i) + " prêté pour « " + vue + " » au lieu de « " + marque + " »");
        }
    }

    /**
     * From one build to another, a death under the second, then « Reprendre mon équipement » far from the counter and right
     * after a hit: each time only what goes with the new outfit, and everything back at the exit.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 800)
    public static void changingBuildsGivesEverythingBack(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild premier = owned(player);
        final ArenaBuild second = ArenaBuildTests.build(ClasseRpg.ARCHER, 0);
        ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), second.id(), 1);
        final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        ArenaBuildTests.steps(helper, player, ArenaBuildTests.GAP, () -> {
            enter(helper, player);
            ArenaBuildTests.ok(player, Action.EQUIPER, premier);
            onlyLent(helper, player, premier.id(), "premier build");
        }, () -> {
            ArenaBuildTests.ok(player, Action.EQUIPER, second);
            helper.assertTrue(ArenaBuildTests.wears(player, second, 1), "second build pas porté");
            onlyLent(helper, player, second.id(), "second build");
            ArenaBuildTests.kill(helper, player);
        });
        // Past the 3 s after joining and the respawn protection, when the hit lands
        final int apparu = ArenaBuildTests.GAP + ArenaBuildTests.respawnTicks();
        ArenaBuildTests.steps(helper, player, apparu + Config.ARENA_SPAWN_PROTECTION_TICKS.get() + 20L, ArenaBuildTests.GAP, () -> {
            helper.assertTrue(ArenaBuildTests.wears(player, second, 1), "second build pas redonné à la réapparition");
            onlyLent(helper, player, second.id(), "réapparition");
            player.teleportTo(player.getX() / 2, player.getY(), player.getZ() / 2);
            // The Archer's outfit dodges now and then: several blows, until one lands
            boolean porte = false;
            for (int i = 0; i < 30 && !porte; i++)
            {
                player.invulnerableTime = 0;
                porte = player.hurt(player.damageSources().mobAttack(zombie), 1);
            }
            helper.assertTrue(porte, "aucun coup n'a porté");
            zombie.discard();
            ArenaBuildTests.ok(player, Action.RETIRER, null);
            wearsOwn(helper, player, "retrait en combat");
            onlyLent(helper, player, ArenaBuildItems.PERSO, "retrait en combat");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    /** The last build equipped is put on at the entry itself: what the player came with is set aside all the same. */
    @GameTest(template = "empty", batch = BATCH)
    public static void enteringWithTheLastBuildGivesEverythingBack(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = owned(player);
        ArenaBuildsData.get(player.server).setPorte(player.getUUID(), build.id());
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        enter(helper, player);
        helper.assertTrue(ArenaBuildTests.wears(player, build, 1), "dernier build pas porté à l'entrée");
        onlyLent(helper, player, build.id(), "entrée");
        helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
        avant.same(helper, player, "sortie");
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    /** The ways out that do not wait for the respawn: the exit, a /tp to another dimension, a logout, each while dead too. */
    private enum Sortie
    {
        SORTIE, TELEPORTATION, DECONNEXION
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void everyWayOutGivesEverythingBackDeadOrAlive(final GameTestHelper helper)
    {
        final int fuites = ArenaOwnGear.fuites();
        for (final Sortie sortie : Sortie.values())
        {
            for (final boolean withBuild : new boolean[] {false, true})
            {
                for (final boolean mort : new boolean[] {false, true})
                {
                    final String cas = sortie + (withBuild ? ", avec un build" : ", mon équipement") + (mort ? ", mort" : ", vivant");
                    final GameProfile profile = ArenaSessionTests.profile();
                    ServerPlayer player = joined(helper, profile);
                    final Affaires avant = inGame(helper, player, withBuild, mort);
                    switch (sortie)
                    {
                        case SORTIE -> helper.assertTrue(ArenaSessions.exit(player, true), cas + " : sortie refusée");
                        case TELEPORTATION -> player.teleportTo(helper.getLevel(), 0, 200, 0, 0, 0);
                        case DECONNEXION ->
                        {
                            ArenaSessionTests.leave(player);
                            player = ArenaSessionTests.join(helper, profile);
                        }
                    }
                    settled(helper, player, avant, cas);
                }
            }
        }
        helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
        helper.succeed();
    }

    /** In the arena with a full survival inventory, returned as it was before. */
    private static Affaires inGame(final GameTestHelper helper, final ServerPlayer player, final boolean withBuild, final boolean mort)
    {
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        enter(helper, player);
        if (withBuild)
        {
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
        }
        if (mort)
        {
            ArenaBuildTests.kill(helper, player);
        }
        return avant;
    }

    /** Out of the arena, everything back once, no stash left; the player logs out. */
    private static void settled(final GameTestHelper helper, final ServerPlayer player, final Affaires avant, final String cas)
    {
        helper.assertFalse(ArenaSessions.inGame(player), cas + " : encore en partie");
        avant.same(helper, player, cas);
        helper.assertTrue(ArenaBuildLoan.worn(player) == null, cas + " : build encore prêté");
        helper.assertFalse(Files.exists(ArenaStash.file(player.server, player.getUUID())), cas + " : sauvegarde restée");
        ArenaSessionTests.leave(player);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aRealDeathGivesEverythingBack(final GameTestHelper helper)
    {
        realDeath(helper, false);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aRealDeathWithABuildOnGivesEverythingBack(final GameTestHelper helper)
    {
        realDeath(helper, true);
    }

    /** A death that gets around the cancelling: the corpse keeps nothing, drops nothing, the respawn gives everything back. */
    private static void realDeath(final GameTestHelper helper, final boolean withBuild)
    {
        final int fuites = ArenaOwnGear.fuites();
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Affaires avant = inGame(helper, player, withBuild, false);
        ArenaSessions.letDie(player.getUUID());
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(player.isDeadOrDying(), "la mort n'a pas eu lieu");
        final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        // What the respawn button does once respawn() returns
        respawned.connection.player = respawned;
        helper.runAfterDelay(2, () -> {
            settled(helper, respawned, avant, "vraie mort");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The server restarts (a batch of its own: the stop takes every player out, the startup reads every stash)

    private static final String BATCH_REDEMARRAGE = "arene_mon_equipement_redemarrage";

    /** A clean stop: the exit is done before the players are saved and disconnected. */
    @GameTest(template = "empty", batch = BATCH_REDEMARRAGE, timeoutTicks = 200)
    public static void aServerStopGivesEverythingBack(final GameTestHelper helper)
    {
        for (final boolean withBuild : new boolean[] {false, true})
        {
            for (final boolean mort : new boolean[] {false, true})
            {
                final GameProfile profile = ArenaSessionTests.profile();
                final ServerPlayer player = joined(helper, profile);
                final Affaires avant = inGame(helper, player, withBuild, mort);
                ArenaSessions.onServerStopping(new ServerStoppingEvent(player.server));
                ArenaSessionTests.leave(player);
                ArenaSessions.settleOffline(player.server);
                settled(helper, ArenaSessionTests.join(helper, profile), avant, "arrêt" + (withBuild ? ", avec un build" : "") + (mort ? ", mort" : ""));
            }
        }
        helper.succeed();
    }

    /**
     * The server killed at each moment when the player's file and the stash can disagree. Both files are put back as they
     * were on disk at that moment, then the startup and the login settle them: everything back, once.
     */
    private enum Coupure
    {
        /** The stash written, the player's file still the one from before the entry. */
        ENTREE_AVANT_FICHIER(ArenaStashState.Stage.EN_ATTENTE, false),
        ENTREE_APRES_FICHIER(ArenaStashState.Stage.EN_ATTENTE, true),
        EN_JEU(ArenaStashState.Stage.VALIDEE, true),
        SORTIE_AVANT_FICHIER(ArenaStashState.Stage.RENDUE, true),
        /** Everything given back and saved, the stash not deleted yet. */
        SORTIE_APRES_FICHIER(ArenaStashState.Stage.RENDUE, false);

        private final ArenaStashState.Stage etape;
        private final boolean fichierEnJeu;

        Coupure(final ArenaStashState.Stage etape, final boolean fichierEnJeu)
        {
            this.etape = etape;
            this.fichierEnJeu = fichierEnJeu;
        }
    }

    @GameTest(template = "empty", batch = BATCH_REDEMARRAGE, timeoutTicks = 200)
    public static void aCrashGivesEverythingBack(final GameTestHelper helper)
    {
        final int fuites = ArenaOwnGear.fuites();
        for (final Coupure coupure : Coupure.values())
        {
            for (final boolean withBuild : new boolean[] {false, true})
            {
                final String cas = "coupure " + coupure + (withBuild ? ", avec un build" : "");
                final GameProfile profile = ArenaSessionTests.profile();
                final ServerPlayer player = joined(helper, profile);
                final Affaires avant = inGame(helper, player, withBuild, false);
                final Path fichier = player.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(profile.getId() + ".dat");
                // As an autosave in the middle of the game
                player.server.getPlayerList().saveAll();
                final byte[] enJeu = bytes(fichier);
                final CompoundTag sauvegarde = stash(player);
                ArenaSessionTests.leave(player);

                ArenaStash.setStage(sauvegarde, coupure.etape);
                try
                {
                    ArenaStash.write(player.server, profile.getId(), sauvegarde);
                }
                catch (final IOException e)
                {
                    throw new GameTestAssertException("fichier de sauvegarde : " + e);
                }
                if (coupure.fichierEnJeu)
                {
                    swap(fichier, enJeu);
                }
                ArenaSessions.settleOffline(player.server);
                settled(helper, ArenaSessionTests.join(helper, profile), avant, cas);
            }
        }
        helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés à la connexion");
        helper.succeed();
    }

    private static CompoundTag stash(final ServerPlayer player)
    {
        try
        {
            final CompoundTag sauvegarde = ArenaStash.read(player.server, player.getUUID());
            if (sauvegarde == null)
            {
                throw new GameTestAssertException("pas de sauvegarde en jeu");
            }
            return sauvegarde;
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichier de sauvegarde : " + e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What is never copied

    private static ItemStack backpack(final GameTestHelper helper)
    {
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(BACKPACK));
        helper.assertTrue(item != Items.AIR, "Sophisticated Backpacks absent du serveur de test (cible gametest de mod/env/mods.txt)");
        final ItemStack stack = new ItemStack(item);
        try
        {
            final IItemHandlerModifiable contents = (IItemHandlerModifiable) Class.forName(CORE).getMethod("getInventoryHandler").invoke(wrapper(stack));
            contents.setStackInSlot(0, new ItemStack(Items.DIAMOND, 33));
            contents.setStackInSlot(5, new ItemStack(Items.NETHERITE_INGOT, 4));
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("sac à dos pas rempli : " + e);
        }
        return stack;
    }

    private static Object wrapper(final ItemStack stack) throws ReflectiveOperationException
    {
        return Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper").getMethod("fromStack", ItemStack.class).invoke(null, stack);
    }

    /** The contents as the world holds them, under the id the stack carries. */
    private static CompoundTag contents(final ItemStack stack)
    {
        try
        {
            final Optional<?> id = (Optional<?>) Class.forName(CORE).getMethod("getContentsUuid").invoke(wrapper(stack));
            final Class<?> storage = Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackStorage");
            return ((CompoundTag) storage.getMethod("getOrCreateBackpackContents", UUID.class).invoke(storage.getMethod("get").invoke(null), id.orElseThrow())).copy();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("contenu du sac à dos illisible : " + e);
        }
    }

    /**
     * A full Sophisticated backpack worn on the back, then on the chest, then in the hotbar: never copied (the copy would
     * open the real one), and its contents in the world's data are the same after the exit.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aFullBackpackIsNeverCopied(final GameTestHelper helper)
    {
        final Item sac = BuiltInRegistries.ITEM.get(ResourceLocation.parse(BACKPACK));
        for (final String ou : List.of("dos", "torse", "barre", "main gauche"))
        {
            final ServerPlayer player = ArenaSessionTests.player(helper);
            survival(helper, player);
            final ItemStack porte = backpack(helper);
            switch (ou)
            {
                case "dos" -> helper.assertTrue(ArenaCurios.put(player, "back", porte), "emplacement Curios « back » introuvable");
                case "torse" -> player.setItemSlot(EquipmentSlot.CHEST, porte);
                case "barre" -> player.getInventory().setItem(8, porte);
                default -> player.setItemSlot(EquipmentSlot.OFFHAND, porte);
            }
            final Affaires avant = Affaires.de(player);
            final CompoundTag contenu = contents(porte);
            helper.assertTrue(contenu.toString().contains("diamond"), "contenu lu vide : le test ne prouve rien : " + contenu);

            enter(helper, player);
            helper.assertTrue(lent(player.getInventory().getItem(0), Items.DIAMOND_SWORD), ou + " : équipement pas copié");
            helper.assertTrue(count(player, sac) == 0 && ArenaCurios.get(player, "back").isEmpty(), ou + " : sac à dos copié");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, ou);
            helper.assertTrue(contenu.equals(contents(porte)), ou + " : contenu du sac changé\n" + contenu + "\n" + contents(porte));
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /** A totem, then golden apples in the off hand: they would come back new at every respawn. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void theOffHandGivesNeitherTotemNorApples(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        survival(helper, player);
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        player.getInventory().setItem(8, new ItemStack(Items.TOTEM_OF_UNDYING));
        final ServerPlayer autre = ArenaSessionTests.player(helper);
        survival(helper, autre);
        autre.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.GOLDEN_APPLE, 32));
        final Runnable rien = () -> {
            for (final ServerPlayer un : List.of(player, autre))
            {
                helper.assertTrue(un.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty() && count(un, Items.TOTEM_OF_UNDYING) == 0 && count(un, Items.GOLDEN_APPLE) == 0,
                  "main gauche copiée : " + un.getItemBySlot(EquipmentSlot.OFFHAND));
                helper.assertTrue(lent(un.getInventory().getItem(0), Items.DIAMOND_SWORD), "équipement pas copié");
            }
        };
        ArenaBuildTests.steps(helper, player, ArenaBuildTests.respawnTicks(), () -> {
            enter(helper, player);
            enter(helper, autre);
            rien.run();
            ArenaBuildTests.kill(helper, player);
            ArenaBuildTests.kill(helper, autre);
        }, () -> {
            rien.run();
            ArenaBuildTests.kill(helper, player);
            ArenaBuildTests.kill(helper, autre);
        }, () -> {
            rien.run();
            ArenaSessions.exit(autre, true);
            helper.assertTrue(autre.getItemBySlot(EquipmentSlot.OFFHAND).getCount() == 32, "pommes dorées pas rendues");
            ArenaSessionTests.leave(autre);
            ArenaBuildTests.finish(helper, player);
        });
    }

    /** Tools alone, or the stone weapons of the first login, are not an equipment to fight with: the base kit, like empty pockets. */
    @GameTest(template = "empty", batch = BATCH)
    public static void withoutWeaponNorArmourTheBaseKitIsGiven(final GameTestHelper helper)
    {
        for (final Item item : List.of(Items.AIR, Items.NETHERITE_PICKAXE, Items.STONE_SWORD, Items.SHIELD))
        {
            final ServerPlayer player = ArenaSessionTests.player(helper);
            player.getInventory().clearContent();
            player.getInventory().setItem(3, new ItemStack(item));
            final Affaires avant = Affaires.de(player);
            enter(helper, player);
            helper.assertTrue(lent(player.getInventory().getItem(0), Items.IRON_SWORD) && lent(player.getItemBySlot(EquipmentSlot.CHEST), Items.LEATHER_CHESTPLATE),
              item + " : pas de kit de base, barre " + player.getInventory().items.subList(0, 9));
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /** Armour without a weapon, and what else the hotbar holds; the base kit's sword and bow come to hand, once. */
    private static void armourOnly(final ServerPlayer player)
    {
        player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.HEAD, enchanted(player, Items.DIAMOND_HELMET, 42));
        player.setItemSlot(EquipmentSlot.CHEST, enchanted(player, Items.NETHERITE_CHESTPLATE, 8));
    }

    private static void armedByTheBaseKit(final GameTestHelper helper, final ServerPlayer player, final String when)
    {
        final Inventory inventory = player.getInventory();
        helper.assertTrue(lent(player.getItemBySlot(EquipmentSlot.HEAD), Items.DIAMOND_HELMET) && lent(player.getItemBySlot(EquipmentSlot.CHEST), Items.NETHERITE_CHESTPLATE)
          && player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && player.getItemBySlot(EquipmentSlot.FEET).isEmpty(), when + " : armure " + inventory.armor);
        helper.assertTrue(lent(inventory.getItem(0), Items.IRON_SWORD) && lent(inventory.getItem(1), Items.BOW) && count(player, Items.IRON_SWORD) == 1
          && count(player, Items.BOW) == 1, when + " : armes du kit de base, " + inventory.items);
    }

    /** Armour but no weapon: the copies, and the base kit's weapons with them, at the entry, after a death and after a build. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void armourWithoutWeaponGetsTheBaseWeapons(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        armourOnly(player);
        player.getInventory().setItem(0, enchanted(player, Items.DIAMOND_PICKAXE, 9));
        final Affaires avant = Affaires.de(player);
        ArenaBuildTests.steps(helper, player, 0, ArenaBuildTests.respawnTicks(), () -> {
            enter(helper, player);
            armedByTheBaseKit(helper, player, "entrée");
            helper.assertTrue(count(player, Items.DIAMOND_PICKAXE) == 1, "pioche perdue");
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            armedByTheBaseKit(helper, player, "réapparition");
            ArenaLoadout.openCounterForDev(player);
            final List<ItemStack> perso = ArenaBuildTests.ok(player, Action.EQUIPER, build).perso();
            helper.assertTrue(perso.size() == 6 && perso.get(0).is(Items.DIAMOND_HELMET) && perso.get(4).is(Items.IRON_SWORD),
              "pièces de « Mon équipement » pour l'écran : " + perso);
            onlyLent(helper, player, build.id(), "build");
        }, () -> {
            ArenaBuildTests.ok(player, Action.RETIRER, null);
            armedByTheBaseKit(helper, player, "retrait");
            helper.assertTrue(count(player, Items.DIAMOND_PICKAXE) == 1, "pioche perdue ou doublée au retrait");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    /** What does not count as a weapon (nothing, the stone sword of the first login, a hotbar full of tools), and a bow in the off hand, which does. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theBaseWeaponsComeOnlyForWantOfOne(final GameTestHelper helper)
    {
        for (final String cas : List.of("rien", "épée en pierre", "barre pleine d'outils", "arc en main gauche"))
        {
            final ServerPlayer player = ArenaSessionTests.player(helper);
            armourOnly(player);
            switch (cas)
            {
                case "épée en pierre" -> player.getInventory().setItem(0, new ItemStack(Items.STONE_SWORD));
                case "barre pleine d'outils" ->
                {
                    for (int i = 0; i < Inventory.getSelectionSize(); i++)
                    {
                        player.getInventory().setItem(i, new ItemStack(Items.IRON_PICKAXE));
                    }
                }
                case "arc en main gauche" -> player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BOW));
                default ->
                {
                }
            }
            final Affaires avant = Affaires.de(player);
            enter(helper, player);
            if (cas.equals("arc en main gauche"))
            {
                helper.assertTrue(lent(player.getItemBySlot(EquipmentSlot.OFFHAND), Items.BOW) && count(player, Items.BOW) == 1 && count(player, Items.IRON_SWORD) == 0,
                  cas + " : armes du kit de base données en trop, " + player.getInventory().items);
            }
            else
            {
                armedByTheBaseKit(helper, player, cas);
                helper.assertTrue(count(player, Items.IRON_PICKAXE) == (cas.startsWith("barre") ? Inventory.getSelectionSize() : 0), cas + " : outils perdus");
            }
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, cas);
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /** A bow of one's own shoots without arrows, like the base kit's. */
    @GameTest(template = "empty", batch = BATCH)
    public static void onesOwnBowShootsWithoutArrows(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        survival(helper, player);
        enter(helper, player);
        helper.assertTrue(count(player, Items.ARROW) == 0, "des flèches ont été données");
        helper.assertFalse(player.getProjectile(player.getInventory().getItem(1)).isEmpty(), "l'arc copié ne tire pas");
        ArenaBuildTests.finish(helper, player);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A stash that does not read

    /** Unreadable at the first need: the base kit at once and at each respawn, no exception; the own equipment once it reads. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void anUnreadableStashGivesTheBaseKit(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        survival(helper, player);
        final Affaires avant = Affaires.de(player);
        final Path file = ArenaStash.file(player.server, player.getUUID());
        final byte[][] good = new byte[1][];
        ArenaBuildTests.steps(helper, player, ArenaBuildTests.respawnTicks(), () -> {
            enter(helper, player);
            // As after a restart: nothing read yet
            ArenaOwnGear.forget(player);
            good[0] = swap(file, "pas une sauvegarde".getBytes());
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            helper.assertTrue(lent(player.getInventory().getItem(0), Items.IRON_SWORD), "pas de kit de base sur une sauvegarde illisible : " + player.getInventory().getItem(0));
            helper.assertTrue(count(player, Items.DIAMOND_SWORD) == 0, "équipement copié d'une sauvegarde illisible");
            swap(file, good[0]);
            ArenaBuildTests.kill(helper, player);
        }, () -> {
            wearsOwn(helper, player, "sauvegarde de nouveau lisible");
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            avant.same(helper, player, "sortie");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    private static byte[] swap(final Path file, final byte[] content)
    {
        try
        {
            final byte[] before = Files.readAllBytes(file);
            Files.write(file, content);
            return before;
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichier de sauvegarde : " + e);
        }
    }

    /** The stash's file is the same, byte for byte, whatever the player puts on and takes off. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theStashIsNeverWritten(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = owned(player);
        survival(helper, player);
        final Path file = ArenaStash.file(player.server, player.getUUID());
        final byte[][] before = new byte[1][];
        ArenaBuildTests.steps(helper, player, ArenaBuildTests.GAP, () -> {
            enter(helper, player);
            before[0] = bytes(file);
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
        }, () -> ArenaBuildTests.ok(player, Action.RETIRER, null), () -> {
            helper.assertTrue(java.util.Arrays.equals(before[0], bytes(file)), "sauvegarde réécrite pendant la partie");
            ArenaBuildTests.finish(helper, player);
        });
    }

    private static byte[] bytes(final Path file)
    {
        try
        {
            return Files.readAllBytes(file);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException("fichier de sauvegarde : " + e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The three ways out of the arena

    /** Thrown, picked up by another, who leaves: nothing survives. A build's weapon picked up under another outfit goes too. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aThrownItemNeverComesOut(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ServerPlayer autre = ArenaSessionTests.player(helper);
        final int fuites = ArenaOwnGear.fuites();
        final ArenaBuild build = owned(player);
        survival(helper, player);
        autre.getInventory().clearContent();
        final Affaires avant = Affaires.de(autre);
        ArenaBuildTests.steps(helper, player, 30, () -> {
            enter(helper, player);
            enter(helper, autre);
            handOver(helper, player, 0, autre);
            helper.assertTrue(count(autre, Items.DIAMOND_SWORD) == 1, "pas ramassé : le test ne prouve rien");
            ArenaBuildTests.ok(player, Action.EQUIPER, build);
            final Item arme = player.getInventory().getItem(0).getItem();
            handOver(helper, player, 0, autre);
            helper.assertTrue(count(autre, arme) == 1, "arme du build pas ramassée : le test ne prouve rien");
        }, () -> {
            helper.assertTrue(autre.getInventory().items.stream().noneMatch(stack -> build.id().equals(ArenaBuildItems.marque(stack))),
              "l'arme d'un build est restée sur qui ne le porte pas");
            helper.assertTrue(ArenaSessions.exit(autre, true), "sortie refusée");
            avant.same(helper, autre, "sortie de qui a ramassé");
            helper.assertTrue(ArenaOwnGear.fuites() == fuites, "objets prêtés trouvés hors de l'arène");
            ArenaSessionTests.leave(autre);
            ArenaBuildTests.finish(helper, player);
        });
    }

    private static void handOver(final GameTestHelper helper, final ServerPlayer from, final int slot, final ServerPlayer to)
    {
        final ItemEntity thrown = from.drop(from.getInventory().removeItemNoUpdate(slot), false, true);
        helper.assertTrue(thrown != null, "objet pas jeté");
        thrown.setNoPickUpDelay();
        thrown.playerTouch(to);
        thrown.discard();
    }

    /** What stores items does not open in the arena: nothing lent can wait there. Our own furniture and plain blocks do. */
    @GameTest(template = "empty", batch = BATCH)
    public static void storageBlocksAreRecognised(final GameTestHelper helper)
    {
        final BlockPos at = new BlockPos(1, 2, 1);
        for (final Block block : List.of(Blocks.ENDER_CHEST, Blocks.CHEST, Blocks.FURNACE, Blocks.SMOKER, Blocks.BREWING_STAND, Blocks.LECTERN,
          Blocks.CHISELED_BOOKSHELF, Blocks.CAMPFIRE, Blocks.COMPOSTER, Blocks.BARREL))
        {
            helper.setBlock(at, block);
            helper.assertTrue(ArenaWorldGuard.stores(helper.getLevel(), helper.absolutePos(at)), block + " s'ouvrirait dans l'arène");
        }
        for (final Block block : List.of(Blocks.STONE, Blocks.LEVER, Blocks.OAK_DOOR, Blocks.STONE_BUTTON))
        {
            helper.setBlock(at, block);
            helper.assertFalse(ArenaWorldGuard.stores(helper.getLevel(), helper.absolutePos(at)), block + " refusé dans l'arène");
        }
        helper.setBlock(at, Blocks.AIR);
        helper.succeed();
    }

    /** The last resort does destroy what it finds, everywhere, and only that. Alone: it moves the counter the others watch. */
    @GameTest(template = "empty", batch = "arene_mon_equipement_garde")
    public static void theLastResortDestroysWhatIsLent(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        survival(helper, player);
        final ItemStack lent = new ItemStack(Items.DIAMOND_SWORD);
        ArenaBuildItems.marquer(lent, "feu_meteore");
        player.getInventory().setItem(8, ItemStack.EMPTY);
        player.getEnderChestInventory().setItem(9, ItemStack.EMPTY);
        final ItemStack livre = ArenaCurios.get(player, ArenaCuriosTests.SLOT).copy();
        ArenaCurios.clear(player);
        final Affaires avant = Affaires.de(player);
        ArenaBuildItems.marquer(livre, ArenaBuildItems.PERSO);
        ArenaCurios.put(player, ArenaCuriosTests.SLOT, livre);
        player.getInventory().setItem(8, lent.copy());
        player.getEnderChestInventory().setItem(9, lent.copy());
        final int fuites = ArenaOwnGear.fuites();
        helper.assertTrue(ArenaOwnGear.fouiller(player) == 3, "objets prêtés oubliés");
        helper.assertTrue(ArenaOwnGear.fuites() == fuites + 3, "fuite pas comptée");
        avant.same(helper, player, "après la fouille");
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    /** A weapon enchanted, renamed, mod data included: the copy only differs by the mark and the wear. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aCopyKeepsEverythingButTheWear(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        survival(helper, player);
        final ItemStack arbalete = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()), JsonParser.parseString(
          "{\"id\":\"minecraft:crossbow\",\"components\":{\"minecraft:charged_projectiles\":[{\"id\":\"minecraft:firework_rocket\"}]}}")).getOrThrow();
        player.getInventory().setItem(8, arbalete);
        final Tag epee = player.getInventory().getItem(0).save(player.registryAccess());
        enter(helper, player);
        final ItemStack copie = player.getInventory().getItem(0).copy();
        copie.remove(DataComponents.UNBREAKABLE);
        copie.remove(DataComponents.CUSTOM_DATA);
        helper.assertTrue(epee.equals(copie.save(player.registryAccess())), "copie différente :\n" + epee + "\n" + copie.save(player.registryAccess()));
        final ItemStack chargee = player.getInventory().getItem(8);
        helper.assertTrue(chargee.is(Items.CROSSBOW) && chargee.get(DataComponents.CHARGED_PROJECTILES).isEmpty(), "arbalète copiée avec sa fusée : " + chargee);
        ArenaBuildTests.finish(helper, player);
    }
}
