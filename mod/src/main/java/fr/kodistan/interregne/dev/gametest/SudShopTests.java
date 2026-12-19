package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;

/**
 * The south's two service vendors on a real server ({@code ./gradlew runGameTestServer}): the smith repairs for the price of
 * the missing durability and nothing else is touched, nothing to repair costs nothing; the stable-master hands over a
 * tamed, saddled, named horse with the stats of its line, takes exactly its price, and stops after three horses, one horse
 * per click whatever count the click asks.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SudShopTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);

    private SudShopTests()
    {
    }

    private static ShopkeeperEntity vendor(final GameTestHelper helper, final String id, final List<ShopCatalog.Offer> offers)
    {
        ShopCatalogs.put(new ShopCatalog(id, "Essai", offers, List.of()));
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        if (vendor == null)
        {
            throw new IllegalStateException("no vendor entity type");
        }
        vendor.setVendor(id);
        final BlockPos pos = helper.absolutePos(VENDOR);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    private static ServerPlayer customer(final GameTestHelper helper, final long money)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-sud"));
        final BlockPos at = helper.absolutePos(VENDOR.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), money, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    /** Money goes in after the held items are set: the first free slots are the ones the hand would overwrite. */
    private static void fund(final GameTestHelper helper, final ServerPlayer player, final long money)
    {
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), money, stack -> helper.fail("the starting purse overflowed"));
    }

    private static long purse(final GameTestHelper helper, final ServerPlayer player)
    {
        final AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
        final long dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
        return Wallet.value(new PlayerMainInvWrapper(player.getInventory())) + dropped;
    }

    private static void buy(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
    {
        buy(player, vendor, index, 1);
    }

    private static void buy(final ServerPlayer player, final ShopkeeperEntity vendor, final int index, final int count)
    {
        // Clicks spaced as a player's, never a double click (see DoubleAchat): these tests buy again on purpose
        DoubleAchat.oublier(player);
        final IPayloadContext context = (IPayloadContext) Proxy.newProxyInstance(SudShopTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
          (proxy, method, args) -> {
              if (method.getName().equals("player"))
              {
                  return player;
              }
              throw new UnsupportedOperationException(method.getName());
          });
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, index, count, ShopActionPayload.NO_QUOTE), context);
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static List<ShopCatalog.Offer> repairs()
    {
        return List.of(new ShopCatalog.Offer(0, new ItemStack(Items.ANVIL), 0, -1, 0), new ShopCatalog.Offer(1, new ItemStack(Items.SMITHING_TABLE), 0, -1, 0));
    }

    @GameTest(template = "empty")
    public static void smithRepairsForTheMissingDurability(final GameTestHelper helper)
    {
        final ShopkeeperEntity smith = vendor(helper, SudShops.SMITH, repairs());
        final ServerPlayer player = customer(helper, 0);
        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(100);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        final ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.setDamageValue(40);
        player.getInventory().add(axe);
        fund(helper, player, 500);
        final long price = SudShops.repairPrice(sword);
        expect(helper, 3 + (100 + 7) / 8, price, "price of a sword missing 100 points");
        buy(player, smith, SudShops.REPAIR_HAND);
        helper.runAfterDelay(2, () -> {
            expect(helper, 0, player.getMainHandItem().getDamageValue(), "sword damage after the repair");
            expect(helper, 40, player.getInventory().items.stream().filter(i -> i.is(Items.IRON_AXE)).findFirst().orElse(ItemStack.EMPTY).getDamageValue(), "the axe in the bag is not touched by a repair of the hand");
            expect(helper, 500 - price, purse(helper, player), "purse after the repair");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void smithAsksNothingWhenThereIsNothingToRepair(final GameTestHelper helper)
    {
        final ShopkeeperEntity smith = vendor(helper, SudShops.SMITH, repairs());
        final ServerPlayer player = customer(helper, 0);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        fund(helper, player, 200);
        buy(player, smith, SudShops.REPAIR_HAND);
        buy(player, smith, SudShops.REPAIR_ALL);
        helper.runAfterDelay(2, () -> {
            expect(helper, 200, purse(helper, player), "purse when nothing needed repairing");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void smithRepairsEverythingWornAndCarried(final GameTestHelper helper)
    {
        final ShopkeeperEntity smith = vendor(helper, SudShops.SMITH, repairs());
        final ServerPlayer player = customer(helper, 0);
        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(50);
        final ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.setDamageValue(30);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
        fund(helper, player, 1_000);
        final long price = SudShops.repairPrice(sword) + SudShops.repairPrice(helmet);
        buy(player, smith, SudShops.REPAIR_ALL);
        helper.runAfterDelay(2, () -> {
            expect(helper, 0, sword.getDamageValue() + helmet.getDamageValue(), "damage left on the sword and the helmet");
            expect(helper, 1_000 - price, purse(helper, player), "purse after repairing everything");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void stableMasterHandsOverATamedSaddledHorse(final GameTestHelper helper)
    {
        final List<ShopCatalog.Offer> offers = List.of(new ShopCatalog.Offer(0, new ItemStack(Items.SADDLE), 480, -1, 0),
          new ShopCatalog.Offer(4, new ItemStack(Items.SADDLE), 4_000, -1, 0));
        final ShopkeeperEntity master = vendor(helper, SudShops.STABLE, offers);
        final ServerPlayer player = customer(helper, 10_000);
        buy(player, master, 4);
        helper.runAfterDelay(2, () -> {
            final List<AbstractHorse> horses = helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(player.blockPosition()).inflate(8),
              h -> player.getUUID().equals(h.getOwnerUUID()));
            expect(helper, 1, horses.size(), "horses owned by the buyer");
            final AbstractHorse horse = horses.get(0);
            if (!horse.isTamed() || !horse.isSaddled())
            {
                helper.fail("the horse must be tamed and saddled");
            }
            if (horse.getCustomName() == null || !horse.getCustomName().getString().startsWith("Étalon de parade de "))
            {
                helper.fail("the horse of the fifth line is the parade stallion");
            }
            if (Math.abs(horse.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 0.3375) > 1e-6)
            {
                helper.fail("the parade stallion is the fastest");
            }
            expect(helper, 6_000, purse(helper, player), "purse after the stallion");
            helper.succeed();
        });
    }

    /** A city stable-master whose marker puts the arrival spot (4 to the north, 14 to the east) on {@code front}. */
    private static ShopkeeperEntity cityMaster(final GameTestHelper helper, final BlockPos front)
    {
        final ShopkeeperEntity master = vendor(helper, SudShops.STABLE, List.of(new ShopCatalog.Offer(0, new ItemStack(Items.SADDLE), 100, -1, 0)));
        final BlockPos marker = front.relative(Direction.SOUTH, 4).relative(Direction.WEST, 14);
        master.setCite("sud_ecuries/ecuries/palefrenier", marker.getX() + 0.5, marker.getY(), marker.getZ() + 0.5, 180);
        return master;
    }

    private static BlockPos street(final GameTestHelper helper)
    {
        final BlockPos front = new BlockPos(12, 1, 8);
        for (int x = -3; x <= 3; x++)
        {
            for (int z = -3; z <= 3; z++)
            {
                helper.setBlock(front.offset(x, -1, z), Blocks.STONE);
                for (int y = 0; y < 4; y++)
                {
                    helper.setBlock(front.offset(x, y, z), Blocks.AIR);
                }
            }
        }
        return helper.absolutePos(front);
    }

    @GameTest(template = "empty_large")
    public static void aBoughtHorseIsRiddenOutToTheStreet(final GameTestHelper helper)
    {
        final BlockPos front = street(helper);
        final ShopkeeperEntity master = cityMaster(helper, front);
        // A real player: a FakePlayer can ride nothing
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.getInventory().clearContent();
        fund(helper, player, 1_000);
        final Boat boat = new Boat(helper.getLevel(), player.getX(), player.getY(), player.getZ());
        helper.getLevel().addFreshEntity(boat);
        player.startRiding(boat, true);
        buy(player, master, 0);
        if (!(player.getVehicle() instanceof AbstractHorse horse) || !player.getUUID().equals(horse.getOwnerUUID()))
        {
            helper.fail("the buyer must leave in the saddle of their horse, got " + player.getVehicle());
            return;
        }
        expect(helper, 0, Math.round(horse.position().distanceTo(Vec3.atBottomCenterOf(front))), "distance of the horse to the street spot");
        expect(helper, -90, Math.round(net.minecraft.util.Mth.wrapDegrees(horse.getYRot())), "the horse faces the street");
        expect(helper, 900, purse(helper, player), "purse after the horse");
        horse.discard();
        boat.discard();
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty_large")
    public static void aRefusedHorseMovesNobody(final GameTestHelper helper)
    {
        final ShopkeeperEntity master = cityMaster(helper, street(helper));
        final ServerPlayer player = customer(helper, 50);
        final Vec3 before = player.position();
        buy(player, master, 0);
        if (player.isPassenger() || !player.position().equals(before))
        {
            helper.fail("a refused purchase must not move the buyer");
        }
        expect(helper, 50, purse(helper, player), "purse after the refusal");
        helper.succeed();
    }

    @GameTest(template = "empty_large")
    public static void withNoRoomOutsideTheHorseStaysByTheBuyer(final GameTestHelper helper)
    {
        final ShopkeeperEntity master = cityMaster(helper, street(helper).above(30));
        final ServerPlayer player = customer(helper, 1_000);
        final Vec3 before = player.position();
        buy(player, master, 0);
        final List<AbstractHorse> horses = helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(player.blockPosition()).inflate(8),
          h -> player.getUUID().equals(h.getOwnerUUID()));
        expect(helper, 1, horses.size(), "horses owned by the buyer");
        if (player.isPassenger() || !player.position().equals(before))
        {
            helper.fail("with no safe spot the buyer stays where they are");
        }
        horses.get(0).discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stableMasterStopsAfterThreeHorses(final GameTestHelper helper)
    {
        final ShopkeeperEntity master = vendor(helper, SudShops.STABLE, List.of(new ShopCatalog.Offer(0, new ItemStack(Items.SADDLE), 100, -1, 0)));
        final ServerPlayer player = customer(helper, 10_000);
        for (int i = 0; i < 5; i++)
        {
            buy(player, master, 0);
        }
        helper.runAfterDelay(2, () -> {
            final int horses = helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(player.blockPosition()).inflate(8),
              h -> player.getUUID().equals(h.getOwnerUUID())).size();
            expect(helper, SudShops.MAX_HORSES, horses, "horses after five purchases");
            expect(helper, 10_000 - 100L * SudShops.MAX_HORSES, purse(helper, player), "purse after the refused purchases");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void horsesAreBoughtOneAtATime(final GameTestHelper helper)
    {
        final ShopkeeperEntity master = vendor(helper, SudShops.STABLE, List.of(new ShopCatalog.Offer(0, new ItemStack(Items.SADDLE), 100, -1, 0)));
        final ServerPlayer player = customer(helper, 10_000);
        buy(player, master, 0, 64);
        final int first = helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(player.blockPosition()).inflate(8),
          h -> player.getUUID().equals(h.getOwnerUUID())).size();
        expect(helper, 1, first, "horses after one click asking for 64");
        for (int i = 0; i < 4; i++)
        {
            buy(player, master, 0, 64);
        }
        helper.runAfterDelay(2, () -> {
            final int horses = helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(player.blockPosition()).inflate(8),
              h -> player.getUUID().equals(h.getOwnerUUID())).size();
            expect(helper, SudShops.MAX_HORSES, horses, "horses after five clicks asking for 64");
            expect(helper, 10_000 - 100L * SudShops.MAX_HORSES, purse(helper, player), "purse after the horses bought one at a time");
            helper.succeed();
        });
    }
}
