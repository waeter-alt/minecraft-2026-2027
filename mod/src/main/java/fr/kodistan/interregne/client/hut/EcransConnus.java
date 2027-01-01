package fr.kodistan.interregne.client.hut;

import java.util.Map;
import java.util.Set;

/**
 * Every window of MineColonies, Structurize and their libraries, by class name, and what becomes of it when something asks
 * for it. No game class here: {@code EcransConnusTest} reads the mods' jars and fails on a window missing from this list.
 */
public final class EcransConnus
{
    public enum Sort
    {
        /** Ours opens in its place. */
        REMPLACE,
        /** Never opens: only reachable from other old windows, or from an object of no use in our game. */
        REFUSE,
        /** A creation tool: for an operator in creative only. */
        OUTIL_ADMIN,
        /** An old window still let through, only until ours is made: see {@link #PROVISOIRES}. */
        PROVISOIRE,
        /** A chest-like inventory, drawn like the game's own: it stays. */
        INVENTAIRE
    }

    private static final String MC = "com.minecolonies.core.client.gui.";
    private static final String ST = "com.ldtteam.structurize.client.gui.";

    private static final Set<String> REMPLACES = Set.of(
      MC + "WindowAssignCitizen", MC + "WindowBuildBuilding", MC + "WindowBuildingBrowser", MC + "WindowClipBoard", MC + "WindowDecorationController",
      MC + "WindowHireWorker", MC + "WindowHutMinPlaceholder", MC + "WindowHutNameEntry", MC + "WindowInteraction", MC + "WindowPlantationField",
      MC + "WindowPostBox", MC + "WindowReactivateBuilding", MC + "WindowRequestDetail", MC + "WindowSuggestBuildTool", MC + "WindowSupplies",
      MC + "WindowSupplyStory", MC + "citizen.MainWindowCitizen", MC + "huts.WindowBarracksBuilding", MC + "huts.WindowHutBuilderModule",
      MC + "huts.WindowHutLiving", MC + "huts.WindowHutWorkerModulePlaceholder", MC + "map.WindowColonyMap",
      MC + "modules.EnchanterStationModuleWindow", MC + "modules.EntityListModuleWindow", MC + "modules.ExpeditionLogModuleWindow",
      MC + "modules.FarmFieldsModuleWindow", MC + "modules.FoodItemListModuleWindow", MC + "modules.GraveyardManagementWindow",
      MC + "modules.ItemListModuleWindow", MC + "modules.MinimumStockModuleWindow", MC + "modules.PlantationFieldsModuleWindow",
      MC + "modules.RestaurantMenuModuleWindow", MC + "modules.SettingsModuleWindow", MC + "modules.SpecialAssignmentModuleWindow",
      MC + "modules.ToolModuleWindow", MC + "modules.WarehouseOptionsModuleWindow", MC + "modules.WindowHutMinerModule",
      MC + "modules.WindowHutRequestTaskModule", MC + "modules.WindowListRecipes", MC + "modules.WindowMineGuardModule", MC + "modules.WindowStatsModule",
      MC + "townhall.WindowAlliancePage", MC + "townhall.WindowCitizenPage", MC + "townhall.WindowInfoPage", MC + "townhall.WindowMainPage",
      MC + "townhall.WindowPermissionsPage", MC + "townhall.WindowSettings", MC + "townhall.WindowStatsPage", MC + "townhall.WindowTownHallNameEntry",
      // By their server message, before any window is made
      MC + "townhall.WindowTownHallCantCreateColony", MC + "townhall.WindowTownHallColonyManage", MC + "townhall.WindowTownHallColonyReactivate",
      MC + "townhall.WindowTownHallDeleteAbandonColony", MC + "WindowBuildDecoration");

    /** Never opened, and the line that says why; those only old windows lead to share {@link #PAR_DEFAUT}. */
    private static final String PAR_DEFAUT = "Cet écran n'existe pas ici.";
    private static final Map<String, String> REFUS = Map.ofEntries(
      Map.entry(MC + "WindowBannerRallyGuards", "Accroupi, clic droit : rallier ou renvoyer les gardes."),
      Map.entry(MC + "WindowResourceList", "Les chantiers se paient en couronnes : ce parchemin ne sert à rien ici."),
      Map.entry(MC + "containers.WindowField", "Tes fermes ont déjà leur champ : l'épouvantail ne sert à rien ici."),
      Map.entry(MC + "questlog.WindowQuestLog", "Ce carnet ne sert à rien ici."),
      Map.entry("com.ldtteam.multipiston.WindowMultiPiston", "Le multi-piston ne se règle pas ici."),
      Map.entry(MC + "WindowHutAllInventory", PAR_DEFAUT),
      Map.entry(MC + "WindowHutGuide", PAR_DEFAUT),
      Map.entry(MC + "WindowInfo", PAR_DEFAUT),
      Map.entry(MC + "WindowResearchTree", PAR_DEFAUT),
      Map.entry(MC + "WindowSelectRes", PAR_DEFAUT),
      Map.entry(MC + "WindowsBarracksSpies", PAR_DEFAUT),
      Map.entry(MC + "citizen.FamilyWindowCitizen", PAR_DEFAUT),
      Map.entry(MC + "citizen.HappinessWindowCitizen", PAR_DEFAUT),
      Map.entry(MC + "citizen.JobWindowCitizen", PAR_DEFAUT),
      Map.entry(MC + "citizen.RequestWindowCitizen", PAR_DEFAUT),
      Map.entry(MC + "modules.DOCraftingWindow", PAR_DEFAUT),
      Map.entry(MC + "modules.UniversityModuleWindow", PAR_DEFAUT),
      Map.entry(MC + "modules.WindowBuilderResModule", PAR_DEFAUT),
      Map.entry(MC + "modules.WindowSelectRequest", PAR_DEFAUT),
      Map.entry(MC + "modules.WorkOrderModuleWindow", PAR_DEFAUT),
      Map.entry(MC + "townhall.WindowTownHallMercenary", PAR_DEFAUT),
      Map.entry(ST + "WindowSwitchPack", PAR_DEFAUT),
      // BlockUI's own test window, behind a key combination
      Map.entry("com.ldtteam.blockui.mod.ClientEventSubscriber$1", PAR_DEFAUT));

    private static final String RESERVE = "Outil réservé aux administrateurs, en mode créatif.";
    private static final Set<String> OUTILS_ADMIN = Set.of(
      MC + "WindowSchematicAnalyzer", ST + "WindowBlockGetterContents", ST + "WindowExtendedBuildTool", ST + "WindowReplaceBlock", ST + "WindowScan",
      ST + "WindowShapeTool", ST + "WindowTagTool", ST + "WindowUndoRedo");

    /**
     * PROVISIONAL: the flag's window, opened by « Dessiner » ({@link AppearanceScreen}). Duncan asked for a new screen,
     * made elsewhere: once it is there, this set goes and the window moves to {@link #REFUS}.
     */
    static final Set<String> PROVISOIRES = Set.of(MC + "WindowBannerPicker");

    private static final Set<String> INVENTAIRES = Set.of(
      MC + "containers.WindowBrewingstandCrafting", MC + "containers.WindowBuildingInventory", MC + "containers.WindowCitizenInventory",
      MC + "containers.WindowCrafting", MC + "containers.WindowFurnaceCrafting", MC + "containers.WindowGrave", MC + "containers.WindowRack",
      "com.ldtteam.domumornamentum.client.screens.ArchitectsCutterScreen",
      // Not a window: the hover labels BlockUI draws in the world
      "com.ldtteam.blockui.hooks.HookWindow", "com.ldtteam.blockui.hooks.HookScreen");

    private EcransConnus()
    {
    }

    /** Whether this class is a window or screen of these mods, whose opening is ours to decide. */
    static boolean surveille(final String classe)
    {
        return classe.startsWith("com.minecolonies.") || classe.startsWith("com.ldtteam.");
    }

    /** Whether this window was looked at: the test asks it of every window of the jars. */
    static boolean connu(final String classe)
    {
        return REMPLACES.contains(classe) || REFUS.containsKey(classe) || OUTILS_ADMIN.contains(classe) || INVENTAIRES.contains(classe)
                 || PROVISOIRES.contains(classe);
    }

    static Sort sort(final String classe)
    {
        return INVENTAIRES.contains(classe) ? Sort.INVENTAIRE : PROVISOIRES.contains(classe) ? Sort.PROVISOIRE : OUTILS_ADMIN.contains(classe) ? Sort.OUTIL_ADMIN
                 : REMPLACES.contains(classe) ? Sort.REMPLACE : Sort.REFUSE;
    }

    /** What the player reads when this window stays closed. */
    static String refus(final String classe)
    {
        return OUTILS_ADMIN.contains(classe) ? RESERVE : REFUS.getOrDefault(classe, PAR_DEFAUT);
    }
}
