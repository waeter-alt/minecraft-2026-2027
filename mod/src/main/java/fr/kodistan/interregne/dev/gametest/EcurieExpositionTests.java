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
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.EcurieActionPayload;
import fr.kodistan.interregne.ecurie.EcurieAncres;
import fr.kodistan.interregne.ecurie.EcurieData;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import fr.kodistan.interregne.ecurie.EcurieService;
import fr.kodistan.interregne.ecurie.EcurieVille;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import icy.betterhorses.net.IHorseData;
import icy.betterhorses.net.inventory.GearSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The horses shown in the boxes of the town's Écurie (EcurieVille), through the real chain: the packets the stables' actions,
 * the whistle and a wound send, caught at {@link EcurieVille#envoi}; the safety net that sends nothing without a change and
 * everything again once the signature is forgotten (logout); no stables record created for a player without horses, no
 * horse in the world beyond the one that is out. The GameTest server has no town: a stand-in town holds a level 5 Écurie
 * whose hut block is in the test's space (as in EcurieVilleBoxTests).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcurieExpositionTests
{
    private static final int COLONIE = 9473;

    /** The hut block, test-relative: its way out is 9 blocks north, at (8, 1, 4). */
    private static final BlockPos HUTTE = new BlockPos(8, 1, 13);
    private static final BlockPos DANS_LA_GRANGE = new BlockPos(8, 1, 10);
    private static final BlockPos MARCHAND = new BlockPos(10, 1, 10);

    private EcurieExpositionTests()
    {
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new GameTestAssertException(what);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final Map<BlockPos, IBuilding> buildings)
    {
        return (T) Proxy.newProxyInstance(EcurieExpositionTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> COLONIE;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-ecurie-exposition";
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
        return (IPayloadContext) Proxy.newProxyInstance(EcurieExpositionTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    /** The packets this player got, in order. */
    private record Captures(UUID joueur, List<EcurieExpositionPayload> recus)
    {
        EcurieExpositionPayload dernier(final String apres)
        {
            check(!recus.isEmpty(), apres + " : aucune exposition envoyée");
            return recus.getLast();
        }

        /** Exactly one packet since {@code avant} packets, the one returned. */
        EcurieExpositionPayload un(final int avant, final String apres)
        {
            check(recus.size() == avant + 1, apres + " : " + (recus.size() - avant) + " expositions envoyées au lieu d'une");
            return recus.getLast();
        }
    }

    private static void agir(final ServerPlayer player, final EcurieActionPayload payload)
    {
        DoubleAchat.oublier(player);
        EcurieService.onAction(payload, from(player));
    }

    private static void stand(final GameTestHelper helper, final ServerPlayer player, final BlockPos at)
    {
        player.stopRiding();
        final Vec3 pieds = Vec3.atBottomCenterOf(helper.absolutePos(at));
        player.teleportTo(helper.getLevel(), pieds.x, pieds.y, pieds.z, 0, 0);
    }

    private static EcurieExpositionPayload.Apparence cheval(final EcurieExpositionPayload p, final int rang, final String quand)
    {
        final EcurieExpositionPayload.Box box = p.box(rang);
        check(box != null, quand + " : pas de box au rang " + rang);
        check(box.cheval().isPresent(), quand + " : le box " + rang + " devrait avoir son cheval");
        return box.cheval().get();
    }

    private static void vide(final EcurieExpositionPayload p, final int rang, final String quand)
    {
        final EcurieExpositionPayload.Box box = p.box(rang);
        check(box != null && box.cheval().isEmpty(), quand + " : le box " + rang + " devrait être vide");
    }

    private static int chevauxDansLeMonde(final GameTestHelper helper)
    {
        return helper.getLevel().getEntitiesOfClass(AbstractHorse.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(48)).size();
    }

    @GameTest(template = "empty_large", batch = "ecurieExposition", timeoutTicks = 200)
    public static void lesBoxSuiventChaqueCheval(final GameTestHelper helper)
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
        final ServerPlayer autre = ArenaSessionTests.player(helper);
        final Map<BlockPos, IBuilding> buildings = new HashMap<>();
        final IColony ville = stub(IColony.class, buildings);
        final BlockPos hutte = helper.absolutePos(HUTTE);
        final IBuilding ecurie = EcurieHutte.ENTRY.get().produceBuilding(hutte, ville);
        ecurie.setRotationMirror(RotationMirror.NONE);
        ecurie.setCorners(hutte.offset(-6, -1, -6), hutte.offset(6, 8, 2));
        ecurie.setBuildingLevel(5);
        buildings.put(hutte, ecurie);
        final UUID moi = player.getUUID();
        final UUID lui = autre.getUUID();
        final Captures captures = new Captures(moi, new ArrayList<>());
        final Captures siennes = new Captures(lui, new ArrayList<>());
        final BlockPos marchandPos = helper.absolutePos(MARCHAND);
        final ShopkeeperEntity marchand = (ShopkeeperEntity) CiteSpawns.get(helper.getLevel().getServer()).apply(helper.getLevel(),
          new Marker(Marker.Kind.PNJ, marchandPos.getX(), marchandPos.getY(), marchandPos.getZ(), Direction.WEST, Ecuries.MARCHAND,
            "essai/exposition-" + UUID.randomUUID() + "/" + Ecuries.MARCHAND), marchandPos);
        try
        {
            EcurieService.villeDe = (server, joueur) -> joueur.equals(moi) || joueur.equals(lui) ? ville : null;
            EcurieVille.villeDe = EcurieService.villeDe;
            EcurieVille.envoi = (p, payload) -> {
                if (p.getUUID().equals(moi))
                {
                    captures.recus().add(payload);
                }
                else if (p.getUUID().equals(lui))
                {
                    siennes.recus().add(payload);
                }
            };
            EcurieVille.oublier(moi);
            EcurieVille.oublier(lui);
            stand(helper, player, DANS_LA_GRANGE);
            player.getInventory().clearContent();
            Wallet.give(new PlayerMainInvWrapper(player.getInventory()), 10_000, stack -> helper.fail("the starting purse overflowed"));
            check(Montures.disponible(), "le mod des chevaux est chargé");

            // The first check sends what there is: a level 5 Écurie, eight empty boxes where the plan puts them
            check(EcurieVille.filet(player), "le premier passage du filet envoie");
            final EcurieExpositionPayload debut = captures.un(0, "premier filet");
            check(debut.ecurie() && debut.niveau() == 5 && debut.hutte().equals(hutte) && debut.dimension() == Level.OVERWORLD, "écurie niveau 5 : " + debut);
            check(debut.total() == 0 && debut.boxes().size() == Ecuries.places(5) && debut.boxes().stream().allMatch(b -> b.cheval().isEmpty()),
              "huit box vides : " + debut.boxes().size());
            final EcurieAncres.Pose rang0 = EcurieAncres.monde(hutte, RotationMirror.NONE, EcurieAncres.rang(0));
            final EcurieExpositionPayload.Box box0 = debut.box(0);
            check(new Vec3(box0.x(), box0.y(), box0.z()).distanceTo(rang0.pos()) < 1e-6 && box0.lacet() == rang0.lacet(), "le rang 0 est à sa place de la hutte");
            check(!EcurieVille.filet(player) && captures.recus().size() == 1, "sans changement, le filet n'envoie rien");

            // A purchase at the dealer's
            final Style etoile = Style.neuf(Race.ISLANDAIS).nom("Étoile");
            agir(player, new EcurieActionPayload(marchand.getId(), EcurieActionPayload.Action.ACHETER, net.minecraft.Util.NIL_UUID, Race.ISLANDAIS.name(), etoile,
              Ecuries.total(Race.ISLANDAIS, etoile, false)));
            EcurieExpositionPayload p = captures.un(1, "achat");
            final Monture premier = EcurieData.get(player.server).trouver(moi).montures().getFirst();
            check(p.total() == 1 && cheval(p, 0, "achat").race() == Race.ISLANDAIS && "Étoile".equals(cheval(p, 0, "achat").tag().getString("nom")),
              "achat : l'islandais Étoile au rang 0");
            vide(p, 1, "achat");
            check(!EcurieVille.filet(player), "après l'achat, le filet n'envoie rien");
            final Style noisette = Style.neuf(Race.APPALOOSA);
            agir(player, new EcurieActionPayload(marchand.getId(), EcurieActionPayload.Action.ACHETER, net.minecraft.Util.NIL_UUID, Race.APPALOOSA.name(), noisette,
              Ecuries.total(Race.APPALOOSA, noisette, false)));
            p = captures.un(2, "second achat");
            check(p.total() == 2 && cheval(p, 1, "second achat").race() == Race.APPALOOSA, "second achat : l'appaloosa au rang 1");

            // Leaving in the saddle from the town's Écurie: its box empties, the count stays
            stand(helper, player, DANS_LA_GRANGE);
            agir(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.PARTIR, premier.id, 0));
            check(premier.dehors(), "Étoile est sortie");
            p = captures.un(3, "départ");
            vide(p, 0, "départ");
            check(p.total() == 2 && cheval(p, 1, "départ").race() == Race.APPALOOSA, "départ : deux chevaux, l'appaloosa toujours au box");
            check(chevauxDansLeMonde(helper) == 1, "un seul cheval dans le monde, celui qui est sorti : " + chevauxDansLeMonde(helper));
            check(!EcurieVille.filet(player), "après le départ, le filet n'envoie rien");

            // Put away
            stand(helper, player, DANS_LA_GRANGE);
            agir(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, premier.id, 0));
            p = captures.un(4, "rangement");
            final CompoundTag range = cheval(p, 0, "rangement").tag();
            check(!premier.dehors() && "Étoile".equals(range.getString("nom")), "rangement : Étoile revient au rang 0");

            // A change of look
            agir(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.STYLE, premier.id, "", premier.style().nom("Comète"), 0));
            p = captures.un(5, "changement de style");
            final CompoundTag stylee = cheval(p, 0, "changement de style").tag();
            check("Comète".equals(stylee.getString("nom")) && !stylee.equals(range), "changement de style : le nom suit");

            // A horseshoe put on by hand while out, seen when it comes back
            stand(helper, player, DANS_LA_GRANGE);
            agir(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.PARTIR, premier.id, 0));
            final AbstractHorse corps = Montures.trouver(player.server, premier);
            check(corps != null, "Comète est ressortie");
            final ItemStack fer = ShopCatalogs.get(SudShops.STABLE).offers().getFirst().item().copy();
            IHorseData.of(corps).bh_getGearContainer().setItem(GearSlot.HOOVES.ordinal(), fer);
            stand(helper, player, DANS_LA_GRANGE);
            agir(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, premier.id, 0));
            p = captures.un(7, "fer posé puis rangement");
            final CompoundTag ferree = cheval(p, 0, "fer posé").tag();
            check(!ferree.equals(stylee) && !ferree.getList("equipement", Tag.TAG_COMPOUND).getCompound(GearSlot.HOOVES.ordinal()).isEmpty(),
              "fer posé : l'apparence envoyée porte le fer");

            // The whistle, then a wound: back in its box
            stand(helper, player, DANS_LA_GRANGE);
            check(Montures.appeler(player) == null, "le sifflet répond");
            p = captures.un(8, "sifflet");
            vide(p, 0, "sifflet");
            final AbstractHorse venu = Montures.trouver(player.server, premier);
            check(venu != null, "Comète est venue");
            venu.hurt(helper.getLevel().damageSources().genericKill(), 1_000);
            p = captures.un(9, "blessure");
            cheval(p, 0, "blessure");
            check(premier.reste(player.server.overworld().getGameTime()) > 0, "elle se repose");
            check(chevauxDansLeMonde(helper) == 0, "aucun cheval dans le monde, tous sont au box : " + chevauxDansLeMonde(helper));

            // The net: nothing without a change, everything once the signature is forgotten
            check(!EcurieVille.filet(player) && captures.recus().size() == 10, "sans changement, le filet n'envoie rien");
            EcurieVille.oublier(moi);
            check(EcurieVille.filet(player), "signature oubliée : le filet renvoie");
            check(captures.un(10, "renvoi").equals(p), "le renvoi est la même exposition");

            // A member who never had a horse: shown empty boxes, and no stables record made for him
            check(EcurieVille.filet(autre), "le filet envoie au second membre");
            final EcurieExpositionPayload sienne = siennes.un(0, "second membre");
            check(sienne.ecurie() && sienne.total() == 0 && sienne.boxes().stream().allMatch(b -> b.cheval().isEmpty()), "second membre : box vides");
            check(EcurieData.get(player.server).trouver(lui) == null, "aucune entrée d'écurie créée pour un joueur sans cheval");

            // A visitor of no town: nothing to show
            EcurieService.villeDe = (server, joueur) -> joueur.equals(moi) ? ville : null;
            EcurieVille.villeDe = EcurieService.villeDe;
            check(EcurieVille.filet(autre) && !siennes.un(1, "visiteur").ecurie(), "un visiteur d'une autre ville n'a rien à voir");
            check(chevauxDansLeMonde(helper) == 0, "le filet ne met aucun cheval dans le monde");

            // Logout forgets the signature
            ArenaSessionTests.leave(autre);
            check(!EcurieVille.connu(lui), "la déconnexion oublie la signature");
            helper.succeed();
        }
        finally
        {
            EcurieService.villeDe = fr.kodistan.interregne.politics.Membership::colonyOf;
            EcurieVille.villeDe = EcurieVille.VILLE_DU_JOUEUR;
            EcurieVille.envoi = EcurieVille.RESEAU;
            marchand.discard();
            player.stopRiding();
            for (final Monture monture : EcurieData.get(player.server).de(moi).montures())
            {
                final AbstractHorse horse = Montures.trouver(player.server, monture);
                if (horse != null)
                {
                    horse.discard();
                }
            }
            ArenaSessionTests.leave(player);
            if (player.server.getPlayerList().getPlayer(lui) != null)
            {
                ArenaSessionTests.leave(autre);
            }
        }
    }
}
