package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.Permissions;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.IntendanceDesk;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Politics;
import fr.kodistan.interregne.pvp.DeathRule;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Influence belongs to the colony: members share one reserve, a player without a colony earns and spends nothing,
 * any member may pay a war or the intendance, the ranking lists colonies. The colonies are stand-ins (not registered
 * with MineColonies) passed through the injectable overloads; their permissions are MineColonies' real
 * {@link Permissions}, built without a colony (its dirty mark skips a null colony), so an unknown UUID really gets the
 * Neutral rank. Influence and treasuries are the world's real ones, under ids no real colony uses here.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class InfluenceColonyTests
{
    private static final int X = 9501;
    private static final int Y = 9502;
    private static final int Z = 9503;

    private static final UUID OWNER = new UUID(0x1A5L, 1);
    private static final UUID FRIEND = new UUID(0x1A5L, 2);
    private static final UUID STRANGER = new UUID(0x1A5L, 3);
    private static final UUID HOSTILE = new UUID(0x1A5L, 4);
    private static final UUID OTHER_OWNER = new UUID(0x1A5L, 5);

    private InfluenceColonyTests()
    {
    }

    // ---- stand-ins ----

    /** Real MineColonies permissions: OWNER owns, FRIEND is the second member (Officer, politics/membres), HOSTILE is registered as hostile. */
    private static Permissions permissions(final UUID owner)
    {
        final Permissions perms = new Permissions((Colony) null);
        perms.addPlayer(owner, "Joueur-" + owner.getLeastSignificantBits(), perms.getRankOwner());
        if (owner.equals(OWNER))
        {
            perms.addPlayer(FRIEND, "Joueur-ami", perms.getRankOfficer());
            perms.addPlayer(HOSTILE, "Joueur-hostile", perms.getRankHostile());
        }
        return perms;
    }

    private static IColony colony(final int id, final String name, final IPermissions perms)
    {
        return (IColony) Proxy.newProxyInstance(InfluenceColonyTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> name;
            case "toString" -> "colonie-test-" + id;
            case "getPermissions" -> perms;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static IColony home()
    {
        return colony(X, "Aubépine", permissions(OWNER));
    }

    private static FakePlayer player(final GameTestHelper helper, final UUID id, final String name)
    {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(id, name));
    }

    /** The ids are shared by every test and the stores are the world's: each test starts from zero. */
    private static MinecraftServer fresh(final GameTestHelper helper, final IColony... colonies)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final int id : new int[] {X, Y, Z})
        {
            Influence.forget(server, id);
        }
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        for (final IColony colony : colonies)
        {
            treasury.spend(colony, treasury.balance(colony));
        }
        return server;
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    // ---- tests ----

    /** Owner and friend of the same colony read the same reserve, the colony's. */
    @GameTest(template = "empty")
    public static void membersShareOneReserve(final GameTestHelper helper)
    {
        final IColony home = home();
        final List<IColony> colonies = List.of(home, colony(Y, "Bruyère", permissions(OTHER_OWNER)));
        final MinecraftServer server = fresh(helper);

        Influence.add(server, X, 5, "test");
        check(helper, Membership.colonyOf(colonies, OWNER) == home, "the owner's colony is the home colony");
        check(helper, Membership.colonyOf(colonies, FRIEND) == home, "the friend's colony is the home colony");
        expect(helper, 5, Influence.ofPlayer(server, colonies, OWNER), "the owner reads the colony's Influence");
        expect(helper, 5, Influence.ofPlayer(server, colonies, FRIEND), "the friend reads the same Influence");
        expect(helper, 0, Influence.ofPlayer(server, colonies, OTHER_OWNER), "the other colony has its own, empty reserve");
        helper.succeed();
    }

    /** A gain earned by the owner shows for the friend, and the sync goes to online members only. */
    @GameTest(template = "empty")
    public static void aGainOfOneShowsForTheOther(final GameTestHelper helper)
    {
        final IColony home = home();
        final List<IColony> colonies = List.of(home);
        final MinecraftServer server = fresh(helper);

        final long before = Influence.ofPlayer(server, colonies, FRIEND);
        expect(helper, 7, Influence.giveToColonyOf(server, colonies, OWNER, 7, "test"), "the owner's colony receives the gain");
        expect(helper, before + 7, Influence.ofPlayer(server, colonies, FRIEND), "the friend sees the owner's gain");

        final FakePlayer owner = player(helper, OWNER, "Joueur-proprio");
        final FakePlayer friend = player(helper, FRIEND, "Joueur-ami");
        final FakePlayer stranger = player(helper, STRANGER, "Joueur-inconnu");
        final List<ServerPlayer> online = Membership.onlineMembers(List.of(owner, friend, stranger), home);
        check(helper, online.size() == 2 && online.contains(owner) && online.contains(friend),
          "the sync goes to the owner and the friend only, got " + online.stream().map(p -> p.getGameProfile().getName()).toList());
        helper.succeed();
    }

    /** A player in no colony earns nothing (no reserve is even created) and cannot spend. */
    @GameTest(template = "empty")
    public static void noColonyNoInfluence(final GameTestHelper helper)
    {
        final List<IColony> colonies = List.of(home(), colony(Y, "Bruyère", permissions(OTHER_OWNER)));
        final MinecraftServer server = fresh(helper);
        Influence.add(server, X, 10, "test");
        final Set<Integer> ids = Influence.colonyIds(server);

        check(helper, Membership.colonyOf(colonies, STRANGER) == null, "the stranger has no colony");
        expect(helper, 0, Influence.giveToColonyOf(server, colonies, STRANGER, 10, "test"), "a gain without a colony is lost");
        check(helper, Influence.colonyIds(server).equals(ids), "no reserve is created for a player without a colony");
        expect(helper, 0, Influence.ofPlayer(server, colonies, STRANGER), "a player without a colony has no Influence");
        check(helper, !Influence.trySpendFromColonyOf(server, colonies, STRANGER, 1, "test"), "a player without a colony cannot spend");
        expect(helper, 10, Influence.get(server, X), "the colonies' reserves are untouched");
        expect(helper, 0, Influence.get(server, Y), "the colonies' reserves are untouched");
        helper.succeed();
    }

    /** MineColonies gives an unknown UUID the Neutral rank: hut access on Neutral must not make them a member. */
    @GameTest(template = "empty")
    public static void unknownNeutralIsNotMember(final GameTestHelper helper)
    {
        final Permissions perms = permissions(OWNER);
        perms.setPermission(perms.getRankNeutral(), Action.ACCESS_HUTS, true);
        final IColony home = colony(X, "Aubépine", perms);

        final Rank unknownRank = perms.getRank(STRANGER);
        check(helper, unknownRank == perms.getRankNeutral(), "MineColonies gives an unknown UUID the Neutral rank, got " + unknownRank.getName());
        check(helper, perms.hasPermission(unknownRank, Action.ACCESS_HUTS), "the Neutral rank has hut access in this test");
        check(helper, !Membership.isMember(home, STRANGER), "an unknown player is not a member, even with Neutral hut access");
        check(helper, !Membership.isMember(home, HOSTILE), "a registered hostile is not a member");
        check(helper, Membership.isMember(home, FRIEND), "the second member (Officer) is a member");
        final Permissions withFriend = permissions(OWNER);
        withFriend.addPlayer(STRANGER, "Joueur-ancien-ami", withFriend.getRankFriend());
        check(helper, !Membership.isMember(colony(X, "Aubépine", withFriend), STRANGER), "an old Friend rank is no longer a member");
        check(helper, Membership.isMember(home, OWNER), "the owner is a member");
        helper.succeed();
    }

    /** The refusals speak of the colony, not of the player's own Influence. */
    @GameTest(template = "empty")
    public static void refusalMessages(final GameTestHelper helper)
    {
        for (final String refusal : List.of(Membership.REFUSED_INTENDANCE, Membership.REFUSED_WAR))
        {
            check(helper, refusal != null && !refusal.isBlank() && refusal.contains("ville"), "the refusal speaks of the town (« ville »): " + refusal);
            final String lower = Objects.requireNonNull(refusal).toLowerCase();
            check(helper, !lower.contains("ton influence") && !lower.contains("la tienne") && !lower.contains("personnelle"),
              "the refusal does not speak of a personal Influence: " + refusal);
        }
        helper.succeed();
    }

    /** A plain friend may declare war, a hostile or a stranger may not; the declaration is paid by the colony. */
    @GameTest(template = "empty")
    public static void simpleMemberDeclaresWar(final GameTestHelper helper)
    {
        final IColony home = home();
        final MinecraftServer server = fresh(helper, home);
        final FakePlayer friend = player(helper, FRIEND, "Joueur-ami");

        check(helper, Alliances.mayAct(home, friend, DiplomacyActionPayload.DECLARE_WAR), "a friend may declare war");
        check(helper, !Alliances.mayAct(home, player(helper, HOSTILE, "Joueur-hostile"), DiplomacyActionPayload.DECLARE_WAR), "a hostile may not declare war");
        check(helper, !Alliances.mayAct(home, player(helper, STRANGER, "Joueur-inconnu"), DiplomacyActionPayload.DECLARE_WAR), "a stranger may not declare war");

        final long cost = Config.WAR_DECLARATION_COST.get();
        Influence.add(server, X, cost + 4, "test");
        check(helper, Diplomacy.payDeclaration(server, null, home, cost, 0, paid -> { }) == null, "the declaration without a road is paid");
        expect(helper, 4, Influence.get(server, X), "the colony pays the declaration's Influence");

        // With a road to trace, the treasury pays the road as well
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        Influence.add(server, X, cost, "test");
        treasury.credit(home, 150);
        check(helper, Diplomacy.payDeclaration(server, null, home, cost, 100, paid -> { }) == null, "the declaration with a road is paid");
        expect(helper, 4, Influence.get(server, X), "the colony pays the Influence again");
        expect(helper, 50, treasury.balance(home), "the treasury pays the road");
        helper.succeed();
    }

    /** Too little Influence: refused before anything is taken, the treasury keeps the road's gold. */
    @GameTest(template = "empty")
    public static void warRefusedKeepsTreasury(final GameTestHelper helper)
    {
        final IColony home = home();
        final MinecraftServer server = fresh(helper, home);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long cost = Math.max(1, Config.WAR_DECLARATION_COST.get());

        Influence.add(server, X, cost - 1, "test");
        treasury.credit(home, 500);
        final String refusal = Diplomacy.payDeclaration(server, null, home, cost, 100, paid -> { });
        check(helper, refusal != null, "a colony short of Influence cannot declare war");
        check(helper, refusal != null && refusal.contains("ville"), "the refusal speaks of the colony: " + refusal);
        expect(helper, 500, treasury.balance(home), "the treasury keeps the road's gold");
        expect(helper, cost - 1, Influence.get(server, X), "the colony keeps its Influence");
        helper.succeed();
    }

    /** A plain friend pays the intendance: the colony's Influence and treasury are both debited. */
    @GameTest(template = "empty")
    public static void simpleMemberPaysIntendance(final GameTestHelper helper)
    {
        final IColony home = home();
        final MinecraftServer server = fresh(helper, home);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long gold = 50;
        final long influence = IntendanceDesk.influenceFor(gold);

        Influence.add(server, X, influence + 3, "test");
        treasury.credit(home, gold + 10);
        check(helper, IntendanceDesk.charge(player(helper, FRIEND, "Joueur-ami"), home, gold), "a friend pays the intendance");
        expect(helper, 3, Influence.get(server, X), "the colony's Influence is debited");
        expect(helper, 10, treasury.balance(home), "the colony's treasury is debited");
        helper.succeed();
    }

    /** Short of Influence, or of gold: nothing is taken, neither gold nor Influence. */
    @GameTest(template = "empty")
    public static void intendanceRefusedKeepsBoth(final GameTestHelper helper)
    {
        final IColony home = home();
        final MinecraftServer server = fresh(helper, home);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final FakePlayer friend = player(helper, FRIEND, "Joueur-ami");
        final long gold = 50;
        final long influence = IntendanceDesk.influenceFor(gold);

        // Short of Influence
        Influence.add(server, X, influence - 1, "test");
        treasury.credit(home, gold);
        check(helper, !IntendanceDesk.charge(friend, home, gold), "too little Influence refuses the intendance");
        expect(helper, influence - 1, Influence.get(server, X), "no Influence taken");
        expect(helper, gold, treasury.balance(home), "no gold taken");

        // Short of gold (the fake player carries no coins)
        Influence.add(server, X, 10, "test");
        treasury.spend(home, treasury.balance(home));
        check(helper, !IntendanceDesk.charge(friend, home, gold), "too little gold refuses the intendance");
        expect(helper, influence + 9, Influence.get(server, X), "no Influence taken when the gold is short");
        expect(helper, 0, treasury.balance(home), "no gold taken");
        helper.succeed();
    }

    /** The ranking lists colonies, those at zero included, highest first; its text names no player. */
    @GameTest(template = "empty")
    public static void rankingListsColonies(final GameTestHelper helper)
    {
        final List<IColony> colonies = List.of(home(), colony(Y, "Bruyère", permissions(OTHER_OWNER)), colony(Z, "Chardon", permissions(STRANGER)));
        final MinecraftServer server = fresh(helper);
        Influence.add(server, X, 5, "test");
        Influence.add(server, Z, 12, "test");

        final List<Influence.Standing> ranking = Influence.ranking(server, colonies);
        check(helper, ranking.stream().map(Influence.Standing::id).toList().equals(List.of(Z, X, Y)), "sorted by Influence, zero included: " + ranking);
        expect(helper, 0, ranking.get(2).influence(), "the colony at zero is listed");

        final String text = Politics.rankingText(true, "Aubépine", 5, ranking);
        check(helper, text.contains("Aubépine") && text.contains("Bruyère") && text.contains("Chardon"), "the text names the colonies: " + text);
        check(helper, text.contains("ta ville"), "the text speaks of the player's colony: " + text);
        check(helper, !text.contains("Joueur-"), "the text names no player: " + text);
        check(helper, Politics.rankingText(true, null, 0, ranking).contains("aucune ville"), "a player without a colony is told so");
        helper.succeed();
    }

    /** Typed colony ids are validated: text, an unknown id and a negative id resolve to nothing, and nothing is stored. */
    @GameTest(template = "empty")
    public static void badColonyIdIsRejected(final GameTestHelper helper)
    {
        final MinecraftServer server = fresh(helper);
        final Set<Integer> ids = Influence.colonyIds(server);
        for (final String text : List.of("abc", "99999", "-1"))
        {
            check(helper, Politics.resolveColony(server, text) == null, "'" + text + "' is not a colony");
        }
        check(helper, Influence.colonyIds(server).equals(ids), "nothing is stored for a bad id");
        helper.succeed();
    }

    /**
     * A player killed by another player loses no Influence: the death goes through every death listener (the real event
     * bus, not just DeathRule), then no reserve has moved, the killer's colony gained nothing, and the death summary has
     * no Influence line. The players are fake and the colonies stand-ins, so a listener resolving colonies through
     * MineColonies finds none: the snapshot of every reserve still catches any listener that would touch one.
     */
    @GameTest(template = "empty")
    public static void pvpDeathKeepsInfluence(final GameTestHelper helper)
    {
        final List<IColony> colonies = List.of(home(), colony(Y, "Bruyère", permissions(OTHER_OWNER)));
        final MinecraftServer server = fresh(helper);
        Influence.add(server, X, 30, "test");
        Influence.add(server, Y, 12, "test");
        final Map<Integer, Long> before = new HashMap<>();
        Influence.colonyIds(server).forEach(id -> before.put(id, Influence.get(server, id)));

        final FakePlayer victim = player(helper, OWNER, "Joueur-victime");
        final FakePlayer killer = player(helper, OTHER_OWNER, "Joueur-tueur");
        final LivingDeathEvent death = new LivingDeathEvent(victim, helper.getLevel().damageSources().playerAttack(killer));
        NeoForge.EVENT_BUS.post(death);
        check(helper, !death.isCanceled(), "the death went through");

        expect(helper, 30, Influence.ofPlayer(server, colonies, OWNER), "the victim's colony keeps its Influence");
        expect(helper, 12, Influence.ofPlayer(server, colonies, OTHER_OWNER), "the killer's colony gains nothing");
        final Map<Integer, Long> after = new HashMap<>();
        Influence.colonyIds(server).forEach(id -> after.put(id, Influence.get(server, id)));
        check(helper, after.equals(before), "no reserve moved on a PvP death: " + before + " -> " + after);

        final Component summary = takeDeathSummary(helper, victim);
        check(helper, summary != null, "the death summary was written");
        check(helper, summary != null && summary.getString().contains("tué par Joueur-tueur"), "the summary names the killer: " + summary);
        check(helper, summary != null && !summary.getString().toLowerCase().contains("influence"), "the summary has no Influence line: " + summary);

        boolean lossSetting = true;
        try
        {
            Config.class.getField("PVP_INFLUENCE_LOSS");
        }
        catch (final NoSuchFieldException absent)
        {
            lossSetting = false;
        }
        check(helper, !lossSetting, "the PVP_INFLUENCE_LOSS setting is gone");
        helper.succeed();
    }

    /** Reads and removes the summary DeathRule keeps until respawn (a fake player never respawns). */
    @SuppressWarnings("unchecked")
    private static Component takeDeathSummary(final GameTestHelper helper, final FakePlayer victim)
    {
        try
        {
            final Field field = DeathRule.class.getDeclaredField("SUMMARIES");
            field.setAccessible(true);
            return ((Map<UUID, Component>) field.get(null)).remove(victim.getUUID());
        }
        catch (final ReflectiveOperationException e)
        {
            helper.fail("DeathRule.SUMMARIES is unreadable: " + e);
            return null;
        }
    }
}
