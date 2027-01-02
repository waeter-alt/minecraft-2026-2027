package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.tutorial.Messager;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.tutorial.TutorialHooks;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The tutorial's objectives on the server (conception tuto-refonte): each objective reached by its real entry point, in the
 * reverse order, early, by a second player, after a reload of the saved data, skipped and resumed, the wand given back, a
 * building demolished.
 * <ul>
 *     <li>a construction: a real {@link BuildingConstructionModEvent} posted on MineColonies' bus, with a real building made
 *     by the right {@link BuildingEntry} (the town hall, whose constructor needs a real colony, is a stand-in of its real
 *     type), as {@code InstantBuilder.complete} does; habitations placed (no event) through {@link Tutorial#advance}, what
 *     the server's check every 100 ticks calls;</li>
 *     <li>a window opened, the end read, skip, resume, replay: {@link Tutorial#handle}, what the packet handler calls once
 *     the town is known;</li>
 *     <li>the Récolte, the Filons and the recruiting: the hooks {@link Tutorial#onRecolte}, {@link Tutorial#onFilons} and
 *     {@link Tutorial#onRecrutement};</li>
 *     <li>the wand: {@link Tutorial#checkWand}, what the same check calls, with the server's tick count.</li>
 * </ul>
 * The GameTest server has no town: each test's town is a stand-in whose building manager holds the buildings the test puts
 * there. The saved data are the real ones, under town ids of our own (97xx), and players are fake players with a random UUID.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TutorielTests
{
    private TutorielTests()
    {
    }

    // --- Stand-ins ---

    /**
     * A test colony: its stand-in, and the buildings its manager answers with.
     */
    private record Col(IColony colony, Map<BlockPos, IBuilding> buildings)
    {
    }

    private static Col colony(final GameTestHelper helper, final int id)
    {
        return colony(helper, id, new BlockPos(id, 64, id));
    }

    /**
     * A colony in the overworld with this id and this center (its creation mark), and an empty building manager.
     */
    private static Col colony(final GameTestHelper helper, final int id, final BlockPos center)
    {
        final Map<BlockPos, IBuilding> buildings = new LinkedHashMap<>();
        final IRegisteredStructureManager manager = (IRegisteredStructureManager) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(),
          new Class<?>[] {IRegisteredStructureManager.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildings" -> buildings;
              case "getBuilding" -> {
                  final IBuilding building = buildings.get((BlockPos) args[0]);
                  yield args.length > 1 && building != null && !((Class<?>) args[1]).isInstance(building) ? null : building;
              }
              case "hasTownHall" -> buildings.values().stream().anyMatch(b -> "townhall".equals(path(b)));
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString" -> "manager-test-" + id;
              default -> nothing(method.getReturnType(), args, id);
          });
        final Level level = helper.getLevel();
        final IColony colony = (IColony) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {IColony.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getID" -> id;
              case "getDimension" -> Level.OVERWORLD;
              case "getCenter" -> center;
              case "getWorld" -> level;
              case "getBuildingManager" -> manager;
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              case "toString", "getName" -> "colonie-tuto-" + id;
              default -> nothing(method.getReturnType(), args, id);
          });
        return new Col(colony, buildings);
    }

    /**
     * Any MineColonies interface, every call answered with nothing.
     */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final int id)
    {
        return (T) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> method.getReturnType() == int.class ? id : null;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "stub-" + type.getSimpleName();
            default -> nothing(method.getReturnType(), args, id);
        });
    }

    @Nullable
    private static Object nothing(final Class<?> returned, @Nullable final Object[] args, final int id)
    {
        if (returned == boolean.class)
        {
            return false;
        }
        if (returned == int.class)
        {
            return 0;
        }
        if (returned == long.class)
        {
            return 0L;
        }
        if (returned == double.class)
        {
            return 0.0;
        }
        if (returned == float.class)
        {
            return 0f;
        }
        if (returned == List.class || returned == Collection.class)
        {
            return List.of();
        }
        if (returned == Set.class)
        {
            return Set.of();
        }
        if (returned == Map.class)
        {
            return Map.of();
        }
        if (returned == Optional.class)
        {
            return Optional.empty();
        }
        if (returned == IToken.class)
        {
            return StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        }
        if (args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface())
        {
            return stub(token.getRawType(), id);
        }
        return returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, id) : null;
    }

    /**
     * A real building of this MineColonies type (path of its registry name: "townhall", "depot_regional"…), at this level,
     * put in the colony's building manager.
     */
    private static IBuilding build(final Col col, final String type, final int level, final BlockPos pos)
    {
        BuildingEntry entry = null;
        for (final BuildingEntry candidate : IMinecoloniesAPI.getInstance().getBuildingRegistry())
        {
            if (type.equals(candidate.getRegistryName().getPath()))
            {
                entry = candidate;
                break;
            }
        }
        if (entry == null)
        {
            throw new IllegalStateException("bâtiment inconnu du registre de MineColonies : " + type);
        }
        IBuilding building;
        try
        {
            building = entry.produceBuilding(pos, col.colony());
        }
        catch (final RuntimeException e)
        {
            // The town hall's constructor casts its colony to MineColonies' Colony class (others may read more of it): a
            // stand-in building of the real type instead, which answers what the tutorial reads (type, level, colony, position)
            building = standIn(entry, pos, col.colony());
        }
        building.setRotationMirror(RotationMirror.NONE);
        if (level > 0)
        {
            building.setBuildingLevel(level);
        }
        col.buildings().put(pos, building);
        return building;
    }

    private static IBuilding standIn(final BuildingEntry entry, final BlockPos pos, final IColony colony)
    {
        final int[] level = {0};
        return (IBuilding) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {IBuilding.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getBuildingType" -> entry;
            case "getBuildingLevel" -> level[0];
            case "setBuildingLevel" -> {
                level[0] = (int) args[0];
                yield null;
            }
            case "getColony" -> colony;
            case "getID", "getPosition" -> pos;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "batiment-test-" + entry.getRegistryName().getPath();
            default -> nothing(method.getReturnType(), args, colony.getID());
        });
    }

    private static String path(final IBuilding building)
    {
        return building.getBuildingType().getRegistryName().getPath();
    }

    /**
     * A work order like the builder's, through the private constructor {@code WorkOrderBuilding.create} uses (create reads
     * the blueprint path of the building's tile entity, which a stand-in building has not).
     */
    private static WorkOrderBuilding order(final WorkOrderType type, final IBuilding building, final int targetLevel)
    {
        try
        {
            final Constructor<WorkOrderBuilding> constructor = WorkOrderBuilding.class.getDeclaredConstructor(String.class, String.class, String.class,
              WorkOrderType.class, BlockPos.class, RotationMirror.class, int.class, int.class);
            constructor.setAccessible(true);
            return constructor.newInstance("test", "test", building.getBuildingType().getTranslationKey(), type, building.getID(), RotationMirror.NONE,
              Math.max(0, targetLevel - 1), targetLevel);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ordre de travail de test impossible", e);
        }
    }

    /**
     * Post on MineColonies' bus what the builder posts once a site is done.
     */
    private static void finish(final WorkOrderType type, final IBuilding building, final int targetLevel)
    {
        IMinecoloniesAPI.getInstance().getEventBus().post(new BuildingConstructionModEvent(building, order(type, building, targetLevel)));
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name)
    {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }


    // --- Reading the state ---

    private static MinecraftServer server(final GameTestHelper helper)
    {
        return helper.getLevel().getServer();
    }

    private static TutorialData data(final GameTestHelper helper)
    {
        return TutorialData.get(server(helper));
    }

    private static TutorialData.Colony entry(final GameTestHelper helper, final Col col)
    {
        return Tutorial.entry(server(helper), col.colony());
    }

    private static TutorialData.Player state(final GameTestHelper helper, final ServerPlayer player)
    {
        return data(helper).player(player.getUUID());
    }

    private static Parcours.Etat etat(final GameTestHelper helper, final Col col, final ServerPlayer player)
    {
        return Tutorial.etat(server(helper), col.colony(), player);
    }

    private static boolean paid(final GameTestHelper helper, final Col col, final String id)
    {
        return entry(helper, col).payes().contains(id);
    }

    private static boolean done(final GameTestHelper helper, final Col col, final ServerPlayer player, final String id)
    {
        return Parcours.fait(Parcours.byId(id), etat(helper, col, player));
    }

    private static long balance(final GameTestHelper helper, final Col col)
    {
        return RegionalTreasury.get(server(helper)).balance(col.colony());
    }

    private static long reward(final String id)
    {
        return TutorialRewards.of(id).couronnes();
    }

    /**
     * A new town whose entry is made while it is empty, so every building put there later counts.
     */
    private static Col town(final GameTestHelper helper, final int id)
    {
        final Col col = colony(helper, id);
        entry(helper, col);
        return col;
    }

    private static int nextPos;

    private static BlockPos pos(final Col col)
    {
        return new BlockPos(col.colony().getID(), 64, 9000 + 20 * nextPos++);
    }

    /**
     * Build a building to its level, with the construction event a finished site posts.
     */
    private static IBuilding built(final Col col, final String type, final int level)
    {
        final IBuilding building = build(col, type, level, pos(col));
        finish(WorkOrderType.BUILD, building, level);
        return building;
    }

    private static void ouvrir(final ServerPlayer player, final Col col, final String type)
    {
        Tutorial.handle(player, col.colony(), TutorialActionPayload.ouvrir(type));
    }

    /**
     * The town through « stock »: town hall built and opened, warehouse built and opened by this player.
     */
    private static IBuilding fondee(final Col col, final ServerPlayer player)
    {
        final IBuilding townhall = built(col, "townhall", 1);
        ouvrir(player, col, "townhall");
        built(col, "warehouse", 1);
        ouvrir(player, col, "warehouse");
        return townhall;
    }

    /**
     * Leave nothing behind: the town's entry and its treasury.
     */
    private static void cleanUp(final GameTestHelper helper, final Col col)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(server(helper));
        treasury.spend(col.colony(), treasury.balance(col.colony()));
        data(helper).forget(RegionalTreasury.keyOf(col.colony()));
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    private static void expect(final GameTestHelper helper, final Object expected, final Object actual, final String what)
    {
        if (!expected.equals(actual))
        {
            helper.fail(what + " : attendu " + expected + ", obtenu " + actual);
        }
    }

    // --- Each objective by its real entry point ---

    @GameTest(template = "empty")
    public static void fonder(final GameTestHelper helper)
    {
        final Col col = town(helper, 9701);
        final long before = balance(helper, col);
        final IBuilding townhall = build(col, "townhall", 0, pos(col));
        finish(WorkOrderType.BUILD, townhall, 1);
        check(helper, !paid(helper, col, Parcours.FONDER), "un chantier au niveau 0 ne fonde rien");
        townhall.setBuildingLevel(1);
        finish(WorkOrderType.BUILD, townhall, 1);
        check(helper, paid(helper, col, Parcours.FONDER), "l'hôtel de ville niveau 1 fonde la ville");
        expect(helper, before + reward(Parcours.FONDER), balance(helper, col), "récompense de la fondation");
        finish(WorkOrderType.REPAIR, townhall, 1);
        finish(WorkOrderType.BUILD, townhall, 1);
        expect(helper, before + reward(Parcours.FONDER), balance(helper, col), "payé une seule fois");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void diriger(final GameTestHelper helper)
    {
        final Col col = town(helper, 9702);
        final ServerPlayer player = player(helper, "tuto-9702");
        built(col, "townhall", 1);
        final long before = balance(helper, col);
        ouvrir(player, col, "mine_couronnes");
        check(helper, !state(helper, player).ouverts().contains("mine_couronnes"), "une fenêtre que le parcours ne demande pas n'est pas notée");
        ouvrir(player, col, "townhall");
        check(helper, state(helper, player).ouverts().contains("townhall"), "ouverture notée");
        check(helper, paid(helper, col, Parcours.DIRIGER), "la première ouverture paie « diriger »");
        expect(helper, before + reward(Parcours.DIRIGER), balance(helper, col), "récompense de « diriger »");
        ouvrir(player, col, "townhall");
        expect(helper, before + reward(Parcours.DIRIGER), balance(helper, col), "une 2e ouverture ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stock(final GameTestHelper helper)
    {
        final Col col = town(helper, 9703);
        final ServerPlayer player = player(helper, "tuto-9703");
        built(col, "townhall", 1);
        final long before = balance(helper, col);
        built(col, "warehouse", 1);
        check(helper, paid(helper, col, Parcours.STOCK), "l'entrepôt construit paie « stock » : le cadeau est là avant l'ouverture");
        expect(helper, before + reward(Parcours.STOCK), balance(helper, col), "récompense de « stock »");
        expect(helper, TutorialRewards.DOTATION_OBJETS, entry(helper, col).objetsEnAttente(), "pain et outils en attente (pas d'entrepôt réel)");
        check(helper, !done(helper, col, player, Parcours.STOCK), "pas fait tant qu'il n'a pas ouvert l'entrepôt");
        ouvrir(player, col, "warehouse");
        check(helper, done(helper, col, player, Parcours.STOCK), "fait une fois l'entrepôt ouvert");
        expect(helper, before + reward(Parcours.STOCK), balance(helper, col), "l'ouverture ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void loger(final GameTestHelper helper)
    {
        final Col col = town(helper, 9704);
        final ServerPlayer player = player(helper, "tuto-9704");
        fondee(col, player);
        final long before = balance(helper, col);
        for (int i = 0; i < Parcours.HABITATIONS - 1; i++)
        {
            build(col, "residence", i == 0 ? 1 : 0, pos(col));
        }
        Tutorial.advance(server(helper), col.colony(), null);
        check(helper, !paid(helper, col, Parcours.LOGER), "4 maisons ne suffisent pas");
        expect(helper, 4, Parcours.avancement(Parcours.byId(Parcours.LOGER).taches().get(0), etat(helper, col, player)), "compteur 4/5");
        build(col, "residence", 0, pos(col));
        Tutorial.advance(server(helper), col.colony(), null);
        check(helper, paid(helper, col, Parcours.LOGER), "5 maisons posées, chantiers compris");
        expect(helper, before + reward(Parcours.LOGER), balance(helper, col), "récompense de « loger »");
        expect(helper, 1, entry(helper, col).caissesEnAttente().getOrDefault("bois", 0), "une caisse de bois");
        expect(helper, Parcours.LOGER, entry(helper, col).dernierAvance(), "dernier objectif avancé par la ville");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void or(final GameTestHelper helper)
    {
        final Col col = town(helper, 9705);
        final ServerPlayer player = player(helper, "tuto-9705");
        fondee(col, player);
        final long before = balance(helper, col);
        built(col, "banque_regionale", 1);
        final IBuilding mine = built(col, "mine_couronnes", 1);
        check(helper, mine instanceof BuildingMineCouronnes, "mine réelle");
        expect(helper, TutorialRewards.STOCK_MINE, ((BuildingMineCouronnes) mine).stock(), "la mine a de l'or dès sa construction");
        check(helper, !paid(helper, col, Parcours.OR), "pas payé avant le ramassage");
        Tutorial.onFilons(col.colony(), player);
        check(helper, paid(helper, col, Parcours.OR), "banque, mine et ramassage paient « or »");
        expect(helper, before + reward(Parcours.OR), balance(helper, col), "récompense de « or »");
        Tutorial.onFilons(col.colony(), player);
        expect(helper, before + reward(Parcours.OR), balance(helper, col), "un 2e ramassage ne repaie pas");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nourrir(final GameTestHelper helper)
    {
        final Col col = town(helper, 9706);
        final ServerPlayer player = player(helper, "tuto-9706");
        fondee(col, player);
        final long before = balance(helper, col);
        built(col, "chickenherder", 1);
        check(helper, !paid(helper, col, Parcours.NOURRIR), "le poulailler seul ne suffit pas");
        built(col, "cook", 1);
        check(helper, paid(helper, col, Parcours.NOURRIR), "poulailler et restaurant");
        expect(helper, before + reward(Parcours.NOURRIR), balance(helper, col), "récompense de « nourrir »");
        expect(helper, 1, entry(helper, col).caissesEnAttente().getOrDefault("pierre", 0), "une caisse de pierre");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void caisses(final GameTestHelper helper)
    {
        final Col col = town(helper, 9707);
        final ServerPlayer player = player(helper, "tuto-9707");
        fondee(col, player);
        final long before = balance(helper, col);
        built(col, "depot_regional", 1);
        final TutorialData.Colony entry = entry(helper, col);
        expect(helper, TutorialRewards.CAISSES_DEPOT, entry.caissesEnAttenteTotal(), "dès sa construction, sans région, les caisses du dépôt attendent");
        Tutorial.onRecolte(col.colony(), player, false);
        check(helper, paid(helper, col, Parcours.CAISSES), "dépôt et récolte, même sans le petit jeu");
        expect(helper, before + reward(Parcours.CAISSES), balance(helper, col), "récompense de « caisses »");
        final RegionData regions = RegionData.get(server(helper));
        regions.setRegion(col.colony(), Crate.BOIS);
        final int stock = regions.comptoir(col.colony()).stock;
        Tutorial.flushCrates(server(helper), col.colony(), entry);
        expect(helper, stock + TutorialRewards.CAISSES_DEPOT, regions.comptoir(col.colony()).stock, "les caisses vont dans la réserve du dépôt");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void niveau2(final GameTestHelper helper)
    {
        final Col col = town(helper, 9708);
        final ServerPlayer player = player(helper, "tuto-9708");
        final IBuilding townhall = fondee(col, player);
        final long before = balance(helper, col);
        townhall.setBuildingLevel(2);
        finish(WorkOrderType.UPGRADE, townhall, 2);
        check(helper, paid(helper, col, Parcours.NIVEAU2), "l'amélioration paie « niveau2 », sans attendre les quatre");
        expect(helper, before + reward(Parcours.NIVEAU2), balance(helper, col), "récompense de « niveau2 »");
        expect(helper, Map.of("bois", 2, "pierre", 2), entry(helper, col).caissesEnAttente(), "2 caisses de bois, 2 de pierre");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * A purchase {@link Garrison#buy} refuses validates nothing; the hook of a real one does.
     */
    @GameTest(template = "empty")
    public static void garnison(final GameTestHelper helper)
    {
        final Col col = town(helper, 9709);
        final ServerPlayer player = player(helper, "tuto-9709");
        fondee(col, player);
        final long before = balance(helper, col);
        built(col, "barracks", 1);
        final String noSchool = Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE);
        check(helper, noSchool != null, "sans académie, l'achat est refusé");
        built(col, "combatacademy", 1);
        check(helper, !paid(helper, col, Parcours.GARNISON), "pas encore de légionnaire");
        final net.minecraft.core.BlockPos academie = col.colony().getBuildingManager().getBuildings().values().stream()
          .filter(b -> "combatacademy".equals(b.getBuildingType().getRegistryName().getPath())).findFirst().get().getID();
        final net.minecraft.server.level.ServerLevel monde = helper.getLevel().getServer().overworld();
        check(helper, !Garrison.EN_RUINES.equals(Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE)), "une académie debout n'est pas en ruines");
        fr.kodistan.interregne.war.WarAssaults.debugMarkRuined(monde, academie);
        expect(helper, Garrison.EN_RUINES, Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE), "recruter dans une académie en ruines");
        final var ruines = fr.kodistan.interregne.war.WarAssaults.ruinsOf(monde, col.colony());
        final var octets = io.netty.buffer.Unpooled.buffer();
        fr.kodistan.interregne.network.WarRuinsSyncPayload.STREAM_CODEC.encode(octets, ruines);
        expect(helper, ruines, fr.kodistan.interregne.network.WarRuinsSyncPayload.STREAM_CODEC.decode(octets), "les ruines envoyées au client");
        expect(helper, List.of(academie), ruines.ruines(), "l'académie dite en ruines");
        fr.kodistan.interregne.war.WarAssaults.onRepairCompleted(monde, col.colony(), academie);
        check(helper, !Garrison.EN_RUINES.equals(Garrison.buy(player, col.colony(), Garrison.LEGIONNAIRE)), "réparée, l'académie recrute de nouveau");
        recruter(col, player);
        check(helper, paid(helper, col, Parcours.GARNISON), "caserne, académie et recrutement");
        expect(helper, before + reward(Parcours.GARNISON), balance(helper, col), "récompense de « garnison », même avant le niveau 2");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The end card read: refused before « garnison » is done; then paid once, the course finished, and the hooks of what
     * comes after run once for each player who reads it.
     */
    @GameTest(template = "empty")
    public static void fin(final GameTestHelper helper)
    {
        final Col col = town(helper, 9710);
        final ServerPlayer player = player(helper, "tuto-9710");
        final ServerPlayer second = player(helper, "tuto-9710-b");
        final List<UUID> after = new ArrayList<>();
        final BiConsumer<ServerPlayer, IColony> hook = (p, c) -> after.add(p.getUUID());
        TutorialHooks.AFTER_PARCOURS.add(hook);
        try
        {
            final IBuilding townhall = fondee(col, player);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN) && after.isEmpty(), "la fin n'est pas lue avant d'être ouverte");
            townhall.setBuildingLevel(2);
            finish(WorkOrderType.UPGRADE, townhall, 2);
            built(col, "barracks", 1);
            built(col, "combatacademy", 1);
            recruter(col, player);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN), "la fin attend aussi « caisses », ouvert après le niveau 2");
            built(col, "depot_regional", 1);
            Tutorial.onRecolte(col.colony(), player, true);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN), "la fin attend aussi le chemin, la muraille et la décoration");
            Tutorial.onChemin(col.colony(), player);
            Tutorial.onMuraille(col.colony(), player);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN), "la fin attend la décoration");
            Tutorial.onDecoration(col.colony(), player);
            ameliore(col, built(col, "residence", 1));
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN), "la fin attend aussi la doléance réglée");
            Tutorial.onSoin(col.colony(), player);
            check(helper, !paid(helper, col, Parcours.DOLEANCES), "un soin payé avant que l'étape soit dite ne la valide pas");
            Tutorial.handle(player, col.colony(), TutorialActionPayload.seen(Tutorial.DOLEANCE_DITE));
            Tutorial.onSoin(col.colony(), player);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, !paid(helper, col, Parcours.FIN), "la fin attend aussi la guerre contre la rivale (tutoriel-2)");
            for (final String guerre : List.of(Parcours.REPOUSSE, Parcours.ATTAQUE, Parcours.CONQUETE))
            {
                Tutorial.onGuerre(col.colony(), player, guerre);
            }
            check(helper, paid(helper, col, Parcours.DEFENSE) && paid(helper, col, Parcours.VENGEANCE), "acte de la guerre payé");
            check(helper, !paid(helper, col, Parcours.BINOME), "sans invitation, « binome » reste à faire");
            final long before = balance(helper, col);
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            check(helper, paid(helper, col, Parcours.FIN), "fin payée");
            check(helper, entry(helper, col).fini(), "parcours fini pour la ville");
            expect(helper, before + reward(Parcours.FIN), balance(helper, col), "récompense de fin");
            Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            Tutorial.handle(second, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
            expect(helper, before + reward(Parcours.FIN), balance(helper, col), "payée une seule fois");
            expect(helper, List.of(player.getUUID(), second.getUUID()), after, "la suite (tutoriel-2) une fois par joueur");
        }
        finally
        {
            TutorialHooks.AFTER_PARCOURS.remove(hook);
        }
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Block B: path, wall, decoration ---

    /**
     * A path paid and launched (HandPaths' hook) pays « chemins »; once only. It opens with the terraforming done.
     */
    @GameTest(template = "empty")
    public static void chemin(final GameTestHelper helper)
    {
        final Col col = town(helper, 9730);
        final ServerPlayer player = player(helper, "tuto-9730");
        fondee(col, player);
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            built(col, "residence", 1);
        }
        check(helper, !Parcours.ouvert(Parcours.byId(Parcours.CHEMINS), etat(helper, col, player)), "le chemin attend la terraformation");
        Tutorial.onTerrassement(col.colony(), player);
        expect(helper, Parcours.CHEMINS, Parcours.suivi(etat(helper, col, player), Parcours.CHEMINS).id(), "la terraformation faite, le chemin s'ouvre");
        final long before = balance(helper, col);
        Tutorial.onChemin(col.colony(), player);
        check(helper, paid(helper, col, Parcours.CHEMINS), "chemin payé");
        expect(helper, before + reward(Parcours.CHEMINS), balance(helper, col), "récompense du chemin");
        Tutorial.onChemin(col.colony(), player);
        expect(helper, before + reward(Parcours.CHEMINS), balance(helper, col), "un deuxième chemin ne repaie pas");
        expect(helper, Parcours.OR, Parcours.suivi(etat(helper, col, player), Parcours.OR).id(), "puis l'or");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * « Aplanis une zone » opens with the houses placed, just before the path: the town's first gesture pays the
     * objective (Terraformation's hook), once. The tool itself costs nothing to anyone.
     */
    @GameTest(template = "empty")
    public static void terraformation(final GameTestHelper helper)
    {
        final Col col = town(helper, 9733);
        final ServerPlayer player = player(helper, "tuto-9733");
        fondee(col, player);
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            built(col, "residence", 1);
        }
        expect(helper, Parcours.TERRAFORMATION, Parcours.suivi(etat(helper, col, player), Parcours.TERRAFORMATION).id(), "les habitations posées, la terraformation s'ouvre");
        final long before = balance(helper, col);
        Tutorial.onTerrassement(col.colony(), player);
        check(helper, paid(helper, col, Parcours.TERRAFORMATION), "terraformation payée");
        expect(helper, before + reward(Parcours.TERRAFORMATION), balance(helper, col), "récompense de la terraformation");
        Tutorial.onTerrassement(col.colony(), player);
        expect(helper, before + reward(Parcours.TERRAFORMATION), balance(helper, col), "un deuxième geste ne repaie pas");
        expect(helper, Parcours.CHEMINS, Parcours.suivi(etat(helper, col, player), Parcours.CHEMINS).id(), "puis le chemin");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The first wall's site goes ×4 while « murailles » is not paid; launched (Walls' hook), it pays.
     */
    @GameTest(template = "empty")
    public static void muraille(final GameTestHelper helper)
    {
        final Col col = town(helper, 9731);
        final ServerPlayer player = player(helper, "tuto-9731");
        fondee(col, player);
        expect(helper, 10, TutorialSpeed.seconds(col.colony(), Parcours.MURAILLES, 40), "première muraille accélérée");
        final long before = balance(helper, col);
        Tutorial.onMuraille(col.colony(), player);
        check(helper, paid(helper, col, Parcours.MURAILLES), "muraille payée");
        expect(helper, before + reward(Parcours.MURAILLES), balance(helper, col), "récompense de la muraille");
        expect(helper, 40, TutorialSpeed.seconds(col.colony(), Parcours.MURAILLES, 40), "la suivante à vitesse normale");
        final Col exempt = colony(helper, 9732);
        Tutorial.exempt(exempt.colony());
        expect(helper, 40, TutorialSpeed.seconds(exempt.colony(), Parcours.MURAILLES, 40), "ville hors tuto");
        cleanUp(helper, col);
        cleanUp(helper, exempt);
        helper.succeed();
    }

    /**
     * The first decoration's site goes ×4 while « decoration » is not paid (not a hut's order: the decoration's own); launched
     * (InstantBuilder's hook), it pays.
     */
    @GameTest(template = "empty")
    public static void decoration(final GameTestHelper helper)
    {
        final Col col = town(helper, 9733);
        final ServerPlayer player = player(helper, "tuto-9733");
        fondee(col, player);
        final WorkOrderDecoration deco = WorkOrderDecoration.create(WorkOrderType.BUILD, "test", "test/deco.blueprint", "test", pos(col), RotationMirror.NONE, 0);
        expect(helper, 8, TutorialSpeed.seconds(col.colony(), deco, 30), "première décoration accélérée");
        final long before = balance(helper, col);
        Tutorial.onDecoration(col.colony(), player);
        check(helper, paid(helper, col, Parcours.DECORATION), "décoration payée");
        expect(helper, before + reward(Parcours.DECORATION), balance(helper, col), "récompense de la décoration");
        expect(helper, 30, TutorialSpeed.seconds(col.colony(), deco, 30), "la suivante à vitesse normale");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * « Je joue seul » needs a member of the town: a stand-in town has none, so nothing is ticked (the real towns are in
     * {@link TutorielBinomeTests}).
     */
    @GameTest(template = "empty")
    public static void seulRefuseHorsMembre(final GameTestHelper helper)
    {
        final Col col = town(helper, 9734);
        final ServerPlayer player = player(helper, "tuto-9734");
        fondee(col, player);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SEUL));
        check(helper, !paid(helper, col, Parcours.BINOME), "un joueur qui n'est pas membre ne coche rien");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facultatifs(final GameTestHelper helper)
    {
        final Col col = town(helper, 9711);
        final ServerPlayer player = player(helper, "tuto-9711");
        fondee(col, player);
        final long before = balance(helper, col);
        for (final String type : List.of("farmer", "lumberjack", "guardtower", "tavern", "relais_commercial"))
        {
            built(col, type, 1);
        }
        for (final String id : List.of(Parcours.FERME, Parcours.BUCHERON, Parcours.TOUR, Parcours.TAVERNE, Parcours.RELAIS))
        {
            check(helper, paid(helper, col, id), id + " payé");
        }
        expect(helper, before + 25, balance(helper, col), "5 Couronnes chacun");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * The Relais' three trades: each pays its objective when its caravan leaves, for the whole town, and stays done after a
     * reload; a trade between towns only notes that a caravan left.
     */
    @GameTest(template = "empty")
    public static void caravanes(final GameTestHelper helper)
    {
        final Col col = town(helper, 9790);
        final ServerPlayer player = player(helper, "tuto-9790");
        final ServerPlayer second = player(helper, "tuto-9790-b");
        fondee(col, player);
        built(col, "relais_commercial", 1);
        final long before = balance(helper, col);
        Tutorial.onCaravane(col.colony(), null, null);
        check(helper, entry(helper, col).actions().contains(Parcours.CARAVANE), "la caravane d'un échange est notée");
        check(helper, !paid(helper, col, Parcours.VENTE_CAISSE), "un échange n'est pas une étape");
        Tutorial.onRoute(col.colony(), null);
        for (final String id : List.of(Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET))
        {
            check(helper, Parcours.ouvert(Parcours.byId(id), etat(helper, col, second)), id + " ouverte");
            Tutorial.onCaravane(col.colony(), player, id);
            check(helper, paid(helper, col, id), id + " réussie au départ");
            check(helper, done(helper, col, second, id), id + " faite pour l'autre membre");
        }
        expect(helper, before, balance(helper, col), "aucune récompense");
        Tutorial.onPlat(col.colony(), player);
        final TutorialData.Colony relu = TutorialData.load(data(helper).save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess())
          .colonyIfPresent(RegionalTreasury.keyOf(col.colony()));
        check(helper, relu != null && relu.actions().containsAll(Set.of(Parcours.CARAVANE, Parcours.PLAT, Parcours.VENTE_OBJET)), "actions relues");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * No road to the Empire possible: the card goes past the step, a new attempt opens it again, the road built clears it
     * for good. A town out of the tutorial notes nothing.
     */
    @GameTest(template = "empty")
    public static void routeImpossible(final GameTestHelper helper)
    {
        final Col col = town(helper, 9791);
        final ServerPlayer player = player(helper, "tuto-9791");
        fondee(col, player);
        Tutorial.onMuraille(col.colony(), player);
        built(col, "relais_commercial", 1);
        final Parcours.Objectif route = Parcours.byId(Parcours.ROUTE_IMPERIALE);
        check(helper, Parcours.ouvert(route, etat(helper, col, player)), "la route est à ouvrir");
        Tutorial.onRouteImpossible(col.colony(), true);
        check(helper, Tutorial.payload(server(helper), player, col.colony()).actions().contains(Parcours.ROUTE_IMPOSSIBLE), "envoyée au client");
        check(helper, !Parcours.ouvert(route, etat(helper, col, player)), "l'étape est sautée");
        Tutorial.onRouteImpossible(col.colony(), false);
        check(helper, Parcours.ouvert(route, etat(helper, col, player)), "un nouvel essai la rouvre");
        Tutorial.onRouteImpossible(col.colony(), true);
        Tutorial.onRoute(col.colony(), null);
        check(helper, paid(helper, col, Parcours.ROUTE_IMPERIALE), "la route construite réussit l'étape");
        check(helper, !entry(helper, col).actions().contains(Parcours.ROUTE_IMPOSSIBLE), "et n'est plus impossible");
        Tutorial.onRouteImpossible(col.colony(), true);
        check(helper, !entry(helper, col).actions().contains(Parcours.ROUTE_IMPOSSIBLE), "une ville qui a sa route ne la perd pas");
        final Col exempt = colony(helper, 9792);
        Tutorial.exempt(exempt.colony());
        Tutorial.onRouteImpossible(exempt.colony(), true);
        Tutorial.onCaravane(exempt.colony(), player, Parcours.ACHAT_CAISSE);
        check(helper, entry(helper, exempt).actions().isEmpty(), "rien pour une ville hors tuto");
        cleanUp(helper, col);
        cleanUp(helper, exempt);
        helper.succeed();
    }

    private static void ameliore(final Col col, final IBuilding building)
    {
        building.setBuildingLevel(2);
        finish(WorkOrderType.UPGRADE, building, 2);
    }

    /**
     * « Améliore une habitation »: the town hall does not meet it, any other building does, even before level 2 is paid;
     * a second member has nothing left to do. The war waits for it.
     */
    @GameTest(template = "empty")
    public static void ameliorerNImporteQuelBatiment(final GameTestHelper helper)
    {
        final Col col = town(helper, 9738);
        final ServerPlayer player = player(helper, "tuto-9738");
        final ServerPlayer second = player(helper, "tuto-9738-b");
        final IBuilding townhall = fondee(col, player);
        ameliore(col, townhall);
        check(helper, paid(helper, col, Parcours.NIVEAU2), "niveau 2 payé");
        check(helper, !paid(helper, col, Parcours.AMELIORER), "l'hôtel de ville ne valide pas « améliorer »");
        final long avant = balance(helper, col);
        ameliore(col, built(col, "cook", 1));
        check(helper, paid(helper, col, Parcours.AMELIORER), "le restaurant amélioré valide « améliorer »");
        expect(helper, avant, balance(helper, col), "sans récompense");
        check(helper, done(helper, col, second, Parcours.AMELIORER), "fait aussi pour le second membre");

        final Col tot = town(helper, 9739);
        fondee(tot, player);
        ameliore(tot, built(tot, "mine_couronnes", 1));
        check(helper, !paid(helper, tot, Parcours.NIVEAU2), "pas encore au niveau 2");
        check(helper, paid(helper, tot, Parcours.AMELIORER), "un bâtiment amélioré avant l'étape la valide");
        cleanUp(helper, col);
        cleanUp(helper, tot);
        helper.succeed();
    }

    /**
     * Crates and Couronnes spent on something else: what is missing for the upgrade comes back while the card asks for it, no
     * more than that, a few times; then the step is let go. Never a dead end.
     */
    @GameTest(template = "empty")
    public static void ameliorerCaissesDepensees(final GameTestHelper helper)
    {
        final Col col = town(helper, 9740);
        final ServerPlayer player = player(helper, "tuto-9740");
        final MinecraftServer server = server(helper);
        final IBuilding townhall = fondee(col, player);
        ameliore(col, townhall);
        built(col, "residence", 1);
        final TutorialData.Colony entry = entry(helper, col);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final int prix = fr.kodistan.interregne.colony.BuildCosts.forLevel("residence", 2);
        final Map<Crate, Integer> caisses = fr.kodistan.interregne.region.CrateRequirements.forLevel(2);
        // Far from the town, its warehouse is not loaded: it is not empty, nothing is given
        treasury.spend(col.colony(), treasury.balance(col.colony()));
        player.getInventory().clearContent();
        check(helper, fr.kodistan.interregne.region.CrateStores.hasWarehouse(col.colony()) && !fr.kodistan.interregne.region.CrateStores.lisible(col.colony()),
          "l'entrepôt est bâti, loin de tout joueur");
        fr.kodistan.interregne.tutorial.Amelioration.aider(server, col.colony(), entry, List.of(player));
        check(helper, player.getInventory().isEmpty(), "des caisses données alors que l'entrepôt n'est pas chargé");
        // Without a warehouse the crates go to the player
        col.buildings().values().removeIf(b -> b.getBuildingType().getRegistryName().getPath().equals("warehouse"));
        for (int fois = 1; fois <= fr.kodistan.interregne.tutorial.Amelioration.AIDES; fois++)
        {
            treasury.spend(col.colony(), treasury.balance(col.colony()));
            player.getInventory().clearContent();
            fr.kodistan.interregne.tutorial.Amelioration.aider(server, col.colony(), entry, List.of(player));
            expect(helper, (long) prix, fr.kodistan.interregne.economy.TreasuryPayment.available(player, col.colony()), "Couronnes complétées, fois " + fois);
            caisses.forEach((caisse, nombre) -> expect(helper, nombre, fr.kodistan.interregne.region.CrateStores.count(
              new net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper(player.getInventory()), caisse), "caisses complétées : " + caisse));
            // Enough already: nothing more
            fr.kodistan.interregne.tutorial.Amelioration.aider(server, col.colony(), entry, List.of(player));
            expect(helper, (long) prix, fr.kodistan.interregne.economy.TreasuryPayment.available(player, col.colony()), "rien de plus, fois " + fois);
        }
        check(helper, !paid(helper, col, Parcours.AMELIORER), "pas lâchée tant que l'aide suffit");
        treasury.spend(col.colony(), treasury.balance(col.colony()));
        player.getInventory().clearContent();
        fr.kodistan.interregne.tutorial.Amelioration.aider(server, col.colony(), entry, List.of(player));
        Tutorial.advance(server, col.colony(), player);
        check(helper, paid(helper, col, Parcours.AMELIORER), "dépensées une fois de trop : l'étape se coche seule");
        cleanUp(helper, col);
        helper.succeed();
    }

    /** The pauses read are kept by the server for this player only, and come again only after « Rejouer ». */
    @GameTest(template = "empty")
    public static void pausesVuesParJoueur(final GameTestHelper helper)
    {
        final Col col = town(helper, 9745);
        final ServerPlayer player = player(helper, "tuto-9745");
        final ServerPlayer second = player(helper, "tuto-9745-b");
        fondee(col, player);
        for (final String id : List.of("pause.mine", "pause.depot", "pause.ameliorer", "pause.butin", "pause.guerre"))
        {
            Tutorial.handle(player, col.colony(), TutorialActionPayload.seen(id));
            check(helper, data(helper).player(player.getUUID()).vus().contains(id), id + " gardé");
            check(helper, !data(helper).player(second.getUUID()).vus().contains(id), id + " encore à venir pour l'autre membre");
        }
        cleanUp(helper, col);
        helper.succeed();
    }

    /** Level 2 bought early: nobody falls sick for « Règle une doléance » before the card is there, what is left of act 2 comes first. */
    @GameTest(template = "empty")
    public static void pasDeMaladeAvantLaDoleance(final GameTestHelper helper)
    {
        final Col col = town(helper, 9736);
        final ServerPlayer player = player(helper, "tuto-9736");
        final var server = helper.getLevel().getServer();
        final IBuilding townhall = fondee(col, player);
        townhall.setBuildingLevel(2);
        finish(WorkOrderType.UPGRADE, townhall, 2);
        check(helper, paid(helper, col, Parcours.NIVEAU2), "niveau 2 payé");
        check(helper, !Tutorial.suitDoleance(server, col.colony(), player), "un malade alors que la carte est encore aux habitations");
        built(col, "warehouse", 1);
        ouvrir(player, col, "warehouse");
        ouvrir(player, col, "townhall");
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            built(col, "residence", 1);
        }
        for (final String type : List.of("mine_couronnes", "banque_regionale", "chickenherder", "cook", "depot_regional"))
        {
            built(col, type, 1);
        }
        Tutorial.onFilons(col.colony(), player);
        Tutorial.onRecolte(col.colony(), player, true);
        Tutorial.onTerrassement(col.colony(), player);
        Tutorial.onChemin(col.colony(), player);
        ouvrir(player, col, Parcours.CARTE);
        check(helper, !Tutorial.suitDoleance(server, col.colony(), player), "un malade alors que la carte est à « Améliore une habitation »");
        ameliore(col, built(col, "residence", 1));
        check(helper, Tutorial.suitDoleance(server, col.colony(), player), "personne à soigner une fois l'acte 2 fini, la carte suit « "
          + Parcours.suivi(etat(helper, col, player), "").id() + " »");
        cleanUp(helper, col);
        helper.succeed();
    }

    private static void recruter(final Col col, final ServerPlayer player)
    {
        for (int i = 0; i < Parcours.RECRUES; i++)
        {
            Tutorial.onRecrutement(col.colony(), player);
        }
    }

    /** « Recrute 3 soldats »: the first is paid, the next two are on the tutorial, the fourth is paid again. */
    @GameTest(template = "empty")
    public static void troisRecruesDontDeuxOffertes(final GameTestHelper helper)
    {
        final Col col = town(helper, 9737);
        final ServerPlayer player = player(helper, "tuto-9737");
        fondee(col, player);
        final long prix = fr.kodistan.interregne.garrison.Garrison.price(1);
        for (int i = 0; i <= Parcours.RECRUES; i++)
        {
            final boolean faite = entry(helper, col).actions().contains(Parcours.RECRUTEMENT);
            check(helper, faite == (i == Parcours.RECRUES), "étape faite après " + i + " recrue(s) : " + faite);
            expect(helper, i == 1 || i == 2 ? 0L : prix, fr.kodistan.interregne.garrison.Garrison.price(col.colony(), 1), "prix de la recrue " + (i + 1));
            Tutorial.onRecrutement(col.colony(), player);
        }
        cleanUp(helper, col);
        helper.succeed();
    }

    /** The messenger's iron sword and armour: once per player, worn at once, never in place of what he wears. */
    @GameTest(template = "empty")
    public static void leMessagerEquipeUneSeuleFois(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "tuto-equipe");
        final var tete = net.minecraft.world.entity.EquipmentSlot.HEAD;
        final var torse = net.minecraft.world.entity.EquipmentSlot.CHEST;
        player.setItemSlot(tete, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_HELMET));
        // A full hotbar: the sword takes the place of the stone one, which goes to the bag
        for (int i = 0; i < 9; i++)
        {
            player.getInventory().setItem(i, new net.minecraft.world.item.ItemStack(i == 1 ? net.minecraft.world.item.Items.STONE_SWORD : net.minecraft.world.item.Items.STONE_PICKAXE));
        }
        check(helper, Messager.equiper(player), "rien remis la première fois");
        check(helper, player.getInventory().getItem(1).is(net.minecraft.world.item.Items.IRON_SWORD), "l'épée n'est pas dans la barre");
        check(helper, player.getInventory().countItem(net.minecraft.world.item.Items.STONE_SWORD) == 1, "l'épée en pierre est perdue");
        check(helper, player.getInventory().countItem(net.minecraft.world.item.Items.STONE_PICKAXE) == 8, "un outil est perdu");
        check(helper, player.getItemBySlot(torse).is(net.minecraft.world.item.Items.IRON_CHESTPLATE), "le plastron n'est pas porté");
        check(helper, player.getItemBySlot(tete).is(net.minecraft.world.item.Items.GOLDEN_HELMET), "son casque a été remplacé");
        check(helper, player.getInventory().countItem(net.minecraft.world.item.Items.IRON_HELMET) == 1, "le casque offert est perdu");
        check(helper, player.getInventory().countItem(net.minecraft.world.item.Items.IRON_SWORD) == 1, "pas d'épée");
        check(helper, !Messager.equiper(player), "équipé deux fois");
        helper.succeed();
    }

    // --- Order, early, second player, reload ---

    /**
     * The course in the reverse order: the army first, then the level 2, the four backwards, the warehouse last. Every
     * objective is paid once, and the total is the table's.
     */
    @GameTest(template = "empty")
    public static void ordreInverse(final GameTestHelper helper)
    {
        final Col col = town(helper, 9712);
        final ServerPlayer player = player(helper, "tuto-9712");
        final long before = balance(helper, col);
        final IBuilding townhall = built(col, "townhall", 1);
        built(col, "barracks", 1);
        built(col, "combatacademy", 1);
        recruter(col, player);
        townhall.setBuildingLevel(2);
        finish(WorkOrderType.UPGRADE, townhall, 2);
        built(col, "depot_regional", 1);
        Tutorial.onRecolte(col.colony(), player, true);
        built(col, "cook", 1);
        built(col, "chickenherder", 1);
        built(col, "mine_couronnes", 1);
        built(col, "banque_regionale", 1);
        Tutorial.onFilons(col.colony(), player);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.seen(Tutorial.DOLEANCE_DITE));
        Tutorial.onSoin(col.colony(), player);
        Tutorial.onDecoration(col.colony(), player);
        Tutorial.onMuraille(col.colony(), player);
        Tutorial.onTerrassement(col.colony(), player);
        Tutorial.onChemin(col.colony(), player);
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            built(col, "residence", 1);
        }
        ameliore(col, built(col, "residence", 1));
        check(helper, !done(helper, col, player, Parcours.STOCK), "pas d'entrepôt encore");
        built(col, "warehouse", 1);
        ouvrir(player, col, "warehouse");
        ouvrir(player, col, "townhall");
        final List<String> main = List.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK, Parcours.LOGER, Parcours.OR, Parcours.NOURRIR,
          Parcours.CAISSES, Parcours.NIVEAU2, Parcours.AMELIORER, Parcours.DOLEANCES, Parcours.GARNISON, Parcours.CHEMINS, Parcours.TERRAFORMATION, Parcours.MURAILLES, Parcours.DECORATION);
        long total = 0;
        for (final String id : main)
        {
            check(helper, paid(helper, col, id), id + " payé dans l'ordre inverse");
            check(helper, done(helper, col, player, id), id + " fait");
            total += reward(id);
        }
        expect(helper, before + total, balance(helper, col), "chaque objectif payé une fois");
        // The war act (tutoriel-2) comes before the end card
        check(helper, Parcours.ouvert(Parcours.byId(Parcours.DEFENSE), etat(helper, col, player)), "« repousse l'assaut » est ouvert");
        check(helper, !Parcours.ouvert(Parcours.byId(Parcours.FIN), etat(helper, col, player)), "la fin attend la guerre");
        check(helper, Parcours.DEFENSE.equals(Parcours.suivi(etat(helper, col, player), null).id()), "la carte suit la défense");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * Buildings standing before the tutorial met the town are marked paid without reward; an objective reached before it
     * opens (the restaurant and the hen house before the warehouse) pays at once.
     */
    @GameTest(template = "empty")
    public static void enAvance(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9713);
        final ServerPlayer player = player(helper, "tuto-9713");
        build(col, "townhall", 1, pos(col));
        final long before = balance(helper, col);
        check(helper, paid(helper, col, Parcours.FONDER), "hôtel de ville déjà là : compté");
        expect(helper, before, balance(helper, col), "sans récompense");
        built(col, "cook", 1);
        built(col, "chickenherder", 1);
        check(helper, paid(helper, col, Parcours.NOURRIR), "« nourrir » atteint avant d'être ouvert");
        expect(helper, before + reward(Parcours.NOURRIR), balance(helper, col), "et payé");
        check(helper, !Parcours.ouvert(Parcours.byId(Parcours.NOURRIR), etat(helper, col, player)), "il n'apparaîtra plus comme à faire");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * A second member: what the town did is done for him too; he is left with the windows to open, which pay nothing again.
     */
    @GameTest(template = "empty")
    public static void deuxiemeJoueur(final GameTestHelper helper)
    {
        final Col col = town(helper, 9714);
        final ServerPlayer first = player(helper, "tuto-9714");
        final ServerPlayer second = player(helper, "tuto-9714-b");
        fondee(col, first);
        built(col, "depot_regional", 1);
        Tutorial.onRecolte(col.colony(), first, true);
        final long before = balance(helper, col);
        check(helper, done(helper, col, second, Parcours.FONDER), "fonder fait pour lui");
        check(helper, done(helper, col, second, Parcours.CAISSES), "caisses fait pour lui");
        check(helper, !done(helper, col, second, Parcours.DIRIGER), "il doit ouvrir l'hôtel de ville");
        check(helper, !done(helper, col, second, Parcours.STOCK), "il doit ouvrir l'entrepôt");
        expect(helper, Parcours.DIRIGER, Parcours.suivi(etat(helper, col, second), null).id(), "sa carte suit « diriger »");
        ouvrir(second, col, "townhall");
        ouvrir(second, col, "warehouse");
        check(helper, done(helper, col, second, Parcours.DIRIGER) && done(helper, col, second, Parcours.STOCK), "ses ouvertures comptent");
        expect(helper, before, balance(helper, col), "rien n'est repayé");
        expect(helper, Parcours.STOCK, state(helper, second).dernierAvance(), "son dernier objectif avancé");
        cleanUp(helper, col);
        helper.succeed();
    }

    /**
     * What the player gets back at login is read from the saved data: the same after a save and a reload.
     */
    @GameTest(template = "empty")
    public static void reconnexion(final GameTestHelper helper)
    {
        final Col col = town(helper, 9715);
        final ServerPlayer player = player(helper, "tuto-9715");
        fondee(col, player);
        Tutorial.onChemin(col.colony(), player);
        built(col, "banque_regionale", 1);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.seen("catalogue"));
        final TutorialSyncPayload sent = Tutorial.payload(server(helper), player, col.colony());
        expect(helper, Parcours.OR, sent.suivi(), "la carte suit « or », avancé en dernier");

        final CompoundTag saved = data(helper).save(new CompoundTag(), helper.getLevel().registryAccess());
        final TutorialData reloaded = TutorialData.load(saved, helper.getLevel().registryAccess());
        final TutorialData.Colony town = reloaded.colonyIfPresent(RegionalTreasury.keyOf(col.colony()));
        final TutorialData.Player again = reloaded.playerIfPresent(player.getUUID());
        if (town == null || again == null)
        {
            helper.fail("ville ou joueur non relus");
            return;
        }
        expect(helper, entry(helper, col).payes(), town.payes(), "objectifs payés relus");
        expect(helper, entry(helper, col).actions(), town.actions(), "actions relues");
        check(helper, town.actions().contains(Parcours.CHEMIN) && town.payes().contains(Parcours.CHEMINS), "le chemin tracé avant le niveau 2 relu");
        expect(helper, entry(helper, col).objetsEnAttente(), town.objetsEnAttente(), "objets en attente relus");
        expect(helper, entry(helper, col).dernierAvance(), town.dernierAvance(), "dernier objectif de la ville relu");
        expect(helper, state(helper, player).ouverts(), again.ouverts(), "fenêtres ouvertes relues");
        expect(helper, state(helper, player).vus(), again.vus(), "conseils vus relus");
        expect(helper, state(helper, player).dernierAvance(), again.dernierAvance(), "son dernier objectif relu");
        expect(helper, sent, Tutorial.payload(server(helper), player, col.colony()), "même état envoyé à la reconnexion");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Skip, resume, replay ---

    @GameTest(template = "empty")
    public static void passerReprendre(final GameTestHelper helper)
    {
        final Col col = town(helper, 9716);
        final ServerPlayer player = player(helper, "tuto-9716");
        built(col, "townhall", 1);
        Tutorial.handle(player, col.colony(), TutorialActionPayload.seen("catalogue"));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.seen("Pas Un Id"));
        check(helper, !state(helper, player).vus().contains("Pas Un Id"), "un id de conseil mal formé n'est pas gardé");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        check(helper, state(helper, player).passe(), "passé");
        check(helper, Tutorial.payload(server(helper), player, col.colony()).passe(), "le client le sait");
        check(helper, !Tutorial.holdsFoundingWindow(player, col.colony()), "passé : la fenêtre de fondation n'est plus retenue");
        final long before = balance(helper, col);
        built(col, "warehouse", 1);
        check(helper, paid(helper, col, Parcours.STOCK), "la ville avance quand même");
        expect(helper, before + reward(Parcours.STOCK), balance(helper, col), "et touche ses récompenses");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.RESUME));
        check(helper, !state(helper, player).passe(), "repris");
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        Tutorial.handle(player, col.colony(), TutorialActionPayload.of(TutorialActionPayload.Kind.REPLAY));
        check(helper, !state(helper, player).passe() && state(helper, player).vus().isEmpty(), "revoir les conseils : repris, conseils oubliés");
        check(helper, paid(helper, col, Parcours.STOCK), "ce qui est fait reste fait");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- The wand ---

    /**
     * A player without a wand gets one after 10 s, then not again for 5 minutes, even if he loses it at once.
     */
    @GameTest(template = "empty")
    public static void baguette(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "tuto-baguette");
        final Item wand = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold"));
        Tutorial.resetWand(player);
        player.getInventory().clearContent();
        final long t0 = 1_000_000L;
        player.setHealth(0);
        check(helper, !Tutorial.checkWand(player, t0 - 400) && !Tutorial.checkWand(player, t0 - 100), "donnée à un mort");
        player.setHealth(player.getMaxHealth());
        check(helper, !Tutorial.checkWand(player, t0), "pas tout de suite");
        check(helper, !Tutorial.checkWand(player, t0 + 100), "pas avant 10 s");
        check(helper, Tutorial.checkWand(player, t0 + 200), "redonnée après 10 s");
        check(helper, player.getInventory().contains(new ItemStack(wand)), "dans l'inventaire");
        check(helper, !Tutorial.checkWand(player, t0 + 300), "il en a une : rien");
        player.getInventory().clearContent();
        check(helper, !Tutorial.checkWand(player, t0 + 400), "perdue à nouveau");
        check(helper, !Tutorial.checkWand(player, t0 + 1000), "pas avant 5 minutes");
        check(helper, Tutorial.checkWand(player, t0 + 200 + 6000), "5 minutes après, une autre");
        player.getInventory().clearContent();
        player.containerMenu.setCarried(new ItemStack(wand));
        check(helper, !Tutorial.checkWand(player, t0 + 20_000) && !Tutorial.checkWand(player, t0 + 20_400), "tenue au curseur : il en a une");
        player.containerMenu.setCarried(ItemStack.EMPTY);
        Tutorial.resetWand(player);
        helper.succeed();
    }

    // --- Demolition ---

    /**
     * The warehouse demolished once « stock » is paid: its window is no longer asked, the objective stays paid, and a new
     * warehouse pays nothing again.
     */
    @GameTest(template = "empty")
    public static void demolition(final GameTestHelper helper)
    {
        final Col col = town(helper, 9717);
        final ServerPlayer player = player(helper, "tuto-9717");
        built(col, "townhall", 1);
        ouvrir(player, col, "townhall");
        final IBuilding warehouse = built(col, "warehouse", 1);
        check(helper, !done(helper, col, player, Parcours.STOCK), "à ouvrir");
        col.buildings().values().remove(warehouse);
        Tutorial.advance(server(helper), col.colony(), null);
        check(helper, done(helper, col, player, Parcours.STOCK), "plus d'entrepôt : l'ouverture est dispensée");
        final long before = balance(helper, col);
        built(col, "warehouse", 1);
        expect(helper, before, balance(helper, col), "un nouvel entrepôt ne repaie pas");
        check(helper, !done(helper, col, player, Parcours.STOCK), "de nouveau là : à ouvrir");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Speed, towns created and deleted, out of the tutorial ---

    @GameTest(template = "empty")
    public static void acceleration(final GameTestHelper helper)
    {
        final Col col = town(helper, 9718);
        final IBuilding townhall = built(col, "townhall", 1);
        final IBuilding warehouse = build(col, "warehouse", 0, pos(col));
        expect(helper, 8, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, warehouse, 1), 30), "premier entrepôt niveau 1");
        expect(helper, 30, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.REPAIR, warehouse, 1), 30), "réparation");
        expect(helper, 13, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.UPGRADE, townhall, 2), 52), "hôtel de ville niveau 2");
        final IBuilding tavern = build(col, "tavern", 0, pos(col));
        expect(helper, 8, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, tavern, 1), 30), "taverne, objectif facultatif");
        built(col, "warehouse", 1);
        expect(helper, 30, TutorialSpeed.seconds(col.colony(), order(WorkOrderType.BUILD, warehouse, 1), 30), "deuxième entrepôt");

        final Col exempt = colony(helper, 9719);
        final IBuilding exemptWarehouse = build(exempt, "warehouse", 0, pos(exempt));
        Tutorial.exempt(exempt.colony());
        expect(helper, 30, TutorialSpeed.seconds(exempt.colony(), order(WorkOrderType.BUILD, exemptWarehouse, 1), 30), "ville hors tuto");
        cleanUp(helper, col);
        cleanUp(helper, exempt);
        helper.succeed();
    }

    /**
     * An entry left under a town id is reset when MineColonies creates a town under that id and forgotten when it deletes
     * it; a town under the same id with another centre never inherits it.
     */
    @GameTest(template = "empty")
    public static void villeCreeeEtSupprimee(final GameTestHelper helper)
    {
        final Col col = town(helper, 9720);
        final String key = RegionalTreasury.keyOf(col.colony());
        built(col, "townhall", 1);
        check(helper, paid(helper, col, Parcours.FONDER), "mise en place");
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(col.colony()));
        final TutorialData.Colony reset = data(helper).colonyIfPresent(key);
        check(helper, reset != null && reset.payes().isEmpty() && reset.actions().isEmpty(), "ColonyCreatedModEvent remet l'entrée à zéro");
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyDeletedModEvent(col.colony()));
        check(helper, data(helper).colonyIfPresent(key) == null, "ColonyDeletedModEvent efface l'entrée");
        final TutorialData.Colony old = entry(helper, col);
        data(helper).act(old, Parcours.RECOLTE);
        final Col reused = colony(helper, 9720, new BlockPos(1, 64, 1));
        check(helper, !entry(helper, reused).actions().contains(Parcours.RECOLTE), "un autre centre sous le même numéro n'hérite de rien");
        cleanUp(helper, col);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void villeHorsTuto(final GameTestHelper helper)
    {
        final Col col = colony(helper, 9721);
        final ServerPlayer player = player(helper, "tuto-9721");
        Tutorial.exempt(col.colony());
        final long before = balance(helper, col);
        built(col, "townhall", 1);
        ouvrir(player, col, "townhall");
        Tutorial.onRecolte(col.colony(), player, true);
        Tutorial.onFilons(col.colony(), player);
        recruter(col, player);
        final TutorialData.Colony entry = entry(helper, col);
        check(helper, entry.horsTuto(), "reste hors tuto");
        check(helper, entry.payes().isEmpty() && entry.actions().isEmpty(), "rien de payé ni d'action, obtenu " + entry.payes() + entry.actions());
        expect(helper, before, balance(helper, col), "aucune récompense");
        check(helper, !Tutorial.payload(server(helper), player, col.colony()).actif(), "rien ne s'affiche");
        check(helper, !Tutorial.holdsFoundingWindow(player, col.colony()), "fenêtre de fondation laissée à MineColonies");
        cleanUp(helper, col);
        helper.succeed();
    }

    // --- Review fixes (pretest-complet, revue/cite.md) ---

    private static IColony standIn(final int id, final com.minecolonies.api.colony.permissions.IPermissions perms)
    {
        return (IColony) Proxy.newProxyInstance(TutorielTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getPermissions" -> perms;
            case "toString" -> "ville-test-" + id;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    /**
     * TUT-01: a player put as Neutral (or Hostile) in a rival's town of a lower id keeps following his own town, where he is
     * an officer.
     */
    @GameTest(template = "empty")
    public static void referenceTownIsWhereHeReallyBelongs(final GameTestHelper helper)
    {
        final UUID ariuk = new UUID(0x7A7L, 1);
        final com.minecolonies.core.colony.permissions.Permissions rivale = new com.minecolonies.core.colony.permissions.Permissions((com.minecolonies.core.colony.Colony) null);
        rivale.addPlayer(new UUID(0x7A7L, 2), "Duncan", rivale.getRankOwner());
        rivale.addPlayer(ariuk, "Ariuk", rivale.getRankNeutral());
        final com.minecolonies.core.colony.permissions.Permissions hostile = new com.minecolonies.core.colony.permissions.Permissions((com.minecolonies.core.colony.Colony) null);
        hostile.addPlayer(new UUID(0x7A7L, 4), "Autre", hostile.getRankOwner());
        hostile.addPlayer(ariuk, "Ariuk", hostile.getRankHostile());
        final com.minecolonies.core.colony.permissions.Permissions sienne = new com.minecolonies.core.colony.permissions.Permissions((com.minecolonies.core.colony.Colony) null);
        sienne.addPlayer(new UUID(0x7A7L, 3), "Luca", sienne.getRankOwner());
        sienne.addPlayer(ariuk, "Ariuk", sienne.getRankOfficer());
        final IColony a = standIn(1, rivale);
        final IColony h = standIn(2, hostile);
        final IColony b = standIn(3, sienne);
        check(helper, Tutorial.reference(List.of(a, h, b), ariuk) == b, "un Neutre ou un Hostile d'une ville rivale y est suivi par le tuto");
        check(helper, Tutorial.reference(List.of(a, h), ariuk) == null, "inscrit seulement comme Neutre et Hostile : aucune ville");
        helper.succeed();
    }

    /**
     * TUT-02: a world stopped forgets the wands given; the next world (its tick count back near 0) gives one again.
     * Its own batch: clearing the tutorial's memory must not run beside another tutorial test.
     */
    @GameTest(template = "empty", batch = "tuto_memoire")
    public static void aStoppedWorldForgetsTheWandsGiven(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper, "tuto-monde-suivant");
        Tutorial.resetWand(player);
        player.getInventory().clearContent();
        check(helper, !Tutorial.checkWand(player, 5_000_000L) && Tutorial.checkWand(player, 5_000_200L), "baguette donnée dans le premier monde");
        player.getInventory().clearContent();
        Tutorial.onServerStopped(null);
        check(helper, !Tutorial.checkWand(player, 10L) && Tutorial.checkWand(player, 210L), "le monde suivant ne rend plus la baguette");
        Tutorial.resetWand(player);
        helper.succeed();
    }

    /**
     * TUT-03: no wand in an arena, where the inventory is put away and a wand would fall to the floor.
     */
    @GameTest(template = "empty")
    public static void noWandInTheArena(final GameTestHelper helper)
    {
        final net.minecraft.server.level.ServerLevel arena = helper.getLevel().getServer().getLevel(
          net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_portes")));
        check(helper, arena != null, "dimension interregne:arene_portes absente");
        final ServerPlayer player = FakePlayerFactory.get(arena, new GameProfile(UUID.randomUUID(), "tuto-arene"));
        Tutorial.resetWand(player);
        player.getInventory().clearContent();
        final long t0 = 3_000_000L;
        check(helper, !Tutorial.checkWand(player, t0) && !Tutorial.checkWand(player, t0 + 200) && !Tutorial.checkWand(player, t0 + 10_000),
          "une baguette a été donnée en arène");
        Tutorial.resetWand(player);
        helper.succeed();
    }
}
