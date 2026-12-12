package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.boutiques.Boutiques;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.shop.Vendors;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The city's real vendors, with their shipped catalogues ({@code ./gradlew runGameTestServer}): one purchase at each
 * shop, exactly the price taken, the item given with its components; the inn's night, the banker, the crier. The
 * gametest server has no RPG mods, so the modded lines of a catalogue are simply absent here: the test buys the
 * cheapest line that did load.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class BoutiquesTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);
    private static final List<String> SHOPS = List.of("armurier", "mage", "enchanteur", "apothicaire", "marchand_bazar", "joaillier", "aubergiste");

    private BoutiquesTests()
    {
    }

    private static ShopkeeperEntity vendor(final GameTestHelper helper, final String id, final BlockPos at)
    {
        Boutiques.register();
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        if (vendor == null)
        {
            throw new IllegalStateException("no vendor entity type");
        }
        vendor.setVendor(id);
        final BlockPos pos = helper.absolutePos(at);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    private static ServerPlayer customer(final GameTestHelper helper, final long money)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-" + UUID.randomUUID().toString().substring(0, 5)));
        final BlockPos at = helper.absolutePos(VENDOR.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), money, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(BoutiquesTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static long dropped(final GameTestHelper helper)
    {
        final AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
    }

    private static ShopCatalog.Offer cheapest(final GameTestHelper helper, final ShopCatalog catalog)
    {
        ShopCatalog.Offer best = null;
        for (final ShopCatalog.Offer offer : catalog.offers())
        {
            if (!offer.limited() && (best == null || offer.price() < best.price()))
            {
                best = offer;
            }
        }
        if (best == null)
        {
            helper.fail("no unlimited offer loaded in " + catalog.vendor());
            throw new IllegalStateException();
        }
        return best;
    }

    @GameTest(template = "empty")
    public static void everyShopSellsItsCheapestLine(final GameTestHelper helper)
    {
        for (final String id : SHOPS)
        {
            final ShopCatalog catalog = ShopCatalogs.get(id);
            if (catalog == null || catalog.offers().isEmpty())
            {
                helper.fail("no catalogue loaded for " + id);
                return;
            }
            final ShopCatalog.Offer offer = cheapest(helper, catalog);
            final ShopkeeperEntity vendor = vendor(helper, id, VENDOR);
            final long start = 1_000;
            final ServerPlayer player = customer(helper, start);
            final long droppedBefore = dropped(helper);
            ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, offer.index()), from(player));
            final int held = player.getInventory().countItem(offer.item().getItem());
            if (held < offer.item().getCount())
            {
                helper.fail(id + ": " + offer.item().getHoverName().getString() + " not delivered (" + held + ")");
                return;
            }
            final long left = Wallet.value(new PlayerMainInvWrapper(player.getInventory())) + dropped(helper) - droppedBefore;
            if (left != start - offer.price())
            {
                helper.fail(id + ": purse " + left + " after buying at " + offer.price() + ", expected " + (start - offer.price()));
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aDishKeepsItsEffects(final GameTestHelper helper)
    {
        final ShopCatalog inn = ShopCatalogs.get("aubergiste");
        ShopCatalog.Offer dish = null;
        for (final ShopCatalog.Offer offer : inn.offers())
        {
            if (offer.category().equals("Plats"))
            {
                dish = offer;
                break;
            }
        }
        if (dish == null)
        {
            helper.fail("no dish in the inn's catalogue");
            return;
        }
        final ShopkeeperEntity vendor = vendor(helper, "aubergiste", VENDOR);
        final ServerPlayer player = customer(helper, 500);
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, dish.index()), from(player));
        for (final ItemStack stack : player.getInventory().items)
        {
            if (stack.getItem() == dish.item().getItem())
            {
                final var food = stack.get(DataComponents.FOOD);
                if (food == null || food.effects().isEmpty())
                {
                    helper.fail("the dish lost its food effects");
                    return;
                }
                helper.succeed();
                return;
            }
        }
        helper.fail("the dish was not delivered");
    }

    /** A fake player whose item use can be ticked by hand: the stock one never ticks. */
    private static final class Eater extends FakePlayer
    {
        Eater(final ServerLevel level)
        {
            super(level, new GameProfile(UUID.randomUUID(), "convive-" + UUID.randomUUID().toString().substring(0, 4)));
        }

        void chew()
        {
            updateUsingItem(getUseItem());
        }
    }

    /**
     * Every line the inn serves (dishes, the four ex-drinks, provisions) is eaten the way a player eats it: a right click
     * ({@code use}) has to start the use, the use runs its full duration tick by tick, and the line's effects land. Calling
     * {@code finishUsingItem} straight away would pass even for an item whose click never starts eating.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyInnDishIsEdible(final GameTestHelper helper)
    {
        final ShopCatalog inn = ShopCatalogs.get("aubergiste");
        if (inn == null)
        {
            helper.fail("no catalogue loaded for the inn");
            return;
        }
        final Eater player = new Eater(helper.getLevel());
        final BlockPos at = helper.absolutePos(VENDOR);
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        final List<String> refused = new ArrayList<>();
        int eaten = 0;
        for (final ShopCatalog.Offer offer : inn.offers())
        {
            if (offer.category().equals("Chambre"))
            {
                continue;
            }
            final ItemStack stack = offer.item().copyWithCount(1);
            final String name = BuiltInRegistries.ITEM.getKey(stack.getItem()) + " (" + stack.getHoverName().getString() + ")";
            player.removeAllEffects();
            player.getFoodData().setFoodLevel(0);
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            final InteractionResultHolder<ItemStack> click = stack.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            if (!click.getResult().consumesAction() || !player.isUsingItem())
            {
                refused.add(name + " : le clic droit ne lance pas la consommation (" + click.getResult() + ")");
                player.stopUsingItem();
                continue;
            }
            final int duration = player.getUseItem().getUseDuration(player);
            int ticks = 0;
            while (player.isUsingItem() && ticks <= duration + 5)
            {
                player.chew();
                ticks++;
            }
            if (player.isUsingItem() || ticks != duration)
            {
                refused.add(name + " : consommation pas finie en " + duration + " ticks (" + ticks + ")");
                player.stopUsingItem();
                continue;
            }
            if (player.getFoodData().getFoodLevel() <= 0)
            {
                refused.add(name + " : mangé sans nourrir");
                continue;
            }
            final FoodProperties food = offer.item().get(DataComponents.FOOD);
            if (food != null)
            {
                for (final FoodProperties.PossibleEffect effect : food.effects())
                {
                    if (!player.hasEffect(effect.effect().getEffect()))
                    {
                        refused.add(name + " : effet " + effect.effect().getEffect().getRegisteredName() + " absent");
                    }
                }
            }
            eaten++;
        }
        if (!refused.isEmpty())
        {
            helper.fail(String.join(" ; ", refused));
            return;
        }
        if (eaten < 21)
        {
            helper.fail("only " + eaten + " lines of the inn loaded and eaten, expected 21");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aNightAtTheInnRestsAndSetsTheSpawn(final GameTestHelper helper)
    {
        final ShopCatalog inn = ShopCatalogs.get("aubergiste");
        ShopCatalog.Offer night = null;
        for (final ShopCatalog.Offer offer : inn.offers())
        {
            if (offer.category().equals("Chambre"))
            {
                night = offer;
            }
        }
        if (night == null)
        {
            helper.fail("no night's rest in the inn's catalogue");
            return;
        }
        final ShopkeeperEntity vendor = vendor(helper, "aubergiste", VENDOR);
        final ServerPlayer player = customer(helper, 200);
        player.setHealth(3.0F);
        player.getFoodData().setFoodLevel(4);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 600));
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, night.index()), from(player));
        final long left = Wallet.value(new PlayerMainInvWrapper(player.getInventory())) + dropped(helper);
        if (left != 200 - night.price())
        {
            helper.fail("the night cost " + (200 - left) + ", expected " + night.price());
            return;
        }
        if (player.getHealth() < player.getMaxHealth() || player.getFoodData().getFoodLevel() < 20)
        {
            helper.fail("not rested: " + player.getHealth() + " health, " + player.getFoodData().getFoodLevel() + " food");
            return;
        }
        if (player.hasEffect(MobEffects.POISON) || !player.hasEffect(MobEffects.ABSORPTION))
        {
            helper.fail("a night clears poison and leaves absorption");
            return;
        }
        if (player.getRespawnPosition() == null || !player.getRespawnPosition().equals(vendor.blockPosition()))
        {
            helper.fail("the respawn point is " + player.getRespawnPosition() + ", not the inn " + vendor.blockPosition());
            return;
        }
        if (player.getInventory().countItem(night.item().getItem()) != 0)
        {
            helper.fail("a night is a service, not a bed handed over");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theBankerOpensTheBankAtHisCounter(final GameTestHelper helper)
    {
        final ShopkeeperEntity banker = vendor(helper, "banquier", VENDOR);
        helper.setBlock(VENDOR.east(), Couronnes.GUICHET.get().defaultBlockState());
        final ServerPlayer player = customer(helper, 0);
        if (!ShopBehaviour.of("banquier").interact(player, banker))
        {
            helper.fail("the banker did not handle the click himself");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCrierHandlesTheClickHimself(final GameTestHelper helper)
    {
        final ShopkeeperEntity crier = vendor(helper, "crieur_marche", VENDOR);
        final ServerPlayer player = customer(helper, 0);
        if (!ShopBehaviour.of("crieur_marche").interact(player, crier))
        {
            helper.fail("the crier did not handle the click himself");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPasserByTalksAndStandsWhileTheCrowdWalksOnTheClients(final GameTestHelper helper)
    {
        // The crowd of the streets walks on the clients (cite/foule): a passer-by entity strolls only under the measuring switch,
        // as the old crowd did; otherwise it answers but stands where it was put, like those of the squares
        final boolean strolls = Vendors.walks("passant");
        final ShopkeeperEntity walker = vendor(helper, "passant", VENDOR);
        final ShopkeeperEntity guard = vendor(helper, "garde_imperial", VENDOR.east(4));
        final ServerPlayer player = customer(helper, 0);
        if (!ShopBehaviour.of("passant").interact(player, walker) || !ShopBehaviour.of("garde_imperial").interact(player, guard))
        {
            helper.fail("a figurant did not answer the click himself");
            return;
        }
        helper.runAfterDelay(3, () -> {
            final boolean moves = walker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0 && walker.hasRestriction();
            if (strolls && !moves)
            {
                helper.fail("under the measuring switch, the passer-by cannot stroll around its spot");
            }
            else if (!strolls && (moves || walker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) != 0))
            {
                helper.fail("a passer-by entity strolls although the crowd walks on the clients");
            }
            else if (guard.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) != 0)
            {
                helper.fail("the guard left his post");
            }
            else
            {
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty")
    public static void everyVendorHasAnId(final GameTestHelper helper)
    {
        for (final String id : SHOPS)
        {
            if (!Vendors.known(id))
            {
                helper.fail(id + " is not a known vendor");
                return;
            }
        }
        helper.succeed();
    }
}
