package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateSink;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.region.DepotPillage;
import fr.kodistan.interregne.region.DepotTuning;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.region.Regions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.UUID;

/**
 * The Dépôt régional's reserve on the server: production fills it up to its level's cap and stops, cashing sends to the
 * warehouse racks only what they take (bonus and carried thousandths included), the server judges a game of La récolte
 * by its own clock, and an assault hands the reserve to the attacker. The arithmetic itself is DepotReserveTest's
 * (JUnit). The GameTest server has no MineColonies warehouse: the racks are a {@link RackSink}, so the real
 * getRackForStack path is left to a playtest.
 * <p>
 * DepotCollect's cash, start and judge are package-private (the network handler is their only caller in play): they are
 * reached here by reflection, within the mod's own module.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DepotTests
{
    private static final int COLONIE = 9501;
    private static final String NAME = "colonie-test-depot";

    private DepotTests()
    {
    }

    /**
     * A colony that only has an id and a dimension, enough for RegionData's key; every other call answers nothing.
     */
    private static IColony colony(final int id)
    {
        return (IColony) Proxy.newProxyInstance(DepotTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> id;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> NAME;
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f : null;
            };
        });
    }

    private static RegionData.Comptoir comptoir(final int stock)
    {
        final RegionData.Comptoir comptoir = new RegionData.Comptoir();
        comptoir.stock = stock;
        return comptoir;
    }

    private static DepotCollect.Result cash(final RegionData.Comptoir comptoir, final Crate crate, final CrateSink sink, final int percent)
    {
        return (DepotCollect.Result) call("cash", new Class<?>[] {RegionData.Comptoir.class, Crate.class, CrateSink.class, int.class, String.class},
          comptoir, crate, sink, percent, NAME);
    }

    private static void start(final UUID player, final BlockPos depot, final long millis)
    {
        call("start", new Class<?>[] {UUID.class, BlockPos.class, long.class}, player, depot, millis);
    }

    private static int judge(final UUID player, final BlockPos depot, final long nowMs, final int catches, final int missed)
    {
        return (int) call("judge", new Class<?>[] {UUID.class, BlockPos.class, long.class, int.class, int.class}, player, depot, nowMs, catches, missed);
    }

    private static boolean hasStart(final UUID player)
    {
        return (boolean) call("hasStart", new Class<?>[] {UUID.class}, player);
    }

    private static Object call(final String name, final Class<?>[] types, final Object... args)
    {
        try
        {
            final Method method = DepotCollect.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        }
        catch (final InvocationTargetException e)
        {
            throw new IllegalStateException("DepotCollect." + name + " threw", e.getCause());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("DepotCollect." + name + " not reachable", e);
        }
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    /**
     * Production goes to the reserve only, one crate per interval, up to the level's cap; a full reserve makes nothing
     * more and keeps one interval ready, so a crate comes as soon as room is made. The stand-in colony has no warehouse:
     * every crate made must still be in the reserve.
     */
    @GameTest(template = "empty")
    public static void productionFillsTheReserveThenStops(final GameTestHelper helper)
    {
        final RegionData data = RegionData.get(helper.getLevel().getServer());
        final RegionData.Comptoir comptoir = data.comptoir(colony(COLONIE));
        comptoir.level = 1;
        comptoir.stock = 0;
        comptoir.progress = 0;
        comptoir.carryMilli = 0;
        comptoir.lastTime = -1;
        final int cap = Regions.reserveCap(1);
        final int interval = Regions.ticksPerCrate(1);
        check(helper, cap > 0, "a level 1 reserve holds crates");

        long now = 1000;
        expect(helper, 0, Regions.produce(comptoir, now), "the first round only sets the clock");
        int made = 0;
        for (int i = 0; i < cap; i++)
        {
            final int round = advance(comptoir, now, interval);
            now += interval;
            expect(helper, 1, round, "one crate per interval (crate " + i + ")");
            made += round;
            expect(helper, made, comptoir.stock, "every crate made stays in the reserve");
        }
        expect(helper, cap, comptoir.stock, "the reserve is full");

        expect(helper, 0, advance(comptoir, now, 50L * interval), "a full reserve stops production");
        now += 50L * interval;
        expect(helper, cap, comptoir.stock, "nothing past the cap");
        check(helper, comptoir.progress <= interval, "a full reserve does not hoard progress: " + comptoir.progress);

        comptoir.stock -= 5;
        expect(helper, 1, Regions.produce(comptoir, now), "room made: the crate kept ready comes at once");
        expect(helper, cap - 4, comptoir.stock, "only that one");

        comptoir.stock = cap + 10;
        expect(helper, 0, advance(comptoir, now, 10L * interval), "a reserve above its cap (cap lowered) makes nothing");
        now += 10L * interval;
        expect(helper, cap + 10, comptoir.stock, "and keeps what it holds");

        comptoir.level = 5;
        comptoir.stock = Regions.reserveCap(5) - 1;
        expect(helper, 1, advance(comptoir, now, 10L * Regions.ticksPerCrate(5)), "level 5 stops at its own cap");
        expect(helper, Regions.reserveCap(5), comptoir.stock, "level 5 cap");

        comptoir.level = 1;
        comptoir.stock = 0;
        comptoir.progress = 0;
        comptoir.lastTime = -1;
        data.touch();
        helper.succeed();
    }

    /**
     * Runs production from {@code from} for {@code ticks} game ticks, one second at a time as the server does (so the
     * catch-up limit never cuts a round short), and returns the crates made.
     */
    private static int advance(final RegionData.Comptoir comptoir, final long from, final long ticks)
    {
        int made = 0;
        for (long t = 20; t <= ticks; t += 20)
        {
            made += Regions.produce(comptoir, from + t);
        }
        return made;
    }

    /**
     * Without a game every crate goes as is; with 23 % the bonus is created on top and its fraction carried, until the
     * carry makes one more crate.
     */
    @GameTest(template = "empty")
    public static void cashWithAndWithoutBonus(final GameTestHelper helper)
    {
        final RackSink sink = RackSink.ready(27, 27);
        final RegionData.Comptoir comptoir = comptoir(17);

        final DepotCollect.Result plain = cash(comptoir, Crate.BOIS, sink, 0);
        expect(helper, 17, plain.sent(), "17 crates sent");
        expect(helper, 17, plain.base(), "17 left the reserve");
        expect(helper, 0, plain.bonus(), "no game, no bonus");
        check(helper, plain.problem() == null, "nothing to complain about: " + plain.problem());
        check(helper, plain.kind() == Crate.BOIS, "the reserve's type");
        expect(helper, 0, comptoir.stock, "the reserve is empty");
        expect(helper, 0, comptoir.carryMilli, "no carry");
        expect(helper, 17, sink.count(Crate.BOIS), "in the racks");

        comptoir.stock = 17;
        final DepotCollect.Result bonus = cash(comptoir, Crate.BOIS, sink, 23);
        expect(helper, 20, bonus.sent(), "17 × 1.23 = 20.91: 20 sent");
        expect(helper, 3, bonus.bonus(), "3 of them bonus");
        expect(helper, 17, bonus.base(), "the reserve gave 17");
        expect(helper, 0, comptoir.stock, "the reserve is empty");
        expect(helper, 910, comptoir.carryMilli, "0.91 carried");
        expect(helper, 37, sink.count(Crate.BOIS), "17 + 20 in the racks");

        comptoir.stock = 1;
        final DepotCollect.Result carried = cash(comptoir, Crate.BOIS, sink, 23);
        expect(helper, 2, carried.sent(), "1.23 + 0.91: the carry makes one more crate");
        expect(helper, 1, carried.bonus(), "that one is bonus");
        expect(helper, 140, comptoir.carryMilli, "0.14 carried");
        expect(helper, 39, sink.count(Crate.BOIS), "all stored");

        comptoir.stock = 0;
        comptoir.carryMilli = 0;
        comptoir.spoils[Crate.BLE.ordinal()] = 6;
        comptoir.stock = 4;
        final DepotCollect.Result mixed = cash(comptoir, Crate.BOIS, sink, 0);
        expect(helper, 10, mixed.sent(), "the reserve and the spoils go together");
        check(helper, mixed.kind() == null, "several types: no single kind");
        expect(helper, 6, sink.count(Crate.BLE), "the spoils are stored as their own type");
        expect(helper, 0, comptoir.spoilTotal(), "no spoils left");
        helper.succeed();
    }

    /**
     * A warehouse short of room takes what fits; the rest stays in the reserve, nothing is lost and the base taken pays
     * exactly for what was stored.
     */
    @GameTest(template = "empty")
    public static void fullWarehouseKeepsTheRest(final GameTestHelper helper)
    {
        final RackSink sink = RackSink.ready(3).put(0, 0, Crate.PIERRE.stack(16)).put(0, 1, Crate.PIERRE.stack(16));
        expect(helper, 16, sink.room(Crate.BOIS), "one empty slot: room for one stack");
        final RegionData.Comptoir comptoir = comptoir(40);
        final DepotCollect.Result plain = cash(comptoir, Crate.BOIS, sink, 0);
        expect(helper, 16, plain.sent(), "only the room");
        expect(helper, 16, sink.count(Crate.BOIS), "stored = sent");
        expect(helper, 24, comptoir.stock, "the rest stays in the reserve");
        expect(helper, 24, plain.left(), "the result says so");
        check(helper, plain.problem() != null && plain.problem().contains("24"), "the player is told 24 stay: " + plain.problem());

        final RackSink tight = RackSink.ready(3).put(0, 0, Crate.PIERRE.stack(16)).put(0, 1, Crate.PIERRE.stack(16));
        comptoir.stock = 40;
        comptoir.carryMilli = 0;
        final DepotCollect.Result bonus = cash(comptoir, Crate.BOIS, tight, 23);
        expect(helper, 13, bonus.base(), "the biggest base whose result fits: 13 × 1.23 = 15.99");
        expect(helper, 15, bonus.sent(), "15 sent");
        expect(helper, 15, tight.count(Crate.BOIS), "stored = sent");
        expect(helper, 27, comptoir.stock, "40 - 13 stay");
        expect(helper, 990, comptoir.carryMilli, "0.99 carried");

        final RackSink full = RackSink.ready(1).put(0, 0, Crate.PIERRE.stack(16));
        comptoir.stock = 10;
        comptoir.carryMilli = 0;
        final DepotCollect.Result none = cash(comptoir, Crate.BOIS, full, 40);
        expect(helper, 0, none.sent(), "a full warehouse takes nothing");
        expect(helper, 10, comptoir.stock, "the reserve keeps all");
        expect(helper, 0, comptoir.carryMilli, "no carry made from nothing");
        check(helper, none.problem() != null, "the player is told the warehouse is full");
        helper.succeed();
    }

    /**
     * A rack without an empty slot is never chosen, whatever partial stacks it holds: its room is not counted, and when a
     * rack's last empty slot fills before its partial stacks are topped up, the server counts what was really stored.
     */
    @GameTest(template = "empty")
    public static void partialStacksInFullRacksDoNotCount(final GameTestHelper helper)
    {
        final RackSink closed = RackSink.ready(2, 1).put(0, 0, Crate.BOIS.stack(5)).put(0, 1, Crate.BOIS.stack(10));
        expect(helper, 16, closed.room(Crate.BOIS), "the closed rack's 17 missing crates do not count, the empty rack's 16 do");
        final RegionData.Comptoir comptoir = comptoir(30);
        final DepotCollect.Result result = cash(comptoir, Crate.BOIS, closed, 0);
        expect(helper, 16, result.sent(), "what was announced");
        expect(helper, 15 + 16, closed.count(Crate.BOIS), "only the empty rack took crates");
        expect(helper, 5, closed.racks.get(0).getStackInSlot(0).getCount(), "the closed rack is untouched");
        expect(helper, 14, comptoir.stock, "the rest stays");

        final RackSink onlyClosed = RackSink.ready(2).put(0, 0, Crate.BOIS.stack(5)).put(0, 1, Crate.BOIS.stack(10));
        expect(helper, 0, onlyClosed.room(Crate.BOIS), "no empty slot anywhere: no room");
        comptoir.stock = 30;
        final DepotCollect.Result nothing = cash(comptoir, Crate.BOIS, onlyClosed, 0);
        expect(helper, 0, nothing.sent(), "nothing stored");
        expect(helper, 30, comptoir.stock, "nothing left the reserve");

        // Room says 9 + 16 = 25, but the first stack tops up the 7 and fills the empty slot: the rack closes at 16
        final RackSink closing = RackSink.ready(2).put(0, 0, Crate.BOIS.stack(7));
        expect(helper, 25, closing.room(Crate.BOIS), "the partial stack counts while the rack has an empty slot");
        comptoir.stock = 30;
        comptoir.carryMilli = 0;
        final DepotCollect.Result settled = cash(comptoir, Crate.BOIS, closing, 0);
        expect(helper, 16, settled.sent(), "the server counts what the racks really took");
        expect(helper, 7 + 16, closing.count(Crate.BOIS), "stored = announced");
        expect(helper, 14, comptoir.stock, "only what was stored left the reserve");

        final RackSink closingBonus = RackSink.ready(2).put(0, 0, Crate.BOIS.stack(7));
        comptoir.stock = 17;
        comptoir.carryMilli = 0;
        final DepotCollect.Result settledBonus = cash(comptoir, Crate.BOIS, closingBonus, 23);
        final int stored = closingBonus.count(Crate.BOIS) - 7;
        expect(helper, stored, settledBonus.sent(), "with a bonus too, sent = stored");
        expect(helper, 17 - settledBonus.base(), comptoir.stock, "the reserve gave only the base");
        check(helper, settledBonus.sent() >= settledBonus.base(), "the player never loses a crate");
        helper.succeed();
    }

    /**
     * A warehouse built out of reach (chunk not loaded) or no warehouse at all: cashing is refused and says why, the
     * reserve and its carry are untouched. An empty reserve says so.
     */
    @GameTest(template = "empty")
    public static void unloadedWarehouseRefuses(final GameTestHelper helper)
    {
        final RegionData.Comptoir comptoir = comptoir(17);
        comptoir.carryMilli = 400;
        comptoir.spoils[Crate.MINERAI.ordinal()] = 3;

        final RackSink unloaded = new RackSink(CrateSink.Reach.UNLOADED, 27);
        final DepotCollect.Result far = cash(comptoir, Crate.BOIS, unloaded, 30);
        expect(helper, 0, far.sent(), "nothing sent");
        check(helper, DepotCollect.unloaded(NAME).equals(far.problem()), "the « too far » message: " + far.problem());
        expect(helper, 17, comptoir.stock, "the reserve is intact");
        expect(helper, 3, comptoir.spoilTotal(), "the spoils are intact");
        expect(helper, 400, comptoir.carryMilli, "the carry is intact");
        expect(helper, 0, unloaded.count(Crate.BOIS), "nothing reached the racks");

        final DepotCollect.Result none = cash(comptoir, Crate.BOIS, new RackSink(CrateSink.Reach.NONE), 0);
        check(helper, DepotCollect.NO_WAREHOUSE.equals(none.problem()), "the « no warehouse » message: " + none.problem());
        expect(helper, 17, comptoir.stock, "still intact");

        final DepotCollect.Result empty = cash(comptoir(0), Crate.BOIS, RackSink.ready(27), 0);
        check(helper, DepotCollect.EMPTY.equals(empty.problem()), "an empty reserve says so: " + empty.problem());
        helper.succeed();
    }

    /**
     * The server judges a game by its own clock: a forged score is brought down to the plausible maximum (so to the
     * bonus cap), a game too short, too old, never started or started at another Dépôt is refused and forgotten.
     */
    @GameTest(template = "empty")
    public static void serverJudgesTheGame(final GameTestHelper helper)
    {
        final BlockPos depot = new BlockPos(100, 64, 100);
        final long t0 = 1_000_000L;

        final UUID cheat = UUID.randomUUID();
        start(cheat, depot, t0);
        expect(helper, DepotTuning.BONUS_MAX, judge(cheat, depot, t0 + DepotTuning.GAME_MIN_MS + 500, 500, 0), "500 catches brought down: bonus cap");
        check(helper, hasStart(cheat), "an accepted game stays until it is cashed");

        final UUID fair = UUID.randomUUID();
        start(fair, depot, t0);
        expect(helper, DepotTuning.bonusPercent(23), judge(fair, depot, t0 + DepotTuning.GAME_MIN_MS + 900, 23, 5), "23 catches: 23 %");

        final UUID quick = UUID.randomUUID();
        start(quick, depot, t0);
        expect(helper, -1, judge(quick, depot, t0 + DepotTuning.GAME_MIN_MS - 1, 10, 0), "a game shorter than the game is refused");
        check(helper, !hasStart(quick), "and forgotten");

        final UUID late = UUID.randomUUID();
        start(late, depot, t0);
        expect(helper, -1, judge(late, depot, t0 + DepotTuning.GAME_MAX_MS + 1, 10, 0), "an expired game is refused");
        check(helper, !hasStart(late), "and forgotten");

        expect(helper, -1, judge(UUID.randomUUID(), depot, t0 + DepotTuning.GAME_MIN_MS + 500, 10, 0), "no game started: refused");

        final UUID elsewhere = UUID.randomUUID();
        start(elsewhere, depot.east(40), t0);
        expect(helper, -1, judge(elsewhere, depot, t0 + DepotTuning.GAME_MIN_MS + 500, 10, 0), "a game of another Dépôt is refused");
        check(helper, !hasStart(elsewhere), "and forgotten");

        final UUID negative = UUID.randomUUID();
        start(negative, depot, t0);
        expect(helper, -1, judge(negative, depot, t0 + DepotTuning.GAME_MIN_MS + 500, -3, 0), "a negative count is refused");

        // A refused game moves nothing: the reserve is only touched by a cash, never by the judge
        final RegionData.Comptoir comptoir = comptoir(17);
        final int percent = judge(UUID.randomUUID(), depot, t0, 50, 0);
        expect(helper, -1, percent, "refused");
        expect(helper, 17, comptoir.stock, "the reserve is untouched");

        // The capped bonus on a real cash
        final RackSink sink = RackSink.ready(27);
        final DepotCollect.Result capped = cash(comptoir, Crate.BOIS, sink, DepotTuning.BONUS_MAX);
        expect(helper, 17L * (100 + DepotTuning.BONUS_MAX) / 100, capped.sent(), "17 crates at the bonus cap");

        for (final UUID player : new UUID[] {cheat, fair, negative})
        {
            // Leave no game behind for the other tests: a refused judge forgets it
            judge(player, depot, t0, 0, 0);
        }
        helper.succeed();
    }

    /**
     * When the Dépôt falls, its reserve and spoils go to the attacker: its own Dépôt as uncapped spoils, else its
     * warehouse (the rest lost), else nothing. In the dev slice the attacker is the defender: the crates come back whole
     * as spoils. The defender is always left empty, carry included.
     */
    @GameTest(template = "empty")
    public static void anAssaultPillagesTheReserve(final GameTestHelper helper)
    {
        final int fromStock = 34 * DepotTuning.PILLAGE_PERCENT / 100;

        // 1. The attacker has a Dépôt, already full: everything goes to its spoils, past its cap
        RegionData.Comptoir defender = defender();
        final RegionData.Comptoir attacker = comptoir(Regions.reserveCap(1));
        DepotPillage.Pillage pillage = DepotPillage.pillage(defender, attacker, new RackSink(CrateSink.Reach.NONE), Crate.BOIS);
        expect(helper, fromStock, attacker.spoils[Crate.BOIS.ordinal()], "the defender's crates are the attacker's spoils");
        expect(helper, 6, attacker.spoils[Crate.BLE.ordinal()], "and its spoils too");
        expect(helper, Regions.reserveCap(1), attacker.stock, "the attacker's own reserve is not touched");
        expect(helper, fromStock + 6, pillage.toReserve(), "all to the reserve");
        expect(helper, 0, pillage.lost(), "nothing lost");
        check(helper, pillage.reason() == DepotPillage.Reason.RESERVE, "reason RESERVE");
        check(helper, DepotPillage.describe(pillage, "Brumeval").contains("vers la réserve de Brumeval"), DepotPillage.describe(pillage, "Brumeval"));
        emptied(helper, defender, 34 - fromStock);

        // 2. No Dépôt, a warehouse of 2 slots: 32 stored, the rest lost
        defender = comptoir(50);
        final RackSink small = RackSink.ready(2);
        pillage = DepotPillage.pillage(defender, null, small, Crate.BOIS);
        final int taken50 = 50 * DepotTuning.PILLAGE_PERCENT / 100;
        expect(helper, Math.min(32, taken50), pillage.toWarehouse(), "two slots take 32");
        expect(helper, Math.min(32, taken50), small.count(Crate.BOIS), "in the racks");
        expect(helper, taken50 - Math.min(32, taken50), pillage.lost(), "the rest is lost");
        check(helper, pillage.reason() == DepotPillage.Reason.WAREHOUSE, "reason WAREHOUSE");
        emptied(helper, defender, 50 - taken50);

        // 3. No Dépôt, the warehouse out of reach: all lost, and said why
        defender = defender();
        pillage = DepotPillage.pillage(defender, null, new RackSink(CrateSink.Reach.UNLOADED, 27), Crate.BOIS);
        expect(helper, fromStock + 6, pillage.lost(), "all lost");
        check(helper, pillage.reason() == DepotPillage.Reason.UNLOADED, "reason UNLOADED");
        check(helper, DepotPillage.describe(pillage, "Brumeval").contains("trop loin"), DepotPillage.describe(pillage, "Brumeval"));
        emptied(helper, defender, 34 - fromStock);

        // 4. Neither Dépôt nor warehouse: all lost
        defender = defender();
        pillage = DepotPillage.pillage(defender, null, new RackSink(CrateSink.Reach.NONE), Crate.BOIS);
        expect(helper, fromStock + 6, pillage.lost(), "all lost");
        check(helper, pillage.reason() == DepotPillage.Reason.NOWHERE, "reason NOWHERE");
        check(helper, DepotPillage.describe(pillage, "Brumeval").contains("ni Dépôt ni entrepôt"), DepotPillage.describe(pillage, "Brumeval"));
        emptied(helper, defender, 34 - fromStock);

        // 5. The attacker is the defender (dev slice): taken, emptied, then credited back whole as spoils
        final RegionData.Comptoir self = defender();
        pillage = DepotPillage.pillage(self, self, new RackSink(CrateSink.Reach.NONE), Crate.BOIS);
        expect(helper, fromStock, self.spoils[Crate.BOIS.ordinal()], "its crates came back as spoils");
        expect(helper, 6, self.spoils[Crate.BLE.ordinal()], "its spoils came back whole");
        expect(helper, 34 - fromStock, self.stock, "its own reserve gave what was taken");
        expect(helper, 0, self.carryMilli, "carry reset");
        expect(helper, 0, pillage.lost(), "nothing lost");
        helper.succeed();
    }

    /**
     * A defender's Dépôt: 34 crates of wood, 6 of wheat as spoils, a carry.
     */
    private static RegionData.Comptoir defender()
    {
        final RegionData.Comptoir comptoir = comptoir(34);
        comptoir.spoils[Crate.BLE.ordinal()] = 6;
        comptoir.carryMilli = 700;
        return comptoir;
    }

    private static void emptied(final GameTestHelper helper, final RegionData.Comptoir defender, final int stockLeft)
    {
        expect(helper, stockLeft, defender.stock, "the defender keeps only what was not taken");
        expect(helper, 0, defender.spoilTotal(), "the defender has no spoils left");
        expect(helper, 0, defender.carryMilli, "the defender's carry is reset");
    }
}
