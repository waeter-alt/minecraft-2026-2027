package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaMannequins;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.BatKnockback;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.giant.ArenaGiant;
import fr.kodistan.interregne.arena.giant.ArenaStun;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.casting.SpellCasting;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.target.SpellTarget;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The Rage turned into a playable giant (docs/oneshot/arenes-geant-conception.md, 9): hands emptied and given back,
 * no item, no hit, no spell, the sweep down to the ground, the hammer's three charges (hurt and stun, never a throw),
 * no stun on the dead, no free hammer from a release without a charge, the combo on a dummy laid down, and the breath.
 * Built like ArenaBatTests: real mock players in the plain arena, a batch of its own for each test that hits (the
 * players of another test standing at their entry spawn would be in the cone), the ground under the fight put down by
 * hand and put back. The tests call the server methods the giant's packets call.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaGiantTests
{
    private static final String BATCH = "arene_geant";
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    /** A player's spawn invulnerability after joining, then a little margin. */
    private static final int JOINED = 65;
    /** The scene's chunks forced this long before it is built: a forced chunk is ready only a few ticks later. */
    private static final int STAGE_TICKS = 10;
    private static final double EPSILON = 1.0e-3;

    private static final ResourceLocation FIREBALL = ResourceLocation.fromNamespaceAndPath("wizards", "fireball");
    private static final ResourceLocation WAND = ResourceLocation.fromNamespaceAndPath("wizards", "wand_fire");

    /** Nine different items, none stacking with another: a hotbar where every slot is full. */
    private static final List<Item> HOTBAR = List.of(Items.STONE_SWORD, Items.BREAD, Items.DIAMOND_SWORD, Items.OAK_LOG, Items.SNOWBALL,
      Items.COBBLESTONE, Items.APPLE, Items.ARROW, Items.GOLD_INGOT);

    private ArenaGiantTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Players, ground, steps

    private static ServerPlayer fighter(final GameTestHelper helper, final Integer colony)
    {
        final ServerPlayer player = player(helper);
        if (colony != null)
        {
            final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
            officer.setColonyManager(true);
            COLONIES.put(player.getUUID(), colony(colony, officer));
        }
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final BlockPos pos, final float yaw)
    {
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setYHeadRot(yaw);
        player.setXRot(0);
        player.xRotO = 0;
        player.setDeltaMovement(Vec3.ZERO);
    }

    /** Everything that can keep a blow from landing, for a failure's message. */
    private static String why(final ServerPlayer giant, final ServerPlayer victim, final float healthBefore)
    {
        return "géant " + giant.position() + " lacet " + giant.getYRot() + " boîte " + giant.getBoundingBox()
          + ", victime " + victim.position() + " boîte " + victim.getBoundingBox() + " niveau identique " + (victim.level() == giant.level())
          + ", protégée " + ArenaDeath.isProtected(victim) + ", morte " + ArenaDeath.isDead(victim) + ", même colonie " + ArenaCamps.sameColony(victim, giant)
          + ", session " + ArenaCamps.hasSession(victim) + ", vie " + healthBefore + " -> " + victim.getHealth() + ", invulnérable " + victim.invulnerableTime
          + ", géant mort " + ArenaDeath.isDead(giant) + ", touchés " + ArenaGiant.lastSweepHits(giant)
          + ", entités qui tiquent " + giant.serverLevel().isPositionEntityTicking(giant.blockPosition());
    }

    /** ServerPlayer.spawnInvulnerableTime, private, counted down only when the player ticks. */
    private static void setSpawnInvulnerability(final ServerPlayer player, final int ticks)
    {
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(player, ticks);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ServerPlayer.spawnInvulnerableTime introuvable", e);
        }
    }

    /**
     * A victim whose health moves only by the giant's numbers: armour and effects off (the hammer's figures are before
     * armour, conception 0.9), full health, no invulnerability left.
     */
    private static void bare(final ServerPlayer victim)
    {
        for (int i = 0; i < victim.getInventory().armor.size(); i++)
        {
            victim.getInventory().armor.set(i, ItemStack.EMPTY);
        }
        victim.removeAllEffects();
        victim.setAbsorptionAmount(0);
        victim.setHealth(victim.getMaxHealth());
        victim.invulnerableTime = 0;
        setSpawnInvulnerability(victim, 0);
        victim.setDeltaMovement(Vec3.ZERO);
    }

    private static void rage(final GameTestHelper helper, final ServerPlayer giant)
    {
        helper.assertTrue(ArenaBonuses.apply(giant, ArenaBonuses.RAGE), "Rage refusée");
        helper.assertTrue(ArenaGiant.isGiant(giant), "pas géant sous la Rage");
    }

    /** The Rage runs out, as if its time had gone by. */
    private static void endRage(final ServerPlayer giant)
    {
        ArenaBonuses.advanceForTest(giant, ArenaBonuses.duration(ArenaBonuses.RAGE) + 1);
    }

    private static void done(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
    }

    /** Runs a step; a failure there still puts the ground back and takes the players out, for the next batches. */
    private static void step(final Runnable body, final Runnable cleanup, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            cleanup.run();
            done(players);
            throw e;
        }
    }

    private static void step(final Runnable body, final ServerPlayer... players)
    {
        step(body, () -> {}, players);
    }

    /** Blocks put for a test, and put back as they were at its end: the arena is shared with the other batches. */
    private static final class Scaffold
    {
        private final ServerLevel level;
        private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
        private final List<Long> forced = new ArrayList<>();

        Scaffold(final ServerLevel level)
        {
            this.level = level;
        }

        void set(final BlockPos pos, final BlockState state)
        {
            before.putIfAbsent(pos.immutable(), level.getBlockState(pos));
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }

        /**
         * A stone floor around {@code at}, from -5 to +4 blocks on z and -3 to +4 on x, with 6 blocks of air on it: room
         * for a giant (3.96 blocks at x2.2) and a clear line for the hammer's wave.
         */
        void pad(final BlockPos at)
        {
            pad(at, -5, 4);
        }

        /** The same floor from {@code fromZ} to {@code toZ} blocks of {@code at} on z: a long one for the 20-block wave. */
        void pad(final BlockPos at, final int fromZ, final int toZ)
        {
            for (int dz = fromZ; dz <= toZ; dz++)
            {
                for (int dx = -3; dx <= 4; dx++)
                {
                    set(at.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 6; dy++)
                    {
                        set(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        @Nullable
        private BlockPos staged;

        /**
         * The scene's point, {@code at}, and the chunks around it forced: built {@link #STAGE_TICKS} later, the scene
         * (a few blocks) stands in chunks whose entities are in the lookups. The test players have
         * no client that ticks them, so nothing keeps their own chunk loaded the way a real player's is (the cause of
         * the sweep's random misses, 2026-12-12: the sweep found nobody, not even the giant, in a chunk not ticking).
         */
        void stage(final BlockPos at)
        {
            staged = at;
            keepTicking(staged);
        }

        BlockPos staged()
        {
            if (staged == null || !level.isPositionEntityTicking(staged))
            {
                throw new IllegalStateException("scène pas prête : " + staged);
            }
            return staged;
        }

        /** The chunks around {@code at} kept ticking their entities: a dummy in a chunk that is not stays frozen. */
        void keepTicking(final BlockPos at)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 2; dz++)
                {
                    final int x = (at.getX() >> 4) + dx;
                    final int z = (at.getZ() >> 4) + dz;
                    if (level.setChunkForced(x, z, true))
                    {
                        forced.add(ChunkPos.asLong(x, z));
                    }
                }
            }
        }

        /** Whether every chunk kept by {@link #keepTicking} ticks its entities by now. */
        boolean allTicking()
        {
            for (final long chunk : forced)
            {
                if (!level.isPositionEntityTicking(new ChunkPos(chunk).getMiddleBlockPosition(100)))
                {
                    return false;
                }
            }
            return true;
        }

        /**
         * Runs {@code then} once every kept chunk ticks its entities, within 30 s of real time. Counted in real time, not
         * in ticks: the GameTest server catches up a stall by running its ticks back to back, and the far chunks of the
         * hammer's wave were still loading after a fixed wait (2026-12-17: the victim 19 blocks away not found).
         */
        void whenTicking(final GameTestHelper helper, final long deadline, final Runnable then, final ServerPlayer... players)
        {
            if (allTicking())
            {
                then.run();
                return;
            }
            if (System.nanoTime() > deadline)
            {
                restore();
                done(players);
                helper.fail("les chunks de la scène ne tiquent pas après 30 s");
                return;
            }
            helper.runAfterDelay(1, () -> whenTicking(helper, deadline, then, players));
        }

        void restore()
        {
            before.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
            before.clear();
            forced.forEach(chunk -> level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false));
            forced.clear();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Readings

    /**
     * The hotbar items carry their player's name: the tests of a batch stand side by side in the arena, and the item one
     * of them drops at its giant's feet (or a leftover of an earlier batch) must not be counted by another
     * (2026-12-22, « objet par terre alors que sa case était libre » now and then).
     */
    private static void hotbar(final ServerPlayer player, final int filled)
    {
        player.getInventory().clearContent();
        for (int i = 0; i < filled; i++)
        {
            final ItemStack stack = new ItemStack(HOTBAR.get(i));
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(player.getGameProfile().getName()));
            player.getInventory().setItem(i, stack);
        }
        player.getInventory().selected = 0;
    }

    private static boolean mine(final ServerPlayer player, final ItemStack stack)
    {
        final net.minecraft.network.chat.Component name = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        return name != null && name.getString().equals(player.getGameProfile().getName());
    }

    /**
     * Runs {@code then} once the player's chunk and the eight around it tick their entities, forced meanwhile and let go after: an item
     * dropped in a chunk not shown yet is in no lookup, and a test looking for it on the ground saw nothing, or saw it
     * later in another test.
     */
    private static void whenFeetTicking(final GameTestHelper helper, final ServerPlayer player, final Runnable then)
    {
        ArenaPickupTests.whenAreaTicking(helper, player.serverLevel(), player.blockPosition(), release -> {
            try
            {
                then.run();
            }
            finally
            {
                release.run();
            }
        });
    }

    private static int count(final ServerPlayer player, final Item item)
    {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (player.getInventory().getItem(i).is(item))
            {
                count += player.getInventory().getItem(i).getCount();
            }
        }
        return count;
    }

    private static List<ItemEntity> onTheGround(final ServerPlayer player, final Item item)
    {
        return player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8),
          entity -> entity.getItem().is(item) && mine(player, entity.getItem()));
    }

    private static AttributeModifier modifier(final LivingEntity entity, final Holder<Attribute> attribute, final ResourceLocation id)
    {
        final AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? null : instance.getModifier(id);
    }

    /** The side of the giant's last sweep, private in ArenaGiant (the clients hear it through the payload only). */
    private static int lastSide(final ServerPlayer giant)
    {
        try
        {
            final java.lang.reflect.Field giants = ArenaGiant.class.getDeclaredField("GIANTS");
            giants.setAccessible(true);
            final Object state = ((Map<?, ?>) giants.get(null)).get(giant.getUUID());
            if (state == null)
            {
                return -2;
            }
            final java.lang.reflect.Field side = state.getClass().getDeclaredField("lastSide");
            side.setAccessible(true);
            return side.getInt(state);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ArenaGiant.GIANTS / Giant.lastSide introuvables", e);
        }
    }

    private static String fmt(final double value)
    {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Inventory (criterion 3)

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void theRageTakesAnEmptySlotAndSetsTheOffHandAside(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer giant = fighter(helper, null);
        helper.runAfterDelay(2, () -> step(() -> {
            hotbar(giant, 4);
            giant.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
            rage(helper, giant);
            helper.assertTrue(giant.getInventory().selected == 4, "case sélectionnée " + giant.getInventory().selected + " au lieu de la première vide (4)");
            helper.assertTrue(giant.getMainHandItem().isEmpty(), "main droite pas vide : " + giant.getMainHandItem());
            helper.assertTrue(giant.getInventory().getItem(0).is(HOTBAR.get(0)), "l'objet de la case quittée a bougé");
            helper.assertTrue(giant.getOffhandItem().isEmpty(), "main gauche pas vide : " + giant.getOffhandItem());
            final List<ItemStack> aside = ArenaGiant.setAside(giant);
            helper.assertTrue(aside.size() == 1 && aside.get(0).is(Items.SHIELD), "mis de côté : " + aside + " au lieu du bouclier seul");
        }, giant));
        helper.runAfterDelay(5, () -> step(() -> {
            helper.assertTrue(giant.getMainHandItem().isEmpty() && giant.getOffhandItem().isEmpty(), "mains plus vides après quelques ticks");
            endRage(giant);
            helper.assertFalse(ArenaGiant.isGiant(giant), "encore géant après la fin de la Rage");
            helper.assertTrue(giant.getOffhandItem().is(Items.SHIELD), "bouclier pas rendu en main gauche : " + giant.getOffhandItem());
            helper.assertTrue(ArenaGiant.setAside(giant).isEmpty(), "objets encore mis de côté après la fin");
            helper.assertTrue(count(giant, Items.SHIELD) == 1, count(giant, Items.SHIELD) + " boucliers");
            done(giant);
            helper.succeed();
        }, giant));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void aFullHotbarSetsTheHeldItemAsideAndARageTakenTwiceGivesItBackOnce(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer giant = fighter(helper, null);
        helper.runAfterDelay(2, () -> whenFeetTicking(helper, giant, () -> step(() -> {
            hotbar(giant, 9);
            giant.getInventory().selected = 2;
            final Item held = HOTBAR.get(2);
            rage(helper, giant);
            helper.assertTrue(giant.getInventory().selected == 2, "case changée alors qu'aucune n'est vide");
            helper.assertTrue(giant.getMainHandItem().isEmpty(), "barre pleine : objet pas retiré de la main");
            List<ItemStack> aside = ArenaGiant.setAside(giant);
            helper.assertTrue(aside.size() == 1 && aside.get(0).is(held), "mis de côté : " + aside);

            // The Rage picked up again while it runs: the state goes on, nothing is set aside twice or forgotten
            rage(helper, giant);
            aside = ArenaGiant.setAside(giant);
            helper.assertTrue(aside.size() == 1 && aside.get(0).is(held), "Rage reprise, mis de côté : " + aside);

            endRage(giant);
            helper.assertTrue(giant.getInventory().getItem(2).is(held), "objet pas rendu dans sa case : " + giant.getInventory().getItem(2));
            helper.assertTrue(count(giant, held) == 1, count(giant, held) + " exemplaires rendus au lieu d'un");
            helper.assertTrue(onTheGround(giant, held).isEmpty(), "objet par terre alors que sa case était libre");
            done(giant);
            helper.succeed();
        }, giant)));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void anItemSetAsideWhoseSlotWasTakenIsDroppedNotLost(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer giant = fighter(helper, null);
        helper.runAfterDelay(2, () -> whenFeetTicking(helper, giant, () -> step(() -> {
            hotbar(giant, 9);
            for (int i = Inventory.getSelectionSize(); i < Inventory.INVENTORY_SIZE; i++)
            {
                giant.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            }
            giant.getInventory().selected = 2;
            final Item held = HOTBAR.get(2);
            rage(helper, giant);
            helper.assertTrue(giant.getMainHandItem().isEmpty(), "objet pas retiré de la main");
            // Its slot taken meanwhile (a pick-up), every other slot full: it can only go to the giant's feet
            giant.getInventory().setItem(2, new ItemStack(Items.STICK));
            endRage(giant);
            helper.assertTrue(giant.getInventory().getItem(2).is(Items.STICK), "l'objet venu dans la case a été écrasé");
            final List<ItemEntity> dropped = onTheGround(giant, held);
            helper.assertTrue(count(giant, held) + dropped.stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
              "objet mis de côté perdu ou doublé : " + count(giant, held) + " dans l'inventaire, " + dropped.size() + " par terre");
            helper.assertTrue(dropped.size() == 1, "inventaire plein : l'objet n'est pas aux pieds du joueur");
            dropped.forEach(Entity::discard);
            done(giant);
            helper.succeed();
        }, giant)));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void aBatInHandAtTheStartStaysInItsSlot(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer giant = fighter(helper, null);
        helper.runAfterDelay(2, () -> step(() -> {
            hotbar(giant, 4);
            helper.assertTrue(ArenaBat.give(giant), "batte refusée");
            final int batSlot = ArenaBat.slot(giant);
            helper.assertTrue(batSlot == 0 && ArenaBat.isBat(giant.getMainHandItem()), "batte pas en main dans la case 0");
            rage(helper, giant);
            helper.assertTrue(giant.getInventory().selected != batSlot && giant.getMainHandItem().isEmpty(),
              "batte encore en main : case " + giant.getInventory().selected);
            helper.assertTrue(ArenaBat.isBat(giant.getInventory().getItem(batSlot)), "batte sortie de sa case");
            helper.assertTrue(ArenaGiant.setAside(giant).isEmpty(), "la batte a été mise de côté par le géant : " + ArenaGiant.setAside(giant));
        }, giant));
        helper.runAfterDelay(5, () -> step(() -> {
            helper.assertTrue(ArenaBat.carries(giant) && ArenaBat.isBat(giant.getInventory().getItem(ArenaBat.slot(giant))), "batte perdue pendant la Rage");
            helper.assertTrue(giant.getMainHandItem().isEmpty(), "main pas vide après quelques ticks");
            done(giant);
            helper.succeed();
        }, giant));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void aBatReceivedDuringTheRageMovesTheHandToAnotherEmptySlot(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer giant = fighter(helper, null);
        final int[] batSlot = new int[1];
        helper.runAfterDelay(2, () -> step(() -> {
            hotbar(giant, 4);
            rage(helper, giant);
            helper.assertTrue(giant.getInventory().selected == 4, "pas sur la case vide 4");
            // An airdrop or a chest: the bat lands in the selected slot, the giant's empty one
            helper.assertTrue(ArenaBat.give(giant), "batte refusée");
            batSlot[0] = ArenaBat.slot(giant);
            helper.assertTrue(batSlot[0] == 4, "batte en case " + batSlot[0]);
        }, giant));
        helper.runAfterDelay(5, () -> step(() -> {
            helper.assertTrue(giant.getInventory().selected != batSlot[0], "la main est restée sur la batte");
            helper.assertTrue(giant.getMainHandItem().isEmpty(), "main pas vide : " + giant.getMainHandItem());
            helper.assertTrue(ArenaBat.carries(giant) && ArenaBat.isBat(giant.getInventory().getItem(batSlot[0])), "batte plus dans sa case");
            helper.assertTrue(ArenaGiant.setAside(giant).isEmpty(), "quelque chose a été mis de côté : " + ArenaGiant.setAside(giant));
            done(giant);
            helper.succeed();
        }, giant));
    }

    @GameTest(template = "empty", batch = BATCH + "_refus", timeoutTicks = 200)
    public static void aGiantCannotUseNorHitWithAnItem(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(victim.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(victim, level, at, 180);
            standAt(giant, level, at.north(2), 0);
            bare(victim);
            hotbar(giant, 0);

            // Witness: the same blow without the Rage hurts, so the test below proves something
            giant.getInventory().setItem(giant.getInventory().selected, new ItemStack(Items.DIAMOND_SWORD));
            float health = victim.getHealth();
            giant.attack(victim);
            helper.assertTrue(victim.getHealth() < health, "témoin : un coup d'épée sans la Rage ne blesse pas, le test ne prouve rien");
            bare(victim);

            rage(helper, giant);
            giant.getInventory().setItem(giant.getInventory().selected, new ItemStack(Items.DIAMOND_SWORD));
            health = victim.getHealth();
            giant.attack(victim);
            helper.assertTrue(victim.getHealth() == health, "le géant a frappé avec une épée : " + health + " -> " + victim.getHealth());

            giant.getInventory().setItem(giant.getInventory().selected, new ItemStack(Items.SNOWBALL, 4));
            final InteractionResult used = giant.gameMode.useItem(giant, level, giant.getMainHandItem(), InteractionHand.MAIN_HAND);
            helper.assertFalse(used.consumesAction(), "objet utilisé par le géant : " + used);
            helper.assertTrue(giant.getMainHandItem().is(Items.SNOWBALL) && giant.getMainHandItem().getCount() == 4,
              "boule de neige lancée par le géant : " + giant.getMainHandItem());
            giant.getInventory().setItem(giant.getInventory().selected, ItemStack.EMPTY);
            scaffold.restore();
            done(giant, victim);
            helper.succeed();
        }, scaffold::restore, giant, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_sorts", timeoutTicks = 200)
    public static void aGiantCannotCastSpells(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final Holder<Spell> spell = SpellRegistry.from(level).getHolder(FIREBALL).orElse(null);
            helper.assertTrue(spell != null && BuiltInRegistries.ITEM.containsKey(WAND),
              "Wizards / Spell Engine absents du serveur de GameTests (env/mods.txt, ./gradlew syncEnv)");
            hotbar(giant, 0);
            // Straight up: a fireball let go would land on nobody
            giant.setXRot(-90);
            giant.xRotO = -90;
            final ItemStack wand = new ItemStack(BuiltInRegistries.ITEM.get(WAND));
            wand.set(SpellDataComponents.SPELL_CONTAINER, SpellContainers.forWeapon(SpellContainer.ContentType.MAGIC, List.of(FIREBALL)));

            // Witness: without the Rage the cast is allowed
            giant.getInventory().setItem(giant.getInventory().selected, wand.copy());
            SpellContainerSource.setDirtyServerSide(giant);
            SpellContainerSource.update(giant);
            final SpellCast.Attempt witness = SpellCasting.attempt(giant, giant.getMainHandItem(), FIREBALL);
            helper.assertTrue(witness.isSuccess(), "témoin : boule de feu refusée sans la Rage (" + witness.result() + "), le test ne prouve rien");

            rage(helper, giant);
            giant.getInventory().setItem(giant.getInventory().selected, wand.copy());
            SpellContainerSource.setDirtyServerSide(giant);
            SpellContainerSource.update(giant);
            final SpellCast.Attempt attempt = SpellCasting.attempt(giant, giant.getMainHandItem(), FIREBALL);
            helper.assertFalse(attempt.isSuccess(), "un géant peut lancer un sort");

            final int before = spellEntities(giant).size();
            SpellExecution.performSpell(level, giant, spell, SpellTarget.SearchResult.empty(), SpellCast.Action.RELEASE, 1F);
            final List<Entity> after = spellEntities(giant);
            final boolean cooling = ((SpellCaster.Player) giant).getCooldownManager().isCoolingDown(spell);
            after.forEach(Entity::discard);
            helper.assertTrue(after.size() == before, "un géant a lancé une boule de feu");
            helper.assertFalse(cooling, "sort mis en recharge sur un géant : il a été lancé");
            giant.getInventory().setItem(giant.getInventory().selected, ItemStack.EMPTY);
            done(giant);
            helper.succeed();
        }, giant));
    }

    private static List<Entity> spellEntities(final ServerPlayer player)
    {
        return player.serverLevel().getEntities(player, player.getBoundingBox().inflate(16),
          e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("spell_engine"));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The sweep (criterion 4)

    @GameTest(template = "empty", batch = BATCH + "_balayage", timeoutTicks = 200)
    public static void sweepAlternatesHitsInTheArcAndPushesHarderThanTheBat(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final ServerPlayer behind = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final BlockPos[] at = new BlockPos[1];
        final float damage = (float) (GiantNumbers.SWEEP_BASE_DAMAGE * (1 + Config.ARENA_RAGE_DAMAGE_BONUS.get()));
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(victim.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            at[0] = scaffold.staged();
            scaffold.pad(at[0]);
            standAt(victim, level, at[0], 180);
            standAt(giant, level, at[0].north(2), 0);
            standAt(behind, level, at[0].north(4), 0);
            bare(victim);
            bare(behind);
            rage(helper, giant);
            final float health = victim.getHealth();
            final float behindHealth = behind.getHealth();

            helper.assertTrue(ArenaGiant.sweep(giant), "premier balayage refusé");
            helper.assertTrue(lastSide(giant) == GiantNumbers.SIDE_RIGHT, "premier balayage pas du bras droit : " + lastSide(giant));
            if (!ArenaGiant.lastSweepHits(giant).contains(victim.getUUID()))
            {
                helper.fail("la victime devant n'est pas touchée : " + why(giant, victim, health));
            }
            helper.assertTrue(Math.abs(health - victim.getHealth() - damage) < EPSILON,
              "dégâts " + fmt(health - victim.getHealth()) + " au lieu de " + fmt(damage));
            final Vec3 push = victim.getDeltaMovement();
            final double[] expected = GiantNumbers.sweepPush(0);
            helper.assertTrue(Math.abs(push.x - expected[0]) < EPSILON && Math.abs(push.y - expected[1]) < EPSILON && Math.abs(push.z - expected[2]) < EPSILON,
              "vitesse pas fixée droit devant le géant : " + push);
            helper.assertTrue(push.z > BatKnockback.TAP_SPEED, "balayage pas plus fort que le clic de batte : " + push);
            helper.assertTrue(victim.hurtMarked, "la poussée n'irait pas jusqu'au client de la victime");
            helper.assertFalse(ArenaGiant.lastSweepHits(giant).contains(behind.getUUID()), "un joueur derrière le géant est touché");
            helper.assertTrue(behind.getHealth() == behindHealth, "un joueur derrière le géant est blessé");
            helper.assertFalse(ArenaGiant.sweep(giant), "second balayage accepté pendant la recharge");
        }, scaffold::restore, giant, victim, behind));
        helper.runAfterDelay(JOINED + GiantNumbers.SWEEP_COOLDOWN_TICKS + 2, () -> step(() -> {
            standAt(victim, level, at[0], 180);
            final float health = victim.getHealth();
            helper.assertTrue(ArenaGiant.sweep(giant), "balayage refusé après la recharge");
            helper.assertTrue(lastSide(giant) == GiantNumbers.SIDE_LEFT, "second balayage pas du bras gauche : " + lastSide(giant));
            helper.assertTrue(ArenaGiant.lastSweepHits(giant).contains(victim.getUUID()) && health - victim.getHealth() > damage - EPSILON,
              "second balayage : victime pas touchée (" + fmt(health) + " -> " + fmt(victim.getHealth()) + ")");
            scaffold.restore();
            done(giant, victim, behind);
            helper.succeed();
        }, scaffold::restore, giant, victim, behind));
    }

    @GameTest(template = "empty", batch = BATCH + "_balayage_couche", timeoutTicks = 200)
    public static void sweepReachesADummyLyingOnTheGround(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final ArenaMannequin[] dummy = new ArenaMannequin[1];
        final Runnable cleanup = () -> {
            if (dummy[0] != null)
            {
                ArenaStun.clear(dummy[0]);
                dummy[0].discard();
            }
            scaffold.restore();
        };
        // Every chunk around the scene ticking, then the dummy seen by the level: the dummy 2 blocks off may stand in a
        // neighbouring chunk, and the sweep missed it now and then after a fixed wait (2026-12-22)
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        helper.runAfterDelay(JOINED, () -> scaffold.whenTicking(helper, System.nanoTime() + 30_000_000_000L, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(giant, level, at, 0);
            dummy[0] = ArenaMannequins.spawn(level, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 2.5), 180);
            helper.assertTrue(dummy[0] != null && dummy[0].arena() != null, "mannequin refusé ou hors de l'arène");
            helper.runAfterDelay(5, () -> whenSeen(helper, level, dummy[0], System.nanoTime() + 30_000_000_000L,
              () -> sweepTheLyingDummy(helper, giant, dummy, cleanup), cleanup, giant));
        }, cleanup, giant), giant));
    }

    /** Runs {@code then} once the level's lookups find {@code entity}, the way the giant's blows look for their targets. */
    private static void whenSeen(final GameTestHelper helper, final ServerLevel level, final Entity entity, final long deadline, final Runnable then,
      final Runnable cleanup, final ServerPlayer... players)
    {
        if (level.getEntities((Entity) null, entity.getBoundingBox().inflate(1), e -> e == entity).contains(entity))
        {
            then.run();
            return;
        }
        if (System.nanoTime() > deadline)
        {
            cleanup.run();
            done(players);
            helper.fail("le niveau ne voit pas " + entity + " après 30 s");
            return;
        }
        helper.runAfterDelay(1, () -> whenSeen(helper, level, entity, deadline, then, cleanup, players));
    }

    private static void sweepTheLyingDummy(final GameTestHelper helper, final ServerPlayer giant, final ArenaMannequin[] dummy, final Runnable cleanup)
    {
        step(() -> {
            ArenaStun.apply(dummy[0], GiantNumbers.Tier.RED, 200);
            helper.assertTrue(ArenaStun.lying(dummy[0]) && dummy[0].isLying(), "mannequin pas couché");
            helper.assertTrue(dummy[0].getBbHeight() < 1, "mannequin couché encore haut de " + fmt(dummy[0].getBbHeight()));
            rage(helper, giant);
            final float health = dummy[0].getHealth();
            helper.assertTrue(ArenaGiant.sweep(giant), "balayage refusé");
            helper.assertTrue(ArenaGiant.lastSweepHits(giant).contains(dummy[0].getUUID()), "le balayage passe au-dessus du mannequin couché");
            helper.assertTrue(dummy[0].getHealth() < health, "mannequin couché pas blessé : " + fmt(health) + " -> " + fmt(dummy[0].getHealth()));
            cleanup.run();
            done(giant);
            helper.succeed();
        }, cleanup, giant);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The hammer (criterion 5)

    @GameTest(template = "empty", batch = BATCH + "_marteau_blanc", timeoutTicks = 300)
    public static void slamWhiteHurtsSlowsAndStopsTheJumpWithoutLayingDown(final GameTestHelper helper)
    {
        slam(helper, 30, GiantNumbers.Tier.WHITE);
    }

    @GameTest(template = "empty", batch = BATCH + "_marteau_jaune", timeoutTicks = 300)
    public static void slamYellowHurtsMoreAndSlowsLongerWithoutLayingDown(final GameTestHelper helper)
    {
        slam(helper, 70, GiantNumbers.Tier.YELLOW);
    }

    @GameTest(template = "empty", batch = BATCH + "_marteau_rouge", timeoutTicks = 300)
    public static void slamRedLaysTheVictimDownAndStopsIt(final GameTestHelper helper)
    {
        slam(helper, 100, GiantNumbers.Tier.RED);
    }

    /**
     * The giant 2 blocks north of the victim, both facing each other, a bystander 3 blocks east of the giant (out of
     * the wedge, 1.5 blocks to each side at the giant's feet). A hammer charged {@code ticks}: damage, stun length, slow, no jump, lying only when red, no throw,
     * nobody out of the cone; once the stun is over, everything is gone; a death then is the giant's kill.
     */
    private static void slam(final GameTestHelper helper, final int ticks, final GiantNumbers.Tier tier)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final ServerPlayer aside = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final double charge = GiantNumbers.charge(ticks, ArenaGiant.chargeTicks());
        final int stunTicks = GiantNumbers.stunTicks(charge);
        final boolean lying = GiantNumbers.lying(tier);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(victim.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            helper.assertTrue(GiantNumbers.tier(charge) == tier, "test mal réglé : " + ticks + " ticks donnent " + GiantNumbers.tier(charge));
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(victim, level, at, 180);
            standAt(giant, level, at.north(2), 0);
            standAt(aside, level, at.north(2).east(3), 270);
            bare(victim);
            bare(aside);
            rage(helper, giant);
            final float health = victim.getHealth();
            final float asideHealth = aside.getHealth();

            helper.assertTrue(ArenaGiant.chargeForTest(giant, ticks), "charge refusée");
            helper.assertTrue(ArenaGiant.release(giant), "le marteau ne frappe pas");
            ArenaGiant.finishWavesForTest(giant);
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(victim.getUUID()), "la victime dans l'onde n'est pas touchée");
            final float damage = GiantNumbers.slamDamage(charge);
            helper.assertTrue(Math.abs(health - victim.getHealth() - damage) < EPSILON,
              "dégâts " + fmt(health - victim.getHealth()) + " au lieu de " + fmt(damage));
            helper.assertTrue(victim.getDeltaMovement().horizontalDistance() < 0.05, "victime projetée : " + victim.getDeltaMovement());

            helper.assertTrue(ArenaStun.tier(victim) == tier, "palier d'étourdissement " + ArenaStun.tier(victim) + " au lieu de " + tier);
            helper.assertTrue(ArenaStun.ticksLeft(victim) == stunTicks, "étourdie " + ArenaStun.ticksLeft(victim) + " ticks au lieu de " + stunTicks);
            final AttributeModifier speed = modifier(victim, Attributes.MOVEMENT_SPEED, ArenaStun.SPEED);
            final double slow = lying ? -1 : GiantNumbers.slowFactor(tier) - 1;
            helper.assertTrue(speed != null && Math.abs(speed.amount() - slow) < EPSILON
              && speed.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "ralentissement " + speed + " au lieu de " + slow);
            final AttributeModifier jump = modifier(victim, Attributes.JUMP_STRENGTH, ArenaStun.JUMP);
            helper.assertTrue(jump != null && Math.abs(jump.amount() + 1) < EPSILON, "saut encore possible : " + jump);
            helper.assertTrue(victim.getAttributeValue(Attributes.JUMP_STRENGTH) < EPSILON, "force de saut " + fmt(victim.getAttributeValue(Attributes.JUMP_STRENGTH)));
            helper.assertTrue(ArenaStun.lying(victim) == lying, lying ? "pas couchée par un marteau rouge" : "couchée par un marteau " + tier);
            helper.assertTrue((victim.getForcedPose() == Pose.SWIMMING) == lying, "pose forcée " + victim.getForcedPose());
            if (lying)
            {
                helper.assertTrue(victim.getPose() == Pose.SWIMMING && victim.getBbHeight() < 1, "couchée mais pas à plat : " + victim.getPose()
                  + ", " + fmt(victim.getBbHeight()) + " de haut");
            }

            helper.assertFalse(ArenaGiant.lastSlamHits(giant).contains(aside.getUUID()), "un joueur hors de l'onde est touché");
            helper.assertTrue(aside.getHealth() == asideHealth && !ArenaStun.stunned(aside), "un joueur hors de l'onde est blessé ou étourdi");
        }, scaffold::restore, giant, victim, aside));
        helper.runAfterDelay(JOINED + stunTicks + 3, () -> step(() -> {
            helper.assertFalse(ArenaStun.stunned(victim), "encore étourdie après " + stunTicks + " ticks");
            helper.assertTrue(modifier(victim, Attributes.MOVEMENT_SPEED, ArenaStun.SPEED) == null
              && modifier(victim, Attributes.JUMP_STRENGTH, ArenaStun.JUMP) == null, "ralentissement ou saut pas rendus à la fin");
            helper.assertTrue(victim.getForcedPose() == null, "pose forcée restée : " + victim.getForcedPose());

            // A death now, by nobody, is the giant's kill: the hammer went through the arena's credit
            victim.hurt(victim.damageSources().fellOutOfWorld(), 1000);
            final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
            helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "pas morte");
            helper.assertTrue(Objects.equals(kill.killer(), giant.getUUID()), "mort créditée à " + kill.killer() + " au lieu du géant");
            InterregneMod.LOGGER.info("GameTest géant : marteau {} (charge {}), {} dégâts, {} ticks d'étourdissement", tier, fmt(charge),
              fmt(GiantNumbers.slamDamage(charge)), stunTicks);
            scaffold.restore();
            done(giant, victim, aside);
            helper.succeed();
        }, scaffold::restore, giant, victim, aside));
    }

    @GameTest(template = "empty", batch = BATCH + "_marteau_mortel", timeoutTicks = 300)
    public static void aLethalSlamDoesNotStunTheDead(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final ArenaMannequin[] dummy = new ArenaMannequin[1];
        final BlockPos[] at = new BlockPos[1];
        final Runnable cleanup = () -> {
            if (dummy[0] != null && !dummy[0].isRemoved())
            {
                dummy[0].discard();
            }
            scaffold.restore();
        };
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(victim.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            at[0] = scaffold.staged();
            scaffold.keepTicking(at[0]);
            scaffold.pad(at[0]);
            standAt(victim, level, at[0], 180);
            standAt(giant, level, at[0].north(2), 0);
            bare(victim);
            victim.setHealth(1);
            rage(helper, giant);

            helper.assertTrue(ArenaGiant.chargeForTest(giant, ArenaGiant.chargeTicks()), "charge refusée");
            helper.assertTrue(ArenaGiant.release(giant), "le marteau ne frappe pas");
            ArenaGiant.finishWavesForTest(giant);
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(victim.getUUID()), "victime pas touchée");
            helper.assertTrue(ArenaDeath.isDead(victim), "victime à 1 PV pas morte d'un marteau rouge");
            final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
            helper.assertTrue(kill != null && Objects.equals(kill.killer(), giant.getUUID()), "mort pas créditée au géant : " + kill);
            helper.assertFalse(ArenaStun.stunned(victim), "un mort est étourdi");
            helper.assertTrue(modifier(victim, Attributes.MOVEMENT_SPEED, ArenaStun.SPEED) == null
              && modifier(victim, Attributes.JUMP_STRENGTH, ArenaStun.JUMP) == null, "modificateurs d'étourdissement posés sur un mort");
            helper.assertTrue(victim.getForcedPose() == null, "un mort est couché de force");
        }, cleanup, giant, victim));
        // The same on a dummy at 1 health, once the giant has its breath back
        helper.runAfterDelay(JOINED + 2, () -> step(() -> {
            dummy[0] = ArenaMannequins.spawn(level, new Vec3(at[0].getX() + 0.5, at[0].getY(), at[0].getZ() + 0.5), 180);
            helper.assertTrue(dummy[0] != null && dummy[0].arena() != null, "mannequin refusé ou hors de l'arène");
        }, cleanup, giant, victim));
        helper.runAfterDelay(JOINED + GiantNumbers.BREATH_TICKS + 3, () -> step(() -> {
            dummy[0].setHealth(1);
            helper.assertTrue(ArenaGiant.chargeForTest(giant, ArenaGiant.chargeTicks()), "charge refusée après le souffle");
            helper.assertTrue(ArenaGiant.release(giant), "le marteau ne frappe pas le mannequin");
            ArenaGiant.finishWavesForTest(giant);
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(dummy[0].getUUID()), "mannequin pas touché");
            helper.assertFalse(dummy[0].isAlive(), "mannequin à 1 PV pas mort d'un marteau rouge");
            helper.assertFalse(ArenaStun.stunned(dummy[0]), "un mannequin mort est étourdi");
            helper.assertFalse(dummy[0].isLying(), "un mannequin mort est couché");
        }, cleanup, giant, victim));
        helper.runAfterDelay(JOINED + GiantNumbers.BREATH_TICKS + 6, () -> step(() -> {
            helper.assertFalse(ArenaStun.stunned(dummy[0]), "entrée d'étourdissement restée pour le mannequin mort");
            cleanup.run();
            done(giant, victim);
            helper.succeed();
        }, cleanup, giant, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_relache", timeoutTicks = 200)
    public static void releaseWithoutAcceptedChargeDoesNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final BlockPos[] at = new BlockPos[1];
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(victim.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            at[0] = scaffold.staged();
            scaffold.pad(at[0]);
            standAt(victim, level, at[0], 180);
            standAt(giant, level, at[0].north(2), 0);
            bare(victim);
            rage(helper, giant);
            float health = victim.getHealth();

            // A RELEASE with no CHARGE before it (a forged packet): nothing
            helper.assertFalse(ArenaGiant.release(giant), "un relâchement sans charge a frappé");
            helper.assertTrue(victim.getHealth() == health && !ArenaStun.stunned(victim), "un relâchement sans charge a blessé ou étourdi");

            // A real hammer, then during the breath: the click held is refused, and its release gives no free red hammer
            helper.assertTrue(ArenaGiant.chargeForTest(giant, 30) && ArenaGiant.release(giant), "le marteau blanc ne frappe pas");
            ArenaGiant.finishWavesForTest(giant);
            helper.assertTrue(ArenaGiant.breathLeft(giant) > 0, "pas de souffle après le marteau");
            victim.invulnerableTime = 0;
            health = victim.getHealth();
            helper.assertFalse(ArenaGiant.chargeStart(giant), "charge acceptée pendant le souffle");
            helper.assertFalse(ArenaGiant.release(giant), "relâchement pendant le souffle : marteau gratuit");
            helper.assertTrue(victim.getHealth() == health, "relâchement pendant le souffle : victime blessée");
            helper.assertTrue(ArenaStun.tier(victim) == GiantNumbers.Tier.WHITE, "relâchement pendant le souffle : étourdissement changé en " + ArenaStun.tier(victim));
        }, scaffold::restore, giant, victim));
        helper.runAfterDelay(JOINED + GiantNumbers.BREATH_TICKS + 3, () -> step(() -> {
            // A twitch of the hand once breathing again: under the bat's minimum charge, nothing
            victim.invulnerableTime = 0;
            final float health = victim.getHealth();
            helper.assertTrue(ArenaGiant.breathLeft(giant) == 0, "souffle pas fini");
            helper.assertTrue(GiantNumbers.charge(1, ArenaGiant.chargeTicks()) < GiantNumbers.MIN_CHARGE, "test mal réglé : un tick dépasse la charge minimale");
            helper.assertTrue(ArenaGiant.chargeForTest(giant, 1), "charge refusée après le souffle");
            helper.assertFalse(ArenaGiant.release(giant), "un clic sec a frappé");
            helper.assertFalse(ArenaGiant.release(giant), "second relâchement accepté");
            helper.assertTrue(victim.getHealth() == health, "un clic sec a blessé");
            helper.assertTrue(ArenaGiant.breathLeft(giant) == 0, "un clic sec donne un souffle");
            scaffold.restore();
            done(giant, victim);
            helper.succeed();
        }, scaffold::restore, giant, victim));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The combo (criterion 7) and the breath (criterion 8)

    @GameTest(template = "empty", batch = BATCH + "_combo", timeoutTicks = 600)
    public static void redSlamLaysTheDummyDownThenASweepHitsItOnTheGround(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final ArenaMannequin[] dummy = new ArenaMannequin[1];
        final float[] afterSlam = new float[1];
        final Runnable cleanup = () -> {
            if (dummy[0] != null)
            {
                ArenaStun.clear(dummy[0]);
                dummy[0].discard();
            }
            scaffold.restore();
        };
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        // As for the sweep on a lying dummy: every chunk around the scene ticking, then the dummy seen by the level (2 blocks
        // off, it may stand in a neighbouring chunk, and the hammer missed it now and then after a fixed wait)
        helper.runAfterDelay(JOINED, () -> scaffold.whenTicking(helper, System.nanoTime() + 30_000_000_000L, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(giant, level, at, 0);
            dummy[0] = ArenaMannequins.spawn(level, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 2.5), 180);
            helper.assertTrue(dummy[0] != null && dummy[0].arena() != null, "mannequin refusé ou hors de l'arène");
            helper.runAfterDelay(5, () -> whenSeen(helper, level, dummy[0], System.nanoTime() + 30_000_000_000L,
              () -> slamThenSweep(helper, giant, dummy, afterSlam, cleanup), cleanup, giant));
        }, cleanup, giant), giant));
    }

    private static void slamThenSweep(final GameTestHelper helper, final ServerPlayer giant, final ArenaMannequin[] dummy, final float[] afterSlam,
      final Runnable cleanup)
    {
        step(() -> {
            rage(helper, giant);
            final float health = dummy[0].getHealth();
            helper.assertTrue(ArenaGiant.chargeForTest(giant, ArenaGiant.chargeTicks()) && ArenaGiant.release(giant), "le marteau rouge ne frappe pas");
            ArenaGiant.finishWavesForTest(giant);
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(dummy[0].getUUID()), "mannequin pas touché par le marteau");
            helper.assertTrue(Math.abs(health - dummy[0].getHealth() - GiantNumbers.SLAM_DAMAGE_RED) < EPSILON,
              "dégâts du marteau rouge sur le mannequin : " + fmt(health - dummy[0].getHealth()));
            helper.assertTrue(ArenaStun.lying(dummy[0]) && dummy[0].isLying(), "mannequin pas couché par le marteau rouge");
            helper.assertTrue(dummy[0].getBbHeight() < 1, "mannequin couché encore haut de " + fmt(dummy[0].getBbHeight()));
            helper.assertFalse(ArenaGiant.sweep(giant), "balayage accepté pendant le souffle");
            afterSlam[0] = dummy[0].getHealth();
        }, cleanup, giant);
        helper.runAfterDelay(GiantNumbers.BREATH_TICKS + 2, () -> step(() -> {
            helper.assertTrue(ArenaStun.lying(dummy[0]) && dummy[0].isLying(), "mannequin relevé avant la fin de l'étourdissement rouge");
            helper.assertTrue(ArenaGiant.sweep(giant), "balayage refusé après le souffle");
            helper.assertTrue(ArenaGiant.lastSweepHits(giant).contains(dummy[0].getUUID()), "le balayage ne touche pas le mannequin couché");
            helper.assertTrue(dummy[0].getHealth() < afterSlam[0], "mannequin couché pas blessé par le balayage : " + fmt(afterSlam[0]) + " -> "
              + fmt(dummy[0].getHealth()));
            InterregneMod.LOGGER.info("GameTest géant : combo marteau rouge puis balayage, mannequin à {} PV", fmt(dummy[0].getHealth()));
            cleanup.run();
            done(giant);
            helper.succeed();
        }, cleanup, giant));
    }

    @GameTest(template = "empty", batch = BATCH + "_souffle", timeoutTicks = 200)
    public static void afterTheSlamTheGiantCatchesItsBreathForOneSecond(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(giant, level, at, 0);
            rage(helper, giant);
            helper.assertTrue(ArenaGiant.chargeForTest(giant, 30) && ArenaGiant.release(giant), "le marteau ne frappe pas");
            helper.assertTrue(ArenaGiant.breathLeft(giant) == GiantNumbers.BREATH_TICKS, "souffle de " + ArenaGiant.breathLeft(giant) + " ticks au lieu de "
              + GiantNumbers.BREATH_TICKS);
            final AttributeModifier slow = modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.BREATH_SPEED);
            helper.assertTrue(slow != null && Math.abs(slow.amount() - (GiantNumbers.BREATH_SPEED_FACTOR - 1)) < EPSILON,
              "le géant ne marche pas lentement pendant son souffle : " + slow);
            helper.assertFalse(ArenaGiant.sweep(giant), "balayage accepté au début du souffle");
            helper.assertFalse(ArenaGiant.chargeStart(giant), "charge acceptée au début du souffle");
        }, scaffold::restore, giant));
        helper.runAfterDelay(JOINED + GiantNumbers.BREATH_TICKS - 2, () -> step(() -> {
            helper.assertTrue(ArenaGiant.breathLeft(giant) > 0, "souffle fini avant 1 s");
            helper.assertTrue(modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.BREATH_SPEED) != null, "ralentissement retiré avant la fin du souffle");
            helper.assertFalse(ArenaGiant.sweep(giant), "balayage accepté à la fin du souffle");
            helper.assertFalse(ArenaGiant.chargeStart(giant), "charge acceptée à la fin du souffle");
        }, scaffold::restore, giant));
        helper.runAfterDelay(JOINED + GiantNumbers.BREATH_TICKS + 1, () -> step(() -> {
            helper.assertTrue(ArenaGiant.breathLeft(giant) == 0, "souffle encore là après 1 s : " + ArenaGiant.breathLeft(giant));
            helper.assertTrue(modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.BREATH_SPEED) == null, "ralentissement du souffle resté");
            helper.assertTrue(ArenaGiant.sweep(giant), "balayage refusé après le souffle");
            scaffold.restore();
            done(giant);
            helper.succeed();
        }, scaffold::restore, giant));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Duncan's feedback of 2026-12-14: a giant half as tall again, a longer sweep, a 20-block hammer charged in 5 s

    /**
     * Under the Rage the giant reaches the configured size (2.2: half as tall again as the old 1.5, a little
     * less so it goes through the arenas' 4-block doors): model and box, 3.96 blocks high and 1.32 wide. Under a ceiling 3
     * blocks above its feet it stops at what fits (1.64).
     */
    @GameTest(template = "empty", batch = BATCH + "_taille", timeoutTicks = 300)
    public static void theGiantIsHalfAsTallAgainAndAPlayerCeilingKeepsItSmaller(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final BlockPos[] at = new BlockPos[1];
        final double size = Config.ARENA_RAGE_SCALE.get();
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            helper.assertTrue(Math.abs(size - 2.2) < EPSILON, "taille de la Rage " + size + " au lieu de 2,2");
            helper.assertTrue(1.8 * size < 4, "le géant ne passe plus une porte de 4 blocs : " + 1.8 * size);
            at[0] = scaffold.staged();
            scaffold.pad(at[0]);
            standAt(giant, level, at[0], 0);
            rage(helper, giant);
        }, scaffold::restore, giant));
        // The Rage grows in one second
        helper.runAfterDelay(JOINED + 30, () -> step(() -> {
            // A test player never ticks: its box follows its size on the next tick in a real game
            giant.refreshDimensions();
            helper.assertTrue(Math.abs(giant.getScale() - size) < EPSILON, "taille " + fmt(giant.getScale()) + " au lieu de " + fmt(size));
            helper.assertTrue(Math.abs(giant.getBbHeight() - 1.8 * size) < 0.01, "boîte haute de " + fmt(giant.getBbHeight()));
            helper.assertTrue(Math.abs(giant.getBbWidth() - 0.6 * size) < 0.01, "boîte large de " + fmt(giant.getBbWidth()));
            InterregneMod.LOGGER.info("GameTest géant : taille {}, boîte {} x {}", fmt(giant.getScale()), fmt(giant.getBbWidth()), fmt(giant.getBbHeight()));
            endRage(giant);
            // A ceiling 3 blocks above the feet, then the Rage again
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dx = -2; dx <= 2; dx++)
                {
                    scaffold.set(at[0].offset(dx, 3, dz), Blocks.STONE.defaultBlockState());
                }
            }
        }, scaffold::restore, giant));
        helper.runAfterDelay(JOINED + 35, () -> step(() -> {
            helper.assertTrue(giant.getScale() < 1 + EPSILON, "pas revenu à sa taille après la Rage : " + fmt(giant.getScale()));
            standAt(giant, level, at[0], 0);
            rage(helper, giant);
        }, scaffold::restore, giant));
        helper.runAfterDelay(JOINED + 65, () -> step(() -> {
            giant.refreshDimensions();
            final double fits = (3 - 0.05) / 1.8;
            helper.assertTrue(Math.abs(giant.getScale() - fits) < 0.02, "sous un plafond à 3 blocs : taille " + fmt(giant.getScale())
              + " au lieu de " + fmt(fits));
            helper.assertTrue(giant.getBoundingBox().maxY < at[0].getY() + 3, "la tête du géant entre dans le plafond");
            InterregneMod.LOGGER.info("GameTest géant : sous un plafond à 3 blocs, taille {} ({} de haut)", fmt(giant.getScale()), fmt(giant.getBbHeight()));
            scaffold.restore();
            done(giant);
            helper.succeed();
        }, scaffold::restore, giant));
    }

    /** The sweep reaches 7 blocks (the stretched arm): a victim 7 blocks ahead is hit, one 8 blocks ahead is not. */
    @GameTest(template = "empty", batch = BATCH + "_balayage_portee", timeoutTicks = 200)
    public static void theSweepReachesSevenBlocks(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer near = fighter(helper, null);
        final ServerPlayer far = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at, -2, 10);
            standAt(giant, level, at, 0);
            standAt(near, level, at.south(7), 180);
            standAt(far, level, at.south(8).east(), 180);
            bare(near);
            bare(far);
            rage(helper, giant);
            final double reach = ArenaGiant.sweepReach();
            helper.assertTrue(reach >= 7 - EPSILON, "portée du balayage " + fmt(reach));
            final float health = near.getHealth();
            helper.assertTrue(ArenaGiant.sweep(giant), "balayage refusé");
            helper.assertTrue(ArenaGiant.lastSweepHits(giant).contains(near.getUUID()) && near.getHealth() < health,
              "la victime à 7 blocs n'est pas touchée : " + why(giant, near, health));
            helper.assertFalse(ArenaGiant.lastSweepHits(giant).contains(far.getUUID()), "la victime à 8 blocs est touchée");
            scaffold.restore();
            done(giant, near, far);
            helper.succeed();
        }, scaffold::restore, giant, near, far));
    }

    /**
     * The hammer's wave goes 20 blocks ahead and takes its time: at release only the giant's feet are reached; 5 blocks
     * ahead is hit a few ticks later, 19 blocks ahead about 16 ticks later, 22 blocks ahead never. Nothing in the world
     * changes.
     */
    @GameTest(template = "empty", batch = BATCH + "_marteau_portee", timeoutTicks = 1200)
    public static void theHammerWaveGoesTwentyBlocksAndTakesItsTime(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final ServerPlayer near = fighter(helper, null);
        final ServerPlayer far = fighter(helper, null);
        final ServerPlayer beyond = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final BlockPos[] at = new BlockPos[1];
        final int[] released = new int[1];
        final int[] dir = new int[1];
        final int farTicks = (int) Math.ceil((19.2 - 0.5) / GiantNumbers.WAVE_SPEED);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> {
            scaffold.stage(giant.blockPosition());
            // The far victims stand up to 22 blocks away: their chunks too must tick, or the wave's lookup misses them
            final int toward = giant.blockPosition().getZ() < 0 ? 1 : -1;
            scaffold.keepTicking(giant.blockPosition().offset(0, 0, 20 * toward));
        });
        helper.runAfterDelay(JOINED, () -> scaffold.whenTicking(helper, System.nanoTime() + 30_000_000_000L, () -> slamAndWatch(helper, scaffold, level, server,
          giant, near, far, beyond, at, released, dir, farTicks), giant, near, far, beyond));
    }

    private static void slamAndWatch(final GameTestHelper helper, final Scaffold scaffold, final ServerLevel level, final MinecraftServer server,
      final ServerPlayer giant, final ServerPlayer near, final ServerPlayer far, final ServerPlayer beyond, final BlockPos[] at, final int[] released,
      final int[] dir, final int farTicks)
    {
        step(() -> {
            at[0] = scaffold.staged();
            // Toward the arena's middle: out of its box a player dies (ArenaBounds)
            dir[0] = at[0].getZ() < 0 ? 1 : -1;
            scaffold.pad(at[0], dir[0] > 0 ? -2 : -24, dir[0] > 0 ? 24 : 2);
            standAt(giant, level, at[0], dir[0] > 0 ? 0 : 180);
            standAt(near, level, at[0].offset(0, 0, 5 * dir[0]), dir[0] > 0 ? 180 : 0);
            standAt(far, level, at[0].offset(1, 0, 19 * dir[0]), dir[0] > 0 ? 180 : 0);
            standAt(beyond, level, at[0].offset(0, 0, 22 * dir[0]), dir[0] > 0 ? 180 : 0);
            bare(near);
            bare(far);
            bare(beyond);
            rage(helper, giant);
            helper.assertTrue(ArenaGiant.slamRange() >= 20 - EPSILON, "portée du marteau " + fmt(ArenaGiant.slamRange()));
            helper.assertTrue(ArenaGiant.chargeForTest(giant, ArenaGiant.chargeTicks()) && ArenaGiant.release(giant), "le marteau rouge ne frappe pas");
            released[0] = server.getTickCount();
            helper.assertTrue(ArenaGiant.waveRunning(giant), "aucune onde en route");
            helper.assertFalse(ArenaStun.stunned(near) || ArenaStun.stunned(far), "l'onde touche avant d'arriver");
        }, scaffold::restore, giant, near, far, beyond);
        helper.runAfterDelay(6, () -> step(() -> {
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(near.getUUID()) && ArenaStun.tier(near) == GiantNumbers.Tier.RED,
              "la victime à 5 blocs n'est pas touchée 6 ticks après : " + ArenaGiant.lastSlamHits(giant));
            helper.assertFalse(ArenaStun.stunned(far), "la victime à 19 blocs est touchée avant que l'onde n'arrive");
        }, scaffold::restore, giant, near, far, beyond));
        helper.runAfterDelay(farTicks + 2, () -> step(() -> {
            helper.assertTrue(ArenaGiant.lastSlamHits(giant).contains(far.getUUID()) && ArenaStun.lying(far),
              "la victime à 19 blocs n'est pas couchée par l'onde rouge : " + ArenaGiant.lastSlamHits(giant) + " ; " + why(giant, far, far.getMaxHealth())
              + ", trouvée par le monde " + level.getEntitiesOfClass(ServerPlayer.class, giant.getBoundingBox().inflate(25)).contains(far)
              + ", mur " + level.clip(new net.minecraft.world.level.ClipContext(giant.position().add(0, 0.5, 0), far.getBoundingBox().getCenter(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, giant)).getBlockPos()
              + ", étourdie " + ArenaStun.stunned(far));
            helper.assertTrue(far.getHealth() < far.getMaxHealth(), "la victime à 19 blocs n'est pas blessée");
        }, scaffold::restore, giant, near, far, beyond));
        helper.runAfterDelay(40, () -> step(() -> {
            helper.assertFalse(ArenaGiant.waveRunning(giant), "l'onde ne s'arrête pas");
            helper.assertFalse(ArenaGiant.lastSlamHits(giant).contains(beyond.getUUID()) || ArenaStun.stunned(beyond), "la victime à 22 blocs est touchée");
            for (int d = 0; d <= 22; d++)
            {
                helper.assertTrue(level.getBlockState(at[0].offset(0, -1, d * dir[0])).is(Blocks.STONE) && level.getBlockState(at[0].offset(0, 0, d * dir[0])).isAir(),
                  "le marteau a changé un bloc à " + d + " blocs");
            }
            InterregneMod.LOGGER.info("GameTest géant : onde de {} blocs, la victime à 19 blocs touchée en {} ticks au plus", fmt(ArenaGiant.slamRange()), farTicks);
            scaffold.restore();
            done(giant, near, far, beyond);
            helper.succeed();
        }, scaffold::restore, giant, near, far, beyond));
    }

    /**
     * While charging the hammer the giant walks at a tenth of its speed; the slow goes at the release, and when the
     * charge is cancelled.
     */
    @GameTest(template = "empty", batch = BATCH + "_charge_lente", timeoutTicks = 200)
    public static void whileChargingTheGiantIsVeryVerySlow(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer giant = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        helper.runAfterDelay(JOINED - STAGE_TICKS, () -> scaffold.stage(giant.blockPosition()));
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final BlockPos at = scaffold.staged();
            scaffold.pad(at);
            standAt(giant, level, at, 0);
            rage(helper, giant);
            final double before = giant.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(ArenaGiant.chargeStart(giant), "charge refusée");
            final AttributeModifier slow = modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.CHARGE_SPEED);
            helper.assertTrue(slow != null && Math.abs(slow.amount() - (ArenaGiant.chargeSpeed() - 1)) < EPSILON
              && slow.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "pas ralenti pendant la charge : " + slow);
            final double during = giant.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(during <= before * 0.1 + EPSILON, "vitesse pendant la charge " + fmt(during) + " pour " + fmt(before) + " avant");
            InterregneMod.LOGGER.info("GameTest géant : vitesse {} avant la charge, {} pendant", fmt(before), fmt(during));
            ArenaGiant.cancelCharge(giant);
            helper.assertTrue(modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.CHARGE_SPEED) == null, "ralentissement resté après une charge annulée");
            helper.assertTrue(ArenaGiant.chargeForTest(giant, 30), "charge refusée");
            helper.assertTrue(modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.CHARGE_SPEED) != null, "pas ralenti pendant la seconde charge");
            helper.assertTrue(ArenaGiant.release(giant), "le marteau ne frappe pas");
            helper.assertTrue(modifier(giant, Attributes.MOVEMENT_SPEED, ArenaGiant.CHARGE_SPEED) == null, "ralentissement de charge resté après le coup");
            scaffold.restore();
            done(giant);
            helper.succeed();
        }, scaffold::restore, giant));
    }
}
