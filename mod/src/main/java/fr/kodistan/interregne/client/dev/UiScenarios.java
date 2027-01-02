package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.modules.IBuildingModuleView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingTownHall;
import fr.kodistan.interregne.client.blocks.BankScreen;
import fr.kodistan.interregne.client.blocks.CropChoiceScreen;
import fr.kodistan.interregne.client.blocks.MarketScreen;
import fr.kodistan.interregne.client.blocks.BoardScreen;
import fr.kodistan.interregne.client.blocks.ThroneScreen;
import fr.kodistan.interregne.network.OpenBoardPayload;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.hud.AlertesHud;
import fr.kodistan.interregne.client.hut.AppearanceScreen;
import fr.kodistan.interregne.client.hut.CitizenScreen;
import fr.kodistan.interregne.client.hut.ClipboardScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutNav;
import fr.kodistan.interregne.client.hut.HutBodies;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.hut.MercenaryScreen;
import fr.kodistan.interregne.client.hut.RelaisBody;
import fr.kodistan.interregne.client.hut.StatsScreen;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Entry;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Etat;
import fr.kodistan.interregne.network.IntendanceQuotePayload;
import fr.kodistan.interregne.network.OpenBankPayload;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.client.routes.RoadScreen;
import fr.kodistan.interregne.routes.RoadStatePayload;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.client.commerce.KingdomMapScreen;
import fr.kodistan.interregne.commerce.MapStatePayload;
import fr.kodistan.interregne.commerce.MapTracesPayload;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import fr.kodistan.interregne.network.OpenFarmCropPayload;
import fr.kodistan.interregne.network.OpenMarketPayload;
import fr.kodistan.interregne.network.OpenRegionalBankPayload;
import fr.kodistan.interregne.network.OpenThronePayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.colony.AlerteGenre;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Everything {@link UiShot} can capture. A request names one or more specs, comma-separated; each spec expands into
 * targets, each a named way to open one screen in one state:
 * <ul>
 * <li>{@code hub:<page>|all}: the town hall hub (overview, buildings, citizens, intendance, walls). The Intendance comes
 * in fake states: payable, short, empty, list, loading.</li>
 * <li>{@code hubtool:<tool>|all}: the hub's other pages (clipboard, permissions, appearance, mercenary, stats).</li>
 * <li>{@code building:<type>|all}: a hut window and every page of its left column, the colony's first building of that
 * type ({@code list} names the types present).</li>
 * <li>{@code aide:<type>|all}: a hut's help page, whether or not the colony has that building; {@code aide:exemple} is the
 * page of every hut with a made-up text, to check the layout.</li>
 * <li>{@code citizen:<n>}: the n-th citizen's sheet (0 by default).</li>
 * <li>{@code hud}: no screen, the in-game HUD alone.</li>
 * <li>{@code hud-war}: the HUD with the war indicator forced on.</li>
 * <li>{@code alertes}: the Intendance's banners and the G tab's badge, over the HUD.</li>
 * <li>{@code tir-abandon}: the HUD of a shooter at the archery range holding Shift, above a fake action bar.</li>
 * <li>{@code block:<name>|all}: our blocks' screens with fake data (bank, regionalbank, comptoir-*, depot-recolte-*, mine-*, market,
 * throne, relais-*, garnison-*, crops...). They
 * send nothing to the server unless a button is clicked, and captures never click.</li>
 * <li>{@code catalogue[:<town hall level>[:<category>]]}: the build catalogue, optionally with a faked town hall level.</li>
 * <li>{@code creatif[:<tab id>]}: the creative inventory on one tab, the city's {@code interregne:cite_kit} by default.</li>
 * <li>{@code deplacer}: moving a building, from its sheet to the banner, see {@link Deplacer}.</li>
 * <li>{@code war}: the end-of-war recap, as the winner, the loser, and after a surrender.</li>
 * <li>{@code liaison*}, {@code niveau*}: the Spell Binding Table and the level-up screen, see LiaisonUiShots and
 * NiveauUiShots.</li>
 * <li>{@code arene-respawn}: the arena respawn screen (countdown, spawn map), over the terrain around the player.</li>
 * <li>{@code arene-…}: the other PvP mode captures, listed in {@code client/dev/arena} (one file per feature).</li>
 * </ul>
 * Names of the real colony's data are captured as they are; fake states exist where the real colony can't show them.
 * <p>
 * A target without {@code expected} must end on some screen: UiShot counts a bare HUD as a problem ("no screen"), so one
 * that failed to open never passes. Targets that capture the HUD declare it with {@code Objects::isNull}.
 */
public final class UiScenarios
{
    /**
     * Where fake block screens say they are: nothing is ever sent for it.
     */
    private static final BlockPos NOWHERE = new BlockPos(0, -10_000, 0);

    /**
     * {@code expected}, when set, says which screen the capture must show: UiShot counts any other one (a death screen
     * above all) as a problem, so a capture that went wrong cannot pass as a good one.
     */
    public record Target(String name, int settleTicks, Runnable open,
                         @org.jetbrains.annotations.Nullable java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> expected)
    {
        public Target(final String name, final int settleTicks, final Runnable open)
        {
            this(name, settleTicks, open, null);
        }

        Target(final String name, final Runnable open)
        {
            this(name, 0, open, null);
        }
    }

    /** Undoes what the current target set outside DevOverrides (the archery hold); run by UiShot after each capture. */
    @org.jetbrains.annotations.Nullable
    private static Runnable cleanup;

    private UiScenarios()
    {
    }

    /** What to undo once the current target is captured (TerraShots: its timed steps, the weather): replaces any earlier one. */
    static void apresCapture(@org.jetbrains.annotations.Nullable final Runnable undo)
    {
        cleanup = undo;
    }

    static void endTarget()
    {
        final Runnable undo = cleanup;
        cleanup = null;
        if (undo != null)
        {
            undo.run();
        }
    }

    /**
     * {@code catalogue}: as the real town hall has it. {@code catalogue:<n>} pretends the town hall is at level n, and
     * {@code catalogue:<n>:<category>} opens that category (fundamentals, food, wood_stone, mines, services, army, walls,
     * knowledge, grounds, decoration). A third part picks the style ({@code catalogue:5:decoration:Pagoda}), a fourth scrolls that many rows. {@code catalogue:locks} is levels 1, 2 and 5 on the first category. {@code catalogue:plafond}
     * is the Mine à couronnes' card under, at and past its town hall cap.
     */
    private static void catalogue(final List<Target> targets, final String arg)
    {
        if (arg.isEmpty())
        {
            targets.add(new Target("catalogue", 60, () -> CatalogueScreen.open(Minecraft.getInstance().player.blockPosition(), null)));
            return;
        }
        if (arg.equals("plafond"))
        {
            // Town hall level and mines already there: one short of the cap, at the cap with a level to go, at the very top
            for (final int[] shot : new int[][] {{3, 1}, {2, 1}, {5, 3}})
            {
                targets.add(new Target("catalogue-plafond-niv" + shot[0] + "-" + shot[1] + "mines", 60, () -> {
                    DevOverrides.townHallLevel = shot[0];
                    DevOverrides.hutCount = shot[1];
                    CatalogueScreen.openForUiShot(Minecraft.getInstance().player.blockPosition(), fr.kodistan.interregne.client.catalogue.CatalogueIndex.Need.FUNDAMENTALS);
                }));
            }
            return;
        }
        if (arg.equals("ecurie"))
        {
            // The Écurie's card sits low in Fondamentaux: scrolled to the bottom so its icon is on screen
            targets.add(new Target("catalogue-ecurie", 60, () -> {
                DevOverrides.townHallLevel = 1;
                CatalogueScreen.openForUiShot(Minecraft.getInstance().player.blockPosition(), fr.kodistan.interregne.client.catalogue.CatalogueIndex.Need.FUNDAMENTALS);
                if (Minecraft.getInstance().screen instanceof CatalogueScreen screen)
                {
                    screen.mouseScrolled(0, 0, 0, -50);
                }
            }));
            return;
        }
        if (arg.equals("locks"))
        {
            for (final int level : new int[] {1, 2, 5})
            {
                catalogue(targets, level + ":fundamentals");
            }
            return;
        }
        final String[] parts = arg.split(":");
        final int level = Integer.parseInt(parts[0]);
        final String category = parts.length > 1 ? parts[1] : "fundamentals";
        final fr.kodistan.interregne.client.catalogue.CatalogueIndex.Need need = java.util.Arrays.stream(fr.kodistan.interregne.client.catalogue.CatalogueIndex.Need.values())
          .filter(n -> n.name().equalsIgnoreCase(category)).findFirst().orElseThrow(() -> new IllegalArgumentException("unknown catalogue category " + category));
        final String style = parts.length > 2 ? parts[2] : "";
        final int rows = parts.length > 3 ? Integer.parseInt(parts[3]) : 0;
        final String name = "catalogue-niv" + level + "-" + category + (style.isEmpty() ? "" : "-" + style.replace(' ', '_')) + (rows == 0 ? "" : "-r" + rows);
        targets.add(new Target(name, 60, () -> {
            DevOverrides.townHallLevel = level;
            com.ldtteam.structurize.storage.StructurePacks.getPackMetas().stream().filter(pack -> pack.getName().equals(style)).findFirst()
              .ifPresent(com.ldtteam.structurize.storage.StructurePacks::switchSelectedPack);
            CatalogueScreen.openForUiShot(Minecraft.getInstance().player.blockPosition(), need);
            for (int row = 0; row < rows && Minecraft.getInstance().screen instanceof CatalogueScreen screen; row++)
            {
                screen.mouseScrolled(0, 0, 0, -1);
            }
        }));
    }

    /** The Intendance's banners at rest, one opening and one flying to the G tab, then the badge at 1, 2 and 12. */
    private static void alertes(final List<Target> targets)
    {
        alerte(targets, "alerte-malade", () -> AlertesHud.figer(AlerteGenre.MALADE, 1, 2000));
        alerte(targets, "alerte-faim", () -> AlertesHud.figer(AlerteGenre.FAIM, 2, 2000));
        alerte(targets, "alerte-outil", () -> AlertesHud.figer(AlerteGenre.OUTIL, 1, 2000));
        alerte(targets, "alerte-entree", () -> AlertesHud.figer(AlerteGenre.MALADE, 1, 700));
        alerte(targets, "alerte-vol", () -> AlertesHud.figer(AlerteGenre.MALADE, 1, 4750));
        for (final int n : new int[] {1, 2, 12})
        {
            alerte(targets, "alerte-pastille-" + n, () -> AlertesHud.figerPastille(n));
        }
    }

    private static void alerte(final List<Target> targets, final String nom, final Runnable figer)
    {
        targets.add(new Target(nom, 5, () -> {
            Minecraft.getInstance().setScreen(null);
            figer.run();
            apresCapture(AlertesHud::defiger);
        }, java.util.Objects::isNull));
    }

    public static List<Target> targets(final String specs, final IColonyView colony)
    {
        final List<Target> targets = new ArrayList<>();
        for (final String raw : specs.split(","))
        {
            final String spec = raw.trim().toLowerCase(Locale.ROOT);
            if (spec.isEmpty())
            {
                continue;
            }
            // RPG screens (docs/rpg.md): each lot owns its targets, liaison* and niveau*
            if (spec.startsWith("liaison"))
            {
                fr.kodistan.interregne.client.rpg.liaison.LiaisonUiShots.targets(targets, spec, colony);
                continue;
            }
            // The town hall's members page and its confirmations (lot 2 of tuto-suite, agent MH)
            if (spec.startsWith("membres"))
            {
                fr.kodistan.interregne.client.hut.membres.MembresUiShots.targets(targets, spec, colony);
                continue;
            }
            // The invitation letter, the celebration and the members' notices (lot 2 of tuto-suite, agent ML)
            if (spec.startsWith("invitation"))
            {
                fr.kodistan.interregne.client.hut.membres.InvitationUiShots.targets(targets, spec);
                continue;
            }
            // The abandoned town's screen and notice (lot 4 of tuto-suite, agent AB)
            if (spec.startsWith("abandon"))
            {
                fr.kodistan.interregne.client.hut.membres.AbandonUiShots.targets(targets, spec);
                continue;
            }
            if (spec.startsWith("niveau"))
            {
                fr.kodistan.interregne.client.rpg.niveau.NiveauUiShots.targets(targets, spec, colony);
                continue;
            }
            // The class screen (gallery, card, confirmation, gift): the class lot's screen agent
            if (spec.startsWith(fr.kodistan.interregne.client.rpg.classes.ClassesUiShots.PREFIXE))
            {
                fr.kodistan.interregne.client.rpg.classes.ClassesUiShots.targets(targets, spec);
                continue;
            }
            // The guide over the skill tree (classes-arbre, classes-tard, classes-rappel-k): the class lot's tree agent
            if (spec.startsWith(fr.kodistan.interregne.client.rpg.classes.ArbreUiShots.PREFIXE))
            {
                fr.kodistan.interregne.client.rpg.classes.ArbreUiShots.targets(targets, spec, colony);
                continue;
            }
            final int colon = spec.indexOf(':');
            final String kind = colon < 0 ? spec : spec.substring(0, colon);
            final String arg = colon < 0 ? "" : spec.substring(colon + 1);
            switch (kind)
            {
                case "hub" -> hub(targets, arg, colony);
                case "pastille" -> VilleShots.pastille(targets, colony);
                case "entrepot" -> VilleShots.entrepot(targets, colony);
                case "hubtool" -> hubTools(targets, arg, colony);
                case "building" -> buildings(targets, arg, colony);
                case "aide" -> aide(targets, arg, colony);
                case "citizen" -> citizen(targets, arg, colony);
                case "recettes" -> dishes(targets, colony);
                case "artisans" -> artisans(targets, arg, colony);
                case "legume" -> targets.add(new Target("legume", 5, () -> Minecraft.getInstance().setScreen(vegetableTooltip())));
                case "hud" -> targets.add(new Target("hud", 0, () -> {
                    Minecraft.getInstance().setScreen(null);
                    // The star shows the colony's Influence: a figure a colony gathers, not a lone player's.
                    fr.kodistan.interregne.client.hud.InterregneHud.setInfluence(1_240, 0, colony.getID());
                }, java.util.Objects::isNull));
                case "banner" -> {
                    // The colony's sign, one capture per kind of crate
                    for (final fr.kodistan.interregne.region.Crate crate : fr.kodistan.interregne.region.Crate.values())
                    {
                        if (arg.isEmpty() || arg.equals("all") || arg.equals(crate.id()))
                        {
                            targets.add(new Target("banner-" + crate.id(), 0, () -> {
                                DevOverrides.bannerCrate = crate.id();
                                Minecraft.getInstance().setScreen(null);
                            }, java.util.Objects::isNull));
                        }
                    }
                }
                case "zone" -> {
                    // The sign at the top of the screen, one capture per zone: zone:cite, zone:domaine, zone:vaste, zone:palais or all
                    for (final fr.kodistan.interregne.zone.ZoneImperiale zone : new fr.kodistan.interregne.zone.ZoneImperiale[] {
                      fr.kodistan.interregne.zone.ZoneImperiale.CITE, fr.kodistan.interregne.zone.ZoneImperiale.DOMAINE,
                      fr.kodistan.interregne.zone.ZoneImperiale.VASTE_MONDE})
                    {
                        final String id = switch (zone) { case CITE -> "cite"; case DOMAINE -> "domaine"; default -> "vaste"; };
                        if (arg.isEmpty() || arg.equals("all") || arg.equals(id))
                        {
                            targets.add(new Target("zone-" + id, 0, () -> {
                                Minecraft.getInstance().setScreen(null);
                                fr.kodistan.interregne.client.zone.PanneauZone.apercu(zone);
                            }, java.util.Objects::isNull));
                        }
                    }
                    if (arg.isEmpty() || arg.equals("all") || arg.equals("palais"))
                    {
                        targets.add(new Target("zone-palais", 0, () -> {
                            Minecraft.getInstance().setScreen(null);
                            fr.kodistan.interregne.client.zone.PanneauZone.apercuPalais();
                        }, java.util.Objects::isNull));
                    }
                }
                case "hud-caisses" -> targets.add(new Target("hud-caisses", 0, () -> {
                    Minecraft.getInstance().setScreen(null);
                    DevOverrides.crates = 23;
                }, java.util.Objects::isNull));
                case "hud-war" -> targets.add(new Target("hud-war", 0, () -> {
                    Minecraft.getInstance().setScreen(null);
                    DevOverrides.war = true;
                }, java.util.Objects::isNull));
                case "alertes" -> alertes(targets);
                case "tir-abandon" -> targets.add(new Target("tir-abandon", 0, UiScenarios::archeryQuitBar, java.util.Objects::isNull));
                case "block" -> blocks(targets, arg, colony);
                case "ecurie" -> {
                    // The horse dealer's window and the boxes: all their pages, or only ecurie:<page>
                    for (final String page : arg.isEmpty() ? fr.kodistan.interregne.client.ecurie.EcurieClient.CAPTURES : java.util.List.of(arg))
                    {
                        targets.add(new Target("ecurie-" + page, 0, () -> fr.kodistan.interregne.client.ecurie.EcurieClient.openForUiShot(page),
                          fr.kodistan.interregne.client.ecurie.EcurieClient::estEcran));
                    }
                }
                case "boutique" -> {
                    if (arg.isEmpty())
                    {
                        // A city vendor's shop with fake lines: one sold out, one too dear for the UiShot purse, a buy-back tab
                        for (final String state : new String[] {"achat", "revente"})
                        {
                            targets.add(new Target("boutique-" + state, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(state.equals("revente"))));
                        }
                        // Same shop with a full purse: green buttons and the "Acheté" line, the state players actually see
                        targets.add(new Target("boutique-achat-riche", () -> {
                            DevOverrides.purse = 500_000L;
                            fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(false);
                        }));
                    }
                    else if (arg.equals(fr.kodistan.interregne.cite.jeux.ArcheryService.MASTER))
                    {
                        // No catalogue: the shooting master's own window, as a click on him opens it
                        targets.add(new Target("boutique-" + arg, 0, () -> fr.kodistan.interregne.client.cite.ArcheryScreen.openForUiShot("libre"),
                          screen -> screen instanceof fr.kodistan.interregne.client.cite.ArcheryScreen));
                    }
                    else if (arg.equals(fr.kodistan.interregne.cite.entrepots.CommisEntrepots.VENDOR))
                    {
                        // No catalogue: the clerk opens the counter beside him, the crate market
                        targets.add(new Target("boutique-" + arg, 0, () -> openMarketCite(130, 200), screen -> screen instanceof MarketScreen));
                    }
                    else
                    {
                        if (fr.kodistan.interregne.client.cite.ShopScreen.class.getResource(
                          "/data/interregne/" + fr.kodistan.interregne.cite.shop.ShopCatalogs.FOLDER + "/" + arg + ".json") == null)
                        {
                            // Refused here rather than captured as an empty HUD
                            throw new IllegalArgumentException("boutique:" + arg + " : ce vendeur n'a ni catalogue ni fenêtre connue de UiShot");
                        }
                        final java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> shop = screen -> screen instanceof fr.kodistan.interregne.client.cite.ShopScreen;
                        // boutique:armurier -> the real catalogue: « Tout », its second shelf, its selling tab (faked bag), an article's
                        // sheet, recent sales to buy back
                        targets.add(new Target("boutique-" + arg, 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, false, false), shop));
                        targets.add(new Target("boutique-" + arg + "-riche", 0, () -> {
                            DevOverrides.purse = 500_000L;
                            fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, false, false);
                        }, shop));
                        // A shelf other than the first one
                        targets.add(new Target("boutique-" + arg + "-categorie", 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, 1, false, false, false), shop));
                        targets.add(new Target("boutique-" + arg + "-revente", 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, true, false, false), shop));
                        targets.add(new Target("boutique-" + arg + "-fiche", 0, () -> {
                            DevOverrides.purse = 12_450L;
                            fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, true, false);
                        }, shop));
                        targets.add(new Target("boutique-" + arg + "-rachat", 0, () -> {
                            DevOverrides.purse = 12_450L;
                            fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, false, true);
                        }, shop));
                    }
                }
                case "paiement-cite" -> paiementCite(targets);
                case "casino" -> {
                    // The changer of the casino: tokens for Couronnes, and back (« Encaisser »)
                    targets.add(new Target("casino-acheter", () -> {
                        DevOverrides.purse = 340L;
                        fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot("croupier", -1, false, false, false);
                    }));
                    targets.add(new Target("casino-encaisser", () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot("croupier", -1, true, false, false)));
                }
                case "inventaire" -> targets.add(new Target("inventaire", 10, UiScenarios::inventory,
                  screen -> screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen));
                case "conteneur" -> targets.add(new Target("conteneur", 40, UiScenarios::container,
                  screen -> screen != null && screen.getClass().getName().startsWith("net.p3pp3rf1y.sophisticatedbackpacks.")));
                case "creatif" -> creative(targets, arg.isEmpty() ? "interregne:cite_kit" : arg);
                // The arena not open yet (« Bientôt »), a dungeon open, one closed with a line, one whose dimension is missing
                case "portails" -> targets.add(new Target("portails", 0, fr.kodistan.interregne.client.cite.PortalScreen::openForUiShot,
                  screen -> screen instanceof fr.kodistan.interregne.client.cite.PortalScreen));
                case "tableau" -> targets.add(new Target("tableau", () -> fr.kodistan.interregne.client.cite.GroupBoardScreen.openForUiShot()));
                case "services" -> {
                    // The auction house (buy and sell tabs) with fake lines: plain, rich purse, a lot's sheet, recent sales
                    // The build wand on sale: its name on the sheet and in the sale's line (R12)
                    targets.add(new Target("services-hdv-vente-sceptre", () -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot("hdv-vente-sceptre", true, false)));
                    for (final String state : new String[] {"hdv-achat", "hdv-vente"})
                    {
                        targets.add(new Target("services-" + state, () -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot(state, false, false)));
                        targets.add(new Target("services-" + state + "-riche", () -> {
                            DevOverrides.purse = 500_000L;
                            fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot(state, false, false);
                        }));
                        targets.add(new Target("services-" + state + "-fiche", () -> {
                            DevOverrides.purse = 1_200L;
                            fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot(state, true, false);
                        }));
                        targets.add(new Target("services-" + state + "-rachat", () -> {
                            DevOverrides.purse = 12_450L;
                            fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot(state, false, true);
                        }));
                    }
                }
                case "tir" -> {
                    // The master archer's window: free, range busy, a refusal, a game just started
                    for (final String state : new String[] {"libre", "occupe", "refus", "lance"})
                    {
                        targets.add(new Target("tir-" + state, () -> fr.kodistan.interregne.client.cite.ArcheryScreen.openForUiShot(state)));
                        if (state.equals("libre"))
                        {
                            targets.add(new Target("tir-libre-riche", () -> {
                                DevOverrides.purse = 500_000L;
                                fr.kodistan.interregne.client.cite.ArcheryScreen.openForUiShot(state);
                            }));
                        }
                    }
                }
                case "ecrans" -> EcransShots.add(targets);
                case "remplacants" -> RemplacantsShots.add(targets, colony);
                case "admin" -> AdminShots.add(targets, arg);
                case "tuto" -> TutoShots.add(targets, colony);
                case "maq" -> MaquetteCarte.add(targets, colony);
                case "barre" -> BarreShots.add(targets, colony);
                case "camps" -> CampsShots.add(targets, colony);
                case "signal" ->
                {
                    SignalShots.add(targets, colony);
                    SignalShots.sansBarres(targets);
                }
                case "terra" -> TerraShots.add(targets, colony);
                case "chemin" -> CheminShots.add(targets, colony);
                case "deplacer" -> Deplacer.add(targets, colony);
                case "pnj-editeur", "pnj-editeur-hud", "pnj-editeur-liste" -> {
                    // The NPC editor (F7): its overlay with a long-named NPC selected, a pending move, one aimed at and the
                    // server's answer; and its list of twelve made-up NPCs
                    if (!kind.equals("pnj-editeur-liste"))
                    {
                        targets.add(new Target("pnj-editeur-hud", 0, () -> {
                            Minecraft.getInstance().setScreen(null);
                            fr.kodistan.interregne.client.cite.editeur.PnjEditorMode.fakeForUiShot(new fr.kodistan.interregne.client.cite.editeur.PnjEditorMode.Vue(
                              true, "Commissaire-priseur de l'Hôtel des Ventes de la cité", "commissaire_priseur", true, 2, 0, -1.0625, 90, true,
                              "Maître armurier de la Garde impériale", "armurier", false, "Commissaire-priseur de l'Hôtel des Ventes enregistré.", true, 3));
                        }, java.util.Objects::isNull));
                    }
                    if (!kind.equals("pnj-editeur-hud"))
                    {
                        targets.add(new Target("pnj-editeur-liste", fr.kodistan.interregne.client.cite.editeur.PnjListScreen::openForUiShot));
                    }
                }
                case "catalogue" -> catalogue(targets, arg);
                case "style" -> targets.add(new Target("style", 60, () -> {
                    final BlockPos pos = Minecraft.getInstance().player.blockPosition();
                    CatalogueScreen.openStyleGalleryForUiShot(pos);
                }));
                case "walls" -> {
                    // The aerial wall planner: the camera needs a moment to settle and the terrain to be read
                    targets.add(new Target("walls-closed", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openDemo(colony.getTownHall(), true)));
                    targets.add(new Target("walls-open", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openDemo(colony.getTownHall(), false)));
                }
                case "maq-mur" -> {
                    // The planner as a first-time player meets it, one moment per capture (mock-ups, nothing is sent)
                    for (final String cas : new String[] {"vide", "vide-offerte", "trace", "trace-offerte", "sans-porte", "aucune-place", "diagonale", "obstacles", "offerte", "payant", "trop-cher", "refus",
                      "porte-seule", "porte-seule-offerte", "offerte-portes", "limite", "ouverture", "entourer", "dehors", "aide", "choisie", "route-coin"})
                    {
                        targets.add(new Target("maq-mur-" + cas, 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openMaquette(colony.getTownHall(), cas)));
                    }
                }
                case "muraille" ->
                    // The preview of a wall whose corner stands on a road: the gate the game adds there, the tower it
                    // moves or the stretch it straightens, said in the panel before the player pays (mock-up, nothing sent)
                    targets.add(new Target("muraille", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openMaquette(colony.getTownHall(), "route-coin")));
                case "essai-mur" -> {
                    // Trials of the wall rules as a player meets them; they change the world, run them on a copy of the save
                    targets.add(new Target("essai-mur-frole", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "frole")));
                    targets.add(new Target("essai-mur-loin", 100, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "loin")));
                    targets.add(new Target("essai-mur-chemin-pose", 500, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "chemin-pose")));
                    targets.add(new Target("essai-mur-chemin", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "chemin")));
                    // A player's lone blocks under a tower and a stretch: set, shown under the trace, then built over
                    targets.add(new Target("essai-mur-bloc-pose", 60, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "bloc-pose")));
                    targets.add(new Target("essai-mur-bloc", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "bloc")));
                    targets.add(new Target("essai-mur-bloc-bati", 700, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "bloc-bati")));
                }
                case "essai-ville" -> {
                    // The enclosure a beginner means: round all the town's buildings. In a mock-up, then in the real planner
                    // (the server's offer in the button), then sent: the server's verdict on the screen
                    targets.add(new Target("essai-ville", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "ville")));
                    targets.add(new Target("essai-ville-vrai", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "ville-vrai")));
                    targets.add(new Target("essai-ville-bati", 240, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "ville-bati")));
                }
                case "essai-bati" -> {
                    // One enclosure in the real planner (« essai-bati:48 »: the server's offer in the button), then really sent
                    // to the server: its site, or its refusal, on the screen
                    targets.add(new Target("essai-offre-" + arg, 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "tour-vrai-" + arg)));
                    targets.add(new Target("essai-bati-" + arg, 200, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "tour-bati-" + arg)));
                }
                case "essai-tour" -> {
                    // A square enclosure around the town hall at several sizes, on whatever terrain the world has
                    for (final int r : new int[] {16, 24, 32, 40, 48, 56, 64, 80})
                    {
                        targets.add(new Target("essai-tour-" + r, 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEssai(colony.getTownHall(), "tour-" + r)));
                    }
                }
                case "wallbuild" -> {
                    // Builds a real wall in the test world: one capture mid-site, one once it stands
                    targets.add(new Target("wallbuild-site", 300, () -> {
                        if (!fr.kodistan.interregne.client.walls.WallPlannerScreen.buildDemo(colony.getTownHall()))
                        {
                            fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot: no free square for a demo wall");
                        }
                    }));
                    targets.add(new Target("wallbuild-done", 900, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                    // Then the hub with its two actions, an upgrade to level 2 and the planner retracing the built wall
                    targets.add(new Target("wallbuild-hub", 40, () -> ColonyHubScreen.openDev(colony.getTownHall(), "walls", 0)));
                    targets.add(new Target("wallbuild-preview", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.upgradeDemo(colony.getTownHall(), false)));
                    targets.add(new Target("wallbuild-upsite", 300, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.upgradeDemo(colony.getTownHall(), true)));
                    targets.add(new Target("wallbuild-updone", 900, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                    targets.add(new Target("wallbuild-uphub", 40, () -> ColonyHubScreen.openDev(colony.getTownHall(), "walls", 0)));
                    // Level 3 (stairs by the gate), seen from close on two sides
                    targets.add(new Target("wallbuild-up3", 950, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.upgradeDemo(colony.getTownHall(), true)));
                    targets.add(new Target("wallbuild-close", 60, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.closeUpDemo(colony.getTownHall(), 0)));
                    targets.add(new Target("wallbuild-close2", 60, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.closeUpDemo(colony.getTownHall(), 135)));
                    // Then the planner with « Démolir », and the wall torn down
                    targets.add(new Target("wallbuild-planner", 40, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                    targets.add(new Target("wallbuild-demolish", 30, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.demolishDemo(colony.getTownHall())));
                    targets.add(new Target("wallbuild-gone", 160, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                }
                case "wallupgrade" -> {
                    // Screen04/05 of 2026-12-22: a wall half in a pond, cluttered by a player, then upgraded; the
                    // planner over the standing wall shows no ghost (no flicker), the upgrade no obstacle
                    targets.add(new Target("wallupgrade-vide", 120, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.clearDemo(colony.getTownHall())));
                    // Each target opens once per capture size: the wall is built, cluttered and upgraded only once
                    final java.util.Set<String> once = new java.util.HashSet<>();
                    targets.add(new Target("wallupgrade-niv1", 1000, () -> {
                        if (!once.add("niv1"))
                        {
                            fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall());
                        }
                        else if (!fr.kodistan.interregne.client.walls.WallPlannerScreen.buildDemo(colony.getTownHall(), true))
                        {
                            fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot: no free square for a demo wall");
                        }
                    }));
                    targets.add(new Target("wallupgrade-batie", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                    targets.add(new Target("wallupgrade-encombree", 100, () -> {
                        if (once.add("clutter"))
                        {
                            fr.kodistan.interregne.client.walls.WallPlannerScreen.clutterDemo(colony.getTownHall());
                        }
                        fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall());
                    }));
                    targets.add(new Target("wallupgrade-apercu", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.upgradeDemo(colony.getTownHall(), false)));
                    targets.add(new Target("wallupgrade-chantier", 300, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.upgradeDemo(colony.getTownHall(), once.add("upgrade"))));
                    targets.add(new Target("wallupgrade-finie", 900, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.reopenDemo(colony.getTownHall())));
                    targets.add(new Target("wallupgrade-pres", 60, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.closeUpDemo(colony.getTownHall(), 0)));
                    targets.add(new Target("wallupgrade-pres2", 60, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.closeUpDemo(colony.getTownHall(), 135)));
                }
                case "walledit" -> {
                    // Over a built wall: the planner retracing it unchanged, then with its first tower moved
                    targets.add(new Target("walledit-same", 80, () -> net.minecraft.client.Minecraft.getInstance().setScreen(new fr.kodistan.interregne.client.walls.WallPlannerScreen(colony.getTownHall()))));
                    targets.add(new Target("walledit-moved", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEditDemo(colony.getTownHall())));
                }
                case "respawn" -> {
                    // The broken crown through a 10 s wait (captured ~0.5 s after opening): shards flying, landing, cracked, glowing, healed, then gilded
                    targets.add(new Target("respawn-shards", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(8500, 10_000, "ton hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-landing", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(6000, 10_000, "ton hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-cracks", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(4200, 10_000, "ton hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-glow", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(2500, 10_000, "ton hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-healed", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(1200, 10_000, "ton hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-gold", 4, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(0, 8_000, "l'hôtel de ville de Valombre", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-ready", 40, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(0, 8_000, "l'hôtel de ville de Valombre", colony.getTownHall().getPosition())));
                }
                case "war" -> {
                    // Settled long enough for the title pop and every figure's count-up to finish
                    targets.add(new Target("war-recap-victory", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.CONQUETE))));
                    targets.add(new Target("war-recap-defeat", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.CONQUETE))));
                    targets.add(new Target("war-recap-repoussee-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.REPOUSSEE))));
                    targets.add(new Target("war-recap-repoussee-loss", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.REPOUSSEE))));
                    targets.add(new Target("war-recap-reddition-attaquante-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.REDDITION_ATTAQUANTE))));
                    targets.add(new Target("war-recap-reddition-attaquante-loss", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.REDDITION_ATTAQUANTE))));
                    targets.add(new Target("war-recap-reddition-defenseure-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.REDDITION_DEFENSEURE))));
                    targets.add(new Target("war-recap-reddition-defenseure-loss", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.REDDITION_DEFENSEURE))));
                    // Given up on the road: no battle, no figure of one
                    for (final boolean gagne : new boolean[] {true, false})
                    {
                        targets.add(new Target(gagne ? "war-recap-reddition-marche-win" : "war-recap-reddition-marche-loss", 60, () -> {
                            final var p = fakeRecap(gagne, fr.kodistan.interregne.network.WarRecapPayload.REDDITION_ATTAQUANTE);
                            fr.kodistan.interregne.client.war.WarRecapScreen.open(new fr.kodistan.interregne.network.WarRecapPayload(p.victory(), p.outcome(), p.winner(), p.loser(),
                              p.winnerFlag(), p.loserFlag(), 20L * 50, 18, 0, 0, 0, 0, p.tribute(), 0, 0));
                        }));
                    }
                    targets.add(new Target("war-recap-rivale", 60, () -> {
                        final var p = fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.CONQUETE);
                        fr.kodistan.interregne.client.war.WarRecapScreen.open(new fr.kodistan.interregne.network.WarRecapPayload(true, p.outcome(), p.winner(), "Sombreval",
                          p.winnerFlag(), p.loserFlag(), 20L * 140, 11, 3, 5, fr.kodistan.interregne.tutorial.Butin.COURONNES, 4, 0, 50, 0, 0, 0,
                          fr.kodistan.interregne.tutorial.Butin.CAISSES));
                    }));
                    targets.add(new Target("war-recap-defense-aid", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(withAid(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.CONQUETE)))));
                    targets.add(new Target("war-recap-defense-aid-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(withAid(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.REPOUSSEE)))));
                    targets.add(new Target("war-recap-break", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.BREAK))));
                }
                default -> {
                    // The PvP mode's captures, one file per feature (client/dev/arena)
                    if (!fr.kodistan.interregne.client.dev.arena.ArenaShots.add(targets, spec))
                    {
                        throw new IllegalArgumentException("Unknown screen " + spec);
                    }
                }
            }
        }
        return targets;
    }

    /** The crate market with fake prices and stock, as the imperial market and the Entrepôts' counter show it. */
    /** Every kind of purchase window of the city, each with the Imperial Bank completing, then out of reach. */
    private static void paiementCite(final List<Target> targets)
    {
        final java.util.function.BiConsumer<String, Runnable> add = (nom, open) -> targets.add(new Target("paiement-cite-" + nom, 0, open, java.util.Objects::nonNull));
        for (final boolean paye : new boolean[] {true, false})
        {
            final String fin = paye ? "-banque" : "-impossible";
            final long porte = paye ? 60 : 20;
            final long banque = paye ? 12_000 : 35;
            final java.util.function.Consumer<Runnable> bourse = open -> {
                DevOverrides.purse = porte;
                DevOverrides.bank = banque;
                open.run();
            };
            add.accept("boutique" + fin, () -> bourse.accept(() -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot("armurier", -1, false, true, false)));
            add.accept("hdv" + fin, () -> bourse.accept(() -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot("hdv-achat", true, false)));
            add.accept("tir" + fin, () -> {
                DevOverrides.purse = 10L;
                DevOverrides.bank = paye ? 12_000L : 5L;
                fr.kodistan.interregne.client.cite.ArcheryScreen.openForUiShot("libre");
            });
            add.accept("entrepots" + fin, () -> openMarketCite(paye ? 130 : 20, paye ? 200 : 60));
        }
        for (final String page : new String[] {"banque", "banque-confirme", "banque-frais", "banque-soin"})
        {
            add.accept("ecurie-" + page, () -> fr.kodistan.interregne.client.ecurie.EcurieClient.openForUiShot(page));
        }
    }

    private static void openMarketCite(final long purse, final long bank)
    {
        DevOverrides.purse = purse;
        DevOverrides.bank = bank;
        final int crates = fr.kodistan.interregne.region.Crate.values().length;
        MarketScreen.open(new OpenMarketPayload(NOWHERE, series(crates, 120, 35), series(crates, 80, 25), series(crates, 64, -9), series(crates, 3, -1), 0, true));
    }

    /** The same market on a dock, paid from the regional treasury. */
    private static void openMarket(final long purse)
    {
        final int crates = Crate.values().length;
        MarketScreen.open(new OpenMarketPayload(NOWHERE, series(crates, 120, 35), series(crates, 80, 25), series(crates, 64, -9), series(crates, 3, -1), purse, false));
    }

    /**
     * A shooter at the archery range holding Shift halfway to giving up, under the longest action bar a game writes: the
     * « Abandonner » plate must stay clear of it. The hold is dropped once captured ({@link #endTarget}).
     */
    private static void archeryQuitBar()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        fr.kodistan.interregne.client.cite.ArcheryClient.devHold(fr.kodistan.interregne.client.cite.ArcheryClient.QUIT_TICKS / 2);
        mc.gui.setOverlayMessage(Component.literal("Temps 42 s   Score 35   Série x3   (Maj maintenue : abandonner)"), false);
        cleanup = () -> {
            fr.kodistan.interregne.client.cite.ArcheryClient.devHold(null);
            mc.gui.setOverlayMessage(Component.empty(), false);
        };
    }

    /**
     * The building types present in the colony, for {@code building:<type>}.
     */
    public static List<String> buildingTypes(final IColonyView colony)
    {
        return new ArrayList<>(firstOfEachType(colony).keySet());
    }

    // --- Hub ---

    /** The Influence the fake hub pages give the colony they show, the same the Intendance's purse override uses. */
    private static final long HUB_INFLUENCE = 90;

    private static void hub(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final List<String> pages = arg.isEmpty() || arg.equals("all") ? List.of("overview", "buildings", "citizens", "intendance", "walls", "diplomacy") : List.of(arg);
        for (final String page : pages)
        {
            if (page.equals("diplomacy"))
            {
                // Nothing made up: what the server sends of the other towns of the world
                targets.add(new Target("hub-diplomacy-vraie", () -> ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0)));
                diplomatie(targets, colony);
                // Aide de clan: only allies, so the contingent lines are above the fold. « Remplir » payable (900 of
                // 1240), then short; a full contingent, an engaged one, and reinforcements kept for us.
                for (final long treasury : new long[] {1240L, 320L})
                {
                    targets.add(new Target(treasury >= 900L ? "hub-diplomacy-aid" : "hub-diplomacy-aid-short", () -> {
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(21, "Haute-Garde", "Brenn", 31, -300, 260, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, 2).aide(4, 5, -1, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(22, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, 2).aide(0, 0, -1, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(23, "Port-Sombrebois", "Alix", 14, 410, -120, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, 2).aide(3, 0, 7, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(24, "Mont-Cuivre", "Gaël", 19, -500, 400, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, 2).aide(10, 0, -1, 6));
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, treasury, 150L, 10, fake, 200L, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
                // The trade road on each ally's row: « Tracer la route » payable then short, study, site; then a road
                // built, a failed one (« Réessayer ») and one out of reach.
                for (final String state : new String[] {"todo", "todo-short", "done"})
                {
                    targets.add(new Target("hub-diplomacy-road-" + state, () -> {
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        if (state.startsWith("todo"))
                        {
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(31, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_NONE));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(32, "Haute-Garde", "Brenn", 31, -300, 260, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_STUDYING).aide(4, 5, -1, -1));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(33, "Port-Sombrebois", "Alix", 14, 410, -120, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_BUILDING).aide(3, 0, -1, -1));
                        }
                        else
                        {
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(34, "Mont-Cuivre", "Gaël", 19, -500, 400, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_READY).route(3, 0).aide(10, 0, -1, -1));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(35, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE).route(1, fr.kodistan.interregne.routes.AllianceRoad.WHY_NO_PATH));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(36, "Rive-Lointaine", "Fenn", 12, 2900, 700, fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.ALLIEE, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE).route(1, fr.kodistan.interregne.routes.AllianceRoad.WHY_TOO_FAR));
                        }
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3,
                          state.equals("todo-short") ? 120L : 1240L, 150L, 10, fake, 200L, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
                continue;
            }
            if (page.equals("overview"))
            {
                // The war banner and « Tout reconstruire » after an assault: only players' walls pierced, then everything at once
                final String key = fr.kodistan.interregne.economy.RegionalTreasury.keyOf(colony.getDimension(), colony.getID());
                targets.add(new Target("hub-overview-murs", () -> {
                    fr.kodistan.interregne.client.war.ClientWarRuins.put(new fr.kodistan.interregne.network.WarRuinsSyncPayload(key, List.of(), 0, false, 0, 12, 1));
                    ColonyHubScreen.openDev(colony.getTownHall(), page, 0);
                }));
                targets.add(new Target("hub-overview-guerre", () -> {
                    fr.kodistan.interregne.client.war.ClientWarRuins.put(new fr.kodistan.interregne.network.WarRuinsSyncPayload(key, List.of(BlockPos.ZERO, BlockPos.ZERO.above()), 8, true, 40, 137, 2));
                    ColonyHubScreen.openDev(colony.getTownHall(), page, 0);
                }));
                targets.add(new Target("hub-overview", () -> {
                    fr.kodistan.interregne.client.war.ClientWarRuins.put(new fr.kodistan.interregne.network.WarRuinsSyncPayload(key, List.of(), 0, false, 0, 0, 0));
                    ColonyHubScreen.openDev(colony.getTownHall(), page, 0);
                }));
                continue;
            }
            if (!page.equals("intendance"))
            {
                targets.add(new Target("hub-" + page, () -> ColonyHubScreen.openDev(colony.getTownHall(), page, 0)));
                continue;
            }
            for (final String state : List.of("payable", "short", "empty", "list", "care", "list-short", "loading"))
            {
                targets.add(new Target("intendance-" + state, () -> {
                    intendance(state, colony.getID());
                    ColonyHubScreen.openDev(colony.getTownHall(), "intendance", state.startsWith("list") ? 2 : state.equals("care") ? 1 : 0);
                }));
            }
        }
    }

    /** Every state of a town on the Diplomatie page, then the windows « Attaquer » and of the war, each from both sides. */
    private static void diplomatie(final List<Target> targets, final IColonyView colony)
    {
        // The mock-up's five towns, one state each
        targets.add(new Target("hub-diplomacy", () -> {
            villes(colony, 1240L, ville(11, "Morteval", Etat.RECUE), ville(12, "Corbière", Etat.NEUTRE), revanche(ville(13, "Malbourg", Etat.NEUTRE), 42 * 60),
              ville(14, "Sombreval", Etat.ALLIEE), ville(15, "Noirval", Etat.PROTEGEE).protegee(4800));
            ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
        }));
        targets.add(new Target("hub-diplomacy-longs", () -> {
            villes(colony, 1240L, ville(11, LONG, Etat.RECUE), ville(12, LONG, Etat.PROPOSEE), revanche(ville(13, LONG, Etat.NEUTRE).prix(0, 300), 3600),
              ville(15, LONG, Etat.PROTEGEE).protegee(7200));
            ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
        }));
        targets.add(new Target("hub-diplomacy-war", () -> {
            villes(colony, 1240L, ville(11, "Corbière", Etat.MARCHE).enGuerre(162, true, 9, 310), ville(12, LONG, Etat.MARCHE).enGuerre(95, false, 12, 310),
              ville(13, "Malbourg", Etat.BATAILLE).enGuerre(0, true, 7, 310), ville(14, "Noirval", Etat.BATAILLE).enGuerre(0, false, 12, 310));
            ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
        }));
        targets.add(new Target("hub-diplomacy-rompre", () -> {
            villes(colony, 1240L, ville(14, "Sombreval", Etat.ALLIEE), ville(12, "Corbière", Etat.PROPOSEE));
            ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 14);
        }));
        targets.add(new Target("hub-diplomacy-vide", () -> {
            villes(colony, 1240L);
            ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
        }));

        attaquer(targets, colony, "attaquer", 8, 5, 430L, ville(12, "Corbière", Etat.NEUTRE).prix(20, 0));
        attaquer(targets, colony, "attaquer-route", 8, 5, 1240L, ville(12, LONG, Etat.NEUTRE).prix(20, 300));
        attaquer(targets, colony, "attaquer-manque", 8, 5, 120L, ville(12, "Corbière", Etat.NEUTRE).prix(200, 300));
        attaquer(targets, colony, "attaquer-gratuit", 8, 0, 430L, revanche(ville(12, "Malbourg", Etat.NEUTRE).prix(0, 0), 42 * 60));
        attaquer(targets, colony, "attaquer-sans-garde", 0, 0, 0L, ville(12, "Corbière", Etat.NEUTRE).prix(20, 0));
        attaquer(targets, colony, "attaquer-protegee", 8, 5, 430L, ville(12, "Noirval", Etat.PROTEGEE).protegee(4800));
        attaquer(targets, colony, "attaquer-deja", 8, 5, 430L, ville(12, "Corbière", Etat.NEUTRE).prix(20, 0), ville(13, LONG, Etat.BATAILLE).enGuerre(0, true, 7, 107));

        marche(targets, colony, "marche", false, ville(12, "Corbière", Etat.MARCHE).enGuerre(128, true, 13, 107));
        marche(targets, colony, "marche-rendre", true, ville(12, LONG, Etat.MARCHE).enGuerre(40, true, 2, 12_345));
        // The ground still loading at the hour: the clock stays at 0:00
        marche(targets, colony, "marche-report", false, ville(12, "Corbière", Etat.MARCHE).enGuerre(0, true, 13, 107));
        marche(targets, colony, "marche-attaque", false, ville(12, "Corbière", Etat.MARCHE).enGuerre(128, false, 13, 107));
        marche(targets, colony, "marche-attaque-rendre", true, ville(12, LONG, Etat.MARCHE).enGuerre(40, false, 13, 107));
        marche(targets, colony, "bataille", false, ville(12, "Corbière", Etat.BATAILLE).enGuerre(0, true, 7, 107));
        marche(targets, colony, "bataille-attaque", false, ville(12, LONG, Etat.BATAILLE).enGuerre(0, false, 12, 107));
        // The countdown under the key of the town
        targets.add(new Target("hud-marche", 0, () -> {
            villes(colony, 430L, ville(12, "Corbière", Etat.MARCHE).enGuerre(128, false, 13, 107));
            Minecraft.getInstance().setScreen(null);
        }, java.util.Objects::isNull));
    }

    private static final String LONG = "Fort-Écarlate avec un nom très long";

    private static Entry ville(final int id, final String nom, final Etat etat)
    {
        return new Entry(id, nom, "Alix", 14, 410, -120, etat, fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_READY).enGuerre(0, false, 0, 107);
    }

    /** A town that plundered this one's caravan: free to attack for so long. */
    private static Entry revanche(final Entry e, final int secondes)
    {
        return new Entry(e.id(), e.name(), e.owner(), e.citizens(), e.x(), e.z(), e.etat(), 0, 0, false, 0, secondes, e.tributSiPerdu(), 0, e.prixRoute(), e.roadState(),
          e.roadLevel(), e.roadWhy(), 0, 0, -1, -1, e.banniere());
    }

    private static void attaquer(final List<Target> targets, final IColonyView colony, final String nom, final int legionnaires, final int archeres, final long tresor,
      final Entry... villes)
    {
        targets.add(new Target(nom, 20, () -> {
            villes(colony, legionnaires, archeres, tresor, villes);
            fr.kodistan.interregne.client.hut.guerre.AttaquerScreen.ouvrir(colony, villes[0], null);
        }));
    }

    private static void marche(final List<Target> targets, final IColonyView colony, final String nom, final boolean rendre, final Entry guerre)
    {
        targets.add(new Target(nom, 20, () -> {
            villes(colony, 430L, guerre);
            fr.kodistan.interregne.client.hut.guerre.MarcheScreen.ouvrir(colony, guerre, null);
            if (rendre && Minecraft.getInstance().screen instanceof fr.kodistan.interregne.client.hut.guerre.MarcheScreen ecran)
            {
                ecran.devConfirmer();
            }
        }));
    }

    private static void villes(final IColonyView colony, final long tresor, final Entry... villes)
    {
        villes(colony, 6, 3, tresor, villes);
    }

    private static void villes(final IColonyView colony, final int legionnaires, final int archeres, final long tresor, final Entry... villes)
    {
        DevOverrides.purse = 0L;
        DevOverrides.influence = HUB_INFLUENCE;
        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), legionnaires, archeres, tresor, 150L, 10,
          java.util.Arrays.stream(villes).map(ville -> ville.banniere(drapeau(ville.id()))).toList(), 200L, HUB_INFLUENCE));
    }

    /** A banner with our own charges, as the founding menu makes them. */
    private static net.minecraft.world.level.block.entity.BannerPatternLayers drapeau(final int id)
    {
        final var motifs = Minecraft.getInstance().level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN);
        final net.minecraft.world.item.DyeColor[] couleurs = net.minecraft.world.item.DyeColor.values();
        final String[] charges = {"dragon", "region_pierre", "region_minerai", "couronne", "chaines"};
        return new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
          .add(motifs.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.BASE), couleurs[(id * 5 + 2) % 16])
          .add(motifs.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.HALF_HORIZONTAL), couleurs[(id * 3 + 7) % 16])
          .add(motifs.getHolderOrThrow(fr.kodistan.interregne.heraldry.Heraldry.pattern(charges[id % charges.length])), couleurs[(id * 7) % 16]).build();
    }

    private static void intendance(final String state, final int id)
    {
        switch (state)
        {
            case "payable", "list", "care" -> money(fullQuote(id, HUB_INFLUENCE), 12_500, 340, HUB_INFLUENCE);
            case "short", "list-short" -> money(fullQuote(id, 3), 180, 25, 3);
            case "empty" -> money(new IntendanceQuotePayload(id, List.of(), 0, 0, List.of(), 0, 0, HUB_INFLUENCE), 12_500, 0, HUB_INFLUENCE);
            default -> DevOverrides.quoteLoading = true;
        }
    }

    private static void money(final IntendanceQuotePayload quote, final long treasury, final long purse, final long influence)
    {
        DevOverrides.quote = quote;
        DevOverrides.treasury = treasury;
        DevOverrides.purse = purse;
        DevOverrides.influence = influence;
    }

    private static IntendanceQuotePayload fullQuote(final int id, final long influence)
    {
        final List<IntendanceQuotePayload.Care> care = List.of(
          new IntendanceQuotePayload.Care(1, "Jehanne Beaumanoir", true, 120),
          new IntendanceQuotePayload.Care(2, "Gauthier de Montfort-l'Amaury", true, 120),
          new IntendanceQuotePayload.Care(3, "Aude", false, 35),
          new IntendanceQuotePayload.Care(4, "Bertrand Lefèvre", false, 35),
          new IntendanceQuotePayload.Care(5, "Isabeau Chastelain", false, 35));
        final List<IntendanceQuotePayload.Supply> supplies = List.of(
          new IntendanceQuotePayload.Supply(new ItemStack(Items.OAK_PLANKS, 64), Component.literal("Bûcheron"), 96, 171),
          new IntendanceQuotePayload.Supply(new ItemStack(Items.COBBLESTONE, 32), Component.literal("Tailleur de pierre"), 40, 172),
          new IntendanceQuotePayload.Supply(new ItemStack(Items.WHEAT_SEEDS, 16), Component.literal("Fermier"), 12, 173),
          new IntendanceQuotePayload.Supply(new ItemStack(Items.IRON_INGOT, 8), Component.literal("Forgeron"), 240, 174),
          new IntendanceQuotePayload.Supply(new ItemStack(Items.DIAMOND, 2), Component.literal("Forgeron"), -1, 175));
        return new IntendanceQuotePayload(id, care, 345, 12, supplies, 1388, 28, influence);
    }

    private static void hubTools(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final Map<String, Runnable> tools = new LinkedHashMap<>();
        final IBuildingView townHall = colony.getTownHall();
        final BuildingTownHall.View view = (BuildingTownHall.View) townHall;
        tools.put("clipboard", () -> ClipboardScreen.open(colony));
        tools.put("appearance", () -> AppearanceScreen.open(view, null));
        tools.put("mercenary", () -> MercenaryScreen.open(townHall, null));
        tools.put("stats", () -> StatsScreen.openColony(townHall, null));
        for (final Map.Entry<String, Runnable> tool : tools.entrySet())
        {
            if (arg.isEmpty() || arg.equals("all") || arg.equals(tool.getKey()))
            {
                targets.add(new Target("hubtool-" + tool.getKey(), tool.getValue()));
            }
        }
    }

    // --- Buildings and citizens ---

    private static Map<String, IBuildingView> firstOfEachType(final IColonyView colony)
    {
        final Map<String, IBuildingView> types = new LinkedHashMap<>();
        for (final IBuildingView building : colony.getBuildings())
        {
            types.putIfAbsent(building.getBuildingType().getRegistryName().getPath(), building);
        }
        return types;
    }

    private static void buildings(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final Map<String, IBuildingView> types = firstOfEachType(colony);
        for (final Map.Entry<String, IBuildingView> type : types.entrySet())
        {
            if (!(arg.isEmpty() || arg.equals("all") || arg.equals(type.getKey())))
            {
                continue;
            }
            final IBuildingView building = type.getValue();
            if (type.getKey().equals("townhall"))
            {
                continue;
            }
            // Through the hut's own window, as a right-click opens it: catches a type our window redirect misses
            targets.add(new Target(type.getKey() + "-overview", () -> building.getWindow().open()));
            for (final IBuildingModuleView page : HutNav.pages(building))
            {
                // « com.minecolonies.coremod.gui.workerhuts.settings » → « settings »
                final String full = HutNav.key(page);
                final String key = full.substring(full.lastIndexOf('.') + 1).replaceAll("[^a-zA-Z0-9]+", "_");
                targets.add(new Target(type.getKey() + "-" + key, () -> {
                    // From the hut window, as a player would open it
                    HutScreen.open(building);
                    page.getWindow().open();
                }));
            }
        }
        if (targets.isEmpty() && !arg.isEmpty() && !arg.equals("all"))
        {
            throw new IllegalArgumentException("No building of type " + arg + " (present: " + types.keySet() + ")");
        }
    }

    private static void aide(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final boolean exemple = arg.equals("exemple");
        for (final BuildingUnlocks.Rule rule : BuildingUnlocks.rules())
        {
            final String id = rule.id();
            // The town hall opens its hub and the postbox its order form (BOWindowMixin): neither has an « Aide » entry
            if (id.equals("townhall") || id.equals("postbox") || !exemple && !(arg.isEmpty() || arg.equals("all") || arg.equals(id))
                  || !exemple && fr.kodistan.interregne.client.catalogue.CatalogueIndex.aide(id) == null)
            {
                continue;
            }
            // The first one waits for the « Nouvelle(s) recette(s) » toasts of a world just opened to go
            targets.add(new Target((exemple ? "aide-exemple-" : "aide-") + id, targets.isEmpty() ? 120 : 0, () -> {
                if (exemple)
                {
                    fr.kodistan.interregne.client.hut.HelpScreen.preview(new fr.kodistan.interregne.client.catalogue.CatalogueIndex.Aide(
                      "Texte d'exemple : une ou deux phrases qui disent à quoi sert ce bâtiment dans la ville, sans répéter sa description du catalogue.",
                      "Texte d'exemple : un habitant pour y travailler, et ce que l'Entrepôt doit lui fournir.",
                      "Texte d'exemple : ce que le niveau suivant change vraiment, dit sans chiffre quand il se règle."));
                    cleanup = () -> fr.kodistan.interregne.client.hut.HelpScreen.preview(null);
                }
                final IBuildingView building = unbuilt(colony, id);
                HutScreen.open(building);
                fr.kodistan.interregne.client.hut.HelpScreen.open(building, Minecraft.getInstance().screen);
            }, fr.kodistan.interregne.client.hut.HelpScreen.class::isInstance));
        }
        if (targets.isEmpty())
        {
            throw new IllegalArgumentException("No help page for " + (arg.isEmpty() ? "all" : arg) + " in building_info.json");
        }
    }

    /**
     * A building of this type at level 1 that stands nowhere: enough for a page that reads nothing from the town. Its top
     * level comes from the integrated server, the only side that knows it without a real building.
     */
    private static IBuildingView unbuilt(final IColonyView colony, final String id)
    {
        final var type = com.minecolonies.api.colony.buildings.registry.IBuildingRegistry.getInstance().stream()
          .filter(entry -> entry.getRegistryName().getPath().equals(id)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown building " + id));
        final var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null)
        {
            throw new IllegalStateException("aide needs a single-player world");
        }
        final int max = server.submit(() -> type.produceBuilding(NOWHERE,
          com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByDimension(colony.getID(), colony.getDimension())).getMaxBuildingLevel()).join();
        final IBuildingView building = type.produceBuildingView(NOWHERE, colony);
        try
        {
            for (final Map.Entry<String, Integer> level : Map.of("buildingLevel", 1, "buildingMaxLevel", max).entrySet())
            {
                final java.lang.reflect.Field field = com.minecolonies.core.colony.buildings.views.AbstractBuildingView.class.getDeclaredField(level.getKey());
                field.setAccessible(true);
                field.setInt(building, level.getValue());
            }
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Cannot set the level of " + id + " for the capture", e);
        }
        return building;
    }

    /** The tooltip of a MineColonies vegetable, as hovering it shows it. */
    private static net.minecraft.client.gui.screens.Screen vegetableTooltip()
    {
        final net.minecraft.world.item.ItemStack squash = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
          .get(net.minecraft.resources.ResourceLocation.parse("minecolonies:butternut_squash")));
        return new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Légume"))
        {
            @Override
            public void render(final net.minecraft.client.gui.GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
            {
                super.render(graphics, mouseX, mouseY, partialTick);
                graphics.renderTooltip(font, squash, width / 3, height / 2);
            }
        };
    }

    /**
     * {@code recettes}: the restaurant's menu with the hover panel of a dish cooked on the spot, a prepared one, one made of
     * prepared ingredients and one with a long name (needs a restaurant: {@code commands=playtest hutte {colony} restaurant 5}).
     */
    private static void dishes(final List<Target> targets, final IColonyView colony)
    {
        for (final String dish : new String[] {"minecraft:cooked_beef", "minecolonies:cheese_ravioli", "minecolonies:pita_hummus",
          "minecolonies:mintchoco_cheesecake", "minecolonies:muffin", "minecolonies:spicy_grilled_chicken"})
        {
            targets.add(new Target("recettes-" + dish.substring(dish.indexOf(':') + 1), 10, () -> {
                final IBuildingView cook = firstOfEachType(colony).get("cook");
                if (cook == null)
                {
                    throw new IllegalArgumentException("No restaurant in the colony");
                }
                final var menu = cook.getModuleViewByType(com.minecolonies.core.colony.buildings.moduleviews.RestaurantMenuModuleView.class);
                fr.kodistan.interregne.client.hut.MenuScreen.previewDish = net.minecraft.resources.ResourceLocation.parse(dish);
                cleanup = () -> fr.kodistan.interregne.client.hut.MenuScreen.previewDish = null;
                HutScreen.open(cook);
                menu.getWindow().open();
            }));
        }
    }

    /**
     * {@code artisans:<hut>[@level]}: the recipes grid of a crafter (sawmill by default, level 2), with its real trade
     * worked out by the integrated server and fake states (locked above the level, some switched off). Framed in the
     * colony's hut of that type, or the town hall when there is none.
     */
    private static void artisans(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final String spec = arg.isEmpty() ? "sawmill" : arg;
        final int at = spec.indexOf('@');
        final String hut = at < 0 ? spec : spec.substring(0, at);
        final int level = at < 0 ? 2 : Integer.parseInt(spec.substring(at + 1));
        targets.add(new Target("artisans-" + hut + "-" + level, 10, () -> {
            final Minecraft mc = Minecraft.getInstance();
            final var server = mc.getSingleplayerServer();
            if (server == null)
            {
                throw new IllegalStateException("artisans needs a single-player world");
            }
            final net.minecraft.nbt.CompoundTag state = server.submit(
              () -> fr.kodistan.interregne.production.ArtisanNetwork.preview(server.overworld(), hut, level)).join();
            final IBuildingView building = firstOfEachType(colony).getOrDefault(hut, colony.getTownHall());
            fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.preview(state);
            cleanup = () -> fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.preview(null);
            HutScreen.open(building);
            fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.open(building, state.getString("module"), mc.screen);
        }));
    }

    private static void citizen(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final List<ICitizenDataView> citizens = new ArrayList<>(colony.getCitizens().values());
        final int index = arg.isEmpty() ? 0 : Integer.parseInt(arg);
        if (index >= citizens.size())
        {
            throw new IllegalArgumentException("The colony has " + citizens.size() + " citizens");
        }
        targets.add(new Target("citizen-" + index, () -> CitizenScreen.open(citizens.get(index), null)));
    }

    // --- Our blocks, with fake data ---

    /**
     * Feeds the building's own body with fake data at the real building's position, then opens its hut window (on a page when given).
     */
    private static void ownBody(final IColonyView colony, final String type, final String tab, final java.util.function.Consumer<IBuildingView> feed)
    {
        final IBuildingView building = firstOfEachType(colony).get(type);
        if (building == null)
        {
            throw new IllegalArgumentException("No " + type + " in the colony: build one first");
        }
        feed.accept(building);
        if (tab == null)
        {
            HutScreen.open(building);
        }
        else
        {
            HutScreen.openTab(building, tab);
        }
    }

    private static void mine(final IBuildingView building, final long stock, final long cap, final int rate, final double slowdown, final boolean staffed,
      final boolean bank)
    {
        if (building instanceof fr.kodistan.interregne.economy.mine.BuildingMineCouronnes.View mine)
        {
            mine.preview(stock, cap, rate, slowdown, staffed, bank, 25_000);
        }
    }

    /**
     * Opens the Écurie's hut window as if it stood at {@code level}: the building's view takes that level until the server
     * syncs it again, so the right column (level, next level's gains) matches the body.
     */
    private static void ecurie(final IColonyView colony, final int level, final int horses, final boolean far)
    {
        ownBody(colony, "ecurie", null, b -> {
            try
            {
                final java.lang.reflect.Field field = com.minecolonies.core.colony.buildings.views.AbstractBuildingView.class.getDeclaredField("buildingLevel");
                field.setAccessible(true);
                field.setInt(b, level);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException("Cannot set the Écurie's level for the capture", e);
            }
            HutBodies.previewEcurie(horses, far);
        });
    }

    /** A mine's state as {@code MinesDesk.state} writes it, made up for a capture. */
    private static net.minecraft.nbt.CompoundTag serviceState(final IBuildingView b, final String hut)
    {
        final net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putLong("pos", b.getPosition().asLong());
        tag.putString("hut", hut);
        tag.putInt("level", Math.max(1, b.getBuildingLevel()));
        tag.putString("notice", "");
        tag.putBoolean("staffed", true);
        tag.putInt("cycle", 30);
        tag.putInt("intake", 16);
        return tag;
    }

    /** {@code stocks}: one farm then florists; {@code farms}: whether the first is a farm. */
    private static net.minecraft.nbt.CompoundTag compostState(final IBuildingView b, final int taken, final int made, final int[] stocks, final boolean farms)
    {
        final net.minecraft.nbt.CompoundTag tag = serviceState(b, "composter");
        tag.putInt("taken", taken);
        tag.putInt("made", made);
        final net.minecraft.nbt.ListTag users = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < stocks.length; i++)
        {
            final net.minecraft.nbt.CompoundTag row = new net.minecraft.nbt.CompoundTag();
            row.putBoolean("farm", farms && i != 1);
            row.putInt("stock", stocks[i]);
            users.add(row);
        }
        tag.put("users", users);
        tag.putInt("warehouse", 7);
        return tag;
    }

    private static net.minecraft.nbt.CompoundTag hospitalState(final IBuildingView b, final int sick, final int remedies, final long cost, final long money)
    {
        final net.minecraft.nbt.CompoundTag tag = serviceState(b, "hospital");
        tag.putInt("sick", sick);
        tag.putInt("remedies", remedies);
        tag.putInt("byCare", sick > 0 ? 4 : 0);
        tag.putInt("byRemedy", remedies);
        tag.putLong("cost", cost);
        tag.putLong("money", money);
        return tag;
    }

    private static net.minecraft.nbt.CompoundTag studyState(final IBuildingView b, final String hut, final boolean staffed, final boolean fed, final int spare)
    {
        final net.minecraft.nbt.CompoundTag tag = serviceState(b, hut);
        final int level = Math.max(1, b.getBuildingLevel());
        tag.putBoolean("staffed", staffed);
        tag.putBoolean("fed", fed);
        tag.putInt("spare", spare);
        tag.putInt("percent", staffed ? fr.kodistan.interregne.production.ServiceRules.xpPercent(level) + (fed ? fr.kodistan.interregne.production.ServiceRules.xpSurplusPercent(level) : 0) : 0);
        tag.putInt("town", staffed ? 30 : 12);
        return tag;
    }

    private static net.minecraft.nbt.CompoundTag minesState(final IBuildingView b, final String hut, final int ore, final boolean keep, final int depth)
    {
        final net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("colony", b.getColony().getID());
        tag.putLong("pos", b.getPosition().asLong());
        tag.putString("hut", hut);
        tag.putInt("level", Math.max(1, b.getBuildingLevel()));
        tag.putInt("ore", ore);
        tag.putBoolean("keep", keep);
        tag.put("discarded", new net.minecraft.nbt.ListTag());
        tag.putInt("depth", depth);
        return tag;
    }

    /** The Nether mine's state for a capture: destination, food in the warehouse, armour pieces, away or not, last return. */
    private static net.minecraft.nbt.CompoundTag netherState(final IBuildingView b, final int destination, final int food, final int[] armor, final boolean away,
      final boolean last)
    {
        final net.minecraft.nbt.CompoundTag tag = minesState(b, "netherworker", 0, false, 0);
        tag.remove("depth");
        tag.putInt("level", 3);
        tag.putInt("destination", destination);
        final fr.kodistan.interregne.mines.NetherDestination chosen = fr.kodistan.interregne.mines.NetherDestination.of(destination);
        tag.putInt("food", food);
        tag.putInt("foodNeeded", chosen.food);
        tag.putIntArray("armor", armor);
        tag.putInt("risk", (int) Math.round(chosen.riskWith(9) * 100));
        if (away)
        {
            tag.putInt("away", destination);
            tag.putInt("remaining", 135);
            tag.putInt("total", chosen.minutes * 60);
        }
        if (last)
        {
            tag.putInt("lastDestination", 1);
            tag.putBoolean("lastWounded", true);
            final net.minecraft.nbt.ListTag loot = new net.minecraft.nbt.ListTag();
            final var access = net.minecraft.client.Minecraft.getInstance().level.registryAccess();
            for (final net.minecraft.world.item.ItemStack stack : java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.QUARTZ, 12),
              new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 9), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SOUL_SAND, 14),
              new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET, 4), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GHAST_TEAR, 1)))
            {
                loot.add(stack.save(access));
            }
            tag.put("lastLoot", loot);
        }
        return tag;
    }

    /** The Dépôt régional's reserve at levels 1 to 5, as {@code comptoirReserve} ships. */
    private static final int[] DEPOT_RESERVE = {48, 60, 80, 120, 240};

    /**
     * Opens the Dépôt's hut window (on a page when given) with fake data that the server's answer never replaces.
     */
    private static void depot(final IColonyView colony, final String tab, final String region, final int level, final int stock, final byte warehouse,
      final int room, final int carryMilli, final int[] spoils, final boolean assault)
    {
        ownBody(colony, "depot_regional", tab, b -> depotData(b, region, level, stock, warehouse, room, carryMilli, spoils, assault));
    }

    private static void depotData(final IBuildingView b, final String region, final int level, final int stock, final byte warehouse, final int room,
      final int carryMilli, final int[] spoils, final boolean assault)
    {
        final int next = level < DEPOT_RESERVE.length ? DEPOT_RESERVE[level] : -1;
        HutBodies.previewComptoir(new OpenComptoirPayload(b.getPosition(), "Val-de-Loire", region, level, 90, level < DEPOT_RESERVE.length ? 60 : 0,
          level < DEPOT_RESERVE.length ? 1_500 : -1, stock, DEPOT_RESERVE[level - 1], next, warehouse, room, carryMilli, spoils, assault, 37, 2_340));
    }

    /**
     * A frozen game of La récolte in a level 2 Dépôt of this crate type, its warehouse ready with {@code room} crates of space.
     */
    private static void recolte(final IColonyView colony, final String region, final int stock, final int room,
      final fr.kodistan.interregne.client.hut.recolte.RecolteGame.State state, final int caught, final int missed, final int best, final int streak,
      final double time, final double heap)
    {
        ownBody(colony, "depot_regional", null, b -> {
            depotData(b, region, 2, stock, OpenComptoirPayload.WAREHOUSE_READY, room, 910, new int[Crate.values().length], false);
            HutBodies.previewRecolte(b, state, caught, missed, best, streak, time, heap);
        });
    }

    private static double heap(final int caught)
    {
        return fr.kodistan.interregne.client.hut.recolte.RecolteGame.heapHeight(caught);
    }

    private static void relais(final IColonyView colony, final String tab, final int level, final int capacity, final long available, final String notice,
      final List<RelaisStatePayload.Partner> partners, final java.util.function.IntFunction<List<RelaisStatePayload.Row>> rows, final List<RelaisStatePayload.Tier> tiers,
      final int escort)
    {
        relais(colony, tab, level, capacity, available, notice, partners, rows, tiers, escort, RelaisStatePayload.Imperial.NONE);
    }

    private static void relais(final IColonyView colony, final String tab, final int level, final int capacity, final long available, final String notice,
      final List<RelaisStatePayload.Partner> partners, final java.util.function.IntFunction<List<RelaisStatePayload.Row>> rows, final List<RelaisStatePayload.Tier> tiers,
      final int escort, final RelaisStatePayload.Imperial imperial)
    {
        ownBody(colony, "relais_commercial", tab, b -> HutBodies.preview(
          new RelaisStatePayload(b.getColony().getID(), "Vielle Ville", level, capacity, available, notice, partners, rows.apply(b.getColony().getID()), tiers, imperial), escort));
    }

    /**
     * The Empire's price curves as the server sends them: base stock 100, base sell price 10, base buy price 60, elasticity 1,
     * factor between 0.5 and 2, the road 1.5 times dearer than the counter. Two Entrepôts de la Couronne (world without a city).
     */
    private static RelaisStatePayload.Imperial imperial(final int state)
    {
        return imperial(new int[] {140, 100, 60, 100, 100}, List.of(new RelaisStatePayload.Dock(1L, 840, state, 2_600, false, 0, 720),
          new RelaisStatePayload.Dock(2L, 1_920, RelaisStatePayload.Dock.CLOSED, 2_600, false, 0, 0)));
    }

    /** The south gate of the imperial city, the one destination of a world with a city, 3 100 blocks away. */
    private static RelaisStatePayload.Imperial porteSud(final int state, final int brique, final int roads)
    {
        return imperial(new int[] {140, brique, 60, 100, 100}, List.of(new RelaisStatePayload.Dock(3L, 3_100, state, 3_840, true, roads, 630)));
    }

    private static void suivi(final IColonyView colony, final List<RelaisStatePayload.Tier> tiers, final boolean achat, final int caisse, final int nombre, final long or,
      final java.util.function.IntFunction<List<RelaisStatePayload.Row>> caravanes)
    {
        fr.kodistan.interregne.client.ClientCrateStock.set(List.of(4, 0, 23, 2, 0));
        RelaisBody.previewEmpire(achat, caisse, nombre);
        relais(colony, "empire", 1, 2, or, "", List.of(), caravanes, tiers, 0, new RelaisStatePayload.Imperial(400, 64, new int[] {32, 32, 41, 18, 0},
          new double[] {32, 25, 1, 0.5, 2.5}, new double[] {32, 60, 1, 0.5, 2.5, 1.5}, 3, 200,
          List.of(new RelaisStatePayload.Dock(3L, 3_100, RelaisStatePayload.Dock.OPEN, 3_840, true, 0, 630)), entrepotHdv()));
    }

    private static void routeEnChantier(final IColonyView colony, final List<RelaisStatePayload.Tier> tiers, final int poses, final int total, final int secondes)
    {
        fr.kodistan.interregne.client.hut.PageRoute.preview(-1);
        relais(colony, "empire", 1, 2, 1_002, "", List.of(), cid -> List.of(), tiers, 0, imperial(new int[] {140, 100, 60, 100, 100},
          List.of(new RelaisStatePayload.Dock(3L, 3_100, RelaisStatePayload.Dock.BUILDING, 3_840, true, 0, 0, poses, total, secondes))));
    }

    private static void caisseOfferte(final IColonyView colony, final List<RelaisStatePayload.Tier> tiers, final String tab, final boolean offre,
      final java.util.function.IntFunction<List<RelaisStatePayload.Row>> caravanes)
    {
        fr.kodistan.interregne.client.ClientCrateStock.set(List.of(4, 0, 23, 2, 0));
        RelaisBody.previewEmpire(true, 1, 5);
        final RelaisStatePayload.Imperial i = porteSud(RelaisStatePayload.Dock.OPEN, 0, 0);
        relais(colony, tab, 1, 2, 0, "", List.of(), caravanes, tiers, 0, new RelaisStatePayload.Imperial(i.routeCost(), i.maxCrates(), i.stock(), i.curve(), i.buyCurve(),
          i.vitesse(), i.joinRefund(), i.docks(), i.goods(), offre));
    }

    /**
     * The Relais' window at one click of the tutorial's trades (TutoShots): this page ({@code null}: the overview), the road
     * in this state, the Empire's gift still there or not, {@code pleins} contracts under way out of 2.
     *
     * @param arrivee the page « Route ouverte ! » comes first
     */
    static void relaisTuto(final IColonyView colony, @org.jetbrains.annotations.Nullable final String tab, final int route, final boolean achat, final boolean offre,
      final boolean arrivee, final int pleins)
    {
        relaisTuto(colony, tab, route, achat, offre, arrivee, pleins, 1_002);
    }

    static void relaisTuto(final IColonyView colony, @org.jetbrains.annotations.Nullable final String tab, final int route, final boolean achat, final boolean offre,
      final boolean arrivee, final int pleins, final long tresor)
    {
        if (arrivee)
        {
            fr.kodistan.interregne.client.hut.PageRoute.preview(4);
        }
        HutBodies.previewRelaisChosen(List.of());
        RelaisBody.previewEmpire(achat, 2, 1);
        final RelaisStatePayload.Imperial i = porteSud(route, 100, 0);
        relais(colony, tab, 1, 2, tresor, "", List.of(), cid -> java.util.stream.IntStream.range(0, pleins).mapToObj(n -> caravane(n + 1, cid, false, 2, 10, 0.2 + 0.3 * n)).toList(),
          List.of(new RelaisStatePayload.Tier(150, 2, 1)), 0, new RelaisStatePayload.Imperial(i.routeCost(), i.maxCrates(), i.stock(), i.curve(), i.buyCurve(), i.vitesse(),
            i.joinRefund(), i.docks(), i.goods(), offre));
    }

    /** The kitchen's recipes as the integrated server works them out, framed in the town's kitchen or its town hall. */
    static void cuisineTuto(final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final var server = mc.getSingleplayerServer();
        if (server == null)
        {
            throw new IllegalStateException("tuto-cuisine needs a single-player world");
        }
        final net.minecraft.nbt.CompoundTag state = server.submit(() -> fr.kodistan.interregne.production.ArtisanNetwork.preview(server.overworld(), "kitchen", 1)).join();
        for (final net.minecraft.nbt.Tag each : state.getList("entries", net.minecraft.nbt.Tag.TAG_COMPOUND))
        {
            // A menu with room: the page would open on the dish that waits for some
            ((net.minecraft.nbt.CompoundTag) each).putBoolean("a", false);
        }
        fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.preview(state);
        cleanup = () -> fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.preview(null);
        fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.open(firstOfEachType(colony).getOrDefault("kitchen", colony.getTownHall()), state.getString("module"), null);
    }

    /** A caravan of the Empire tab, {@code trajet} trips done: 0.45 almost half way out, 1.45 almost half way back. */
    private static RelaisStatePayload.Row caravane(final long id, final int ville, final boolean achat, final int caisse, final int nombre, final double trajet)
    {
        final double fait = trajet - Math.floor(trajet);
        return new RelaisStatePayload.Row(id, achat ? Contract.IMPERIAL : ville, achat ? "l'Empire" : "Vielle Ville", achat ? ville : Contract.IMPERIAL,
          achat ? "Vielle Ville" : "l'Empire", caisse, nombre, 20, Contract.TRANSIT, (int) (100 * fait), 0, 0, net.minecraft.world.item.ItemStack.EMPTY, 20L * nombre,
          trajet >= 1 ? Contract.RETOUR : Contract.ALLER, fait * 630, 630, false);
    }

    private static RelaisStatePayload.Imperial imperial(final int[] stock, final List<RelaisStatePayload.Dock> docks)
    {
        return new RelaisStatePayload.Imperial(400, 64, stock, new double[] {100, 10, 1, 0.5, 2}, new double[] {100, 60, 1, 0.5, 2, 1.5}, 3, 200, docks,
          entrepotHdv());
    }

    /** A warehouse's goods the Hôtel des Ventes buys, richest first, at the Empire's fixed price of one. */
    private static List<RelaisStatePayload.Good> entrepotHdv()
    {
        final var diamondSword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
        return List.of(new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), 23, 20),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 41, 8),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT), 150, 2),
          new RelaisStatePayload.Good(diamondSword, 2, 47),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT), 30, 4),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS), 1_280, 1),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD), 96, 1),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL), 6, 5),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), 1, 15),
          new RelaisStatePayload.Good(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT), 320, 1));
    }

    private static void blocks(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final Map<String, Runnable> blocks = new LinkedHashMap<>();
        blocks.put("bank", () -> BankScreen.open(new OpenBankPayload(NOWHERE, 48_250, 0.02)));
        blocks.put("bank-empty", () -> BankScreen.open(new OpenBankPayload(NOWHERE, 0, 0.02)));
        blocks.put("bank-bourse", () -> {
            DevOverrides.purse = 3_275L;
            BankScreen.open(new OpenBankPayload(NOWHERE, 7_400, 0.02));
        });
        blocks.put("regionalbank-loin", () -> {
            DevOverrides.bankFar = true;
            ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
              new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, 2, 2_500, 25_000, true, true, -1)));
        });
        blocks.put("regionalbank-agrandissement", () -> {
            DevOverrides.bankFar = false;
            ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
              new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 10_000, 10_000, b.getBuildingLevel(), -2, 25_000, true, true, 760)));
        });
        blocks.put("regionalbank", () -> { DevOverrides.bankFar = false; ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
          new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, b.getBuildingLevel(), 2_500, 25_000, true, true, -1))); });
        blocks.put("regionalbank-visitor", () -> { DevOverrides.bankFar = false; ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
          new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, b.getBuildingLevel(), 2_500, 25_000, false, false, -1))); });
        // Dépôt régional: reserve 60 at level 2 (80 at level 3); the warehouse racks ready, unloaded, missing or full
        final int[] noSpoils = new int[Crate.values().length];
        final int[] spoils = new int[Crate.values().length];
        spoils[Crate.BOIS.ordinal()] = 12;
        spoils[Crate.PIERRE.ordinal()] = 14;
        spoils[Crate.MINERAI.ordinal()] = 8;
        final byte ready = OpenComptoirPayload.WAREHOUSE_READY;
        blocks.put("comptoir", () -> depot(colony, null, "bois", 2, 30, ready, 200, 450, noSpoils, false));
        blocks.put("comptoir-pleine", () -> depot(colony, null, "bois", 2, 60, ready, 200, 450, noSpoils, false));
        blocks.put("comptoir-nowarehouse", () -> depot(colony, null, "bois", 1, 20, OpenComptoirPayload.WAREHOUSE_NONE, 0, 0, noSpoils, false));
        blocks.put("comptoir-horsportee", () -> depot(colony, null, "bois", 2, 30, OpenComptoirPayload.WAREHOUSE_UNLOADED, 0, 450, noSpoils, false));
        blocks.put("comptoir-entrepot-plein", () -> depot(colony, null, "bois", 2, 30, ready, 0, 450, noSpoils, false));
        blocks.put("comptoir-assaut", () -> depot(colony, null, "bois", 2, 30, ready, 200, 450, noSpoils, true));
        blocks.put("comptoir-butin", () -> depot(colony, null, "bois", 2, 30, ready, 200, 450, spoils, false));
        blocks.put("comptoir-caisses", () -> depot(colony, "caisses", "bois", 2, 30, ready, 200, 450, noSpoils, false));
        // La récolte, frozen: countdown, mid-play with a milestone banner, bonus max (rays, rainbow gauge), a forced heap for
        // the camera's pull-back, the result (racks too small for it all, a fraction carried over), then each crate skin
        final var readyState = fr.kodistan.interregne.client.hut.recolte.RecolteGame.State.READY;
        final var playState = fr.kodistan.interregne.client.hut.recolte.RecolteGame.State.PLAY;
        final var doneState = fr.kodistan.interregne.client.hut.recolte.RecolteGame.State.DONE;
        blocks.put("depot-recolte-debut", () -> recolte(colony, "bois", 30, 200, readyState, 0, 0, 0, 0, -0.5, 0));
        blocks.put("depot-recolte-milieu", () -> recolte(colony, "bois", 30, 200, playState, 22, 5, 12, 7, 5.0, heap(22)));
        blocks.put("depot-recolte-max", () -> recolte(colony, "bois", 30, 200, playState, 45, 4, 25, 15, 8.5, heap(45)));
        blocks.put("depot-recolte-recul", () -> recolte(colony, "bois", 30, 200, playState, 45, 4, 25, 15, 8.5, 120));
        blocks.put("depot-recolte-fin", () -> recolte(colony, "bois", 30, 25, doneState, 23, 9, 11, 0, 10, heap(23)));
        for (final String skin : List.of("ble", "brique", "pierre", "minerai"))
        {
            blocks.put("depot-recolte-" + skin, () -> recolte(colony, skin, 30, 200, playState, 22, 5, 12, 7, 5.0, heap(22)));
        }
        // Mine à couronnes: the figures live on the building's view (a resync from the server replaces them)
        blocks.put("mine", () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 640, 2_000, 200, 1.0, true, true)));
        blocks.put("mine-pleine", () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 2_000, 2_000, 200, 1.0, true, true)));
        blocks.put("mine-ralentie", () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 1_250, 2_000, 200, 3.0, true, true)));
        blocks.put("mine-sans-banque", () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 640, 2_000, 200, 1.0, true, false)));
        blocks.put("mine-sans-mineur", () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 0, 2_000, 200, 1.0, false, true)));
        // Les filons, frozen: mid-game with the cursor, mid-game with the Valorant crosshair, a new record, a plain result
        final var play = fr.kodistan.interregne.client.hut.filons.FilonsGame.State.PLAY;
        final var done = fr.kodistan.interregne.client.hut.filons.FilonsGame.State.DONE;
        blocks.put("mine-filons", () -> ownBody(colony, "mine_couronnes", null, b -> {
            mine(b, 640, 2_000, 200, 1.0, true, true);
            HutBodies.previewFilons(b, play, 7, 9, 4.2, false, false);
        }));
        blocks.put("mine-filons-viseur", () -> ownBody(colony, "mine_couronnes", null, b -> {
            mine(b, 640, 2_000, 200, 1.0, true, true);
            HutBodies.previewFilons(b, play, 12, 13, 6.5, false, true);
        }));
        blocks.put("mine-filons-record", () -> ownBody(colony, "mine_couronnes", null, b -> {
            mine(b, 640, 2_000, 200, 1.0, true, true);
            HutBodies.previewFilons(b, done, 24, 27, 10, true, false);
        }));
        blocks.put("mine-filons-resultat", () -> ownBody(colony, "mine_couronnes", null, b -> {
            mine(b, 1_640, 2_000, 200, 1.0, true, true);
            HutBodies.previewFilons(b, done, 1, 6, 10, false, false);
        }));
        blocks.put("mine-reglages", () -> ownBody(colony, "mine_couronnes", "reglages", b -> mine(b, 640, 2_000, 200, 1.0, true, true)));
        // The town's Écurie (one in the colony: /playtest hutte <colonie> ecurie 5), shown at the level asked: horses owned / places
        blocks.put("ecurie-hutte-1", () -> ecurie(colony, 1, 2, false));
        blocks.put("ecurie-hutte-3", () -> ecurie(colony, 3, 4, false));
        blocks.put("ecurie-hutte-5", () -> ecurie(colony, 5, 8, false));
        blocks.put("ecurie-hutte-loin", () -> ecurie(colony, 3, 4, true));
        blocks.put("ecurie-hutte-sans-cheval", () -> ecurie(colony, 1, 0, false));
        // The mines' own settings (/playtest hutte <colonie> mineur|nether|carriere <niveau>): fake state, never refreshed
        blocks.put("mines-mineur", () -> ownBody(colony, "miner", null, b -> HutBodies.previewMines(minesState(b, "miner", 2, false, 16))));
        blocks.put("mines-mineur-tout", () -> ownBody(colony, "miner", null, b -> HutBodies.previewMines(minesState(b, "miner", 0, true, -20))));
        blocks.put("mines-carriere", () -> ownBody(colony, "simplequarry", null, b -> {
            final net.minecraft.nbt.CompoundTag state = minesState(b, "simplequarry", 0, false, 0);
            final net.minecraft.nbt.ListTag out = new net.minecraft.nbt.ListTag();
            out.add(net.minecraft.nbt.StringTag.valueOf("minecraft:dirt"));
            out.add(net.minecraft.nbt.StringTag.valueOf("minecraft:gravel"));
            out.add(net.minecraft.nbt.StringTag.valueOf("minecraft:diorite"));
            state.put("discarded", out);
            HutBodies.previewMines(state);
        }));
        blocks.put("mines-nether", () -> ownBody(colony, "netherworker", null, b -> HutBodies.previewMines(netherState(b, 1, 16, new int[] {1, 2, 2, 1}, false, true))));
        blocks.put("mines-nether-manque", () -> ownBody(colony, "netherworker", null, b -> HutBodies.previewMines(netherState(b, 1, 3, new int[] {0, 2, 1, 0}, false, false))));
        blocks.put("mines-nether-parti", () -> ownBody(colony, "netherworker", null, b -> HutBodies.previewMines(netherState(b, 0, 8, new int[] {1, 1, 1, 1}, true, true))));
        // The service huts (/playtest hutte <colonie> composteur|hopital|ecole|bibliotheque <niveau>): fake state, never refreshed
        blocks.put("service-composteur", () -> ownBody(colony, "composter", null, b -> HutBodies.previewService(compostState(b, 24, 3, new int[] {6, 16, 0}, true))));
        blocks.put("service-composteur-vide", () -> ownBody(colony, "composter", null, b -> HutBodies.previewService(compostState(b, 0, 1, new int[] {0, 2}, true))));
        blocks.put("service-composteur-seul", () -> ownBody(colony, "composter", null, b -> HutBodies.previewService(compostState(b, 0, 0, new int[0], false))));
        blocks.put("service-hopital", () -> ownBody(colony, "hospital", null, b -> HutBodies.previewService(hospitalState(b, 3, 1, 30, 5_000))));
        blocks.put("service-hopital-pauvre", () -> ownBody(colony, "hospital", null, b -> HutBodies.previewService(hospitalState(b, 12, 0, 120, 45))));
        blocks.put("service-hopital-sain", () -> ownBody(colony, "hospital", null, b -> HutBodies.previewService(hospitalState(b, 0, 0, 0, 5_000))));
        blocks.put("service-ecole", () -> ownBody(colony, "school", null, b -> HutBodies.previewService(studyState(b, "school", true, true, 40))));
        blocks.put("service-ecole-sans-papier", () -> ownBody(colony, "school", null, b -> HutBodies.previewService(studyState(b, "school", true, false, 0))));
        blocks.put("service-bibliotheque", () -> ownBody(colony, "library", null, b -> HutBodies.previewService(studyState(b, "library", true, true, 12))));
        blocks.put("service-bibliotheque-vide", () -> ownBody(colony, "library", null, b -> HutBodies.previewService(studyState(b, "library", false, false, 0))));
        final int crates = Crate.values().length;
        blocks.put("market",() -> openMarket(5_600));
        blocks.put("market-poor", () -> MarketScreen.open(new OpenMarketPayload(NOWHERE, series(crates, 120, 35), series(crates, 80, 25),
          series(crates, 2, 0), new int[crates], 30, false)));
        // Eleven colonies: the top 8 shows, the Intendant's selector reaches the rest; the member's colony is 11th, below the top.
        // The Intendant's list has a name too long for two columns (one column then), the member's has short names (two columns)
        final var standings = List.of(new OpenThronePayload.Standing(4, "Val-de-Loire", 1_480), new OpenThronePayload.Standing(7, "Marches de l'Ouest et de la Grande Forêt Sombre", 1_210),
          new OpenThronePayload.Standing(2, "Aubépine", 960), new OpenThronePayload.Standing(9, "Ville Neuve", 655), new OpenThronePayload.Standing(1, "Brumeval", 420),
          new OpenThronePayload.Standing(12, "Roche-Haute", 310), new OpenThronePayload.Standing(5, "Port-Saint-Clair", 125), new OpenThronePayload.Standing(3, "Hautmont", 60),
          new OpenThronePayload.Standing(8, "Les Essarts", 25), new OpenThronePayload.Standing(11, "Combe-aux-Loups", 4), new OpenThronePayload.Standing(6, "Petit-Pré", 0));
        blocks.put("throne", () -> ThroneScreen.open(new OpenThronePayload(NOWHERE, true, 1, true, 3_600 * 20 + 754, false, "Val-de-Loire",
          series(crates, 6, 2), series(crates, 4, -1), 12_500, 4, standings)));
        blocks.put("throne-member", () -> ThroneScreen.open(new OpenThronePayload(NOWHERE, false, 1, true, 754, true, "Petit-Pré",
          series(crates, 6, 2), new int[crates], 12_500, 6, standings.stream()
            .map(standing -> standing.id() == 7 ? new OpenThronePayload.Standing(7, "Marches de l'Ouest", standing.influence()) : standing).toList())));
        final var boardColonies = List.of(new OpenBoardPayload.ColonyRow("Val-de-Loire", "Aurélien", 24, 31, 480, 8_200, 10_000),
          new OpenBoardPayload.ColonyRow("Marches de l'Ouest et de la Grande Forêt Sombre", "Maëlle", 17, 22, 310, 1_450, 10_000),
          new OpenBoardPayload.ColonyRow("Ville Neuve", "Ariuk", 9, 12, 95, 0, 2_500), new OpenBoardPayload.ColonyRow("Petit-Pré", "Luca", 3, 4, 0, 0, 2_500));
        blocks.put("board", () -> BoardScreen.open(new OpenBoardPayload(NOWHERE, true, 12_500, 3, boardColonies,
          List.of(new OpenBoardPayload.CarrierRow("Aurélien", "Val-de-Loire", 3_250), new OpenBoardPayload.CarrierRow("Maëlle", "Marches de l'Ouest et de la Grande Forêt Sombre", 120),
            new OpenBoardPayload.CarrierRow("Visiteur", "", 0)))));
        blocks.put("board-member", () -> BoardScreen.open(new OpenBoardPayload(NOWHERE, false, 12_500, 3, boardColonies, List.of())));
        final var partners = List.of(new RelaisStatePayload.Partner(2, "Ville Neuve", true), new RelaisStatePayload.Partner(3, "Marches de l'Ouest", true),
          new RelaisStatePayload.Partner(4, "Val-de-Loire", false));
        final var tiers = List.of(new RelaisStatePayload.Tier(150, 2, 1), new RelaisStatePayload.Tier(400, 3, 1), new RelaisStatePayload.Tier(900, 4, 2),
          new RelaisStatePayload.Tier(2_000, 5, 3), new RelaisStatePayload.Tier(4_500, 6, 4));
        final java.util.function.IntFunction<List<RelaisStatePayload.Row>> relaisRows = cid -> List.of(
          new RelaisStatePayload.Row(1, cid, "Vielle Ville", 2, "Ville Neuve", 0, 40, 5, Contract.TRANSIT, 62, 2, 4, net.minecraft.world.item.ItemStack.EMPTY, 200, 0, 0, 0, false),
          new RelaisStatePayload.Row(2, 3, "Marches de l'Ouest", cid, "Vielle Ville", 2, 25, 12, Contract.OFFER, 0, 0, 0, net.minecraft.world.item.ItemStack.EMPTY, 300, 0, 0, 0, false),
          new RelaisStatePayload.Row(3, cid, "Vielle Ville", 3, "Marches de l'Ouest", 4, 8, 30, Contract.OFFER, 0, 3, 6, net.minecraft.world.item.ItemStack.EMPTY, 240, 0, 0, 0, false),
          new RelaisStatePayload.Row(4, cid, "Vielle Ville", Contract.IMPERIAL, "l'Empire", 0, 214, 0, Contract.TRANSIT, 35, 0, 0,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND), 1_076, 0, 252, 720, false));
        // Purchases from the Empire on their way: out empty, back loaded, waiting at the warehouse door
        final java.util.function.IntFunction<List<RelaisStatePayload.Row>> achatRows = cid -> List.of(
          new RelaisStatePayload.Row(5, Contract.IMPERIAL, "l'Empire", cid, "Vielle Ville", 1, 3, 90, Contract.TRANSIT, 40, 0, 0,
            net.minecraft.world.item.ItemStack.EMPTY, 270, Contract.ALLER, 288, 720, false),
          new RelaisStatePayload.Row(6, Contract.IMPERIAL, "l'Empire", cid, "Vielle Ville", 3, 12, 81, Contract.TRANSIT, 75, 0, 0,
            net.minecraft.world.item.ItemStack.EMPTY, 972, Contract.RETOUR, 540, 720, false),
          new RelaisStatePayload.Row(7, Contract.IMPERIAL, "l'Empire", cid, "Vielle Ville", 0, 20, 70, Contract.WAITING, 100, 0, 0,
            net.minecraft.world.item.ItemStack.EMPTY, 1_400, Contract.RETOUR, 720, 720, false));
        blocks.put("relais", () -> relais(colony, null, 2, 4, 5_000, "", partners, relaisRows, tiers, 0));
        blocks.put("relais-offre", () -> relais(colony, "offre", 2, 4, 5_000, "", partners, relaisRows, tiers, 0));
        blocks.put("relais-escorte", () -> relais(colony, "offre", 3, 6, 5_000, "", partners, relaisRows, tiers, 2));
        blocks.put("relais-escorte-chere", () -> relais(colony, "offre", 5, 10, 300, "", partners, relaisRows, tiers, 5));
        blocks.put("relais-empire-ferme", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.CLOSED)));
        blocks.put("relais-empire-pauvre", () -> relais(colony, "empire", 2, 4, 120, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.CLOSED)));
        blocks.put("relais-empire-ouvert", () -> {
            RelaisBody.previewEmpire(false, 1, 5);
            relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.OPEN));
        });
        // Buying crates by the road (routes-citadelle): the price in the button, green, grey with « have / cost » in red, no stock.
        // A level 3 Relais (6 contracts), so the 4 sample contracts leave room for one more
        blocks.put("relais-empire-achat", () -> {
            RelaisBody.previewEmpire(true, 1, 5);
            relais(colony, "empire", 3, 6, 5_000, "", partners, relaisRows, tiers, 0, porteSud(RelaisStatePayload.Dock.OPEN, 100, 0));
        });
        blocks.put("relais-empire-achat-pauvre", () -> {
            RelaisBody.previewEmpire(true, 1, 12);
            relais(colony, "empire", 3, 6, 120, "", partners, relaisRows, tiers, 0, porteSud(RelaisStatePayload.Dock.OPEN, 100, 0));
        });
        blocks.put("relais-empire-achat-vide", () -> {
            RelaisBody.previewEmpire(true, 1, 5);
            relais(colony, "empire", 3, 6, 5_000, "", partners, relaisRows, tiers, 0, porteSud(RelaisStatePayload.Dock.OPEN, 0, 0));
        });
        // The states of the validated mockup (R42), same stocks, purse and progress, to lay side by side
        blocks.put("relais-suivi-achat-repos", () -> suivi(colony, tiers, true, 1, 5, 1_002, cid -> List.of()));
        blocks.put("relais-suivi-achat-aller", () -> suivi(colony, tiers, true, 1, 5, 1_002, cid -> List.of(caravane(1, cid, true, 1, 5, 0.45))));
        blocks.put("relais-suivi-achat-retour", () -> suivi(colony, tiers, true, 1, 5, 1_002, cid -> List.of(caravane(1, cid, true, 1, 5, 1.45))));
        blocks.put("relais-suivi-vente-repos", () -> suivi(colony, tiers, false, 2, 10, 1_002, cid -> List.of()));
        blocks.put("relais-suivi-vente-aller", () -> suivi(colony, tiers, false, 2, 10, 1_002, cid -> List.of(caravane(1, cid, false, 2, 10, 0.45))));
        blocks.put("relais-suivi-vente-retour", () -> suivi(colony, tiers, false, 2, 10, 1_002, cid -> List.of(caravane(1, cid, false, 2, 10, 1.45))));
        blocks.put("relais-suivi-deux", () -> suivi(colony, tiers, true, 1, 5, 1_002, cid -> List.of(caravane(1, cid, true, 1, 5, 1.3), caravane(2, cid, false, 2, 10, 0.3))));
        blocks.put("relais-suivi-pauvre", () -> suivi(colony, tiers, true, 1, 30, 1_002, cid -> List.of()));
        blocks.put("relais-empire-achats", () -> relais(colony, null, 2, 4, 5_000, "", partners, achatRows, tiers, 0));
        blocks.put("relais-empire-porte-sud", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0,
          porteSud(RelaisStatePayload.Dock.CLOSED, 100, 0)));
        blocks.put("relais-empire-jonction", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0,
          porteSud(RelaisStatePayload.Dock.CLOSED, 100, 2)));
        blocks.put("relais-empire-chantier", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.BUILDING)));
        // The road's works at three moments of the server's count, then « Route ouverte ! » (fin: seconds after the opening)
        blocks.put("relais-route-etude", () -> routeEnChantier(colony, tiers, 0, 0, 0));
        blocks.put("relais-route-10", () -> routeEnChantier(colony, tiers, 158, 1_576, 54));
        blocks.put("relais-route-50", () -> routeEnChantier(colony, tiers, 788, 1_576, 30));
        blocks.put("relais-route-90", () -> routeEnChantier(colony, tiers, 1_418, 1_576, 6));
        for (final double fin : new double[] {0.1, 0.6, 1.5, 4})
        {
            blocks.put("relais-route-ouverte-" + (int) (fin * 10), () -> {
                fr.kodistan.interregne.client.hut.PageRoute.preview(fin);
                relais(colony, "empire", 1, 2, 1_002, "", List.of(), cid -> List.of(), tiers, 0, porteSud(RelaisStatePayload.Dock.OPEN, 100, 0));
            });
        }
        // The Empire's gift: out of stock, no purse, all contracts taken, and still for the taking
        blocks.put("relais-caisse-offerte", () -> caisseOfferte(colony, tiers, "empire", true, cid -> List.of()));
        blocks.put("relais-caisse-offerte-complet", () -> caisseOfferte(colony, tiers, "empire", true,
          cid -> List.of(caravane(1, cid, false, 2, 10, 0.45), caravane(2, cid, false, 0, 4, 0.2))));
        blocks.put("relais-caisse-offerte-partie", () -> caisseOfferte(colony, tiers, "", false, cid -> {
            final RelaisStatePayload.Row r = caravane(1, cid, true, 1, 1, 0.45);
            return List.of(new RelaisStatePayload.Row(r.id(), r.seller(), r.sellerName(), r.buyer(), r.buyerName(), r.crate(), r.quantity(), 0, r.state(), r.percent(), 0, 0,
              r.goods(), 0, r.phase(), r.progress(), r.length(), false, true));
        }));
        blocks.put("relais-empire-echec", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.FAILED)));
        blocks.put("relais-empire-loin", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.TOO_FAR)));
        blocks.put("relais-hdv", () -> {
            HutBodies.previewRelaisChosen(List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 12),
              new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT)));
            relais(colony, "hdv", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.OPEN));
        });
        blocks.put("relais-hdv-ferme", () -> {
            HutBodies.previewRelaisChosen(List.of());
            relais(colony, "hdv", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.CLOSED));
        });
        blocks.put("relais-empire-aucun",() -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, RelaisStatePayload.Imperial.NONE));
        blocks.put("relais-refus", () -> relais(colony, null, 1, 2, 20, "L'entrepôt n'a pas assez de caisses de bois.", List.of(), cid -> List.of(), tiers, 0));
        blocks.put("garnison", () -> ownBody(colony, "combatacademy", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 0, 3, 220, 5_000, 4, 7, 12, ""))));
        for (final String ecole : new String[] {"combatacademy", "archery"})
        {
            // Put in place by /garnison poser, at level 1 to 4 for « Au niveau suivant »
            blocks.put("garnison-aide-" + ecole, () -> fr.kodistan.interregne.client.hut.HelpScreen.open(firstOfEachType(colony).get(ecole), null));
        }
        blocks.put("garnison-chere", () -> ownBody(colony, "combatacademy", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 0, 5, 550, 140, 9, 11, 16, ""))));
        for (final String ecole : new String[] {"combatacademy", "archery", "guardtower"})
        {
            blocks.put("ruine-" + ecole, () -> {
                final String key = fr.kodistan.interregne.economy.RegionalTreasury.keyOf(colony.getDimension(), colony.getID());
                fr.kodistan.interregne.client.war.ClientWarRuins.put(new fr.kodistan.interregne.network.WarRuinsSyncPayload(key,
                  List.of(firstOfEachType(colony).get(ecole).getPosition()), 4, false, 0, 0, 0));
                apresCapture(() -> fr.kodistan.interregne.client.war.ClientWarRuins.put(new fr.kodistan.interregne.network.WarRuinsSyncPayload(key, List.of(), 0, false, 0, 0, 0)));
                ownBody(colony, ecole, null, b -> HutBodies.preview(
                  new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), "archery".equals(ecole) ? 1 : 0, 3, 220, 5_000, 4, 7, 12, "")));
            });
        }
        blocks.put("garnison-pleine", () -> ownBody(colony, "archery", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 1, 2, 120, 5_000, 6, 12, 12,
            "Plus de place dans la garnison : construisez une tour de garde ou agrandissez la caserne."))));
        blocks.put("garnison-chantier", () -> ownBody(colony, "archery", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 1, 0, 0, 5_000, 0, 0, 4, ""))));
        blocks.put("relais-chantier", () -> relais(colony, null, 0, 0, 0, "", List.of(), cid -> List.of(), tiers, 0));
        blocks.put("carte", () -> Minecraft.getInstance().setScreen(KingdomMapScreen.preview(fakeMap(), fakeRoads())));
        blocks.put("carte-vide", () -> Minecraft.getInstance().setScreen(KingdomMapScreen.preview(new MapStatePayload(List.of(), List.of(), List.of()), MapTracesPayload.de(List.of()))));
        // A lone town and the imperial city, no road yet: the first evening of a server
        blocks.put("carte-seule", () -> Minecraft.getInstance().setScreen(KingdomMapScreen.preview(new MapStatePayload(
          List.of(new MapStatePayload.Colony(1, "Ville de Duncan", 640, 64, 410, 5)),
          List.of(new MapStatePayload.Place(MapStatePayload.CITE, "Cité impériale", 64, -70, -70, 70, 70),
            new MapStatePayload.Place(MapStatePayload.DOCK, "Entrepôts de la Couronne", 64, 0, 80, 0, 80)),
          List.of()), MapTracesPayload.de(List.of()))));
        final var perks = List.of("+10 % de vitesse", "+20 % de vitesse · chute de +0 bloc sans dégât", "+30 % de vitesse · +5 % de saut · chute de +1 bloc sans dégât",
          "+40 % de vitesse · +10 % de saut · chute de +2 blocs sans dégât · régénération",
          "+50 % de vitesse · +15 % de saut · monte les marches sans sauter · chute de +3 blocs sans dégât · régénération et résistance");
        blocks.put("route", () -> RoadScreen.preview(new RoadStatePayload(NOWHERE, "Vielle Ville", "Ville Neuve", 481, 2, false, 1_500, 2_300, 120, "", perks)));
        blocks.put("route-pauvre", () -> RoadScreen.preview(new RoadStatePayload(NOWHERE, "Vielle Ville", "Ville Neuve", 481, 3, false, 4_000, 650, 120, "", perks)));
        blocks.put("route-travaux", () -> RoadScreen.preview(new RoadStatePayload(NOWHERE, "Vielle Ville", "Ville Neuve", 481, 1, true, 500, 5_000, 120, "", perks)));
        blocks.put("route-max", () -> RoadScreen.preview(new RoadStatePayload(NOWHERE, "Vielle Ville", "Ville Neuve", 481, 5, false, -1, 5_000, 120, "", perks)));
        // Closing it only sends a cancel the server ignores, no construction waits for it here
        blocks.put("crops-ferme", () -> CropChoiceScreen.openForFarm(new OpenFarmCropPayload(NOWHERE, "tomate", false)));
        for (final Map.Entry<String, Runnable> block : blocks.entrySet())
        {
            if (arg.isEmpty() || arg.equals("all") || block.getKey().equals(arg) || block.getKey().startsWith(arg + "-"))
            {
                targets.add(new Target("block-" + block.getKey(), block.getValue()));
            }
        }
    }

    /**
     * {@code creatif[:<tab id>]}: the vanilla creative inventory on one tab ({@code interregne:cite_kit} by default), one
     * capture per screenful of five rows so every item of the tab is seen. The player is switched to creative first:
     * the screen falls back to the survival inventory otherwise.
     */
    private static void creative(final List<Target> targets, final String tabId)
    {
        final Minecraft mc = Minecraft.getInstance();
        final net.minecraft.world.item.CreativeModeTab tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB
          .get(net.minecraft.resources.ResourceLocation.parse(tabId));
        if (tab == null)
        {
            throw new IllegalArgumentException("Unknown creative tab " + tabId);
        }
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
        final int rows = (tab.getDisplayItems().size() + 8) / 9;
        final int screenfuls = Math.max(1, (rows - 5 + 4) / 5 + 1);
        final String name = "creatif-" + tabId.substring(tabId.indexOf(':') + 1).replace('/', '-');
        for (int i = 0; i < screenfuls; i++)
        {
            final int scrollRows = Math.min(i * 5, Math.max(0, rows - 5));
            targets.add(new Target(screenfuls == 1 ? name : name + "-" + (i + 1), 20, () -> openCreative(tab, scrollRows)));
        }
    }

    private static void openCreative(final net.minecraft.world.item.CreativeModeTab tab, final int scrollRows)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!mc.gameMode.hasInfiniteItems())
        {
            final var server = mc.getSingleplayerServer();
            final String player = mc.player.getGameProfile().getName();
            if (server != null)
            {
                server.execute(() -> {
                    final net.minecraft.server.level.ServerPlayer target = server.getPlayerList().getPlayerByName(player);
                    if (target != null)
                    {
                        remember(target);
                    }
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamemode creative " + player);
                });
            }
            mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);
        }
        try
        {
            // The screen opens on its static selected tab (and the page holding it); no public way to pick one
            final java.lang.reflect.Field selected = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredField("selectedTab");
            selected.setAccessible(true);
            selected.set(null, tab);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("CreativeModeInventoryScreen.selectedTab not found", e);
        }
        // init() runs again on every resize and puts the scroll back on top: scroll after each one
        mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get())
        {
            @Override
            protected void init()
            {
                super.init();
                if (scrollRows > 0)
                {
                    mouseScrolled(0, 0, 0, -scrollRows);
                }
            }
        });
    }

    /** The same recap seen by a defender that two allies' contingents helped (Aide de clan). */
    private static fr.kodistan.interregne.network.WarRecapPayload withAid(final fr.kodistan.interregne.network.WarRecapPayload p)
    {
        return new fr.kodistan.interregne.network.WarRecapPayload(p.victory(), p.outcome(), p.winner(), p.loser(), p.winnerFlag(), p.loserFlag(), p.durationTicks(),
          p.sent(), p.lost(), p.destroyed(), p.loot(), p.fallen(), p.tribute(), p.influence(), p.shieldTicks(), 14, 5, 0);
    }

    private static fr.kodistan.interregne.network.WarRecapPayload fakeRecap(final boolean victory, final int outcome)
    {
        final var patterns = Minecraft.getInstance().level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN);
        final var red = new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
          .add(patterns.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.CROSS), net.minecraft.world.item.DyeColor.RED)
          .add(patterns.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.BORDER), net.minecraft.world.item.DyeColor.BLACK).build();
        final var blue = new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
          .add(patterns.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.STRIPE_CENTER), net.minecraft.world.item.DyeColor.BLUE)
          .add(patterns.getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.TRIANGLE_TOP), net.minecraft.world.item.DyeColor.YELLOW).build();
        // sent / lost are the attacker's troops, destroyed / loot / fallen the defender's losses
        if (outcome == fr.kodistan.interregne.network.WarRecapPayload.BREAK)
        {
            return new fr.kodistan.interregne.network.WarRecapPayload(victory, outcome, "Hautebrume-sur-Loire", "Valdorée", red, blue,
              0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        final boolean conquete = outcome == fr.kodistan.interregne.network.WarRecapPayload.CONQUETE;
        return new fr.kodistan.interregne.network.WarRecapPayload(victory, outcome, "Hautebrume-sur-Loire", "Valdorée", red, blue,
          20L * 60 * 9, 18, 11, conquete ? 7 : 3, conquete ? 18_450 : 2_300, 9, conquete ? 0 : 25_000,
          120, 20L * 60 * 60 * 2);
    }

    private static MapStatePayload fakeMap()
    {
        return new MapStatePayload(List.of(
          new MapStatePayload.Colony(1, "Vielle Ville", 0, 64, 0, 24), new MapStatePayload.Colony(2, "Ville Neuve", 600, 64, 120, 9),
          new MapStatePayload.Colony(3, "Marches de l'Ouest", -420, 64, 380, 1), new MapStatePayload.Colony(4, "Val-de-Loire", 180, 64, -520, 14)),
          List.of(new MapStatePayload.Place(MapStatePayload.CITE, "Cité impériale", 64, -330, -170, -190, -60),
            new MapStatePayload.Place(MapStatePayload.DOCK, "Entrepôts de la Couronne", 64, -260, -50, -260, -50)),
          List.of(new MapStatePayload.Caravan(1, 1, 2, "Vielle Ville → Ville Neuve : 40 × caisse de bois", 270, 64, 55, -75, 45, 2, false),
            new MapStatePayload.Caravan(2, 3, 1, "Marches de l'Ouest → Vielle Ville : 25 × caisse de pierre", -250, 64, 230, 140, 40, 0, false),
            new MapStatePayload.Caravan(3, 4, 1, "Val-de-Loire → Vielle Ville : 8 × caisse de minerai", 90, 64, -260, 10, 50, 3, true)));
    }

    /** Straight roads from the first colony to each of the others, a square of land around each. */
    private static MapTracesPayload fakeRoads()
    {
        final List<MapTracesPayload.Trace> traces = new ArrayList<>();
        final int[][] villes = {{0, 0, 1}, {600, 120, 2}, {-420, 380, 3}, {180, -520, 4}};
        for (final int[] ville : villes)
        {
            final int x = ville[0];
            final int z = ville[1];
            traces.add(new MapTracesPayload.Trace(MapTracesPayload.ROUTE, 0, new int[][] {{0, 64, 0}, {x, 64, z}}));
            traces.add(new MapTracesPayload.Trace(MapTracesPayload.FRONTIERE, ville[2],
              new int[][] {{x - 80, 64, z - 80}, {x + 80, 64, z - 80}, {x + 80, 64, z + 80}, {x - 80, 64, z + 80}, {x - 80, 64, z - 80}}));
        }
        return MapTracesPayload.de(traces);
    }

    private static int[] series(final int length, final int start, final int step)
    {
        final int[] values = new int[length];
        for (int i = 0; i < length; i++)
        {
            values[i] = Math.max(0, start + step * i);
        }
        return values;
    }

    /**
     * {@code inventaire}: the vanilla inventory in survival, with a few items of each rarity put in the client's bag only
     * (nothing is sent to the server, the save is not touched), the mouse over the dungeon grapple.
     */
    private static void inventory()
    {
        final Minecraft mc = Minecraft.getInstance();
        survival(mc);
        final var inventory = mc.player.getInventory();
        final List<ItemStack> shown = showcase(mc.level.registryAccess());
        for (int i = 0; i < shown.size(); i++)
        {
            inventory.setItem(9 + i, shown.get(i));
        }
        SlotHover.arm(9);
        mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
    }

    /**
     * {@code conteneur}: a screen of another mod, a Sophisticated Backpacks backpack. The server puts a backpack in the
     * hotbar and opens it, then puts the items of each rarity in the backpack's own slots (and the grapple in the
     * player's bag), so the frames show in the other mod's slots. The mouse stays off the slots: no tooltip hides them.
     */
    private static void container()
    {
        final Minecraft mc = Minecraft.getInstance();
        final var server = mc.getSingleplayerServer();
        final var backpack = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("sophisticatedbackpacks:backpack"));
        if (server == null || backpack.isEmpty())
        {
            fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot conteneur : pas de serveur intégré ou pas de Sophisticated Backpacks");
            return;
        }
        survival(mc);
        // An earlier inventaire capture leaves the mouse armed over a slot
        SlotHover.arm(-1);
        final java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            final net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            final var inventory = player.getInventory();
            final ItemStack grapple = item("donjon:grappin", Items.GOLDEN_SWORD);
            boolean hasGrapple = false;
            for (int slot = 9; slot < 36; slot++)
            {
                hasGrapple |= ItemStack.isSameItem(inventory.getItem(slot), grapple);
            }
            for (int slot = 9; slot < 36 && !hasGrapple; slot++)
            {
                if (inventory.getItem(slot).isEmpty())
                {
                    inventory.setItem(slot, grapple.copy());
                    hasGrapple = true;
                }
            }
            int hand = -1;
            for (int slot = 0; slot < 9 && hand < 0; slot++)
            {
                if (inventory.getItem(slot).isEmpty() || inventory.getItem(slot).is(backpack.get()))
                {
                    hand = slot;
                }
            }
            if (hand < 0)
            {
                fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot conteneur : barre d'action pleine, rien n'est remplacé");
                return;
            }
            if (!inventory.getItem(hand).is(backpack.get()))
            {
                inventory.setItem(hand, new ItemStack(backpack.get()));
            }
            inventory.selected = hand;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(hand));
            player.inventoryMenu.broadcastChanges();
            inventory.getItem(hand).use(player.level(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
            if (player.containerMenu == player.inventoryMenu)
            {
                fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot conteneur : le sac ne s'est pas ouvert");
                return;
            }
            // The backpack's own slots come before the player's; upgrade slots refuse these items
            final java.util.Iterator<ItemStack> items = showcase(player.level().registryAccess()).iterator();
            ItemStack next = items.next();
            for (final net.minecraft.world.inventory.Slot slot : player.containerMenu.slots)
            {
                if (slot.container instanceof net.minecraft.world.entity.player.Inventory || !slot.mayPlace(next))
                {
                    continue;
                }
                if (slot.getItem().isEmpty())
                {
                    slot.set(next);
                }
                else if (!ItemStack.isSameItemSameComponents(slot.getItem(), next))
                {
                    continue;
                }
                if (!items.hasNext())
                {
                    break;
                }
                next = items.next();
            }
            player.containerMenu.broadcastChanges();
        });
    }

    /** One or more items of each rarity, from the dungeon grapple (legendary) down to diamonds. */
    private static List<ItemStack> showcase(final net.minecraft.core.RegistryAccess registries)
    {
        final List<ItemStack> shown = new ArrayList<>();
        shown.add(item("donjon:grappin", Items.GOLDEN_SWORD));
        shown.add(new ItemStack(Items.NETHERITE_SWORD));
        shown.add(new ItemStack(Items.DIAMOND_HELMET));
        shown.add(new ItemStack(Items.IRON_PICKAXE));
        shown.add(mendingBook(registries));
        shown.add(new ItemStack(Items.GOLDEN_APPLE, 5));
        shown.add(new ItemStack(Items.DIAMOND, 64));
        shown.add(item("donjon:paravoile", Items.ELYTRA));
        return shown;
    }

    /**
     * Survival, so InventoryScreen does not turn itself into the creative one, but the player can't be hurt: a capture
     * that ends on a death screen proves nothing (slimes of the superflat SandboxV2 killed him once). The game mode and
     * the invulnerability are put back by {@link #restorePlayer()} at the end of the session.
     */
    static void survival(final Minecraft mc)
    {
        final var server = mc.getSingleplayerServer();
        if (server != null)
        {
            final java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                final net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null)
                {
                    return;
                }
                remember(player);
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                player.onUpdateAbilities();
                player.setHealth(player.getMaxHealth());
                player.getFoodData().setFoodLevel(20);
            });
        }
        mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);
    }

    /**
     * From the moment the world is loaded until {@link #restorePlayer()}: the player can't be hurt, whatever game mode
     * the save left him in, and a player the save left dead is respawned, so no capture shows a death screen.
     */
    public static void protectPlayer()
    {
        final Minecraft mc = Minecraft.getInstance();
        final var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null)
        {
            return;
        }
        if (mc.player.isDeadOrDying())
        {
            mc.player.respawn();
        }
        final java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            final net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isDeadOrDying())
            {
                return;
            }
            remember(player);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.setHealth(player.getMaxHealth());
        });
    }

    @org.jetbrains.annotations.Nullable
    private static net.minecraft.world.level.GameType savedMode;
    private static boolean savedInvulnerable;

    /** On the server thread: the player's own game mode and invulnerability, kept the first time a target changes them. */
    static void remember(final net.minecraft.server.level.ServerPlayer player)
    {
        if (savedMode == null)
        {
            savedMode = player.gameMode.getGameModeForPlayer();
            savedInvulnerable = player.getAbilities().invulnerable;
        }
    }

    /**
     * Puts back the game mode and invulnerability the player had before the capture session ({@code inventaire},
     * {@code conteneur} and {@code creatif} change them, and the integrated server writes them in the save).
     */
    static void restorePlayer()
    {
        final Minecraft mc = Minecraft.getInstance();
        final var server = mc.getSingleplayerServer();
        if (savedMode == null || server == null || mc.player == null)
        {
            return;
        }
        final net.minecraft.world.level.GameType mode = savedMode;
        final boolean invulnerable = savedInvulnerable;
        savedMode = null;
        final java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            final net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            player.setGameMode(mode);
            mode.updatePlayerAbilities(player.getAbilities());
            player.getAbilities().invulnerable = invulnerable || player.getAbilities().invulnerable;
            player.onUpdateAbilities();
        });
        mc.gameMode.setLocalMode(mode);
    }

    private static ItemStack item(final String id, final net.minecraft.world.item.Item fallback)
    {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse(id)).orElse(fallback));
    }

    private static ItemStack mendingBook(final net.minecraft.core.RegistryAccess registries)
    {
        final var enchantments = registries.registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        return net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
          new net.minecraft.world.item.enchantment.EnchantmentInstance(enchantments.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), 1));
    }

    /**
     * The mouse of the {@code inventaire} and {@code conteneur} captures: over one slot of the player's bag in whatever
     * container screen is open, worked out from the screen's own place (it is centred, so the place changes with every
     * size). Puts the session's mouse position back as soon as another screen opens, and does nothing outside a capture.
     */
    @net.neoforged.fml.common.EventBusSubscriber(modid = fr.kodistan.interregne.InterregneMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class SlotHover
    {
        private static volatile int index = -1;
        @org.jetbrains.annotations.Nullable
        private static int[] ours;
        @org.jetbrains.annotations.Nullable
        private static int[] previous;

        private SlotHover()
        {
        }

        static void arm(final int inventorySlot)
        {
            index = inventorySlot;
        }

        @net.neoforged.bus.api.SubscribeEvent
        static void tick(final net.neoforged.neoforge.client.event.ClientTickEvent.Post event)
        {
            if (DevOverrides.hover == null)
            {
                index = -1;
                ours = null;
                return;
            }
            final net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().screen;
            if (index >= 0 && screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container
              && !(screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen))
            {
                for (final net.minecraft.world.inventory.Slot slot : container.getMenu().slots)
                {
                    if (slot.container instanceof net.minecraft.world.entity.player.Inventory && slot.getContainerSlot() == index)
                    {
                        if (DevOverrides.hover != ours)
                        {
                            previous = DevOverrides.hover;
                        }
                        ours = new int[] {container.getGuiLeft() + slot.x + 8, container.getGuiTop() + slot.y + 8};
                        DevOverrides.hover = ours;
                        return;
                    }
                }
                return;
            }
            if (ours != null && DevOverrides.hover == ours)
            {
                DevOverrides.hover = previous;
            }
            ours = null;
            if (screen != null)
            {
                index = -1;
            }
        }
    }

    static String describe()
    {
        return Arrays.toString(new String[] {"hub:<page|all>", "hubtool:<tool|all>", "building:<type|all>", "aide:<type|all|exemple>", "citizen:<n>", "artisans:<hut>[@niveau]", "hud", "hud-war", "hud-caisses", "block:<name|all> (dont relais, relais-escorte, carte)", "catalogue", "ecrans", "tuto", "terra", "chemin", "creatif[:<onglet>]", "boutique[:<vendeur>] (-riche, -categorie, -revente, -fiche, -rachat)", "services (hdv-achat, hdv-vente, -riche, -fiche, -rachat)", "casino", "inventaire", "conteneur"});
    }

    /**
     * {@code deplacer}: a building of the town moved to a free spot, by the clicks and the keys of a player. The server's answers are
     * made up ({@link fr.kodistan.interregne.client.build.DeplacementMode#simuler}): nothing moves, in {@code deplacer-fini} neither.
     */
    @net.neoforged.fml.common.EventBusSubscriber(modid = fr.kodistan.interregne.InterregneMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Deplacer
    {
        private static final int DISTANCE_LIBRE = 24;
        private static final Map<Integer, Runnable> ETAPES = new java.util.HashMap<>();
        private static int ticks;

        private Deplacer()
        {
        }

        private static void add(final List<Target> targets, final IColonyView colony)
        {
            final IBuildingView batiment = colony == null ? null : choisir(colony);
            if (batiment == null)
            {
                throw new IllegalStateException("deplacer : il faut une ville avec un bâtiment construit et chargé (SandboxV2)");
            }
            final BlockPos libre = place(colony, batiment);
            // The first one waits for the « Nouvelle(s) recette(s) » toasts of a world just opened to go
            final java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> vue = fr.kodistan.interregne.client.build.BuildModeScreen.class::isInstance;
            targets.add(new Target("deplacer-fiche", 160, () -> HutScreen.open(batiment), HutScreen.class::isInstance));
            targets.add(new Target("deplacer-carte", 60, () -> {
                final var grounds = fr.kodistan.interregne.client.catalogue.CatalogueIndex.Need.GROUNDS;
                fr.kodistan.interregne.client.catalogue.CatalogueScreen.openForUiShot(Minecraft.getInstance().player.blockPosition(), grounds);
                if (Minecraft.getInstance().screen instanceof fr.kodistan.interregne.client.catalogue.CatalogueScreen catalogue)
                {
                    catalogue.categoryForUiShot(grounds);
                }
            }, fr.kodistan.interregne.client.catalogue.CatalogueScreen.class::isInstance));
            targets.add(new Target("deplacer-survol", 90, () -> jouer(Map.of(
              5, () -> {
                  fr.kodistan.interregne.client.build.DeplacementMode.ouvrir();
                  cadrer(batiment.getPosition(), 34);
              },
              30, () -> souris(batiment.getPosition(), false))), vue));
            for (final String moment : List.of("pose", "refus", "avertissement", "fini"))
            {
                targets.add(new Target("deplacer-" + moment, 130, () -> scene(batiment, libre, moment), vue));
            }
            // From the sheet while the view was already open elsewhere (contre-visite 2, 066): the building must come into the picture
            targets.add(new Target("deplacer-vue-ouverte", 130, () -> jouer(Map.of(
              5, fr.kodistan.interregne.client.build.DeplacementMode::ouvrir,
              10, () -> cadrer(batiment.getPosition().offset(60, 0, 40), 40),
              50, () -> {
                  HutScreen.open(batiment);
                  fr.kodistan.interregne.client.build.DeplacementMode.prendre(batiment, Minecraft.getInstance().screen);
              })), vue));
            // The door under the card, then under the buttons while the answer is awaited: « Entrée » must cover neither
            targets.add(new Target("deplacer-entree-carte", 170, () -> porteSous(batiment, libre, 0.14, 0.14, false), vue));
            targets.add(new Target("deplacer-entree-boutons", 170, () -> porteSous(batiment, libre, 0.55, 0.9, true), vue));
            // A delivery of the warehouse's network over a hut's roof, hands empty then with the hut in hand (reseau/request.properties
            // keeps them coming)
            final IBuildingView ferme = colony.getBuildings().stream().filter(b -> b.getBuildingType().getRegistryName().getPath().equals("farmer")
                                                                                  && b.getBuildingLevel() > 0).findFirst().orElse(null);
            for (int i = 0; ferme != null && i < 4; i++)
            {
                final boolean prise = i >= 2;
                targets.add(new Target("deplacer-cercle-" + (prise ? "pose-" : "vue-") + (i % 2 + 1), 110 + 37 * (i % 2), () -> jouer(Map.of(
                  5, () -> {
                      fr.kodistan.interregne.client.build.DeplacementMode.ouvrir();
                      cadrer(ferme.getPosition(), 45);
                  },
                  20, () -> {
                      if (prise)
                      {
                          fr.kodistan.interregne.client.build.DeplacementMode.prendre(ferme, null);
                      }
                  },
                  40, () -> souris(ferme.getPosition().offset(6, 0, 3), false),
                  50, () -> souris(ferme.getPosition().offset(6, 0, 3), prise))), vue));
            }
            targets.add(new Target("deplacer-annexe-fiche", 100, () -> annexe(colony, batiment, false), HutScreen.class::isInstance));
            targets.add(new Target("deplacer-annexe", 200, () -> annexe(colony, batiment, true), vue));
        }

        /**
         * « Déplacer » from the sheet of an annexe, a few blocks aside: the whole building is in hand, and does not touch itself. The
         * annexe is a barracks tower really set on the building's roof by the server, taken away after the capture.
         */
        private static void annexe(final IColonyView colony, final IBuildingView batiment, final boolean prise)
        {
            final Minecraft mc = Minecraft.getInstance();
            final var server = mc.getSingleplayerServer();
            final var monde = mc.level.dimension();
            final BlockPos la = batiment.getPosition();
            final BlockPos ici = new BlockPos(la.getX() + 1, mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, la.getX() + 1, la.getZ()) + 1,
              la.getZ());
            final Map<Integer, Runnable> etapes = new java.util.HashMap<>();
            etapes.put(5, () -> server.execute(() -> {
                final var level = server.getLevel(monde);
                final var bloc = com.minecolonies.api.blocks.ModBlocks.blockHutBarracksTower;
                level.setBlock(ici, bloc.defaultBlockState(), 3);
                bloc.setPlacedBy(level, ici, bloc.defaultBlockState(), null, net.minecraft.world.item.ItemStack.EMPTY);
                final var tour = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(colony.getID(), level).getBuildingManager().getBuilding(ici);
                tour.setParent(la);
                tour.setBuildingLevel(1);
            }));
            etapes.put(60, () -> {
                final IBuildingView tour = colony.getBuilding(ici);
                if (tour == null || !la.equals(tour.getParent()))
                {
                    fr.kodistan.interregne.InterregneMod.LOGGER.error("[deplacer] l'annexe n'est pas arrivée chez le client : {}", tour);
                    return;
                }
                HutScreen.open(tour);
                if (prise)
                {
                    fr.kodistan.interregne.client.build.DeplacementMode.prendre(tour, mc.screen);
                    cadrer(la, 40);
                }
            });
            if (prise)
            {
                // Half over its own place: taken alone, the annexe was told « Touche » its own building there
                etapes.put(90, () -> souris(la.offset(5, 0, 4), false));
                etapes.put(100, () -> souris(la.offset(5, 0, 4), true));
            }
            fr.kodistan.interregne.client.build.DeplacementMode.simuler(demande -> mc.tell(() -> fr.kodistan.interregne.client.build.DeplacementMode.recevoir(
              fr.kodistan.interregne.deplacement.DeplacementReponsePayload.accord(demande, List.of()))));
            jouer(etapes);
            final Runnable fin = cleanup;
            apresCapture(() -> {
                fin.run();
                server.execute(() -> {
                    final var level = server.getLevel(monde);
                    final var tour = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(colony.getID(), level).getBuildingManager().getBuilding(ici);
                    if (tour != null)
                    {
                        tour.destroy();
                    }
                    level.removeBlock(ici, false);
                });
            });
        }

        private static IBuildingView choisir(final IColonyView colony)
        {
            // The regional huts of SandboxV2 were built from an older plan: their ghost, drawn from today's, does not fill their lot
            final List<String> preferes = List.of("tavern", "residence");
            IBuildingView choisi = null;
            for (final IBuildingView b : colony.getBuildings())
            {
                if (fr.kodistan.interregne.client.build.DeplacementMode.bouton(b) == fr.kodistan.interregne.client.build.DeplacementMode.Bouton.ACTIF
                      && b.getBuildingLevel() > 0 && !b.isBuilding()
                      && (choisi == null || preferes.indexOf(b.getBuildingType().getRegistryName().getPath())
                      > preferes.indexOf(choisi.getBuildingType().getRegistryName().getPath())))
                {
                    choisi = b;
                }
            }
            return choisi;
        }

        /** The free ground of the town nearest to the building, away from every other. */
        private static BlockPos place(final IColonyView colony, final IBuildingView batiment)
        {
            final Minecraft mc = Minecraft.getInstance();
            final BlockPos la = batiment.getPosition();
            for (int r = DISTANCE_LIBRE; r <= 96; r += 4)
            {
                for (int dx = -r; dx <= r; dx += 4)
                {
                    for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 4 : 2 * r)
                    {
                        final int x = la.getX() + dx;
                        final int z = la.getZ() + dz;
                        if (colony.getBuildings().stream().map(IBuildingView::getPosition).allMatch(b -> Math.max(Math.abs(b.getX() - x), Math.abs(b.getZ() - z)) >= DISTANCE_LIBRE)
                              && java.util.stream.Stream.of(new BlockPos(x - 12, 64, z - 12), new BlockPos(x + 12, 64, z - 12), new BlockPos(x - 12, 64, z + 12),
                            new BlockPos(x + 12, 64, z + 12)).allMatch(c -> mc.level.hasChunk(c.getX() >> 4, c.getZ() >> 4) && colony.isCoordInColony(mc.level, c)))
                        {
                            return new BlockPos(x, 0, z);
                        }
                    }
                }
            }
            throw new IllegalStateException("deplacer : pas de place libre dans la ville");
        }

        private static void scene(final IBuildingView batiment, final BlockPos libre, final String moment)
        {
            final BlockPos la = batiment.getPosition();
            final List<BlockPos> blocs = List.of(la.offset(1, 0, 0), la.offset(1, 1, 0), la.offset(0, 0, 1), la.offset(-1, 0, 1));
            fr.kodistan.interregne.client.build.DeplacementMode.simuler(demande -> Minecraft.getInstance().tell(() ->
              fr.kodistan.interregne.client.build.DeplacementMode.recevoir(
                moment.equals("refus") ? fr.kodistan.interregne.deplacement.DeplacementReponsePayload.refus(demande,
                  net.minecraft.network.chat.Component.literal("Une route passe ici."))
                  : moment.equals("avertissement") && !demande.averti() && !demande.controle()
                      ? fr.kodistan.interregne.deplacement.DeplacementReponsePayload.avertissement(demande, blocs)
                      : fr.kodistan.interregne.deplacement.DeplacementReponsePayload.accord(demande, List.of()))));
            final Map<Integer, Runnable> etapes = new java.util.HashMap<>();
            etapes.put(5, () -> {
                HutScreen.open(batiment);
                fr.kodistan.interregne.client.build.DeplacementMode.prendre(batiment, Minecraft.getInstance().screen);
                final double ecart = Math.sqrt(la.atY(0).distSqr(libre));
                cadrer(new BlockPos((la.getX() + libre.getX()) / 2, la.getY(), (la.getZ() + libre.getZ()) / 2), Math.max(45, ecart * 1.6));
            });
            etapes.put(30, () -> souris(libre, false));
            etapes.put(40, () -> souris(libre, true));
            etapes.put(46, () -> touche(org.lwjgl.glfw.GLFW.GLFW_KEY_R));
            if (moment.equals("avertissement") || moment.equals("fini"))
            {
                etapes.put(90, () -> touche(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER));
            }
            jouer(etapes);
        }

        /** The building set down, then the view slid until its door is at this place of the screen. */
        private static void porteSous(final IBuildingView batiment, final BlockPos libre, final double fx, final double fy, final boolean attente)
        {
            scene(batiment, libre, "pose");
            if (attente)
            {
                // The order leaves and is never answered
                fr.kodistan.interregne.client.build.DeplacementMode.simuler(demande -> {});
                ETAPES.put(110, () -> touche(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER));
            }
            // From higher up, or the corner of the screen is the sky
            ETAPES.put(60, () -> fr.kodistan.interregne.client.camera.AerialCamera.rotate(0, 30));
            for (final int quand : new int[] {65, 95})
            {
                ETAPES.put(quand, () -> {
                    final var porte = fr.kodistan.interregne.client.build.DeplacementMode.entreePourUiShot();
                    final var la = fr.kodistan.interregne.client.camera.AerialCamera.pick(fx, fy);
                    if (porte == null || la == null)
                    {
                        fr.kodistan.interregne.InterregneMod.LOGGER.error("[deplacer] porte {} ou sol {} introuvable", porte, la);
                        return;
                    }
                    fr.kodistan.interregne.client.camera.AerialCamera.glisser(porte.x - la.getLocation().x, porte.z - la.getLocation().z);
                });
            }
        }

        private static void jouer(final Map<Integer, Runnable> etapes)
        {
            DevOverrides.hover = new int[] {-1000, -1000};
            ETAPES.clear();
            ETAPES.putAll(etapes);
            ticks = 0;
            apresCapture(() -> {
                ETAPES.clear();
                fr.kodistan.interregne.client.build.DeplacementMode.simuler(null);
            });
        }

        private static void cadrer(final BlockPos sur, final double distance)
        {
            fr.kodistan.interregne.client.camera.AerialCamera.start(sur, 180, 200);
            fr.kodistan.interregne.client.camera.AerialCamera.zoom(distance / fr.kodistan.interregne.client.camera.AerialCamera.distance());
            fr.kodistan.interregne.client.camera.AerialCamera.rotate(0, 52 - fr.kodistan.interregne.client.camera.AerialCamera.pitch());
        }

        private static void souris(final BlockPos colonne, final boolean clic)
        {
            final Minecraft mc = Minecraft.getInstance();
            final int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, colonne.getX(), colonne.getZ());
            final double[] f = fr.kodistan.interregne.client.camera.AerialCamera.ecran(new net.minecraft.world.phys.Vec3(colonne.getX() + 0.5, y, colonne.getZ() + 0.5));
            if (f == null || mc.screen == null)
            {
                fr.kodistan.interregne.InterregneMod.LOGGER.error("[deplacer] {} hors de l'écran", colonne);
                return;
            }
            final double x = f[0] * mc.getWindow().getGuiScaledWidth();
            final double yEcran = f[1] * mc.getWindow().getGuiScaledHeight();
            DevOverrides.hover = new int[] {(int) x, (int) yEcran};
            if (clic)
            {
                SimulatedMouse.click(mc.screen, x, yEcran);
            }
        }

        private static void touche(final int code)
        {
            final var ecran = Minecraft.getInstance().screen;
            if (ecran != null)
            {
                final int scan = org.lwjgl.glfw.GLFW.glfwGetKeyScancode(code);
                ecran.keyPressed(code, scan, 0);
                ecran.keyReleased(code, scan, 0);
            }
        }

        @net.neoforged.bus.api.SubscribeEvent
        public static void onTick(final net.neoforged.neoforge.client.event.ClientTickEvent.Post event)
        {
            final Runnable etape = ETAPES.isEmpty() ? null : ETAPES.get(++ticks);
            if (etape != null)
            {
                etape.run();
            }
        }
    }
}
