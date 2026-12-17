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
import fr.kodistan.interregne.politics.AllyAid;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * Sabotage of the city's paid services (pretest-complet, lot A): the stable-master's horses across a logout and a
 * double click, and the clan aid a town pays for an ally (a gift between towns from the treasury) asked twice and read
 * back after a restart.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageAServicesTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);
    private static final BlockPos BESIDE = new BlockPos(4, 1, 2);

    private SabotageAServicesTests()
    {
    }

    private static ShopkeeperEntity stable(final GameTestHelper helper)
    {
        ShopCatalogs.put(new ShopCatalog(SudShops.STABLE, "Essai", List.of(new ShopCatalog.Offer(0, new ItemStack(Items.SADDLE), 100, -1, 0)), List.of()));
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        check(vendor != null, "pas de type d'entité vendeur");
        vendor.setVendor(SudShops.STABLE);
        final BlockPos pos = helper.absolutePos(VENDOR);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    private static void buyHorse(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, 0, 1, ShopActionPayload.NO_QUOTE), from(player));
    }

    private static List<AbstractHorse> horses(final GameTestHelper helper, final UUID owner)
    {
        return helper.getLevel().getEntitiesOfClass(AbstractHorse.class, area(helper).inflate(16), h -> owner.equals(h.getOwnerUUID()));
    }

    /**
     * Horses bought, then a logout and a login: they are still the player's, the limit still holds after the login (no
     * horse paid and not given), a double click at the limit takes nothing, and once a horse is gone one more can be
     * bought, paid once.
     */
    @GameTest(template = "empty", batch = "sabotage_a_chevaux", timeoutTicks = 200)
    public static void theStableLimitSurvivesALogout(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = stable(helper);
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer first = ArenaSessionTests.join(helper, profile);
        place(helper, first, BESIDE);
        first.getInventory().clearContent();
        fund(first, 1_000);
        final ServerPlayer[] current = {first};
        final Runnable cleanup = () -> {
            horses(helper, profile.getId()).forEach(Entity::discard);
            vendor.discard();
            ArenaSessionTests.leave(current[0]);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            for (int i = 0; i < SudShops.MAX_HORSES; i++)
            {
                DoubleAchat.oublier(first);
                buyHorse(first, vendor);
            }
            expect(SudShops.MAX_HORSES, horses(helper, profile.getId()).size(), "chevaux achetés");
            expect(1_000 - 100L * SudShops.MAX_HORSES, purse(first), "bourse après les chevaux");
            ArenaSessionTests.leave(first);

            final ServerPlayer back = ArenaSessionTests.join(helper, profile);
            current[0] = back;
            place(helper, back, BESIDE);
            expect(1_000 - 100L * SudShops.MAX_HORSES, purse(back), "bourse après la reconnexion");
            DoubleAchat.oublier(back);
            buyHorse(back, vendor);
            buyHorse(back, vendor);
            expect(SudShops.MAX_HORSES, horses(helper, profile.getId()).size(), "chevaux après un achat au-delà de la limite, reconnecté");
            expect(1_000 - 100L * SudShops.MAX_HORSES, purse(back), "bourse après un achat refusé");
        });
        helper.runAfterDelay(DoubleAchat.TICKS + 2, () -> ArenaPickupTests.step(cleanup, () -> {
            final ServerPlayer back = current[0];
            horses(helper, profile.getId()).getFirst().discard();
            buyHorse(back, vendor);
            buyHorse(back, vendor);
            expect(SudShops.MAX_HORSES, horses(helper, profile.getId()).size(), "chevaux après un double clic, un cheval rentré");
            expect(1_000 - 100L * (SudShops.MAX_HORSES + 1), purse(back) + coinsOnGround(helper), "bourse après un double clic sur un cheval");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * The clan aid one town pays for an ally from its treasury: asked twice, it is paid once; read back after a restart the
     * reserve is whole and asking again pays nothing; a broken alliance takes the reserve (the rule) but no money.
     */
    @GameTest(template = "empty", batch = "sabotage_a_aide_de_clan", timeoutTicks = 100)
    public static void theClanAidIsPaidOnceAndSurvivesARestart(final GameTestHelper helper)
    {
        final AllyAid aid = AllyAid.get(helper.getLevel().getServer());
        final int helperId = 990_001;
        final int helpedId = 990_002;
        final long full = AllyAid.max() * AllyAid.price();
        final long[] treasury = {full * 3};
        final Runnable cleanup = () -> {
            aid.removeColony(helperId);
            aid.removeColony(helpedId);
        };
        ArenaPickupTests.step(cleanup, () -> {
            final java.util.function.LongPredicate pay = cost -> {
                if (cost < 0 || cost > treasury[0])
                {
                    return false;
                }
                treasury[0] -= cost;
                return true;
            };
            check(aid.refill(helperId, helpedId, true, pay) == null, "première réserve refusée");
            check(aid.refill(helperId, helpedId, true, pay) != null, "réserve payée une seconde fois");
            expect(full * 2, treasury[0], "trésor après deux demandes");
            expect(AllyAid.max(), aid.reserve(helperId, helpedId), "réserve après deux demandes");

            final AllyAid reloaded = reload(helper.getLevel(), aid);
            expect(AllyAid.max(), reloaded.reserve(helperId, helpedId), "réserve relue après un redémarrage");
            expect(0, reloaded.refillCost(helperId, helpedId), "réserve à repayer après un redémarrage");
            check(reloaded.refill(helperId, helpedId, true, pay) != null, "réserve repayée après un redémarrage");
            expect(full * 2, treasury[0], "trésor après le redémarrage");

            check(aid.refill(helperId, helpedId, false, pay) != null, "réserve payée pour une ville qui n'est pas alliée");
            aid.forget(helperId, helpedId);
            expect(0, aid.reserve(helperId, helpedId), "réserve gardée après la rupture");
            check(aid.refill(helperId, helpedId, true, pay) == null, "nouvelle réserve refusée après une rupture");
            expect(full, treasury[0], "trésor après la nouvelle réserve");
            cleanup.run();
            helper.succeed();
        });
    }
}
