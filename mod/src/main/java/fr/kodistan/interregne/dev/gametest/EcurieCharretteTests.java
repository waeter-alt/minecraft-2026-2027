package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.EcurieActionPayload;
import fr.kodistan.interregne.ecurie.EcurieData;
import fr.kodistan.interregne.ecurie.EcurieService;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.MontureEntites;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import icy.betterhorses.net.IHorseData;
import icy.betterhorses.net.entity.HorseCartEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Carts at the town's Écurie, every step played as a click: through the payload's handler ({@code EcurieService.onAction}),
 * never through the test command. A draft horse leaves hitched to the large cart, bought in the button; a horse that is not
 * one is refused it before anything is paid; a hitched horse does not answer the whistle; putting it away unhitches it and
 * gives the cart back, refused while the cart's chest holds something; a horse wounded while hitched, once rested, leaves
 * unhitched with its cart and its chest's content given back; the cart carried leaves again for free; no cart stays
 * in the world once the horse is in its box. A stand-in town holds the Écurie, as in EcurieVilleBoxTests.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcurieCharretteTests
{
    private static final int COLONIE = 9473;

    private static final BlockPos HUTTE          = new BlockPos(8, 1, 13);
    private static final BlockPos DANS_LA_GRANGE = new BlockPos(8, 1, 10);

    private EcurieCharretteTests()
    {
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final Map<BlockPos, IBuilding> buildings)
    {
        return (T) Proxy.newProxyInstance(EcurieCharretteTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> COLONIE;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-ecurie-charrette";
                case "getBuildingManager" -> stub(IRegisteredStructureManager.class, buildings);
                case "getBuildings" -> buildings;
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of() : returned == Map.class ? Map.of()
                  : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
                  : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                    ? stub(token.getRawType(), buildings)
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, buildings) : null;
            };
        });
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(EcurieCharretteTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    /** One click in the boxes' window. */
    private static void clic(final ServerPlayer player, final EcurieActionPayload payload)
    {
        DoubleAchat.oublier(player);
        EcurieService.onAction(payload, from(player));
    }

    private static List<HorseCartEntity> charrettes(final GameTestHelper helper)
    {
        final BlockPos o = helper.absolutePos(BlockPos.ZERO);
        return helper.getLevel().getEntitiesOfClass(HorseCartEntity.class, new AABB(o).inflate(64), e -> !e.isRemoved());
    }

    @GameTest(template = "empty_large", batch = "ecurieCharrette", timeoutTicks = 200)
    public static void aCartIsHitchedFromTheStableMastersWindow(final GameTestHelper helper)
    {
        for (int x = 0; x < 16; x++)
        {
            for (int z = 0; z < 16; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y < 5; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Map<BlockPos, IBuilding> buildings = new HashMap<>();
        final IColony ville = stub(IColony.class, buildings);
        final BlockPos hutte = helper.absolutePos(HUTTE);
        final IBuilding ecurie = EcurieHutte.ENTRY.get().produceBuilding(hutte, ville);
        ecurie.setRotationMirror(RotationMirror.NONE);
        ecurie.setCorners(hutte.offset(-6, -1, -6), hutte.offset(6, 8, 2));
        ecurie.setBuildingLevel(1);
        buildings.put(hutte, ecurie);
        final UUID moi = player.getUUID();
        try
        {
            helper.assertTrue(Montures.disponible(), "Icy's Better Horses is loaded on the GameTest server (env/mods.txt: gametest icys-better-horses)");
            EcurieService.villeDe = (server, joueur) -> joueur.equals(moi) ? ville : null;
            stand(helper, player, DANS_LA_GRANGE);
            player.getInventory().clearContent();
            Wallet.give(new PlayerMainInvWrapper(player.getInventory()), 2_000, stack -> helper.fail("the starting purse overflowed"));
            final Monture belge = Montures.donner(player, Race.BELGE).monture();
            final Monture islandais = Montures.donner(player, Race.ISLANDAIS).monture();
            helper.assertTrue(belge != null && islandais != null, "two horses given");
            helper.assertTrue(MontureEntites.trait(helper.getLevel(), Race.BELGE) && !MontureEntites.trait(helper.getLevel(), Race.ISLANDAIS),
              "the Belge is a draft horse for the mod, the Islandais is not");
            final EcurieStatePayload etat = EcurieService.etat(player, EcurieStatePayload.Ecran.BOX, EcurieService.VILLE, null, null);
            helper.assertTrue(etat.vue(belge.id).trait() && !etat.vue(islandais.id).trait(), "the window is told which horse is a draft one");

            // Not a draft horse: the large cart is refused before anything is paid or leaves
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.CHOISIR, islandais.id, 0));
            helper.assertTrue(EcurieData.get(player.server).trouver(moi).active() == islandais, "the Islandais is the mount");
            final long avant = CitePurse.of(player).total();
            clic(player, EcurieActionPayload.atteler(EcurieService.VILLE, islandais.id, Charrette.CHARIOT, Charrette.CHARIOT.prix));
            helper.assertTrue(!islandais.dehors() && Montures.trouver(player.server, islandais) == null && player.getVehicle() == null,
              "refused: the Islandais stays in its box");
            helper.assertTrue(CitePurse.of(player).total() == avant, "refused: nothing paid");
            helper.assertTrue(charrettes(helper).isEmpty(), "refused: no cart in the world");

            // A draft horse leaves hitched to the large cart, bought in the button
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.CHOISIR, belge.id, 0));
            clic(player, EcurieActionPayload.atteler(EcurieService.VILLE, belge.id, Charrette.CHARIOT, Charrette.CHARIOT.prix - 1));
            helper.assertTrue(!belge.dehors() && CitePurse.of(player).total() == avant, "a price that changed is refused, nothing paid");
            clic(player, EcurieActionPayload.atteler(EcurieService.VILLE, belge.id, Charrette.CHARIOT, Charrette.CHARIOT.prix));
            final AbstractHorse horse = Montures.trouver(player.server, belge);
            helper.assertTrue(horse != null && belge.dehors(), "the Belge is out");
            helper.assertTrue(player.getVehicle() == horse, "the player leaves in the saddle");
            helper.assertTrue(MontureEntites.attele(horse) && MontureEntites.charrette(horse) == Charrette.CHARIOT, "harnessed to the large cart");
            final Entity cart = MontureEntites.charretteDe(horse);
            helper.assertTrue(cart instanceof HorseCartEntity c && c.boundHorse() == horse && IHorseData.of(horse).bh_getCartEntity() == c,
              "the cart is in the world at once, bound to the horse and to its rig");
            helper.assertTrue(charrettes(helper).size() == 1, "one cart, got " + charrettes(helper).size());
            helper.assertTrue(CitePurse.of(player).total() == avant - Charrette.CHARIOT.prix, "the large cart is paid " + Charrette.CHARIOT.prix);
            helper.assertTrue(Charrette.CHARIOT.dans(player.getInventory()) == 0, "the cart bought is on the horse, not in the inventory");

            // Hitched: the whistle is refused
            player.stopRiding();
            stand(helper, player, DANS_LA_GRANGE);
            final String sifflet = Montures.appeler(player);
            helper.assertTrue(sifflet != null && sifflet.contains("attelé"), "the whistle is refused while hitched, got " + sifflet);
            helper.assertTrue(Montures.trouver(player.server, belge) == horse && !cart.isRemoved(), "the whistle moved nothing");

            // Put away while its cart's chest holds something: refused, nothing lost
            final var coffre = IHorseData.of(horse).bh_getCartChestContainer();
            coffre.setItem(0, new ItemStack(Items.WHEAT));
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, belge.id, 0));
            helper.assertTrue(belge.dehors() && !cart.isRemoved() && MontureEntites.attele(horse), "a full cart chest: the horse stays out, hitched");
            coffre.setItem(0, ItemStack.EMPTY);

            // Put away: unhitched, the cart given back, no cart left in the world
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, belge.id, 0));
            helper.assertTrue(!belge.dehors() && Montures.trouver(player.server, belge) == null, "the Belge is back in its box");
            helper.assertTrue(cart.isRemoved() && charrettes(helper).isEmpty(), "no cart left behind");
            helper.assertTrue(Charrette.CHARIOT.dans(player.getInventory()) == 1, "the large cart is in the inventory");

            // The cart carried leaves again for free
            final long apres = CitePurse.of(player).total();
            clic(player, EcurieActionPayload.atteler(EcurieService.VILLE, belge.id, Charrette.CHARIOT, 0));
            final AbstractHorse encore = Montures.trouver(player.server, belge);
            helper.assertTrue(encore != null && MontureEntites.charrette(encore) == Charrette.CHARIOT && charrettes(helper).size() == 1,
              "hitched again with the cart carried");
            helper.assertTrue(CitePurse.of(player).total() == apres && Charrette.CHARIOT.dans(player.getInventory()) == 0, "nothing paid, the cart taken from the inventory");

            // Wounded while hitched, its cart's chest full: back in its box still harnessed. Once rested, a plain departure
            // unhitches it and gives back the cart and everything its chest held
            player.stopRiding();
            stand(helper, player, DANS_LA_GRANGE);
            // A chest set on the cart, as a player does: the mod keeps the chest's content in the horse's save only with one
            IHorseData.of(encore).bh_setCartChest(new ItemStack(Items.CHEST));
            IHorseData.of(encore).bh_getCartChestContainer().setItem(3, new ItemStack(Items.WHEAT, 17));
            final int coffres = player.getInventory().countItem(Items.CHEST);
            encore.kill();
            helper.assertTrue(!belge.dehors() && Montures.trouver(player.server, belge) == null && charrettes(helper).isEmpty(),
              "wounded: the Belge is back in its box, its cart out of the world");
            reposFini(belge);
            final int ble = player.getInventory().countItem(Items.WHEAT);
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.PARTIR, belge.id, 0));
            final AbstractHorse gueri = Montures.trouver(player.server, belge);
            helper.assertTrue(gueri != null && !MontureEntites.attele(gueri) && charrettes(helper).isEmpty(), "rested, « Partir en selle »: unhitched, no cart");
            helper.assertTrue(player.getInventory().countItem(Items.WHEAT) == ble + 17, "the 17 wheat of the cart's chest are given back, got "
              + (player.getInventory().countItem(Items.WHEAT) - ble));
            helper.assertTrue(Charrette.CHARIOT.dans(player.getInventory()) == 1 && player.getInventory().countItem(Items.CHEST) == coffres + 1,
              "the large cart and the chest set on it are given back");
            helper.assertTrue(MontureEntites.coffreCharretteVide(gueri), "the cart's chest is emptied: nothing comes back twice");

            // A plain departure from the box leaves the cart behind in the inventory
            player.stopRiding();
            stand(helper, player, DANS_LA_GRANGE);
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, belge.id, 0));
            clic(player, EcurieActionPayload.atteler(EcurieService.VILLE, belge.id, Charrette.CHARIOT, 0));
            player.stopRiding();
            stand(helper, player, DANS_LA_GRANGE);
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, belge.id, 0));
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.PARTIR, belge.id, 0));
            final AbstractHorse seul = Montures.trouver(player.server, belge);
            helper.assertTrue(seul != null && !MontureEntites.attele(seul) && charrettes(helper).isEmpty(), "« Partir en selle »: no cart");
            player.stopRiding();
            stand(helper, player, DANS_LA_GRANGE);
            clic(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, belge.id, 0));
            helper.assertTrue(!belge.dehors() && charrettes(helper).isEmpty(), "back in its box, no cart in the world");
            helper.succeed();
        }
        finally
        {
            EcurieService.villeDe = fr.kodistan.interregne.politics.Membership::colonyOf;
            player.stopRiding();
            for (final HorseCartEntity c : charrettes(helper))
            {
                c.discard();
            }
            ArenaSessionTests.leave(player);
        }
    }

    /** The wound's rest over at once (the record keeps it package-private, as nothing else may shorten it). */
    private static void reposFini(final Monture monture)
    {
        try
        {
            final java.lang.reflect.Field fin = Monture.class.getDeclaredField("reposFin");
            fin.setAccessible(true);
            fin.setLong(monture, 0L);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static void stand(final GameTestHelper helper, final ServerPlayer player, final BlockPos at)
    {
        final Vec3 pieds = Vec3.atBottomCenterOf(helper.absolutePos(at));
        player.teleportTo(helper.getLevel(), pieds.x, pieds.y, pieds.z, 0, 0);
    }
}
