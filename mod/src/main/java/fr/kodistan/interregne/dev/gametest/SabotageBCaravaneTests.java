package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.EntEscorte;
import fr.kodistan.interregne.commerce.Escort;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.Permissions;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lot B of the pretest sabotage: the caravans of the Relais at the worst moment. The mule and its driver killed in the same
 * tick, a caravan shown twice, hidden and shown again after a soldier fell, the contracts saved and loaded back. Every test
 * counts what is on the ground (crates, anything else, experience) against what the caravan carried: a caravan's death may
 * only give back its own crates.
 * <p>
 * Colonies are ids MineColonies does not know, so nothing is paid to a treasury here: the money side of a loss is
 * EcoCaravanLossTests'. Everything runs within one tick, before the road tick (every 20 ticks) cancels a contract between
 * colonies with no alliance.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageBCaravaneTests
{
    private static final int SELLER = 9781;
    private static final int BUYER = 9782;
    private static final int CRATES = 20;
    private static final java.util.concurrent.atomic.AtomicLong NEXT_ID = new java.util.concurrent.atomic.AtomicLong(9_781_000);

    private SabotageBCaravaneTests()
    {
    }

    /** A caravan of 20 wood crates halfway along a road laid on a stone floor of the test. */
    private static Contract caravan(final GameTestHelper helper, final Contracts contracts, final int escort)
    {
        final Contract contract = new Contract(NEXT_ID.incrementAndGet(), SELLER, BUYER, Crate.BOIS.id(), CRATES, 5);
        contract.state = Contract.TRANSIT;
        contract.escrow = contract.total();
        contract.path = new long[20];
        for (int i = 0; i < contract.path.length; i++)
        {
            contract.path[i] = helper.absolutePos(new BlockPos(i / 2, 1, 4)).asLong();
        }
        contract.progress = 4.5;
        contract.left = CRATES;
        contract.escort = escort;
        contract.swordsmenLeft = Escort.swordsmen(escort);
        contract.archersLeft = Escort.archers(escort);
        contracts.all().add(contract);
        for (int x = -1; x < 14; x++)
        {
            for (int z = -1; z < 12; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        return contract;
    }

    private static AABB area(final GameTestHelper helper)
    {
        return new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(24);
    }

    /** What lies on the ground of the test: crates of the caravan's type, every other item, and experience. */
    private record Ground(int crates, List<String> others, int experience)
    {
    }

    private static Ground ground(final GameTestHelper helper)
    {
        int crates = 0;
        final List<String> others = new ArrayList<>();
        for (final ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper)))
        {
            if (Crate.of(item.getItem()) == Crate.BOIS)
            {
                crates += item.getItem().getCount();
            }
            else
            {
                others.add(item.getItem().getCount() + " " + item.getItem().getItem());
            }
        }
        int experience = 0;
        for (final ExperienceOrb orb : helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, area(helper)))
        {
            experience += orb.getValue();
        }
        return new Ground(crates, others, experience);
    }

    private static int count(final GameTestHelper helper, final String tag)
    {
        return helper.getLevel().getEntitiesOfClass(Entity.class, area(helper), e -> e.isAlive() && e.getTags().contains(tag)).size();
    }

    /** Takes away everything the test left: the contract, its entities, the drops. */
    private static void clean(final GameTestHelper helper, final Contracts contracts, final Contract contract)
    {
        contracts.all().remove(contract);
        for (final Entity entity : helper.getLevel().getEntitiesOfClass(Entity.class, area(helper),
          e -> e instanceof ItemEntity || e instanceof ExperienceOrb || e.getTags().contains(Contracts.PUPPET_TAG) || e.getTags().contains(Contracts.ESCORT_TAG)))
        {
            entity.discard();
        }
    }

    private static FakePlayer raider(final GameTestHelper helper)
    {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(new UUID(0x5AB0L, 1), "sab-b-pillard"));
    }

    /** A death as a raider's blow gives it: credited to a player, so experience counts. */
    private static void killedByRaider(final GameTestHelper helper, final Entity entity)
    {
        if (entity instanceof LivingEntity living)
        {
            living.setLastHurtByPlayer(raider(helper));
            living.kill();
        }
    }

    private static void fail(final GameTestHelper helper, final Contracts contracts, final Contract contract, final String what)
    {
        clean(helper, contracts, contract);
        helper.fail(what);
    }

    /**
     * SAB-B01: a caravan's mule killed by a raider gives its 20 crates and nothing else. The mule wore a saddle and a chest
     * (and a mule's leather and experience): every killed caravan made a saddle, which no recipe makes, a chest and
     * experience out of nothing.
     */
    @GameTest(template = "empty", batch = "sabotage_b_mule_pillee", timeoutTicks = 100)
    public static void laMulePilleeNeDonneQueSesCaisses(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts, 0);
        ArenaPickupTests.step(() -> clean(helper, contracts, contract), () -> {
            contracts.showOrHide(level.getServer(), level, contract, true);
            final Entity mule = contract.puppet == null ? null : level.getEntity(contract.puppet);
            if (mule == null)
            {
                fail(helper, contracts, contract, "no mule on the road");
                return;
            }
            killedByRaider(helper, mule);
            final Ground ground = ground(helper);
            final boolean gone = contracts.byId(contract.id) == null;
            final int left = count(helper, Contracts.PUPPET_TAG);
            clean(helper, contracts, contract);
            EcoTests.check(helper, gone, "the pillaged contract ends");
            EcoTests.expect(helper, CRATES, ground.crates(), "the caravan's crates on the ground");
            EcoTests.check(helper, ground.others().isEmpty(), "nothing but the crates may drop from a caravan, found " + ground.others());
            EcoTests.expect(helper, 0, ground.experience(), "experience from a caravan's mule");
            EcoTests.expect(helper, 0, left, "mule and driver left on the road");
            helper.succeed();
        });
    }

    /**
     * The driver and the mule felled in the same tick (a sweeping blow, an explosion): the contract is lost once, the 20
     * crates drop once, the second death finds no contract.
     */
    @GameTest(template = "empty", batch = "sabotage_b_double_mort", timeoutTicks = 100)
    public static void conducteurEtMuleTuesDansLeMemeTick(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts, 0);
        ArenaPickupTests.step(() -> clean(helper, contracts, contract), () -> {
            contracts.showOrHide(level.getServer(), level, contract, true);
            final Entity mule = contract.puppet == null ? null : level.getEntity(contract.puppet);
            final Entity driver = contract.driver == null ? null : level.getEntity(contract.driver);
            if (mule == null || driver == null)
            {
                fail(helper, contracts, contract, "no mule or no driver on the road");
                return;
            }
            killedByRaider(helper, driver);
            killedByRaider(helper, mule);
            killedByRaider(helper, driver);
            final Ground ground = ground(helper);
            final boolean gone = contracts.byId(contract.id) == null;
            clean(helper, contracts, contract);
            EcoTests.check(helper, gone, "the pillaged contract ends");
            EcoTests.expect(helper, CRATES, ground.crates(), "crates dropped once, not once per death");
            EcoTests.check(helper, ground.others().isEmpty(), "nothing but the crates, found " + ground.others());
            helper.succeed();
        });
    }

    /**
     * A soldier of the escort killed by a raider: no gear, no experience, the escort is one man short for good, and the
     * mule stays protected by the others.
     */
    @GameTest(template = "empty", batch = "sabotage_b_soldat", timeoutTicks = 100)
    public static void unSoldatTueNeLaisseRien(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts, 2);
        ArenaPickupTests.step(() -> clean(helper, contracts, contract), () -> {
            contracts.showOrHide(level.getServer(), level, contract, true);
            final int before = contract.swordsmenLeft + contract.archersLeft;
            final Entity soldier = contract.escorts.isEmpty() ? null : level.getEntity(contract.escorts.get(0));
            if (!(soldier instanceof EntEscorte) || before < 2)
            {
                fail(helper, contracts, contract, "no escort of two at least on the road (" + before + ")");
                return;
            }
            // What a town razed by a neighbouring test left on the ground is not the soldier's
            final Ground avant = ground(helper);
            killedByRaider(helper, soldier);
            final Ground ground = ground(helper);
            avant.others().forEach(ground.others()::remove);
            final int after = contract.swordsmenLeft + contract.archersLeft;
            final boolean alive = contracts.byId(contract.id) != null;
            final Entity mule = level.getEntity(contract.puppet);
            final boolean muleAlive = mule != null && mule.isAlive();
            clean(helper, contracts, contract);
            EcoTests.check(helper, ground.others().isEmpty() && ground.crates() == avant.crates(), "a soldier drops nothing, found " + ground.others() + " and " + (ground.crates() - avant.crates()) + " crates");
            EcoTests.expect(helper, avant.experience(), ground.experience(), "experience from a soldier of the escort");
            EcoTests.expect(helper, before - 1, after, "soldiers left");
            EcoTests.check(helper, alive, "the caravan goes on");
            EcoTests.check(helper, muleAlive, "the mule is still there");
            helper.succeed();
        });
    }

    /**
     * The caravan shown twice in a tick (two checks), hidden, shown again after a soldier fell: one mule, one driver, the
     * soldiers still alive and no more, nothing on the ground.
     */
    @GameTest(template = "empty", batch = "sabotage_b_montrer_cacher", timeoutTicks = 100)
    public static void montreeDeuxFoisCacheeRemontree(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts, 2);
        ArenaPickupTests.step(() -> clean(helper, contracts, contract), () -> {
            final int escort = contract.swordsmenLeft + contract.archersLeft;
            contracts.showOrHide(level.getServer(), level, contract, true);
            contracts.showOrHide(level.getServer(), level, contract, true);
            EcoTests.expect(helper, 2, count(helper, Contracts.PUPPET_TAG), "one mule and one driver after two shows");
            EcoTests.expect(helper, escort, count(helper, Contracts.ESCORT_TAG), "the escort once after two shows");
            killedByRaider(helper, level.getEntity(contract.escorts.get(0)));
            contracts.showOrHide(level.getServer(), level, contract, false);
            EcoTests.expect(helper, 0, count(helper, Contracts.PUPPET_TAG) + count(helper, Contracts.ESCORT_TAG), "nothing on the road once hidden");
            contracts.showOrHide(level.getServer(), level, contract, true);
            EcoTests.expect(helper, 2, count(helper, Contracts.PUPPET_TAG), "one mule and one driver shown again");
            EcoTests.expect(helper, escort - 1, count(helper, Contracts.ESCORT_TAG), "the dead soldier stays dead");
            final Ground ground = ground(helper);
            final boolean alive = contracts.byId(contract.id) != null;
            clean(helper, contracts, contract);
            EcoTests.expect(helper, 0, ground.crates(), "no crate on the ground");
            EcoTests.check(helper, alive, "the caravan goes on");
            helper.succeed();
        });
    }

    /**
     * The contracts saved and loaded back (a restart): an offer with its escort money, a caravan on the road, one at the
     * buyer's door with crates still to file. Nothing of the escrow, the escort's money or the load is lost, and the next
     * contract gets a new id.
     */
    @GameTest(template = "empty", batch = "sabotage_b_rechargement_contrats", timeoutTicks = 100)
    public static void lesContratsSurviventAuRechargement(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract road = caravan(helper, contracts, 2);
        final Contract offer = new Contract(NEXT_ID.incrementAndGet(), SELLER, BUYER, Crate.PIERRE.id(), 7, 11);
        offer.escort = 1;
        offer.escortFromTreasury = 30;
        offer.escortFromPurse = 12;
        final Contract door = new Contract(NEXT_ID.incrementAndGet(), SELLER, BUYER, Crate.BLE.id(), 64, 3);
        door.state = Contract.WAITING;
        door.escrow = door.total();
        door.path = road.path.clone();
        door.progress = door.path.length - 1;
        door.left = 24;
        ArenaPickupTests.step(() -> clean(helper, contracts, road), () -> {
            road.swordsmenLeft = 1;
            final CompoundTag saved = contracts.save(new CompoundTag(), level.registryAccess());
            final Contracts back = load(saved, level);
            final CompoundTag offerTag = offer.save();
            final Contract offerBack = Contract.load(offerTag);
            final Contract doorBack = Contract.load(door.save());
            final Contract roadBack = back.byId(road.id);
            clean(helper, contracts, road);
            EcoTests.check(helper, roadBack != null, "the caravan on the road is saved");
            EcoTests.expect(helper, road.escrow, roadBack.escrow, "escrow of the caravan");
            EcoTests.expect(helper, road.left, roadBack.left, "crates of the caravan");
            EcoTests.check(helper, road.progress == roadBack.progress && roadBack.state == Contract.TRANSIT, "where it is on the road");
            EcoTests.expect(helper, 1, roadBack.swordsmenLeft, "the swordsman left");
            EcoTests.expect(helper, road.archersLeft, roadBack.archersLeft, "archers left");
            EcoTests.check(helper, roadBack.puppet == null && roadBack.escorts.isEmpty(), "no entity remembered: shown again fresh");
            EcoTests.expect(helper, 42, offerBack.escortPaid(), "the escort money of an offer");
            EcoTests.expect(helper, 12, offerBack.escortFromPurse, "the purse part, refunded to the purse");
            EcoTests.expect(helper, 24, doorBack.carried(), "crates still to file at the door");
            EcoTests.expect(helper, door.escrowDelivered(), doorBack.escrowDelivered(), "the seller's earned part");
            final long next = back.dispatchImperial(level.getServer(), SELLER, Crate.BOIS, 1, road.path).id;
            EcoTests.check(helper, saved.getLong("next") >= 1 && next == saved.getLong("next"), "the id counter carries on after the reload: " + next + " vs " + saved.getLong("next"));
            helper.succeed();
        });
    }

    private static Contracts load(final CompoundTag tag, final ServerLevel level)
    {
        try
        {
            final Method method = Contracts.class.getDeclaredMethod("load", CompoundTag.class, net.minecraft.core.HolderLookup.Provider.class);
            method.setAccessible(true);
            return (Contracts) method.invoke(null, tag, level.registryAccess());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Contracts.load not reachable", e);
        }
    }

    static long purse(final ServerPlayer player)
    {
        return Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
    }

    /**
     * An offer with an escort paid partly from one member's purse, withdrawn by another member: the purse part goes back to
     * the member who paid it, never to the one who withdraws; the treasury part to the treasury.
     */
    @GameTest(template = "empty", batch = "sabotage_b_escorte_rendue_au_payeur", timeoutTicks = 100)
    public static void lEscorteRetireeRevientACeluiQuiLAPayee(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final ServerPlayer payer = ArenaSessionTests.join(helper, ArenaSessionTests.profile());
        final ServerPlayer other = ArenaSessionTests.join(helper, ArenaSessionTests.profile());
        final Permissions perms = new Permissions((Colony) null);
        perms.addPlayer(payer.getUUID(), payer.getGameProfile().getName(), perms.getRankOfficer());
        perms.addPlayer(other.getUUID(), other.getGameProfile().getName(), perms.getRankOfficer());
        final int id = 9783;
        final IColony seller = (IColony) java.lang.reflect.Proxy.newProxyInstance(SabotageBCaravaneTests.class.getClassLoader(), new Class<?>[] {IColony.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getID" -> id;
              case "getDimension" -> Level.OVERWORLD;
              case "getName" -> "sab-" + id;
              case "getPermissions" -> perms;
              case "getWorld" -> level;
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              case "toString" -> "colonie-test-" + id;
              default -> throw new UnsupportedOperationException(method.getName());
          });
        final Contract offer = new Contract(NEXT_ID.incrementAndGet(), id, BUYER, Crate.PIERRE.id(), 7, 11);
        offer.escort = 1;
        offer.escortFromTreasury = 30;
        offer.escortFromPurse = 12;
        offer.escortPayer = payer.getUUID();
        contracts.all().add(offer);
        final RegionalTreasury treasury = RegionalTreasury.get(level.getServer());
        final long treasuryBefore = treasury.balance(seller);
        final long payerBefore = purse(payer);
        final long otherBefore = purse(other);
        final Runnable clean = () -> {
            contracts.all().remove(offer);
            treasury.credit(seller, treasuryBefore - treasury.balance(seller));
            ArenaSessionTests.leave(payer);
            ArenaSessionTests.leave(other);
        };
        ArenaPickupTests.step(clean, () -> {
            EcoTests.check(helper, contracts.cancel(other, seller, offer.id) == null, "the other member cannot withdraw the offer");
            EcoTests.expect(helper, payerBefore + 12, purse(payer), "the payer's purse after the offer is withdrawn");
            EcoTests.expect(helper, otherBefore, purse(other), "the purse of the member who withdrew");
            EcoTests.expect(helper, treasuryBefore + 30, treasury.balance(seller), "the treasury part");
            clean.run();
            helper.succeed();
        });
    }
}
