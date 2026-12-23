package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BoardActionPayload;
import fr.kodistan.interregne.cite.eglise.EgliseBlocks;
import fr.kodistan.interregne.cite.eglise.GroupBoardData;
import fr.kodistan.interregne.cite.eglise.GroupBoardService;
import fr.kodistan.interregne.cite.eglise.GroupPosts;
import fr.kodistan.interregne.cite.eglise.PortalActionPayload;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The portal hall and the group board on a real server ({@code ./gradlew runGameTestServer}): a closed dungeon puts
 * players in a line and an opening one empties it in order, an open portal takes you through at once, a missing
 * dimension sends nobody into the void, the keeper's window is checked against his reach; the board keeps one
 * announcement per player, lets them expire, and only answers a player who stands at a real board. The arena portal
 * has its own tests, with real players in a real arena: {@link PortalArenaTests}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EgliseTests
{
    private static final BlockPos KEEPER = new BlockPos(2, 1, 2);

    private EgliseTests()
    {
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name)
    {
        final ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("eglise-" + name).getBytes()), "eglise-" + name));
        final BlockPos at = helper.absolutePos(KEEPER.east(2));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        PortalService.QUEUES.leave(p.getUUID());
        return p;
    }

    private static PortalConfig.Destination overworld()
    {
        return new PortalConfig.Destination(ResourceLocation.parse("minecraft:overworld"), 1.5, 70, -2.5, 90f);
    }

    private static void config(final Map<String, PortalConfig.Entry> entries)
    {
        PortalConfig.put(entries);
    }

    private static void reset()
    {
        config(Map.of());
        PortalService.QUEUES.clear();
    }

    /** Donjon 1 « en préparation » (sa dimension, pas encore posé) : le seul cas où un portail inscrit dans une file. */
    static void donjon1EnPreparation(final MinecraftServer server)
    {
        final DonjonInstances.Instance instance = DonjonInstances.all().get(0);
        PortalConfig.put(Map.of(instance.id(), new PortalConfig.Entry("Donjon test", instance.arrival())));
        DonjonInstances.markPosed(server, instance, false);
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(EgliseTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void expect(final GameTestHelper helper, final Object expected, final Object actual, final String what)
    {
        if (!expected.equals(actual))
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static final PortalDefs.Def DONJON_1 = PortalDefs.byId("donjon_1");
    private static final PortalDefs.Def DONJON_2 = PortalDefs.byId("donjon_2");
    private static final String D1 = "donjon_1";
    private static final String D2 = "donjon_2";

    private static PortalStatePayload.Row row(final ServerPlayer player, final PortalDefs.Def def)
    {
        return PortalService.state(player, -1, "", true).rows().stream().filter(r -> r.index() == def.index()).findFirst().orElseThrow();
    }

    // --- the lines -------------------------------------------------------------------------------------------------

    /** A dungeon with no destination yet (the Tour des Souffles) never opens: it says so and puts nobody in a line. */
    @GameTest(template = "empty")
    public static void aPortalWithNoDestinationRefusesAndQueuesNobody(final GameTestHelper helper)
    {
        try
        {
            config(Map.of());
            final ServerPlayer p = player(helper, "pas-ouvert");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Result r = PortalService.use(p, DONJON_1, true, null, (who, level, d) -> moved.add(who.getUUID()));
            expect(helper, false, r.ok(), "the refusal");
            expect(helper, 0, moved.size(), "nobody is sent through");
            expect(helper, 0, PortalService.QUEUES.size(D1), "no line for a dungeon that has no destination");
            final PortalStatePayload.Row dungeon = row(p, DONJON_1);
            expect(helper, PortalStatePayload.SOON, dungeon.status(), "the window shows it as soon");
            expect(helper, r.message(), dungeon.why(), "with the server's sentence");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aLineIsReleasedInOrderOnceItsDungeonOpens(final GameTestHelper helper)
    {
        try
        {
            config(Map.of());
            final ServerPlayer first = player(helper, "file-1");
            final ServerPlayer second = player(helper, "file-2");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Mover mover = (p, level, d) -> moved.add(p.getUUID());
            final long now = helper.getLevel().getGameTime();
            PortalService.QUEUES.join(D1, first.getUUID(), now);
            PortalService.QUEUES.join(D2, second.getUUID(), now);

            // Nothing happens while the destination stays empty, even when the lines are checked
            final Map<UUID, ServerPlayer> online = new HashMap<>();
            online.put(first.getUUID(), first);
            online.put(second.getUUID(), second);
            expect(helper, 0, PortalService.release(helper.getLevel().getServer(), online::get, mover), "players released with no destination");

            // The destination of the first dungeon appears: its line empties
            config(Map.of(D1, new PortalConfig.Entry("Donjon test", overworld())));
            expect(helper, 1, PortalService.release(helper.getLevel().getServer(), online::get, mover), "players released once the dungeon is open");
            expect(helper, List.of(first.getUUID()), moved, "who was sent");
            expect(helper, 0, PortalService.QUEUES.size(D1), "the line is empty afterwards");
            expect(helper, 1, PortalService.QUEUES.size(D2), "the other line is untouched");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anOpenPortalTakesYouThroughAtOnceAndLeavesTheLine(final GameTestHelper helper)
    {
        try
        {
            config(Map.of());
            final ServerPlayer p = player(helper, "ouvert");
            final List<String> moves = new ArrayList<>();
            final PortalService.Mover mover = (who, level, d) -> moves.add(d.dimension() + "@" + d.x() + "," + d.y() + "," + d.z() + "/" + d.yaw());
            PortalService.QUEUES.join(D2, p.getUUID(), helper.getLevel().getGameTime());
            expect(helper, 1, PortalService.QUEUES.size(D2), "waiting in another line");
            config(Map.of(D1, new PortalConfig.Entry("Donjon test", overworld())));
            final PortalService.Result result = PortalService.use(p, DONJON_1, false, null, mover);
            expect(helper, true, result.ok(), "going through");
            expect(helper, List.of("minecraft:overworld@1.5,70.0,-2.5/90.0"), moves, "where the player was put");
            expect(helper, 0, PortalService.QUEUES.size(D2), "going through leaves the other line");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aMissingDimensionSendsNobodyIntoTheVoid(final GameTestHelper helper)
    {
        try
        {
            config(Map.of(D1, new PortalConfig.Entry(null, new PortalConfig.Destination(ResourceLocation.parse("interregne:nulle_part"), 0, 70, 0, 0))));
            final ServerPlayer p = player(helper, "vide");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Result result = PortalService.use(p, DONJON_1, true, null, (who, level, d) -> moved.add(who.getUUID()));
            expect(helper, false, result.ok(), "the refusal");
            expect(helper, 0, moved.size(), "players moved");
            expect(helper, 0, PortalService.QUEUES.size(D1), "a broken portal does not queue either");
            expect(helper, false, PortalService.active(helper.getLevel().getServer(), DONJON_1), "such a portal is not active");
            final PortalStatePayload.Row dungeon = row(p, DONJON_1);
            expect(helper, PortalStatePayload.UNAVAILABLE, dungeon.status(), "the window shows it unavailable, not soon");
            expect(helper, result.message(), dungeon.why(), "with the server's refusal");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theKeepersWindowIsCheckedAgainstHisReach(final GameTestHelper helper)
    {
        try
        {
            donjon1EnPreparation(helper.getLevel().getServer());
            final ShopkeeperEntity keeper = ShopEntities.VENDEUR.get().create(helper.getLevel());
            keeper.setVendor(PortalService.KEEPER);
            final BlockPos at = helper.absolutePos(KEEPER);
            keeper.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            helper.getLevel().addFreshEntity(keeper);

            final ServerPlayer near = player(helper, "proche");
            final ServerPlayer far = player(helper, "loin");
            expect(helper, false, ShopBehaviour.of(PortalService.KEEPER) == ShopBehaviour.NONE, "the keeper has his own behaviour, not a shop's");
            expect(helper, true, ShopBehaviour.of(PortalService.KEEPER).interact(near, keeper), "a click on the keeper opens the portal list, not a shop");
            far.moveTo(far.getX() + 40, far.getY(), far.getZ());
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, DONJON_1.index()), from(far));
            expect(helper, 0, PortalService.QUEUES.size(D1), "a player out of reach joins nothing");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, DONJON_1.index()), from(near));
            expect(helper, 1, PortalService.QUEUES.position(D1, near.getUUID()), "a player at the keeper joins");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, 99), from(near));
            expect(helper, 1, PortalService.QUEUES.position(D1, near.getUUID()), "an unknown portal changes nothing");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.ENTER, 8), from(near));
            expect(helper, 0, PortalService.QUEUES.size(D2), "entering a portal not open yet does not queue");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, 3), from(near));
            expect(helper, 1, PortalService.QUEUES.position(D1, near.getUUID()), "a withdrawn arena index (3) changes nothing");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.LEAVE, 0), from(near));
            expect(helper, 0, PortalService.QUEUES.size(D1), "leaving the line");

            expect(helper, 4, PortalService.state(near, keeper.getId(), "", true).rows().size(), "the window lists the four portals");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    // --- the board -----------------------------------------------------------------------------------------------------

    @GameTest(template = "empty")
    public static void theBoardKeepsOneAnnouncementPerPlayerAndLetsItExpire(final GameTestHelper helper)
    {
        final ServerPlayer p = player(helper, "tableau");
        final GroupBoardData data = GroupBoardData.get(helper.getLevel().getServer());
        data.posts().withdraw(p.getUUID());
        try
        {
            expect(helper, true, GroupBoardService.post(p, false, 3, "  Cherche   soigneur  ").ok(), "a first announcement");
            expect(helper, "Cherche soigneur", data.posts().of(p.getUUID()).note(), "the note is cleaned");
            expect(helper, true, GroupBoardService.post(p, true, 2, "").ok(), "a second one replaces the first");
            expect(helper, true, data.posts().of(p.getUUID()).dungeon(), "it is the new one");
            expect(helper, false, GroupBoardService.post(p, true, 9, "").ok(), "there is no dungeon 9");
            expect(helper, 2, data.posts().of(p.getUUID()).target(), "the refused one changes nothing");
            final BlockPos pos = BlockPos.ZERO;
            expect(helper, 1, GroupBoardService.state(p, pos, "", true).posts().stream().filter(r -> r.mine()).count() > 0 ? 1 : 0, "my announcement shows as mine");

            // Twenty minutes later it has gone, from the list and from the stored data
            final long now = helper.getLevel().getServer().overworld().getGameTime();
            data.posts().withdraw(p.getUUID());
            data.posts().post(new GroupPosts.Post(p.getUUID(), p.getGameProfile().getName(), false, 1, "", now - GroupPosts.LIFETIME + 5), now - GroupPosts.LIFETIME + 5);
            expect(helper, 1L, GroupBoardService.state(p, pos, "", true).posts().stream().filter(r -> r.mine()).count(), "still there just before the end");
            helper.runAfterDelay(10, () -> {
                expect(helper, 0L, GroupBoardService.state(p, pos, "", true).posts().stream().filter(r -> r.mine()).count(), "gone after twenty minutes");
                expect(helper, true, GroupBoardService.withdraw(p).ok() == false, "nothing left to withdraw");
                helper.succeed();
            });
        }
        finally
        {
            helper.runAfterDelay(12, () -> data.posts().withdraw(p.getUUID()));
        }
    }

    @GameTest(template = "empty")
    public static void theBoardOnlyAnswersAPlayerAtARealBoard(final GameTestHelper helper)
    {
        final ServerPlayer near = player(helper, "tableau-proche");
        final ServerPlayer far = player(helper, "tableau-loin");
        far.moveTo(far.getX() + 40, far.getY(), far.getZ());
        final GroupBoardData data = GroupBoardData.get(helper.getLevel().getServer());
        data.posts().withdraw(near.getUUID());
        data.posts().withdraw(far.getUUID());
        final BlockPos board = new BlockPos(3, 2, 1);
        helper.setBlock(board, EgliseBlocks.TABLEAU.get().defaultBlockState());
        helper.setBlock(board.east(), Blocks.STONE.defaultBlockState());
        final BlockPos abs = helper.absolutePos(board);
        final BlockPos stone = helper.absolutePos(board.east());

        GroupBoardService.onAction(new BoardActionPayload(abs, BoardActionPayload.POST, false, 1, "loin"), from(far));
        expect(helper, false, data.posts().of(far.getUUID()) != null, "a player out of reach posts nothing");
        GroupBoardService.onAction(new BoardActionPayload(stone, BoardActionPayload.POST, false, 1, "pierre"), from(near));
        expect(helper, false, data.posts().of(near.getUUID()) != null, "a click on something that is not a board posts nothing");
        GroupBoardService.onAction(new BoardActionPayload(abs, BoardActionPayload.POST, true, 3, "§cDonjon 3"), from(near));
        expect(helper, "Donjon 3", data.posts().of(near.getUUID()).note(), "at the board: posted, formatting codes removed");
        GroupBoardService.onAction(new BoardActionPayload(abs, BoardActionPayload.WITHDRAW, false, 0, ""), from(near));
        expect(helper, false, data.posts().of(near.getUUID()) != null, "withdrawn");
        helper.succeed();
    }
}
