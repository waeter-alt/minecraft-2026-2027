package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaStash;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.cite.eglise.EgliseMats;
import fr.kodistan.interregne.cite.eglise.PortalBlock;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalExit;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;

/**
 * The arena portal of the hall with real players in a real arena (Les Portes, opened without placing it): the portal
 * is the entry of /arene rejoindre, the way back is in front of it, out of the portal, facing the hall, and the portal
 * never takes a player straight back in; a closed arena, one being placed, a closing during the game and a logout during
 * the game all bring the player back there; the counter's « Quitter l'arène » follows the rule of /arene quitter.
 * <p>
 * Each test builds its own piece of hall in the 5×5×5 space: a stone floor at y 1, a portal two blocks high at (2, 2, 2)
 * crossed along z (axis X), and, for some, a wall behind it at z 3.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PortalArenaTests
{
    private static final String BATCH = "arene_portail";
    private static final BlockPos PORTAL = new BlockPos(2, 2, 2);
    private static final PortalDefs.Def ARENE = PortalDefs.byId(PortalDefs.ARENA);

    private PortalArenaTests()
    {
    }

    /** The floor and the portal; {@code walled}: a wall right behind it, so only the north side is free. */
    private static BlockPos hall(final GameTestHelper helper, final boolean walled)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
                for (int y = 2; y < 5; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), walled && z >= 3 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        helper.setBlock(PORTAL, EgliseMats.portal(ARENE.index(), Direction.Axis.X));
        helper.setBlock(PORTAL.above(), EgliseMats.portal(ARENE.index(), Direction.Axis.X));
        return helper.absolutePos(PORTAL);
    }

    /** A real player standing in the portal block, {@code dz} from its middle along z (negative: the north half), facing {@code yaw}. */
    private static ServerPlayer inPortal(final GameTestHelper helper, final double dz, final float yaw)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos at = helper.absolutePos(PORTAL);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5 + dz, yaw, 0);
        return player;
    }

    /** Where the way back must be: the block two north of the portal, on the floor, facing north (the hall). */
    private static Vec3 front(final GameTestHelper helper)
    {
        final BlockPos at = helper.absolutePos(PORTAL.north(2));
        return new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    private static void expectBackInFront(final GameTestHelper helper, final ServerPlayer player, final String what)
    {
        helper.assertTrue(player.level().dimension() == Level.OVERWORLD, what + " : pas revenu dans l'Overworld mais dans " + player.level().dimension().location());
        helper.assertTrue(player.position().distanceTo(front(helper)) < 0.01, what + " : revenu en " + player.position() + " au lieu de " + front(helper));
        helper.assertFalse(player.level().getBlockState(player.blockPosition()).getBlock() instanceof PortalBlock, what + " : revenu dans le portail");
        helper.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(player.getYRot() - 180f)) < 0.01, what + " : pas tourné vers la salle (" + player.getYRot() + ")");
    }

    private static CompoundTag returnTag(final Player player)
    {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ArenaSessions.RETURN);
    }

    private static void enteredByThePortal(final GameTestHelper helper, final ServerPlayer player, final PortalService.Result result)
    {
        helper.assertTrue(result.ok(), "entrée par le portail refusée : " + result.message());
        helper.assertTrue(ArenaSessions.inGame(player) && ArenaDimensions.isArena(player.level()), "pas dans l'arène après le portail");
        player.hasChangedDimension();
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The porter's menu (no portal block): a player standing on the stairs in front of the counter gets a way back where he
     * stands, instead of « pas de sortie sûre » (j4-arene, 110-111: the hall's floor there is stone brick stairs).
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void aPlayerOnStairsBeforeThePorterHasAWayBack(final GameTestHelper helper)
    {
        final BlockPos floor = new BlockPos(1, 1, 1);
        helper.setBlock(floor, Blocks.STONE_BRICK_STAIRS.defaultBlockState());
        helper.setBlock(floor.above(), Blocks.AIR.defaultBlockState());
        helper.setBlock(floor.above(2), Blocks.AIR.defaultBlockState());
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos at = helper.absolutePos(floor.above());
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(fr.kodistan.interregne.cite.eglise.PortalExit.standing(player) != null, "debout sur un escalier devant le portier : pas de sortie sûre");
        // On its low step, inside the stair's block
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY() - 0.5, at.getZ() + 0.8, 0, 0);
        helper.assertTrue(fr.kodistan.interregne.cite.eglise.PortalExit.standing(player) != null, "sur la marche basse d'un escalier : pas de sortie sûre");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void thePortalLeadsInAndBackInFrontOfItNeverStraightBackIn(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, false);
        final ServerPlayer player = inPortal(helper, -0.3, 0f);
        player.getInventory().setItem(3, new ItemStack(Items.EMERALD, 7));

        PortalService.walkedIn(player, ARENE, portal);
        helper.assertTrue(ArenaSessions.inGame(player) && ArenaDimensions.isArena(player.level()), "marcher dans le portail n'entre pas dans l'arène");
        player.hasChangedDimension();
        final CompoundTag back = returnTag(player);
        final Vec3 front = front(helper);
        helper.assertTrue(new Vec3(back.getDouble("X"), back.getDouble("Y"), back.getDouble("Z")).distanceTo(front) < 0.01,
          "position de retour " + back + " au lieu de " + front);
        helper.assertTrue("minecraft:overworld".equals(back.getString("Dimension")), "retour hors de l'Overworld : " + back);
        try
        {
            final CompoundTag stash = ArenaStash.read(player.server, player.getUUID());
            helper.assertTrue(ArenaStash.departure(stash).equals(back), "la réserve et le retour ne disent pas le même point : " + ArenaStash.departure(stash) + " / " + back);
        }
        catch (final java.io.IOException e)
        {
            helper.fail("réserve illisible : " + e);
        }

        // Double click: still one game
        final PortalService.Result again = PortalService.use(player, ARENE, true, portal);
        helper.assertFalse(again.ok(), "un second clic est accepté : " + again.message());

        helper.assertTrue(ArenaSessions.leave(player) == null, "sortie refusée");
        expectBackInFront(helper, player, "sortie");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 7, "inventaire non rendu");

        // Right back at the portal: no entry, even by clicking it
        final PortalService.Result soon = PortalService.use(player, ARENE, true, portal);
        helper.assertTrue(PortalService.JUST_BACK.equals(soon.message()), "le portail reprend aussitôt : " + soon.message());
        helper.assertFalse(ArenaSessions.inGame(player), "rentré aussitôt");

        helper.runAfterDelay(PortalService.RETURN_GRACE + 2, () -> {
            final ServerPlayer same = player;
            same.teleportTo(helper.getLevel(), portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.2, 0, 0);
            enteredByThePortal(helper, same, PortalService.use(same, ARENE, true, portal));
            helper.assertTrue(ArenaSessions.leave(same) == null, "seconde sortie refusée");
            ArenaSessionTests.leave(same);
            helper.succeed();
        });
    }

    /**
     * A1: the server puts a walking player back at the walked position once the portal's block has answered, so the entry
     * must come after. The same order here: the block touched, then the position set as {@code handleMovePlayer} does.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void walkingThroughLandsInTheStartingRoomAndStaysThere(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, false);
        final ServerPlayer player = inPortal(helper, -0.3, 0f);
        final Vec3 walked = player.position();
        helper.getLevel().getBlockState(portal).entityInside(helper.getLevel(), portal, player);
        player.absMoveTo(walked.x, walked.y, walked.z, 0, 0);
        helper.assertFalse(ArenaSessions.inGame(player), "entré pendant le déplacement : le serveur remettrait l'ancienne position");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(ArenaSessions.inGame(player) && ArenaDimensions.isArena(player.level()), "marcher dans le portail n'entre pas dans l'arène");
            helper.assertTrue(player.position().distanceTo(walked) > 1, "resté aux coordonnées du portail : " + player.position());
            player.hasChangedDimension();
            helper.assertTrue(ArenaSessions.leave(player) == null, "sortie refusée");
            ArenaSessionTests.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void backwardsFromTheWalledSideTwoAtOnceAndOffTheBoat(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, true);
        // Walking in backwards from the south: the side of the position counts, not the facing; the wall sends it north
        final CompoundTag exit = PortalExit.inFront(helper.getLevel(), portal, new Vec3(portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.8));
        helper.assertTrue(exit != null, "aucune sortie trouvée devant un portail adossé à un mur");
        helper.assertTrue(new Vec3(exit.getDouble("X"), exit.getDouble("Y"), exit.getDouble("Z")).distanceTo(front(helper)) < 0.01, "sortie " + exit);
        helper.assertTrue(exit.getFloat("Yaw") == 180f, "pas tourné vers la salle : " + exit.getFloat("Yaw"));
        helper.assertTrue(PortalExit.inFront(helper.getLevel(), portal.north(), Vec3.ZERO) == null, "un bloc qui n'est pas un portail donne une sortie");

        // Two players the same tick, one of them on a boat
        final ServerPlayer walker = inPortal(helper, 0.3, 180f);
        final ServerPlayer sailor = inPortal(helper, -0.3, 0f);
        final Boat boat = EntityType.BOAT.create(helper.getLevel());
        boat.moveTo(sailor.getX(), sailor.getY(), sailor.getZ());
        helper.getLevel().addFreshEntity(boat);
        helper.assertTrue(sailor.startRiding(boat, true), "pas monté dans le bateau");
        enteredByThePortal(helper, walker, PortalService.use(walker, ARENE, false, portal));
        enteredByThePortal(helper, sailor, PortalService.use(sailor, ARENE, false, portal));
        helper.assertFalse(sailor.isPassenger(), "toujours dans le bateau");
        helper.assertTrue(boat.isAlive() && boat.level() == helper.getLevel(), "le bateau n'est pas resté devant le portail");
        helper.assertTrue(ArenaSessions.leave(walker) == null && ArenaSessions.leave(sailor) == null, "sorties refusées");
        expectBackInFront(helper, walker, "sortie du premier");
        expectBackInFront(helper, sailor, "sortie du second");

        // Creative: walking through never pulls a builder in, a click does
        final ServerPlayer builder = inPortal(helper, -0.3, 0f);
        builder.setGameMode(GameType.CREATIVE);
        PortalService.walkedIn(builder, ARENE, portal);
        helper.assertFalse(ArenaSessions.inGame(builder), "un joueur créatif est entré en traversant le portail");
        enteredByThePortal(helper, builder, PortalService.use(builder, ARENE, true, portal));
        helper.assertTrue(ArenaSessions.leave(builder) == null, "sortie du créatif refusée");
        helper.assertTrue(builder.gameMode.getGameModeForPlayer() == GameType.CREATIVE, "mode créatif non rendu");

        boat.discard();
        ArenaSessionTests.leave(walker);
        ArenaSessionTests.leave(sailor);
        ArenaSessionTests.leave(builder);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void theCountersLeaveButtonFollowsTheRuleOfAreneQuitter(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        ArenaSessionTests.enter(helper, player);
        helper.assertTrue(ArenaLoadout.payload(player, ArenaKitsPayload.Context.RESPAWN).leaveTicks() == -1, "le menu de réapparition propose de sortir");
        helper.assertTrue(ArenaLoadout.payload(player, ArenaKitsPayload.Context.VENDOR).leaveTicks() == 0, "le guichet ne propose pas de sortir");
        final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.moveTo(player.getX(), player.getY(), player.getZ());
        // The first seconds in the arena, a player takes no hit
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(player.hurt(player.damageSources().mobAttack(zombie), 1), "le coup n'a pas porté");
            final int locked = ArenaLoadout.payload(player, ArenaKitsPayload.Context.VENDOR).leaveTicks();
            helper.assertTrue(locked > 0, "le bouton n'est pas grisé après un coup");
            ArenaKitParts.onLeave(new ArenaLeavePayload(), from(player));
            helper.assertTrue(ArenaSessions.inGame(player), "sorti par le bouton juste après un coup");
            zombie.discard();
            helper.runAfterDelay(locked + 2, () -> {
                helper.assertTrue(ArenaLoadout.payload(player, ArenaKitsPayload.Context.VENDOR).leaveTicks() == 0, "toujours grisé après le délai");
                ArenaKitParts.onLeave(new ArenaLeavePayload(), from(player));
                helper.assertFalse(ArenaSessions.inGame(player), "le bouton ne fait pas sortir");
                helper.assertFalse(ArenaDimensions.isArena(player.level()), "toujours dans l'arène");
                ArenaSessionTests.leave(player);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aLogoutDuringTheGameComesBackInFrontOfThePortalAtLogin(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, false);
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        player.teleportTo(helper.getLevel(), portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.2, 0, 0);
        enteredByThePortal(helper, player, PortalService.use(player, ARENE, false, portal));
        ArenaSessionTests.leave(player);

        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        expectBackInFront(helper, back, "reconnexion");
        helper.assertFalse(ArenaSessions.inGame(back), "toujours en partie après la reconnexion");
        PortalService.walkedIn(back, ARENE, portal);
        helper.assertFalse(ArenaSessions.inGame(back), "le portail reprend le joueur à peine reconnecté");
        ArenaSessionTests.leave(back);
        helper.succeed();
    }

    /** Closing by an admin, players inside: back in front of the portal, and the portal says it is closed. */
    @GameTest(template = "empty", batch = "arene_portail_fermee")
    public static void aClosingDuringTheGameSendsHomeAndThePortalSaysClosed(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, false);
        final ServerPlayer player = inPortal(helper, -0.3, 0f);
        enteredByThePortal(helper, player, PortalService.use(player, ARENE, false, portal));
        try
        {
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
            ArenaRuntime.apply(server);
            helper.assertTrue(ArenaRuntime.status() == ArenaRuntime.Status.CLOSED, "statut " + ArenaRuntime.status());
            helper.assertFalse(ArenaSessions.inGame(player), "toujours en partie dans l'arène fermée");
            expectBackInFront(helper, player, "fermeture");

            final ServerPlayer late = inPortal(helper, -0.3, 0f);
            final PortalService.Result closed = PortalService.use(late, ARENE, false, portal);
            helper.assertTrue("L'arène est fermée par un intendant.".equals(closed.message()) && !closed.ok(), "réponse : " + closed.message());
            helper.assertFalse(ArenaSessions.inGame(late), "entré dans l'arène fermée");
            final PortalStatePayload.Row row = PortalService.state(late, -1, "", true).rows().get(0);
            helper.assertTrue(row.status() == PortalStatePayload.CLOSED && row.why().equals(closed.message()), "fenêtre : " + row);
            helper.assertTrue(PortalService.adminView(server).arena().status() == ArenaRuntime.Status.CLOSED, "vue admin");
            ArenaSessionTests.leave(late);
        }
        finally
        {
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
            ArenaRuntime.apply(server);
        }
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    /**
     * Placing the arena again while someone plays: the closing sends them back in front of the portal, the portal says
     * « en préparation » until the arena is placed, then takes players again.
     */
    @GameTest(template = "empty", batch = "arene_portail_pose", timeoutTicks = 1500)
    public static void anArenaBeingPlacedSaysSoAndOpensAfter(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final BlockPos portal = hall(helper, false);
        final ServerPlayer player = inPortal(helper, -0.3, 0f);
        enteredByThePortal(helper, player, PortalService.use(player, ARENE, false, portal));
        final boolean[] done = {false};
        ArenaRuntime.reimport(server, arena, result -> done[0] = true);
        helper.assertTrue(ArenaRuntime.status() == ArenaRuntime.Status.PREPARING, "statut pendant la pose : " + ArenaRuntime.status());
        helper.assertFalse(ArenaSessions.inGame(player), "toujours en partie pendant la pose");
        expectBackInFront(helper, player, "fermeture pour la pose");
        final ServerPlayer late = inPortal(helper, -0.3, 0f);
        final PortalService.Result preparing = PortalService.use(late, ARENE, false, portal);
        helper.assertTrue(preparing.message().startsWith("Arène en préparation") && !preparing.ok(), "réponse : " + preparing.message());
        final PortalStatePayload.Row row = PortalService.state(late, -1, "", true).rows().get(0);
        helper.assertTrue(row.status() == PortalStatePayload.PREPARING && row.name().endsWith(Arenas.get("portes").name()), "fenêtre : " + row);
        helper.assertFalse(ArenaSessions.inGame(late), "entré pendant la pose");
        helper.succeedWhen(() -> {
            helper.assertTrue(done[0] && ArenaRuntime.status() == ArenaRuntime.Status.OPEN, "pose pas finie");
            // The spawns of the file stand on the placed arena now
            final PortalService.Result in = PortalService.use(late, ARENE, false, portal);
            if (!in.ok())
            {
                helper.fail("pas d'entrée après la pose : " + in.message());
            }
            ArenaSessions.leave(late);
            ArenaSessionTests.leave(late);
            ArenaSessionTests.leave(player);
        });
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(PortalArenaTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
