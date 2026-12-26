package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.region.Crate;
import icy.betterhorses.net.ModItems;
import icy.betterhorses.net.entity.CartType;
import icy.betterhorses.net.entity.HorseCartEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The merchants' caravans with Icy's Better Horses there: a draft horse pulling the large cart instead of the mule. The cart
 * comes and goes with its horse, nobody breaks it or climbs in, the horse's death leaves neither a cart nor its item on the
 * ground (the mod would set one down, {@code HorseCartEntity.strand}), and a cart saved with the chunk never comes back
 * without its contract. Forced to the mule, the mule stays a mule: the mod does not turn it into one of its horses.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CaravaneChariotTests
{
    /**
     * Ids of their own, away from CommerceTests' (9 000 and up). Each test has a batch of its own: they clean a wide area
     * around them (the road, the cart's drops), which would take the caravan of a test running beside them.
     */
    private static final AtomicLong NEXT_ID = new AtomicLong(19_000);

    private CaravaneChariotTests()
    {
    }

    private static Contract caravan(final GameTestHelper helper, final Contracts contracts)
    {
        for (int x = -2; x < 14; x++)
        {
            for (int z = -2; z < 12; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final Contract contract = new Contract(NEXT_ID.incrementAndGet(), 1, 2, Crate.BOIS.id(), 20, 5);
        contract.state = Contract.TRANSIT;
        contract.escrow = 100;
        contract.path = new long[20];
        for (int i = 0; i < contract.path.length; i++)
        {
            contract.path[i] = helper.absolutePos(new BlockPos(i / 2, 1, 2)).asLong();
        }
        contract.progress = 4.5;
        contracts.all().add(contract);
        return contract;
    }

    private static AABB area(final GameTestHelper helper)
    {
        return new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(32);
    }

    private static List<HorseCartEntity> carts(final GameTestHelper helper)
    {
        return helper.getLevel().getEntitiesOfClass(HorseCartEntity.class, area(helper), cart -> !cart.isRemoved());
    }

    private static int cartItems(final GameTestHelper helper)
    {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper), item -> !item.isRemoved() && item.getItem().is(ModItems.HORSE_CART)).size();
    }

    /** Takes away whatever the test left: the contract, the caravan's entities, the drops. */
    private static void clean(final GameTestHelper helper, final Contracts contracts, final Contract contract)
    {
        contracts.showOrHide(helper.getLevel().getServer(), helper.getLevel(), contract, false);
        contracts.all().remove(contract);
        for (final Entity entity : helper.getLevel().getEntitiesOfClass(Entity.class, area(helper), e -> e instanceof ItemEntity || e instanceof HorseCartEntity
          || e.getTags().contains(Contracts.PUPPET_TAG) || e.getTags().contains(Contracts.CART_TAG)))
        {
            entity.discard();
        }
    }

    private static void fail(final GameTestHelper helper, final Contracts contracts, final Contract contract, final String what)
    {
        clean(helper, contracts, contract);
        helper.fail(what);
    }

    /**
     * Shown, the caravan is a draft horse without AI pulling the large cart, marked as the caravan's and unbreakable, that
     * picks nobody up and keeps up with its horse; hidden, horse and cart leave together and the contract forgets both.
     */
    @GameTest(template = "empty", batch = "caravaneChariot_1", timeoutTicks = 100)
    public static void unChevalDeTraitTireLeGrandChariot(final GameTestHelper helper)
    {
        if (!Montures.disponible())
        {
            helper.fail("Icy's Better Horses must be loaded in the GameTests (env/mods.txt, line gametest)");
            return;
        }
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        contracts.showOrHide(level.getServer(), level, contract, true);
        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        final Entity cart = contract.cart == null ? null : level.getEntity(contract.cart);
        if (!(animal instanceof AbstractHorse horse) || animal instanceof Mule || !((Mob) animal).isNoAi() || !animal.getTags().contains(Contracts.PUPPET_TAG))
        {
            fail(helper, contracts, contract, "the caravan's animal must be a draft horse of the mod, without AI, found " + animal);
            return;
        }
        if (!(cart instanceof HorseCartEntity wagon))
        {
            fail(helper, contracts, contract, "the horse must pull a cart known to the contract, found " + cart);
            return;
        }
        if (wagon.type() != CartType.WAGON || wagon.boundHorse() != horse)
        {
            fail(helper, contracts, contract, "the cart must be the large one, bound to the caravan's horse: " + wagon.type() + ", bound to " + wagon.boundHorse());
            return;
        }
        if (!wagon.getTags().contains(Contracts.CART_TAG) || !wagon.isInvulnerable())
        {
            fail(helper, contracts, contract, "the cart must be marked as the caravan's and unbreakable");
            return;
        }
        wagon.hurt(level.damageSources().generic(), 1000);
        if (wagon.isRemoved())
        {
            fail(helper, contracts, contract, "a blow must not break the caravan's cart");
            return;
        }
        contract.progress = 10.5;
        contracts.movePuppet(level, contract);
        if (wagon.position().distanceTo(horse.position()) > 1.0)
        {
            fail(helper, contracts, contract, "the cart must move with its horse, " + wagon.position().distanceTo(horse.position()) + " blocks apart");
            return;
        }
        final UUID driver = contract.driver;
        // Out of the road tick while the mod's own ticks run: with no player near (and no real towns) it would put the
        // caravan away at once
        contracts.all().remove(contract);
        helper.runAfterDelay(20, () -> {
            contracts.all().add(contract);
            final Entity man = driver == null ? null : level.getEntity(driver);
            if (wagon.isRemoved() || level.getEntity(wagon.getUUID()) == null || !wagon.getUUID().equals(contract.cart))
            {
                fail(helper, contracts, contract, "the cart must stay with its horse while the caravan is shown");
                return;
            }
            if (man != null && man.getVehicle() != null)
            {
                fail(helper, contracts, contract, "the cart must pick nobody up: the driver sits in " + man.getVehicle());
                return;
            }
            if ((wagon.pickup() & HorseCartEntity.PICKUP_ON) != 0)
            {
                fail(helper, contracts, contract, "the caravan's cart must not pick up the mobs it passes, pickup " + wagon.pickup());
                return;
            }
            contracts.showOrHide(level.getServer(), level, contract, false);
            final boolean gone = horse.isRemoved() && wagon.isRemoved() && contract.puppet == null && contract.cart == null;
            final int left = carts(helper).size();
            clean(helper, contracts, contract);
            if (!gone || left != 0)
            {
                helper.fail("hidden, the caravan must take its horse and its cart away, " + left + " cart(s) left");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * The horse killed: the contract is lost and the crates drop, as with the mule, but neither the cart nor its item is
     * left on the ground, now or a few ticks later (the mod's death drops come after the death event).
     */
    @GameTest(template = "empty", batch = "caravaneChariot_2", timeoutTicks = 100)
    public static void laMortDuChevalNeLaisseNiCharretteNiSonObjet(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        contracts.showOrHide(level.getServer(), level, contract, true);
        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (!(animal instanceof AbstractHorse) || animal instanceof Mule || contract.cart == null)
        {
            fail(helper, contracts, contract, "no draft horse with its cart on the road");
            return;
        }
        animal.kill();
        final boolean gone = contracts.byId(contract.id) == null;
        final int cartsNow = carts(helper).size();
        final int itemsNow = cartItems(helper);
        helper.runAfterDelay(10, () -> {
            final int cartsLater = carts(helper).size();
            final int itemsLater = cartItems(helper);
            final int crates = level.getEntitiesOfClass(ItemEntity.class, area(helper)).stream().filter(item -> Crate.of(item.getItem()) == Crate.BOIS)
              .mapToInt(item -> item.getItem().getCount()).sum();
            clean(helper, contracts, contract);
            if (!gone)
            {
                helper.fail("the contract must end with its horse");
            }
            else if (cartsNow + cartsLater != 0)
            {
                helper.fail("no cart may stay after the horse's death: " + cartsNow + " at once, " + cartsLater + " later");
            }
            else if (itemsNow + itemsLater != 0)
            {
                helper.fail("the cart's item must not drop: " + itemsNow + " at once, " + itemsLater + " later");
            }
            else if (crates != 20)
            {
                helper.fail("the 20 crates must drop where the horse fell, found " + crates);
            }
            else
            {
                helper.succeed();
            }
        });
    }

    /**
     * After a restart the contract no longer knows its horse nor its cart (neither is saved with it): both, saved with the
     * chunk, are refused when they load, and no cart is left on the road.
     */
    @GameTest(template = "empty", batch = "caravaneChariot_3", timeoutTicks = 100)
    public static void aucuneCharretteOrphelineApresRechargement(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        contracts.showOrHide(level.getServer(), level, contract, true);
        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        final Entity cart = contract.cart == null ? null : level.getEntity(contract.cart);
        if (animal == null || cart == null)
        {
            fail(helper, contracts, contract, "no horse with its cart on the road");
            return;
        }
        final CompoundTag horseSaved = new CompoundTag();
        final CompoundTag cartSaved = new CompoundTag();
        animal.save(horseSaved);
        cart.save(cartSaved);
        if (Contract.load(contract.save()).cart != null)
        {
            fail(helper, contracts, contract, "the cart must not be saved with the contract");
            return;
        }
        // The restart: the entities leave with the chunk, the contract comes back without them
        contracts.showOrHide(level.getServer(), level, contract, false);
        final Entity horseBack = EntityType.loadEntityRecursive(horseSaved, level, e -> e);
        final Entity cartBack = EntityType.loadEntityRecursive(cartSaved, level, e -> e);
        if (horseBack == null || cartBack == null)
        {
            fail(helper, contracts, contract, "the saved horse and cart must read back");
            return;
        }
        final boolean cartIn = level.addFreshEntity(cartBack);
        final boolean horseIn = level.addFreshEntity(horseBack);
        helper.runAfterDelay(5, () -> {
            final int left = carts(helper).size();
            clean(helper, contracts, contract);
            if (cartIn || horseIn || left != 0)
            {
                helper.fail("a caravan's horse and cart must not come back without their contract: cart " + cartIn + ", horse " + horseIn + ", " + left + " cart(s) left");
                return;
            }
            helper.succeed();
        });
    }

    /** Without the cart (forced here as without the mod), the caravan keeps its mule, and the mod leaves it a mule. */
    @GameTest(template = "empty", batch = "caravaneChariot_4", timeoutTicks = 100)
    public static void laMuleResteUneMule(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        Contracts.muleForcee = true;
        try
        {
            contracts.showOrHide(level.getServer(), level, contract, true);
        }
        finally
        {
            Contracts.muleForcee = false;
        }
        final UUID id = contract.puppet;
        final Entity mule = id == null ? null : level.getEntity(id);
        if (!(mule instanceof Mule chested) || !chested.hasChest() || contract.cart != null)
        {
            fail(helper, contracts, contract, "forced to the mule, the caravan must have its chested mule and no cart, found " + mule);
            return;
        }
        contracts.all().remove(contract);
        helper.runAfterDelay(20, () -> {
            contracts.all().add(contract);
            final Entity later = level.getEntity(id);
            final boolean stillMule = later == mule && later.isAlive() && later.getType() == EntityType.MULE;
            final int left = carts(helper).size();
            clean(helper, contracts, contract);
            if (!stillMule || left != 0)
            {
                helper.fail("the caravan's mule must stay the same mule, without a cart: " + later + ", " + left + " cart(s)");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * R43: on the road the horse only ever goes forward, on the ticks where the server looks for players too (one in 20, where
     * nobody placed it after the mod had pulled it back), and it stays put once at the gate.
     */
    @GameTest(template = "empty", batch = "caravaneChariot_5", timeoutTicks = 200)
    public static void leChevalNeReculeJamais(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        contract.progress = 1;
        contracts.showOrHide(level.getServer(), level, contract, true);
        final Entity horse = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (horse == null)
        {
            fail(helper, contracts, contract, "no horse on the road");
            return;
        }
        // Ticked by hand: the server's own tick would put it away, no player being near
        contracts.all().remove(contract);
        final int[] tick = {0};
        final double[] last = {horse.getX()};
        final double[] worst = {0};
        final double[] gate = {0, 0};
        final double sens = Math.signum(contract.cell(contract.path.length - 1).getX() - contract.cell(0).getX());
        helper.onEachTick(() ->
        {
            tick[0]++;
            if (tick[0] <= 85)
            {
                contract.progress += 0.15;
                if (tick[0] % 20 == 0)
                {
                    contracts.showOrHide(level.getServer(), level, contract, true);
                }
                else
                {
                    contracts.movePuppet(level, contract);
                }
                worst[0] = Math.min(worst[0], (horse.getX() - last[0]) * sens);
                last[0] = horse.getX();
            }
            else if (tick[0] <= 110)
            {
                contract.state = Contract.WAITING;
                contracts.tickAchat(level.getServer(), level, contract, 0, false, false, id -> null, sink -> null);
                gate[tick[0] == 86 ? 0 : 1] = horse.getX();
            }
        });
        helper.runAfterDelay(115, () -> {
            contracts.all().add(contract);
            clean(helper, contracts, contract);
            helper.assertTrue(worst[0] > -0.001, "the horse stepped back " + -worst[0] + " blocks");
            helper.assertTrue(Math.abs(gate[0] - gate[1]) < 0.001, "the horse waiting at the gate moved " + Math.abs(gate[0] - gate[1]) + " blocks");
            helper.succeed();
        });
    }

    /** Its escort fighting, the whole caravan stands where the fight started, horse, cart and driver. */
    @GameTest(template = "empty", batch = "caravaneChariot_6", timeoutTicks = 100)
    public static void lEscorteQuiSeBatArreteLaCaravane(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final Contract contract = caravan(helper, contracts);
        contract.escort = 1;
        contract.swordsmenLeft = 2;
        contracts.showOrHide(level.getServer(), level, contract, true);
        final Entity horse = level.getEntity(contract.puppet);
        final Entity cart = level.getEntity(contract.cart);
        final Entity driver = level.getEntity(contract.driver);
        final Mob soldier = (Mob) level.getEntity(contract.escorts.getFirst());
        final var enemy = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(9, 1, 9));
        enemy.setInvulnerable(true);
        contracts.all().remove(contract);
        final double[] start = {horse.getX(), cart.getX(), driver.getX()};
        final double progress = contract.progress;
        final double[] moved = {0};
        helper.onEachTick(() ->
        {
            soldier.setTarget(enemy);
            contracts.tickAchat(level.getServer(), level, contract, 0.15, false, false, id -> null, sink -> null);
            moved[0] = Math.max(moved[0], Math.max(Math.abs(horse.getX() - start[0]), Math.max(Math.abs(cart.getX() - start[1]), Math.abs(driver.getX() - start[2]))));
        });
        helper.runAfterDelay(50, () -> {
            final boolean engaged = contract.engaged;
            enemy.discard();
            contracts.all().add(contract);
            clean(helper, contracts, contract);
            helper.assertTrue(engaged && contract.progress == progress, "a fighting escort must stop the caravan: engaged " + engaged + ", " + progress + " -> " + contract.progress);
            helper.assertTrue(moved[0] < 0.001, "the stopped caravan moved " + moved[0] + " blocks");
            helper.succeed();
        });
    }
}
