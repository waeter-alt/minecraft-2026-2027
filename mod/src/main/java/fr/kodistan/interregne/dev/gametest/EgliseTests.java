package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BoardActionPayload;
import fr.kodistan.interregne.cite.eglise.EgliseBlocks;
import fr.kodistan.interregne.cite.eglise.GroupBoardData;
import fr.kodistan.interregne.cite.eglise.GroupBoardService;
import fr.kodistan.interregne.cite.eglise.GroupPosts;
import fr.kodistan.interregne.cite.eglise.PortalActionPayload;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import fr.kodistan.interregne.cite.eglise.ArenaDuJour;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The portal hall and the group board on a real server ({@code ./gradlew runGameTestServer}): a closed dungeon puts
 * players in a line and an opening one empties it in order, an open portal takes you through at once, a missing
 * dimension sends nobody into the void, the arena without a destination says it opens soon and signs nobody up, the
 * arena portal follows the day, the keeper's window is checked against his reach; the board keeps one
 * announcement per player, lets them expire, and only answers a player who stands at a real board.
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

    /** Wednesday 2026-12-09, noon in Paris: day 3. */
    private static final Instant WEDNESDAY = LocalDateTime.of(2026, 12, 9, 12, 0).atZone(ArenaDuJour.PARIS).toInstant();
    private static final int     DAY       = 3;

    private static void at(final Instant instant)
    {
        ArenaDuJour.clock(Clock.fixed(instant, ArenaDuJour.PARIS));
    }

    /** The arena entry whose day {@code day} leads to {@code destination}. */
    private static PortalConfig.Entry arena(final int day, final PortalConfig.Destination destination)
    {
        return new PortalConfig.Entry(null, null, Map.of(day, new PortalConfig.Entry("Arène test", destination)));
    }

    private static void reset()
    {
        config(Map.of());
        PortalService.QUEUES.clear();
        ArenaDuJour.clock(null);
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

    private static final PortalDefs.Def ARENE = PortalDefs.byId(PortalDefs.ARENA);
    private static final String LINE = "arene@" + DAY;
    private static final PortalDefs.Def DONJON_1 = PortalDefs.byId("donjon_1");
    private static final PortalDefs.Def DONJON_2 = PortalDefs.byId("donjon_2");
    private static final String D1 = "donjon_1";
    private static final String D2 = "donjon_2";

    private static PortalStatePayload.Row row(final ServerPlayer player, final PortalDefs.Def def)
    {
        return PortalService.state(player, -1, "", true).rows().stream().filter(r -> r.index() == def.index()).findFirst().orElseThrow();
    }

    // --- the lines -------------------------------------------------------------------------------------------------

    @GameTest(template = "empty")
    public static void aClosedPortalQueuesAndAnOpeningOneReleasesInOrder(final GameTestHelper helper)
    {
        try
        {
            at(WEDNESDAY);
            config(Map.of());
            final ServerPlayer first = player(helper, "file-1");
            final ServerPlayer second = player(helper, "file-2");
            final ServerPlayer toggler = player(helper, "file-3");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Mover mover = (p, level, d) -> moved.add(p.getUUID());

            final PortalService.Result r1 = PortalService.use(first, DONJON_1, true, mover);
            PortalService.use(second, DONJON_1, true, mover);
            PortalService.use(toggler, DONJON_1, true, mover);
            expect(helper, true, r1.ok(), "a closed dungeon registers the player");
            expect(helper, 0, moved.size(), "nobody is sent through a closed portal");
            expect(helper, 3, PortalService.QUEUES.size(D1), "people in the line");
            expect(helper, 3, PortalService.QUEUES.position(D1, toggler.getUUID()), "the third player's place");
            PortalService.use(toggler, DONJON_1, true, mover);
            expect(helper, 2, PortalService.QUEUES.size(D1), "a second use leaves the line");
            PortalService.use(second, DONJON_2, false, mover);
            expect(helper, 1, PortalService.QUEUES.size(D1), "signing up elsewhere moves the player");
            expect(helper, 1, PortalService.QUEUES.size(D2), "and puts them in the other line");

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
    public static void theArenaWithoutADestinationSaysSoonAndSignsNobodyUp(final GameTestHelper helper)
    {
        try
        {
            at(WEDNESDAY);
            config(Map.of());
            final ServerPlayer p = player(helper, "bientot");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Mover mover = (who, level, d) -> moved.add(who.getUUID());
            for (final boolean toggle : new boolean[] {true, false, true})
            {
                final PortalService.Result result = PortalService.use(p, ARENE, toggle, mover);
                expect(helper, true, result.ok(), "the arena answers without an error");
                expect(helper, PortalService.ARENA_SOON, result.message(), "what the arena answers");
                expect(helper, 0, PortalService.QUEUES.position(LINE, p.getUUID()), "the player is in no arena line");
            }
            expect(helper, 0, PortalService.QUEUES.size(LINE), "the arena line stays empty");
            expect(helper, true, PortalService.QUEUES.waitingAt(p.getUUID()) == null, "the player waits nowhere");
            expect(helper, 0, moved.size(), "nobody is sent anywhere");
            final PortalStatePayload.Row arena = row(p, ARENE);
            expect(helper, PortalStatePayload.SOON, arena.status(), "the window shows the arena as soon");
            expect(helper, PortalService.ARENA_SOON, arena.why(), "with the same message");
            expect(helper, PortalStatePayload.SOON, row(p, DONJON_1).status(), "a dungeon without a destination is soon too");
            expect(helper, "", row(p, DONJON_1).why(), "but its line is open, so nothing blocks it");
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
            at(WEDNESDAY);
            config(Map.of());
            final ServerPlayer p = player(helper, "ouvert");
            final List<String> moves = new ArrayList<>();
            final PortalService.Mover mover = (who, level, d) -> moves.add(d.dimension() + "@" + d.x() + "," + d.y() + "," + d.z() + "/" + d.yaw());
            PortalService.use(p, DONJON_1, false, mover);
            expect(helper, 1, PortalService.QUEUES.size("donjon_1"), "waiting at the closed dungeon");
            config(Map.of(PortalDefs.ARENA, arena(DAY, overworld())));
            final PortalService.Result result = PortalService.use(p, ARENE, false, mover);
            expect(helper, true, result.ok(), "going through");
            expect(helper, List.of("minecraft:overworld@1.5,70.0,-2.5/90.0"), moves, "where the player was put");
            expect(helper, 0, PortalService.QUEUES.size("donjon_1"), "going through leaves the other line");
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
            at(WEDNESDAY);
            config(Map.of(PortalDefs.ARENA, arena(DAY, new PortalConfig.Destination(ResourceLocation.parse("interregne:nulle_part"), 0, 70, 0, 0))));
            final ServerPlayer p = player(helper, "vide");
            final List<UUID> moved = new ArrayList<>();
            final PortalService.Result result = PortalService.use(p, ARENE, true, (who, level, d) -> moved.add(who.getUUID()));
            expect(helper, false, result.ok(), "the refusal");
            expect(helper, 0, moved.size(), "players moved");
            expect(helper, 0, PortalService.QUEUES.size(LINE), "a broken portal does not queue either");
            expect(helper, false, PortalService.active(helper.getLevel().getServer(), ARENE), "such a portal is not active");
            final PortalStatePayload.Row arena = row(p, ARENE);
            expect(helper, PortalStatePayload.UNAVAILABLE, arena.status(), "the window shows it unavailable, not soon");
            expect(helper, result.message(), arena.why(), "with the server's refusal");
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
            at(WEDNESDAY);
            config(Map.of());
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
            expect(helper, 0, PortalService.QUEUES.size(D2), "entering a closed portal does not queue: the window says to sign up");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, 3), from(near));
            expect(helper, 1, PortalService.QUEUES.position(D1, near.getUUID()), "a withdrawn arena index (3) changes nothing");
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.LEAVE, 0), from(near));
            expect(helper, 0, PortalService.QUEUES.size(D1), "leaving the line");

            // The arena without a destination: neither joining nor entering from the window signs up
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.JOIN, ARENE.index()), from(near));
            PortalService.onAction(new PortalActionPayload(keeper.getId(), PortalActionPayload.ENTER, ARENE.index()), from(near));
            expect(helper, 0, PortalService.QUEUES.position(LINE, near.getUUID()), "the window does not sign up for the arena");
            expect(helper, 0, PortalService.QUEUES.size(LINE), "the arena line stays empty");
            expect(helper, 4, PortalService.state(near, keeper.getId(), "", true).rows().size(), "the window lists the four portals");
        }
        finally
        {
            reset();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theArenaFollowsTheDayAndItsLineNeverLeavesForTheNextDaysArena(final GameTestHelper helper)
    {
        try
        {
            at(WEDNESDAY);
            config(Map.of());
            final ServerPlayer p = player(helper, "minuit");
            final List<String> moves = new ArrayList<>();
            final PortalService.Mover mover = (who, level, d) -> moves.add(who.getGameProfile().getName() + "@" + d.x());
            final Map<UUID, ServerPlayer> online = new HashMap<>();
            online.put(p.getUUID(), p);

            // Wednesday has no destination: the arena says soon and signs nobody up
            final PortalService.Result wednesday = PortalService.use(p, ARENE, true, mover);
            expect(helper, PortalService.ARENA_SOON, wednesday.message(), "Wednesday's answer");
            expect(helper, 0, PortalService.QUEUES.position(LINE, p.getUUID()), "in no Wednesday line");

            // Midnight: Thursday's arena is open, and no line sends anybody there
            final PortalConfig.Destination thursday = new PortalConfig.Destination(ResourceLocation.parse("minecraft:overworld"), 4.5, 70, 4.5, 0f);
            config(Map.of(PortalDefs.ARENA, arena(DAY + 1, thursday)));
            at(LocalDateTime.of(2026, 12, 10, 0, 0, 1).atZone(ArenaDuJour.PARIS).toInstant());
            expect(helper, 0, PortalService.release(helper.getLevel().getServer(), online::get, mover), "players sent at midnight");
            expect(helper, List.of(), moves, "nobody left for Thursday's arena");
            expect(helper, true, PortalService.QUEUES.waitingAt(p.getUUID()) == null, "the player waits nowhere");
            expect(helper, true, PortalService.active(helper.getLevel().getServer(), ARENE), "Thursday's arena is open");

            // Going through on Thursday leads to Thursday's arena, read at that moment
            expect(helper, true, PortalService.use(p, ARENE, false, mover).ok(), "going through on Thursday");
            expect(helper, List.of("eglise-minuit@4.5"), moves, "taken to Thursday's arena");

            // Friday has no destination again: soon, still no line
            at(LocalDateTime.of(2026, 12, 11, 12, 0).atZone(ArenaDuJour.PARIS).toInstant());
            expect(helper, PortalService.ARENA_SOON, PortalService.use(p, ARENE, true, mover).message(), "Friday's answer");
            expect(helper, true, PortalService.QUEUES.waitingAt(p.getUUID()) == null, "the player waits nowhere on Friday");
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
