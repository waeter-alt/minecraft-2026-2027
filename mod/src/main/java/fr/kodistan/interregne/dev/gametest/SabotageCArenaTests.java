package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.giant.ArenaGiant;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.join;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.profile;

/**
 * Sabotage, lot C (pretest-complet): the giant (Rage) and the bat at the worst moment. What the giant and the bat set
 * aside belongs to the arena inventory: an exit, a log-out then a log-in, a death during the Rage must give back the
 * survival inventory exactly, never let an arena item (nor a bat) into it or onto the ground, and not give anything back
 * later either (the giant's tick gives its items back when the Rage went another way). The giant's packets twice in one
 * tick strike once. Built like ArenaGiantTests and ArenaBatTests: real mock players in the plain arena, a batch each.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageCArenaTests
{
    /** The arena hotbar: nine items that never stack together, none of them in the survival inventory below. */
    private static final List<Item> ARENA = List.of(Items.STONE_SWORD, Items.BREAD, Items.DIAMOND_SWORD, Items.OAK_PLANKS, Items.SNOWBALL,
      Items.COBBLESTONE, Items.APPLE, Items.ARROW, Items.IRON_INGOT);

    private SabotageCArenaTests()
    {
    }

    /** A survival inventory to find again, exactly, at the end. */
    private static void survival(final ServerPlayer player)
    {
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        player.getInventory().setItem(4, new ItemStack(Items.EMERALD, 37));
        player.getInventory().setItem(20, new ItemStack(Items.OAK_LOG, 64));
        player.getInventory().selected = 0;
    }

    private static ListTag inventory(final ServerPlayer player)
    {
        return player.getInventory().save(new ListTag());
    }

    /** Every slot of the arena hotbar full, the third one in hand: the giant can only set it aside. */
    private static void fullHotbar(final ServerPlayer player)
    {
        player.getInventory().clearContent();
        for (int i = 0; i < ARENA.size(); i++)
        {
            player.getInventory().setItem(i, new ItemStack(ARENA.get(i)));
        }
        player.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
        player.getInventory().selected = 2;
    }

    /** Arena items (or the shield, or a bat) carried or lying around the player. */
    private static String arenaLeftovers(final ServerPlayer player)
    {
        final StringBuilder found = new StringBuilder();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            final ItemStack stack = player.getInventory().getItem(i);
            if (ARENA.contains(stack.getItem()) || stack.is(Items.SHIELD) || ArenaBat.isBat(stack))
            {
                found.append(" porté ").append(stack);
            }
        }
        for (final ItemEntity item : player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16)))
        {
            final ItemStack stack = item.getItem();
            if (ARENA.contains(stack.getItem()) || stack.is(Items.SHIELD) || ArenaBat.isBat(stack))
            {
                found.append(" au sol ").append(stack);
            }
        }
        return found.toString();
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new IllegalStateException(what);
        }
    }

    private static void rage(final ServerPlayer player)
    {
        check(ArenaBonuses.apply(player, ArenaBonuses.RAGE), "Rage refusée");
        check(ArenaGiant.isGiant(player), "pas géant sous la Rage");
    }

    private static void out(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            if (player == null)
            {
                continue;
            }
            if (ArenaSessions.inGame(player))
            {
                ArenaSessions.exit(player, true);
            }
            if (player.server.getPlayerList().getPlayer(player.getUUID()) == player)
            {
                leave(player);
            }
        }
    }

    private static void step(final Runnable body, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            out(players);
            throw e;
        }
    }

    /** {@link #step}, and what a failure leaves lying around goes too: the next batches count items on the ground. */
    private static void stepClean(final Runnable clean, final Runnable body, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            clean.run();
            out(players);
            throw e;
        }
    }

    private static ServerPlayer playerAt(final GameTestHelper helper, final GameProfile profile)
    {
        final ServerPlayer player = join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    /**
     * The exit while a giant, an item and the shield set aside: the survival inventory comes back exactly, nothing of
     * the arena is carried or lies around, and nothing comes back a few ticks later either.
     */
    @GameTest(template = "empty", batch = "sabotage_c_geant_sortie", timeoutTicks = 100)
    public static void aGiantsExitGivesTheSurvivalInventoryBackExactly(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final ServerPlayer player = playerAt(helper, profile());
        survival(player);
        final ListTag before = inventory(player);
        enter(helper, player);
        step(() -> {
            fullHotbar(player);
            rage(player);
            check(ArenaGiant.setAside(player).size() == 2, "mis de côté : " + ArenaGiant.setAside(player) + " (le test ne prouverait rien)");
            check(ArenaSessions.exit(player, true), "sortie refusée");
            check(before.equals(inventory(player)), "inventaire de survie différent après la sortie :\n" + before + "\n" + inventory(player));
            check(!ArenaGiant.isGiant(player) && ArenaGiant.setAside(player).isEmpty(), "géant ou objets mis de côté après la sortie");
        }, player);
        helper.runAfterDelay(5, () -> step(() -> {
            check(before.equals(inventory(player)), "inventaire de survie changé après la sortie :\n" + before + "\n" + inventory(player));
            final String leftovers = arenaLeftovers(player);
            check(leftovers.isEmpty(), "objets d'arène sortis :" + leftovers);
            leave(player);
            helper.succeed();
        }, player));
    }

    /**
     * A log-out while a giant with items set aside, then a log-in under the same UUID: the survival inventory exactly,
     * no giant left, no arena item; the player can enter again and be a giant again, and leave as they came.
     */
    @GameTest(template = "empty", batch = "sabotage_c_geant_reconnexion", timeoutTicks = 200)
    public static void aGiantWhoLogsOutAndBackFindsTheSurvivalInventoryExactly(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final GameProfile profile = profile();
        final ServerPlayer player = playerAt(helper, profile);
        survival(player);
        final ListTag before = inventory(player);
        enter(helper, player);
        step(() -> {
            fullHotbar(player);
            rage(player);
            check(!ArenaGiant.setAside(player).isEmpty(), "rien mis de côté : le test ne prouverait rien");
        }, player);
        leave(player);
        final ServerPlayer back = join(helper, profile);
        step(() -> {
            check(!ArenaSessions.inGame(back), "encore en partie après la reconnexion");
            check(!ArenaGiant.isGiant(back) && ArenaGiant.setAside(back).isEmpty(), "géant ou objets mis de côté après la reconnexion");
            check(before.equals(inventory(back)), "inventaire de survie différent à la reconnexion :\n" + before + "\n" + inventory(back));
        }, back);
        helper.runAfterDelay(5, () -> step(() -> {
            final String leftovers = arenaLeftovers(back);
            check(leftovers.isEmpty(), "objets d'arène après la reconnexion :" + leftovers);
            check(before.equals(inventory(back)), "inventaire changé après la reconnexion :\n" + before + "\n" + inventory(back));
            enter(helper, back);
            fullHotbar(back);
            rage(back);
            check(ArenaGiant.setAside(back).size() == 2, "seconde Rage : mis de côté " + ArenaGiant.setAside(back));
            check(ArenaSessions.exit(back, true), "seconde sortie refusée");
            check(before.equals(inventory(back)), "inventaire de survie différent après la seconde sortie :\n" + before + "\n" + inventory(back));
            leave(back);
            helper.succeed();
        }, back));
    }

    /**
     * A death during the Rage, an item and the shield set aside: they go with the arena inventory, never given back to
     * the dead nor dropped; after the exit, the survival inventory exactly.
     */
    @GameTest(template = "empty", batch = "sabotage_c_geant_mort", timeoutTicks = 100)
    public static void aGiantsDeathGivesNothingBackAndLosesNothingReal(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final ServerPlayer player = playerAt(helper, profile());
        survival(player);
        final ListTag before = inventory(player);
        enter(helper, player);
        step(() -> {
            fullHotbar(player);
            rage(player);
            check(ArenaGiant.setAside(player).size() == 2, "mis de côté : " + ArenaGiant.setAside(player));
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            check(ArenaDeath.isDead(player), "pas en mort d'arène");
            check(!ArenaGiant.isGiant(player) && ArenaGiant.setAside(player).isEmpty(), "géant ou objets mis de côté après la mort");
        }, player);
        helper.runAfterDelay(5, () -> step(() -> {
            check(ArenaDeath.isDead(player), "réapparu trop tôt : le test ne regarde plus le mort");
            final String leftovers = arenaLeftovers(player);
            check(leftovers.isEmpty(), "objets mis de côté rendus au mort ou tombés :" + leftovers);
            check(ArenaSessions.exit(player, true), "sortie refusée");
            check(before.equals(inventory(player)), "inventaire de survie différent après une mort en géant :\n" + before + "\n" + inventory(player));
            leave(player);
            helper.succeed();
        }, player));
    }

    /**
     * The bat and the Rage together (the bat sets the hand aside, the giant the shield), then the exit: the survival
     * inventory exactly, no bat anywhere, then or a few ticks later.
     */
    @GameTest(template = "empty", batch = "sabotage_c_batte_geant_sortie", timeoutTicks = 100)
    public static void aBatAndARageAtTheExitLeaveNothing(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final ServerPlayer player = playerAt(helper, profile());
        survival(player);
        final ListTag before = inventory(player);
        enter(helper, player);
        step(() -> {
            fullHotbar(player);
            check(ArenaBat.give(player), "batte refusée");
            check(!ArenaBat.setAside(player).isEmpty(), "rien mis de côté par la batte");
            rage(player);
            check(!ArenaGiant.setAside(player).isEmpty(), "rien mis de côté par le géant");
            check(ArenaSessions.exit(player, true), "sortie refusée");
            check(before.equals(inventory(player)), "inventaire de survie différent :\n" + before + "\n" + inventory(player));
            check(!ArenaBat.carries(player), "batte encore portée dehors");
        }, player);
        helper.runAfterDelay(25, () -> step(() -> {
            final String leftovers = arenaLeftovers(player);
            check(leftovers.isEmpty(), "objets d'arène ou batte dehors :" + leftovers);
            check(before.equals(inventory(player)), "inventaire changé après la sortie :\n" + before + "\n" + inventory(player));
            leave(player);
            helper.succeed();
        }, player));
    }

    /** How many of {@code item} the player carries, plus those lying within 16 blocks. */
    private static int carriedOrAround(final ServerPlayer player, final Item item)
    {
        int count = player.getInventory().countItem(item) + (player.containerMenu.getCarried().is(item) ? player.containerMenu.getCarried().getCount() : 0);
        for (final ItemEntity entity : around(player))
        {
            if (entity.getItem().is(item))
            {
                count += entity.getItem().getCount();
            }
        }
        return count;
    }

    /**
     * Items within 16 blocks, from every entity the level knows: a lookup by box misses those of a chunk whose entities
     * are not shown yet, and a test player keeps no chunk loaded.
     */
    private static List<ItemEntity> around(final ServerPlayer player)
    {
        final List<ItemEntity> found = new java.util.ArrayList<>();
        for (final net.minecraft.world.entity.Entity entity : player.serverLevel().getAllEntities())
        {
            if (entity instanceof ItemEntity item && item.isAlive() && item.distanceToSqr(player) < 16 * 16)
            {
                found.add(item);
            }
        }
        return found;
    }

    /**
     * A full arena inventory: the item the bat chases from its slot, and the item it set aside when it breaks with its
     * slot taken, both end at the player's feet rather than nowhere.
     */
    @GameTest(template = "empty", batch = "sabotage_c_batte_inventaire_plein", timeoutTicks = 200)
    public static void aFullInventoryLosesNothingToTheBat(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final ServerPlayer player = playerAt(helper, profile());
        survival(player);
        enter(helper, player);
        // What falls at its feet must be seen by the lookups: a test player keeps no chunk loaded (no client)
        final net.minecraft.server.level.ServerLevel level = player.serverLevel();
        final net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(player.blockPosition());
        ArenaPickupTests.whenLoaded(helper, level, player.blockPosition(), 200, () -> bothSetAsides(helper, player, level, chunk));
    }

    /** What happened to the diamond swords of the level during {@link #bothSetAsides}, while it is not null. */
    private static volatile List<String> swordTrail;
    private static boolean trailing;

    /** Each diamond sword that joins or leaves a level, with where and why, for the rare failure's message. */
    private static synchronized void trailSwords()
    {
        if (trailing)
        {
            return;
        }
        trailing = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
          net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, event -> {
              final List<String> trail = swordTrail;
              if (trail != null && !event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && item.getItem().is(Items.DIAMOND_SWORD))
              {
                  trail.add("arrive " + item.position() + (event.isCanceled() ? " ANNULÉE" : ""));
              }
          });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent.class, event -> {
            final List<String> trail = swordTrail;
            if (trail != null && !event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && item.getItem().is(Items.DIAMOND_SWORD))
            {
                final StringBuilder where = new StringBuilder();
                for (final StackTraceElement frame : Thread.currentThread().getStackTrace())
                {
                    final String c = frame.getClassName();
                    if (!c.startsWith("java.") && !c.startsWith("net.neoforged.bus") && !c.contains("SabotageCArenaTests") && where.length() < 600)
                    {
                        where.append(' ').append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(frame.getMethodName());
                    }
                }
                trail.add("part " + item.position() + " " + item.getRemovalReason() + " compte " + item.getItem().getCount() + " par" + where);
            }
        });
    }

    private static void bothSetAsides(final GameTestHelper helper, final ServerPlayer player, final net.minecraft.server.level.ServerLevel level,
      final net.minecraft.world.level.ChunkPos chunk)
    {
        trailSwords();
        swordTrail = new java.util.concurrent.CopyOnWriteArrayList<>();
        final Runnable dropped = () -> {
            swordTrail = null;
            around(player).forEach(ItemEntity::discard);
        };
        stepClean(dropped, () -> {
            fullHotbar(player);
            for (int i = ARENA.size(); i < 36; i++)
            {
                player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            }
            check(ArenaBat.give(player), "batte refusée");
            check(player.getInventory().countItem(Items.DIAMOND_SWORD) == 0 && ArenaBat.setAside(player).is(Items.DIAMOND_SWORD), "l'épée n'est pas mise de côté");
            // The bat gone from everywhere, its slot taken: the bat comes back there and chases the flint
            player.getInventory().setItem(ArenaBat.slot(player), new ItemStack(Items.FLINT));
            check(ArenaBat.give(player), "batte refusée la seconde fois");
            check(carriedOrAround(player, Items.FLINT) == 1, "silex chassé par la batte perdu : " + carriedOrAround(player, Items.FLINT));
            // The bat in hand on the cursor, its slot taken, nowhere to put the sword: it breaks
            final int slot = ArenaBat.slot(player);
            player.containerMenu.setCarried(player.getInventory().getItem(slot));
            player.getInventory().setItem(slot, new ItemStack(Items.GLOWSTONE_DUST));
            ArenaBat.expireIn(player, 0);
        }, player);
        helper.runAfterDelay(3, () -> stepClean(dropped, () -> {
            check(!ArenaBat.carries(player), "batte pas cassée");
            check(carriedOrAround(player, Items.DIAMOND_SWORD) == 1, "épée mise de côté perdue : " + carriedOrAround(player, Items.DIAMOND_SWORD)
              + swordReport(player, level) + " trajet : " + swordTrail);
            check(carriedOrAround(player, Items.GLOWSTONE_DUST) == 1, "objet de la case perdu");
            swordTrail = null;
            around(player).forEach(ItemEntity::discard);
            level.setChunkForced(chunk.x, chunk.z, false);
            out(player);
            helper.succeed();
        }, player));
    }

    /** Where every diamond sword of the level is, and the player's state: the failure is rare, its message must say why. */
    private static String swordReport(final ServerPlayer player, final net.minecraft.server.level.ServerLevel level)
    {
        final StringBuilder report = new StringBuilder(" (joueur ").append(player.position()).append(" en partie ").append(ArenaSessions.inGame(player))
          .append(", tique ").append(level.isPositionEntityTicking(player.blockPosition())).append(", curseur ").append(player.containerMenu.getCarried())
          .append(", mort ").append(fr.kodistan.interregne.arena.ArenaDeath.isDead(player)).append(", main gauche ").append(player.getOffhandItem()).append(", épées du niveau :");
        for (final net.minecraft.world.entity.Entity entity : level.getAllEntities())
        {
            if (entity instanceof ItemEntity item && item.getItem().is(Items.DIAMOND_SWORD))
            {
                report.append(' ').append(item.position()).append(item.isAlive() ? "" : " morte");
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (player.getInventory().getItem(i).is(Items.GLOWSTONE_DUST) || player.getInventory().getItem(i).isEmpty())
            {
                report.append(", case ").append(i).append(' ').append(player.getInventory().getItem(i));
            }
        }
        return report.append(')').toString();
    }

    /**
     * The bat carried at a log-out, then a log-in under the same UUID: no bat, nothing set aside, the survival inventory
     * exactly; a bat can be carried again in the next game.
     */
    @GameTest(template = "empty", batch = "sabotage_c_batte_reconnexion", timeoutTicks = 200)
    public static void aBatCarriedAtALogoutIsGoneAtTheLogin(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final GameProfile profile = profile();
        final ServerPlayer player = playerAt(helper, profile);
        survival(player);
        final ListTag before = inventory(player);
        enter(helper, player);
        step(() -> {
            fullHotbar(player);
            check(ArenaBat.give(player), "batte refusée");
        }, player);
        leave(player);
        final ServerPlayer back = join(helper, profile);
        helper.runAfterDelay(25, () -> step(() -> {
            check(!ArenaBat.carries(back) && ArenaBat.setAside(back).isEmpty(), "batte encore portée après la reconnexion");
            final String leftovers = arenaLeftovers(back);
            check(leftovers.isEmpty(), "objets d'arène ou batte après la reconnexion :" + leftovers);
            check(before.equals(inventory(back)), "inventaire de survie différent à la reconnexion :\n" + before + "\n" + inventory(back));
            enter(helper, back);
            check(ArenaBat.give(back), "batte refusée dans la partie suivante");
            check(ArenaSessions.exit(back, true), "sortie refusée");
            check(before.equals(inventory(back)), "inventaire de survie différent après la partie suivante :\n" + before + "\n" + inventory(back));
            leave(back);
            helper.succeed();
        }, back));
    }

    /**
     * The giant's packets twice in one tick and a tick apart: one sweep, one charge, one hammer, the second of each
     * refused (no free second blow); after the breath, the giant strikes again normally.
     */
    @GameTest(template = "empty", batch = "sabotage_c_geant_double_paquet", timeoutTicks = 200)
    public static void theGiantsPacketsSentTwiceStrikeOnce(final GameTestHelper helper)
    {
        openPlain(helper);
        ArenaCamps.setResolver(p -> null);
        final ServerPlayer player = playerAt(helper, profile());
        enter(helper, player);
        step(() -> {
            player.getInventory().clearContent();
            rage(player);
            check(ArenaGiant.sweep(player), "premier balayage refusé");
            check(!ArenaGiant.sweep(player), "second balayage du même tick accepté");
            check(ArenaGiant.chargeStart(player), "charge refusée");
            check(!ArenaGiant.chargeStart(player), "seconde charge du même tick acceptée");
            check(ArenaGiant.chargeForTest(player, ArenaGiant.chargeTicks()), "charge pleine refusée");
            check(ArenaGiant.release(player), "marteau refusé après une charge pleine");
            check(!ArenaGiant.release(player), "second marteau du même tick : coup gratuit");
        }, player);
        helper.runAfterDelay(1, () -> step(() -> {
            check(!ArenaGiant.sweep(player), "balayage accepté un tick plus tard, pendant le souffle");
            check(!ArenaGiant.release(player), "marteau accepté un tick plus tard sans charge");
            check(!ArenaGiant.chargeStart(player), "charge acceptée pendant le souffle");
        }, player));
        helper.runAfterDelay(60, () -> step(() -> {
            check(ArenaGiant.breathLeft(player) == 0, "encore essoufflé après 3 s");
            check(ArenaGiant.sweep(player), "plus de balayage possible après le souffle");
            ArenaSessions.exit(player, true);
            leave(player);
            helper.succeed();
        }, player));
    }
}
