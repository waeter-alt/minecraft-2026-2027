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
import fr.kodistan.interregne.client.hut.AppearanceScreen;
import fr.kodistan.interregne.client.hut.CitizenScreen;
import fr.kodistan.interregne.client.hut.ClipboardScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutNav;
import fr.kodistan.interregne.client.hut.HutBodies;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.hut.MercenaryScreen;
import fr.kodistan.interregne.client.hut.PermissionsScreen;
import fr.kodistan.interregne.client.hut.StatsScreen;
import fr.kodistan.interregne.network.IntendanceQuotePayload;
import fr.kodistan.interregne.network.OpenBankPayload;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.client.routes.RoadScreen;
import fr.kodistan.interregne.routes.RoadStatePayload;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.client.commerce.KingdomMapScreen;
import fr.kodistan.interregne.commerce.MapStatePayload;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import fr.kodistan.interregne.network.OpenFarmCropPayload;
import fr.kodistan.interregne.network.OpenMarketPayload;
import fr.kodistan.interregne.network.OpenRegionalBankPayload;
import fr.kodistan.interregne.network.OpenThronePayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.tutorial.TutorialScreen;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;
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
 * <li>{@code citizen:<n>}: the n-th citizen's sheet (0 by default).</li>
 * <li>{@code hud}: no screen, the in-game HUD alone.</li>
 * <li>{@code hud-war}: the HUD with the war indicator forced on.</li>
 * <li>{@code tir-abandon}: the HUD of a shooter at the archery range holding Shift, above a fake action bar.</li>
 * <li>{@code block:<name>|all}: our blocks' screens with fake data (bank, regionalbank, comptoir-*, depot-recolte-*, mine-*, market,
 * throne, relais-*, garnison-*, crops...). They
 * send nothing to the server unless a button is clicked, and captures never click.</li>
 * <li>{@code catalogue[:<town hall level>[:<category>]]}: the build catalogue, optionally with a faked town hall level.</li>
 * <li>{@code creatif[:<tab id>]}: the creative inventory on one tab, the city's {@code interregne:cite_kit} by default.</li>
 * <li>{@code war}: the end-of-war recap, as the winner, the loser, and after a capitulation.</li>
 * <li>{@code tuto[:<guide>[:<sous-étape>]]}, {@code tuto-premiere-2e}, {@code tuto-fleche-dessus}, {@code tuto-fleche-bord}: the
 * tutorial's overlay, HUD card and world arrows, in a forced state ({@link #tuto}). Every other target runs with the
 * tutorial suspended.</li>
 * <li>{@code liaison*}, {@code niveau*}: the Spell Binding Table and the level-up screen, see LiaisonUiShots and
 * NiveauUiShots.</li>
 * <li>{@code arene-respawn}: the arena respawn screen (countdown, spawn map), over the terrain around the player.</li>
 * <li>{@code arene-…}: the other PvP mode captures, listed in {@code client/dev/arena} (one file per feature).</li>
 * <li>{@code tuto-rejeu[:<n>]}: not a list of targets but the whole course played as a player, on a fresh copy of
 * {@code Tuto_premiere_connexion}; {@code UiShot} runs it itself ({@code UiShot.Rejeu}).</li>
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
     * @param tuto null for an ordinary capture (the tutorial is then suspended); set for a {@code tuto*} target, which
     *             forces a tutorial state and checks what the overlay shows
     */
    public record Target(String name, int settleTicks, Runnable open,
                         @org.jetbrains.annotations.Nullable java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> expected,
                         @Nullable Tuto tuto)
    {
        public Target(final String name, final int settleTicks, final Runnable open,
                      @org.jetbrains.annotations.Nullable final java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> expected)
        {
            this(name, settleTicks, open, expected, null);
        }

        public Target(final String name, final int settleTicks, final Runnable open)
        {
            this(name, settleTicks, open, null);
        }

        Target(final String name, final Runnable open)
        {
            this(name, 0, open, null);
        }
    }

    /**
     * What a {@code tuto*} capture must show.
     */
    public enum Expect
    {
        /** A sub-step with a target lit on the screen: {@code spot}, else {@code nospot}. */
        SPOT,
        /** A sub-step with its bubble alone (no target to light). */
        BUBBLE,
        /** No guide at all on this screen ({@code spots: 0}). */
        NONE,
        /** No screen: the step's card on the HUD. */
        CARD,
        /** No screen: the 1st version's end bubble on the HUD. No target uses it since the end is a bubble on the hub. */
        FIN,
        /** No screen, the player facing the step's building: the 3D arrow above it is in view. */
        ARROW_IN,
        /** No screen, the player turned away: the target is out of view, the edge arrow shows. */
        ARROW_OUT
    }

    /**
     * A tutorial capture.
     *
     * @param state       the tutorial state forced on the client before the screen opens
     * @param goal        the sub-step to reach before the capture: UiShot clicks (or hovers, for a reading) the lit target
     *                    of each sub-step before it, as a player would; null to take what shows
     * @param goalName    the goal's name in the report
     * @param setup       actions run after the screen settled, before the goal is sought, each with its wait in ticks
     * @param expect      what the capture must show
     * @param noClick     why the lit target is not clicked after the capture (its button talks to the server), or null to
     *                    click it (an action) or hover it (a reading) and check the guide moved on
     * @param offscreenOk the target may sit scrolled out of its column at some sizes (« Fais défiler » is then the right
     *                    answer, not a defect)
     */
    public record Tuto(Supplier<TutorialSyncPayload> state, @Nullable Predicate<Guides.Shown> goal, String goalName, List<Setup> setup, Expect expect,
                       @Nullable String noClick, boolean offscreenOk)
    {
    }

    /**
     * One action before a tutorial capture, then {@code ticks} ticks.
     */
    public record Setup(int ticks, Runnable action)
    {
    }

    /** Undoes what the current target set outside DevOverrides (the archery hold); run by UiShot after each capture. */
    @org.jetbrains.annotations.Nullable
    private static Runnable cleanup;

    private UiScenarios()
    {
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
     * knowledge, grounds, decoration). {@code catalogue:locks} is levels 1, 2 and 5 on the first category. {@code catalogue:plafond}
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
        targets.add(new Target("catalogue-niv" + level + "-" + category, 60, () -> {
            DevOverrides.townHallLevel = level;
            CatalogueScreen.openForUiShot(Minecraft.getInstance().player.blockPosition(), need);
        }));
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
            if (spec.startsWith("niveau"))
            {
                fr.kodistan.interregne.client.rpg.niveau.NiveauUiShots.targets(targets, spec, colony);
                continue;
            }
            final int colon = spec.indexOf(':');
            final String kind = colon < 0 ? spec : spec.substring(0, colon);
            final String arg = colon < 0 ? "" : spec.substring(colon + 1);
            switch (kind)
            {
                case "hub" -> hub(targets, arg, colony);
                case "hubtool" -> hubTools(targets, arg, colony);
                case "building" -> buildings(targets, arg, colony);
                case "citizen" -> citizen(targets, arg, colony);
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
                case "hud-caisses" -> targets.add(new Target("hud-caisses", 0, () -> {
                    Minecraft.getInstance().setScreen(null);
                    DevOverrides.crates = 23;
                }, java.util.Objects::isNull));
                case "hud-war" -> targets.add(new Target("hud-war", 0, () -> {
                    Minecraft.getInstance().setScreen(null);
                    DevOverrides.war = true;
                }, java.util.Objects::isNull));
                case "tir-abandon" -> targets.add(new Target("tir-abandon", 0, UiScenarios::archeryQuitBar, java.util.Objects::isNull));
                case "block" -> blocks(targets, arg, colony);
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
                        targets.add(new Target("boutique-" + arg, 0, () -> openMarket(5_600), screen -> screen instanceof MarketScreen));
                    }
                    else
                    {
                        if (fr.kodistan.interregne.client.cite.ShopScreen.class.getResource(
                          "/data/interregne/" + fr.kodistan.interregne.cite.shop.ShopCatalogs.FOLDER + "/" + arg + ".json") == null)
                        {
                            // Refused here rather than captured as an empty HUD
                            throw new IllegalArgumentException("boutique:" + arg + " : ce vendeur n'a ni catalogue ni fenêtre connue de UiShot");
                        }
                        final boolean stables = fr.kodistan.interregne.cite.sud.SudShops.STABLE.equals(arg);
                        // The stable-master's shop is the stables window, with its horse preview
                        final java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> shop = stables
                          ? screen -> screen instanceof fr.kodistan.interregne.client.cite.StableScreen
                          : screen -> screen instanceof fr.kodistan.interregne.client.cite.ShopScreen;
                        // boutique:armurier -> the real catalogue: « Tout », its second shelf, its selling tab (faked bag), an article's
                        // sheet, recent sales to buy back
                        targets.add(new Target("boutique-" + arg, 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, false, false), shop));
                        targets.add(new Target("boutique-" + arg + "-riche", 0, () -> {
                            DevOverrides.purse = 500_000L;
                            fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, -1, false, false, false);
                        }, shop));
                        // A shelf other than the first one (at the stables, which have no « Tout », « Objets »)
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
                        if (stables)
                        {
                            // The horses' shelf with « Noir de jais » selected (preview and stats), the parade stallion in its golden
                            // armour, and the gear's shelf with a horse armour selected (the usual pedestal)
                            targets.add(new Target("boutique-" + arg + "-chevaux", 0, () -> {
                                DevOverrides.purse = 12_450L;
                                fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, 0, false, false, false, 3);
                            }, shop));
                            targets.add(new Target("boutique-" + arg + "-parade", 0, () -> {
                                DevOverrides.purse = 12_450L;
                                fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, 0, false, false, false, 4);
                            }, shop));
                            targets.add(new Target("boutique-" + arg + "-objets", 0, () -> {
                                DevOverrides.purse = 12_450L;
                                fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(arg, 1, false, false, false, 15);
                            }, shop));
                        }
                    }
                }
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
                case "tuto" -> tuto(targets, arg, colony);
                case "tuto-premiere-2e", "tuto-fleche-dessus", "tuto-fleche-bord" -> tuto(targets, kind.substring("tuto-".length()), colony);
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
                case "walledit" -> {
                    // Over a built wall: the planner retracing it unchanged, then with its first tower moved
                    targets.add(new Target("walledit-same", 80, () -> net.minecraft.client.Minecraft.getInstance().setScreen(new fr.kodistan.interregne.client.walls.WallPlannerScreen(colony.getTownHall()))));
                    targets.add(new Target("walledit-moved", 80, () -> fr.kodistan.interregne.client.walls.WallPlannerScreen.openEditDemo(colony.getTownHall())));
                }
                case "respawn" -> {
                    // The broken crown through a 10 s wait (captured ~0.5 s after opening): shards flying, landing, cracked, glowing, healed, then gilded
                    targets.add(new Target("respawn-shards", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(8500, 10_000, "votre hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-landing", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(6000, 10_000, "votre hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-cracks", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(4200, 10_000, "votre hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-glow", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(2500, 10_000, "votre hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-healed", 10, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(1200, 10_000, "votre hôtel de ville", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-gold", 4, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(0, 8_000, "l'hôtel de ville de Valombre", colony.getTownHall().getPosition())));
                    targets.add(new Target("respawn-ready", 40, () -> fr.kodistan.interregne.client.war.AssaultDeathScreen.openDemo(0, 8_000, "l'hôtel de ville de Valombre", colony.getTownHall().getPosition())));
                }
                case "arene-respawn" -> {
                    // Killed by a player, the farthest spawn preselected; then a death nobody gets credit for, the long-named killer case
                    targets.add(new Target("arene-respawn", 20, () -> fr.kodistan.interregne.client.arena.ArenaRespawnScreen.openDemo("Duncan", 2, 2600)));
                    targets.add(new Target("arene-respawn-chute", 20, () -> fr.kodistan.interregne.client.arena.ArenaRespawnScreen.openDemo("", 0, 3600)));
                    targets.add(new Target("arene-respawn-nom-long", 20, () -> fr.kodistan.interregne.client.arena.ArenaRespawnScreen.openDemo("Chevalier_de_Brumeval", 3, 1900)));
                }
                case "war" -> {
                    // Settled long enough for the title pop and every figure's count-up to finish
                    targets.add(new Target("war-recap-victory", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.CONQUEST))));
                    targets.add(new Target("war-recap-defeat", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.CONQUEST))));
                    targets.add(new Target("war-recap-capitulation", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.CAPITULATION))));
                    targets.add(new Target("war-recap-abandon-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.ABANDON))));
                    targets.add(new Target("war-recap-abandon-loss", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.ABANDON))));
                    targets.add(new Target("war-recap-reddition-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.REDDITION))));
                    targets.add(new Target("war-recap-reddition-loss", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.REDDITION))));
                    targets.add(new Target("war-recap-defense-aid", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(withAid(fakeRecap(false, fr.kodistan.interregne.network.WarRecapPayload.CONQUEST)))));
                    targets.add(new Target("war-recap-defense-aid-win", 60, () -> fr.kodistan.interregne.client.war.WarRecapScreen.open(withAid(fakeRecap(true, fr.kodistan.interregne.network.WarRecapPayload.ABANDON)))));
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
    private static void openMarket(final long purse)
    {
        final int crates = Crate.values().length;
        MarketScreen.open(new OpenMarketPayload(NOWHERE, series(crates, 120, 35), series(crates, 80, 25), series(crates, 64, -9), series(crates, 3, -1), purse));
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
                targets.add(new Target("hub-diplomacy", () -> {
                    final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(11, "Port-Sombrebois", "Alix", 14, 410, -120, 3, 0, 0, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(12, "Haute-Garde", "Brenn", 31, -300, 260, 1, 0, 2, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(13, "Les Trois Moulins", "Cassandre", 8, 150, 520, 2, 0, 0, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(14, "Val-de-Cendre", "Dorian", 22, -640, -90, 0, 0, 0, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(15, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, 0, 0, 0, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(16, "Rive-Noire", "Fenn", 12, 200, 700, 4, 150, 1, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(17, "Mont-Cuivre", "Gaël", 19, -500, 400, 5, 0, 2, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(18, "Bourg-Ferrant", "Hugo", 9, 700, -300, 5, 0, 2, 1));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(19, "Crête-Grise", "Inès", 15, -200, -800, 7, 0, 1, 2));
                    fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, 1240L, fake, HUB_INFLUENCE));
                    ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                }));
                // Wars sit below the fold on the full list: this target shows only them.
                targets.add(new Target("hub-diplomacy-war", () -> {
                    final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(16, "Rive-Noire", "Fenn", 12, 200, 700, 4, 150, 1, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(17, "Mont-Cuivre", "Gaël", 19, -500, 400, 5, 0, 2, 0));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(18, "Bourg-Ferrant", "Hugo", 9, 700, -300, 5, 0, 2, 1));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(19, "Crête-Grise", "Inès", 15, -200, -800, 7, 0, 1, 2));
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(20, "Roc-aux-Corbeaux", "Jade", 27, 380, 610, 6, 240, 1, 0));
                    // Treasury short of the tribute: shows the grey « Capituler » with have/cost in red.
                    fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, 320L, fake, HUB_INFLUENCE));
                    ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                }));
                // Only the wars waged on us, so the « Capituler » buttons are above the fold: payable, then short.
                for (final long treasury : new long[] {1240L, 320L})
                {
                    targets.add(new Target(treasury >= 500L ? "hub-diplomacy-surrender" : "hub-diplomacy-surrender-short", () -> {
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(19, "Crête-Grise", "Inès", 15, -200, -800, 7, 0, 1, 2));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(20, "Roc-aux-Corbeaux", "Jade", 27, 380, 610, 6, 240, 1, 0));
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, treasury, fake, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
                // « Exiger la reddition » on the wars suffered: available, then waiting out the attacker's idleness, then troops out
                for (final String state : new String[] {"ready", "wait", "out"})
                {
                    targets.add(new Target("hub-diplomacy-demand-" + state, () -> {
                        final int seconds = state.equals("ready") ? 0 : state.equals("wait") ? 5 * 3600 + 12 * 60 : -1;
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(19, "Crête-Grise", "Inès", 15, -200, -800, 7, 0, 1, 0, 0, 0, -1, -1, seconds, "", 0));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(20, "Roc-aux-Corbeaux", "Jade", 27, 380, 610, 7, 0, 1, 2, 0, 0, -1, -1,
                          fr.kodistan.interregne.network.DiplomacySyncPayload.SURRENDER_NO, "", 0));
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, 1240L, fake, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
                // Assault launcher while another colony holds the defender (grey button, hover says why)
                targets.add(new Target("hub-diplomacy-locked", () -> {
                    final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                    fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(17, "Mont-Cuivre", "Gaël", 19, -500, 400, 5, 0, 2, 0, 0, 0, -1, -1, -1, "Bourg-Ferrant", 4000));
                    fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, 1240L, fake, HUB_INFLUENCE));
                    ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                }));
                // Aide de clan: only allies, so the contingent lines are above the fold. « Remplir » payable (900 of
                // 1240), then short; a full contingent, an engaged one, and reinforcements kept for us.
                for (final long treasury : new long[] {1240L, 320L})
                {
                    targets.add(new Target(treasury >= 900L ? "hub-diplomacy-aid" : "hub-diplomacy-aid-short", () -> {
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(21, "Haute-Garde", "Brenn", 31, -300, 260, 1, 0, 2, 0, 4, 5, -1, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(22, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, 1, 0, 2, 0, 0, 0, -1, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(23, "Port-Sombrebois", "Alix", 14, 410, -120, 1, 0, 2, 0, 3, 0, 7, -1));
                        fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(24, "Mont-Cuivre", "Gaël", 19, -500, 400, 1, 0, 2, 0, 10, 0, -1, 6));
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L, treasury, 150L, 10, fake, 200L, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
                // The trade road on each ally's row: « Tracer la route » payable then short, study, site; then a road
                // built, a failed one (« Réessayer ») and one out of reach.
                for (final String state : new String[] {"todo", "todo-short", "done"})
                {
                    targets.add(new Target("hub-diplomacy-road-" + state, () -> {
                        final var fake = new java.util.ArrayList<fr.kodistan.interregne.network.DiplomacySyncPayload.Entry>();
                        final int none = fr.kodistan.interregne.network.DiplomacySyncPayload.SURRENDER_NO;
                        if (state.startsWith("todo"))
                        {
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(31, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_NONE, 0, 0, 0, -1, -1, none, "", 0, 1, 0));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(32, "Haute-Garde", "Brenn", 31, -300, 260, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_STUDYING, 0, 4, 5, -1, -1, none, "", 0, 1, 0));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(33, "Port-Sombrebois", "Alix", 14, 410, -120, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_BUILDING, 0, 3, 0, -1, -1, none, "", 0, 1, 0));
                        }
                        else
                        {
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(34, "Mont-Cuivre", "Gaël", 19, -500, 400, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_READY, 0, 10, 0, -1, -1, none, "", 0, 3, 0));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(35, "Fort-Écarlate avec un nom très long", "Eloïse", 40, 900, 900, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE, 0, 0, 0, -1, -1, none, "", 0, 1,
                              fr.kodistan.interregne.routes.AllianceRoad.WHY_NO_PATH));
                            fake.add(new fr.kodistan.interregne.network.DiplomacySyncPayload.Entry(36, "Rive-Lointaine", "Fenn", 12, 2900, 700, 1, 0,
                              fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE, 0, 0, 0, -1, -1, none, "", 0, 1,
                              fr.kodistan.interregne.routes.AllianceRoad.WHY_TOO_FAR));
                        }
                        fr.kodistan.interregne.client.hut.ClientDiplomacy.put(new fr.kodistan.interregne.network.DiplomacySyncPayload(colony.getID(), 6, 3, 20, 500L,
                          state.equals("todo-short") ? 120L : 1240L, 150L, 10, fake, 200L, HUB_INFLUENCE));
                        ColonyHubScreen.openDev(colony.getTownHall(), "diplomacy", 0);
                    }));
                }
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
        tools.put("permissions", () -> PermissionsScreen.open(view, null));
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

    /** The Empire's price curve as the server sends it: base stock 100, base sell price 10, elasticity 1, factor between 0.5 and 2. */
    private static RelaisStatePayload.Imperial imperial(final int state, final long treasury)
    {
        return new RelaisStatePayload.Imperial(400, treasury, 64, new int[] {140, 100, 60, 100, 100}, new double[] {100, 10, 1, 0.5, 2},
          List.of(new RelaisStatePayload.Dock(1L, 840, state), new RelaisStatePayload.Dock(2L, 1_920, RelaisStatePayload.Dock.CLOSED)));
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
        blocks.put("regionalbank", () -> ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
          new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, 2, 2_500, 25_000, true, true))));
        blocks.put("regionalbank-visitor", () -> ownBody(colony, "banque_regionale", null, b -> HutBodies.receive(
          new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, 2, 2_500, 25_000, false, false))));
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
        final int crates = Crate.values().length;
        blocks.put("market",() -> openMarket(5_600));
        blocks.put("market-poor", () -> MarketScreen.open(new OpenMarketPayload(NOWHERE, series(crates, 120, 35), series(crates, 80, 25),
          series(crates, 2, 0), new int[crates], 30)));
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
          new RelaisStatePayload.Row(1, cid, "Vielle Ville", 2, "Ville Neuve", 0, 40, 5, Contract.TRANSIT, 62, 2, 4),
          new RelaisStatePayload.Row(2, 3, "Marches de l'Ouest", cid, "Vielle Ville", 2, 25, 12, Contract.OFFER, 0, 0, 0),
          new RelaisStatePayload.Row(3, cid, "Vielle Ville", 3, "Marches de l'Ouest", 4, 8, 30, Contract.OFFER, 0, 3, 6));
        blocks.put("relais", () -> relais(colony, null, 2, 4, 5_000, "", partners, relaisRows, tiers, 0));
        blocks.put("relais-offre", () -> relais(colony, "offre", 2, 4, 5_000, "", partners, relaisRows, tiers, 0));
        blocks.put("relais-escorte", () -> relais(colony, "offre", 3, 6, 5_000, "", partners, relaisRows, tiers, 2));
        blocks.put("relais-escorte-chere", () -> relais(colony, "offre", 5, 10, 300, "", partners, relaisRows, tiers, 5));
        blocks.put("relais-empire-ferme", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.CLOSED, 5_000)));
        blocks.put("relais-empire-pauvre", () -> relais(colony, "empire", 2, 4, 120, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.CLOSED, 120)));
        blocks.put("relais-empire-ouvert", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.OPEN, 5_000)));
        blocks.put("relais-empire-chantier", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.BUILDING, 5_000)));
        blocks.put("relais-empire-echec", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.FAILED, 5_000)));
        blocks.put("relais-empire-loin", () -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, imperial(RelaisStatePayload.Dock.TOO_FAR, 5_000)));
        blocks.put("relais-empire-aucun",() -> relais(colony, "empire", 2, 4, 5_000, "", partners, relaisRows, tiers, 0, RelaisStatePayload.Imperial.NONE));
        blocks.put("relais-refus", () -> relais(colony, null, 1, 2, 20, "L'entrepôt n'a pas assez de caisses de bois.", List.of(), cid -> List.of(), tiers, 0));
        blocks.put("garnison", () -> ownBody(colony, "combatacademy", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 0, 3, 220, 5_000, 4, 7, 12, ""))));
        blocks.put("garnison-chere", () -> ownBody(colony, "combatacademy", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 0, 5, 550, 140, 9, 11, 16, ""))));
        blocks.put("garnison-pleine", () -> ownBody(colony, "archery", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 1, 2, 120, 5_000, 6, 12, 12,
            "Plus de place dans la garnison : construisez une tour de garde ou agrandissez la caserne."))));
        blocks.put("garnison-chantier", () -> ownBody(colony, "archery", null, b -> HutBodies.preview(
          new fr.kodistan.interregne.garrison.GarrisonStatePayload(b.getColony().getID(), 1, 0, 0, 5_000, 0, 0, 4, ""))));
        blocks.put("relais-chantier", () -> relais(colony, null, 0, 0, 0, "", List.of(), cid -> List.of(), tiers, 0));
        blocks.put("carte", () -> Minecraft.getInstance().setScreen(KingdomMapScreen.preview(fakeMap(), fakeRoads())));
        blocks.put("carte-vide", () -> Minecraft.getInstance().setScreen(KingdomMapScreen.preview(new MapStatePayload(List.of(), List.of()), List.of())));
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
          p.assaults(), p.sent(), p.lost(), p.destroyed(), p.loot(), p.fallen(), p.tribute(), p.influence(), p.shieldTicks(), 14, 5);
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
        // The winner is always the attacker: sent / lost are its troops, destroyed / loot / fallen the loser's losses
        if (outcome == fr.kodistan.interregne.network.WarRecapPayload.BREAK)
        {
            return new fr.kodistan.interregne.network.WarRecapPayload(victory, outcome, "Hautebrume-sur-Loire", "Valdorée", red, blue,
              0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        final boolean capitulation = outcome == fr.kodistan.interregne.network.WarRecapPayload.CAPITULATION
                                       || outcome == fr.kodistan.interregne.network.WarRecapPayload.REDDITION;
        return new fr.kodistan.interregne.network.WarRecapPayload(victory, outcome, "Hautebrume-sur-Loire", "Valdorée", red, blue,
          20L * 60 * 72, capitulation ? 2 : 4, 38, 11, capitulation ? 3 : 7, 18_450, 9, capitulation ? 25_000 : 0,
          120, 20L * 60 * 60 * 2);
    }

    private static MapStatePayload fakeMap()
    {
        return new MapStatePayload(List.of(
          new MapStatePayload.Colony(1, "Vielle Ville", 0, 0), new MapStatePayload.Colony(2, "Ville Neuve", 600, 120),
          new MapStatePayload.Colony(3, "Marches de l'Ouest", -420, 380), new MapStatePayload.Colony(4, "Val-de-Loire", 180, -520)),
          List.of(new MapStatePayload.Caravan(1, 1, 2, "Vielle Ville → Ville Neuve : 40 × caisse de bois", 270, 55, -75, 45, 2, false),
            new MapStatePayload.Caravan(2, 3, 1, "Marches de l'Ouest → Vielle Ville : 25 × caisse de pierre", -250, 230, 140, 40, 0, false),
            new MapStatePayload.Caravan(3, 4, 1, "Val-de-Loire → Vielle Ville : 8 × caisse de minerai", 90, -260, 10, 50, 3, true)));
    }

    /** Straight roads from the first colony to each of the others, a cell per block. */
    private static List<int[]> fakeRoads()
    {
        final List<int[]> cells = new ArrayList<>();
        final int[][] ends = {{600, 120, 2}, {-420, 380, 3}, {180, -520, 4}};
        for (final int[] end : ends)
        {
            final int length = (int) Math.round(Math.hypot(end[0], end[1]));
            for (int i = 0; i <= length; i++)
            {
                cells.add(new int[] {Math.round((float) end[0] * i / length), Math.round((float) end[1] * i / length), 1, end[2]});
            }
        }
        return cells;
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

    // --- Tutorial (chantier tutoriel-1) ---

    private static final Set<String> ALL_SEEN = Set.copyOf(FirstOpen.ALL);

    /**
     * {@code tuto[:<guide>[:<sous-étape>]]}: the tutorial's overlay on each guided screen, the HUD card, the end bubble, the
     * world arrows. Each target forces the client's tutorial state ({@link TutoState}), opens its screen with the fake data
     * of the other targets, then reaches its sub-step the way a player would (clicking the lit target of each sub-step
     * before it). {@code tuto-premiere-2e}, {@code tuto-fleche-dessus} and {@code tuto-fleche-bord} are also in
     * {@code tuto}. The Mine's targets need a mine: {@code commands=playtest hutte {colony} mine 1}.
     */
    private static void tuto(final List<Target> targets, final String arg, final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Parcours.Etape build = absentBuildingStep(colony);
        final String building = build.building();
        final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(building));
        final CatalogueIndex.Need other = need == CatalogueIndex.Need.FUNDAMENTALS ? CatalogueIndex.Need.FOOD : CatalogueIndex.Need.FUNDAMENTALS;
        final Runnable catalogueOther = () -> CatalogueScreen.openForUiShot(mc.player.blockPosition(), other);
        final Runnable catalogue = () -> CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        final Runnable hub = () -> ColonyHubScreen.openDev(colony.getTownHall(), "overview", 0);
        final Supplier<TutorialSyncPayload> atBuild = at(colony, build.id(), false);
        final String serverPlace = "envoie la pose au serveur";
        final List<Object[]> all = new ArrayList<>();

        // The course's catalogue, on a building the colony does not have yet (else the step's site is found and no guide shows)
        all.add(entry("catalogue", "categorie", 60, catalogueOther, tutoSpec(atBuild, lit(Anchors.category(need.name())), "catégorie " + need.name())));
        all.add(entry("catalogue", "carte", 60, catalogueOther, tutoSpec(atBuild, lit(Anchors.card(building)), "carte " + building)));
        all.add(entry("catalogue", "placer", 60, catalogueOther, tutoSpec(atBuild, lit(Anchors.CATALOGUE_PLACE), "Placer")));
        all.add(entry("construction", "poser", 60, catalogueOther, new Tuto(atBuild, bubbleOn(BuildModeScreen.class), "poser au sol", List.of(), Expect.BUBBLE, null, false)));
        all.add(entry("construction", "valider", 60, catalogueOther, new Tuto(atBuild, lit(Anchors.BUILD_CONFIRM), "Valider la construction", List.of(), Expect.SPOT, serverPlace, false)));
        all.add(entry("culture", "choix", 0, () -> CropChoiceScreen.openForFarm(new OpenFarmCropPayload(NOWHERE, "tomate", false)),
          new Tuto(at(colony, Parcours.FERME, false), lit(Anchors.FARM_CROP), "première culture", List.of(), Expect.SPOT, "envoie le choix de culture au serveur", false)));

        // The hub during the founding (town hall site): the course guides nothing there until the site ends (Duncan's point 4),
        // then at its own step
        all.add(entry("hub", "fondation", 0, () -> {
            foundingSite(colony);
            hub.run();
        }, new Tuto(at(colony, Parcours.HOTEL_DE_VILLE, false), null, "aucun guide pendant le chantier de fondation", List.of(), Expect.NONE, null, false)));
        all.add(entry("hub", "batiments", 0, hub, tutoSpec(at(colony, Parcours.HUB, false), lit(Anchors.hubPage("buildings")), "Bâtiments")));
        all.add(entry("hub", "intendance", 0, hub, tutoSpec(at(colony, Parcours.HUB, false), lit(Anchors.hubPage("intendance")), "Intendance")));
        all.add(entry("page", "tutoriel", 0, () -> TutorialScreen.open(colony.getTownHall(), null),
          new Tuto(at(colony, Parcours.BANQUE, false), null, "page Tutoriel", List.of(), Expect.NONE, null, false)));

        // Dépôt and Mine, with the fake data of block:comptoir and block:mine
        final Runnable depot = () -> depot(colony, null, "bois", 2, 30, OpenComptoirPayload.WAREHOUSE_READY, 200, 450, new int[Crate.values().length], false);
        all.add(entry("depot", "recolter", 0, depot, tutoSpec(at(colony, Parcours.RECOLTE, false), lit(Anchors.DEPOT_HARVEST), "Récolter")));
        all.add(entry("depot", "lecture", 0, depot, tutoSpec(at(colony, Parcours.RECOLTE, true), lit(Anchors.DEPOT_HARVEST), "Récolter (2e joueur)")));
        final Runnable mine = () -> ownBody(colony, "mine_couronnes", null, b -> mine(b, 640, 2_000, 200, 1.0, true, true));
        final Runnable mineResult = () -> ownBody(colony, "mine_couronnes", null, b -> {
            mine(b, 1_640, 2_000, 200, 1.0, true, true);
            HutBodies.previewFilons(b, fr.kodistan.interregne.client.hut.filons.FilonsGame.State.DONE, 1, 6, 10, false, false);
        });
        all.add(entry("mine", "jouer", 0, mine, new Tuto(at(colony, Parcours.FILONS, false), lit(Anchors.MINE_PLAY), "Ramasser", List.of(), Expect.SPOT,
          fr.kodistan.interregne.client.hut.filons.FilonsSettings.aims() ? "lancerait le jeu en capturant la souris (réglage de visée)" : null, false)));
        all.add(entry("mine", "encaisser", 0, mineResult, new Tuto(at(colony, Parcours.FILONS, false), lit(Anchors.MINE_CASH), "Encaisser", List.of(), Expect.SPOT,
          "encaisse la mine côté serveur", false)));

        // First-open tutorials, outside the course (the course done): the same walks as the course's (Walks), explanations
        // passed by « Suivant », sought by their lit zone rather than their rank
        final String[][] catalogueSections = {
          {"style", Anchors.CATALOGUE_STYLE}, {"categories", Anchors.CATALOGUE_CATEGORIES}, {"liste", Anchors.CATALOGUE_LIST},
          {"description", Anchors.CATALOGUE_DESCRIPTION}, {"prix", Anchors.CATALOGUE_PRICE}, {"placer", Anchors.CATALOGUE_PLACE}};
        for (final String[] section : catalogueSections)
        {
            all.add(entry("premiere-catalogue", section[0], 60, catalogue, tutoSpec(firstOpen(colony, FirstOpen.CATALOGUE), explained(section[1]), section[1])));
        }
        // The build mode's own first-open walk, reached by Placer on a catalogue whose walk is seen (a card is chosen outside
        // the course)
        all.add(entry("premiere-construction", "vue", 60, catalogue, new Tuto(firstOpen(colony, FirstOpen.CONSTRUCTION),
          s -> s.anchor() == null && s.text().startsWith("Le mode construction"), "mode construction, vue d'en haut",
          List.of(new Setup(40, () -> clickAnchor(Anchors.CATALOGUE_PLACE))), Expect.BUBBLE, null, false)));
        final String[][] hubZones = {
          {"tresor", Anchors.HUB_TREASURY}, {"batiments", Anchors.hubPage("buildings")}, {"intendance", Anchors.hubPage("intendance")},
          {"outils", Anchors.HUB_TOOLS}, {"aregler", Anchors.HUB_SETTLE}};
        for (final String[] zone : hubZones)
        {
            all.add(entry("premiere-hub", zone[0], 0, hub, tutoSpec(firstOpen(colony, FirstOpen.HUB), explained(zone[1]), zone[1])));
        }
        all.add(entry("hdv", "acheter", 0, () -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot("hdv-achat", false, false),
          tutoSpec(firstOpen(colony, FirstOpen.HDV), index(0), "bouton d'achat")));
        all.add(entry("hdv", "vendre", 0, () -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot("hdv-achat", false, false),
          tutoSpec(firstOpen(colony, FirstOpen.HDV), index(1), "onglet Vendre à l'Empire")));
        all.add(entry("hdv", "liste", 0, () -> fr.kodistan.interregne.client.cite.ServiceScreen.openForUiShot("hdv-achat", false, false),
          new Tuto(firstOpen(colony, FirstOpen.HDV), index(2), "liste de vente", List.of(), Expect.BUBBLE, null, false)));
        all.add(entry("boutique", "acheter", 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(false),
          tutoSpec(firstOpen(colony, FirstOpen.BOUTIQUE), index(0), "bouton d'achat")));
        all.add(entry("boutique", "categorie", 0, () -> fr.kodistan.interregne.client.cite.ShopScreen.openForUiShot(false),
          tutoSpec(firstOpen(colony, FirstOpen.BOUTIQUE), index(1), "Revendre")));
        all.add(entry("arbre", "onglets", 40, UiScenarios::openSkillTree, tutoSpec(firstOpen(colony, FirstOpen.ARBRE), lit(Anchors.SKILLS_TABS), "onglets")));
        all.add(entry("arbre", "classes", 40, UiScenarios::openSkillTree,
          new Tuto(firstOpen(colony, FirstOpen.ARBRE), s -> s.anchor() == null && s.text().contains("racine"), "les classes", List.of(), Expect.BUBBLE, null, false)));
        all.add(entry("arbre", "points", 40, UiScenarios::openSkillTree, tutoSpec(firstOpen(colony, FirstOpen.ARBRE), lit(Anchors.SKILLS_POINTS), "points et XP")));

        // Outside screens
        all.add(entry("carte-hud", "etape", 10, () -> mc.setScreen(null), new Tuto(atBuild, null, "carte d'étape", List.of(), Expect.CARD, null, false)));
        // The end: a bubble with « Suivant » on the hub the player opens himself (Guides.courseGuide, step « fin »), no longer a
        // bubble on the HUD that goes away by itself. Its « Suivant » ends the guide; the « fin lue » it sends is held back
        // (TutoState), so the test world's player stays at this step
        all.add(entry("fin", "bulle", 0, hub, new Tuto(at(colony, Parcours.FIN, false),
          s -> s.anchor() == null && s.explain() && s.segment().equals("fin"), "bulle de fin avec « Suivant »", List.of(), Expect.BUBBLE, null, false)));
        // The catalogue opened a second time, once its first-open tutorial was left: no guide
        final Set<String> unseen = new HashSet<>(ALL_SEEN);
        unseen.remove(FirstOpen.CATALOGUE);
        all.add(entry("premiere-2e", "", 60, catalogue, new Tuto(() -> courseDone(colony, unseen), null, "2e ouverture", List.of(
          new Setup(10, () -> mc.setScreen(null)),
          new Setup(70, catalogue)), Expect.NONE, null, false)));
        // The world arrows of step 5 (the Dépôt): facing it, then turned away
        all.add(entry("fleche-dessus", "", 40, () -> face(false), new Tuto(at(colony, Parcours.RECOLTE, false), null, "flèche au-dessus", List.of(), Expect.ARROW_IN, null, false)));
        all.add(entry("fleche-bord", "", 40, () -> face(true), new Tuto(at(colony, Parcours.RECOLTE, false), null, "flèche de bord", List.of(), Expect.ARROW_OUT, null, false)));

        // The targets of the tutoriel-1b tasks, one class each (conception 6)
        final TutoTargets mine1b = new TutoTargets(all, colony);
        fr.kodistan.interregne.client.dev.tuto.PoseShots.add(mine1b);
        fr.kodistan.interregne.client.dev.tuto.HubShots.add(mine1b);
        fr.kodistan.interregne.client.dev.tuto.BatimentShots.add(mine1b);
        fr.kodistan.interregne.client.dev.tuto.ArbreShots.add(mine1b);
        fr.kodistan.interregne.client.dev.tuto.FlecheShots.add(mine1b);
        fr.kodistan.interregne.client.dev.tuto.PorteShots.add(mine1b);

        final String[] wanted = arg.isEmpty() || arg.equals("all") ? new String[0] : arg.split(":");
        for (final Object[] e : all)
        {
            final String guide = (String) e[0];
            final String step = (String) e[1];
            if (wanted.length > 0 && (!wanted[0].equals(guide) || wanted.length > 1 && !wanted[1].equals(step)))
            {
                continue;
            }
            targets.add((Target) e[2]);
        }
        if (wanted.length > 0 && targets.isEmpty())
        {
            throw new IllegalArgumentException("Unknown tuto target " + arg);
        }
    }

    /**
     * Where a {@code client/dev/tuto/*Shots} class adds its {@code tuto} targets: each is named
     * {@code tuto-<guide>-<sub-step>} and picked by {@code screen=tuto:<guide>[:<sub-step>]}, like the targets above.
     */
    public static final class TutoTargets
    {
        private final List<Object[]> all;
        private final IColonyView colony;

        TutoTargets(final List<Object[]> all, final IColonyView colony)
        {
            this.all = all;
            this.colony = colony;
        }

        /** The real colony of the test world. */
        public IColonyView colony()
        {
            return colony;
        }

        /**
         * Adds a target.
         *
         * @param settle extra ticks before the target is sought (the catalogue needs 60 to load)
         * @param open   opens its screen (or closes it, for what is drawn over the world)
         */
        public void add(final String guide, final String step, final int settle, final Runnable open, final Tuto tuto)
        {
            all.add(entry(guide, step, settle, open, tuto));
        }
    }

    private static Object[] entry(final String guide, final String step, final int settle, final Runnable open, final Tuto tuto)
    {
        return new Object[] {guide, step, new Target("tuto-" + guide + (step.isEmpty() ? "" : "-" + step), settle, open, null, tuto)};
    }

    /** An action or reading sub-step with a lit target, clicked (or hovered) after the capture. */
    public static Tuto tutoSpec(final Supplier<TutorialSyncPayload> state, final Predicate<Guides.Shown> goal, final String goalName)
    {
        return new Tuto(state, goal, goalName, List.of(), Expect.SPOT, null, false);
    }

    public static Predicate<Guides.Shown> lit(final String anchor)
    {
        return s -> anchor.equals(s.anchor());
    }

    /** An explanation (passed by « Suivant ») with this zone lit. */
    public static Predicate<Guides.Shown> explained(final String anchor)
    {
        return s -> s.explain() && anchor.equals(s.anchor());
    }

    /**
     * Clicks the middle of a zone of the open screen, as a player would, when no guide lights it.
     */
    private static void clickAnchor(final String anchor)
    {
        final net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().screen;
        final Anchors.Rect rect = Anchors.get(anchor);
        if (screen == null || rect == null)
        {
            fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiScenarios : cible {} absente sur {}", anchor,
              screen == null ? "aucun écran" : screen.getClass().getSimpleName());
            return;
        }
        SimulatedMouse.click(screen, rect.centerX(), rect.centerY());
    }

    public static Predicate<Guides.Shown> index(final int index)
    {
        return s -> s.index() == index;
    }

    public static Predicate<Guides.Shown> bubbleOn(final Class<?> screen)
    {
        return s -> s.anchor() == null && screen.isInstance(Minecraft.getInstance().screen);
    }

    /**
     * Undoes {@link #foundingSite}: the town hall's real level and work order, and its site bar gone. Null when nothing is
     * faked.
     */
    @Nullable
    private static Runnable undoFoundingSite;
    private static boolean undoOnClose;

    /**
     * The colony as the founding leaves it: its town hall placed at level 0 with its site to level 1 running, and the
     * site's bar the server shows the player standing beside it. The town hall's view is changed in place (the hub reads
     * it again every tick) and put back as soon as the hub closes, or at the next tutorial target.
     */
    private static void foundingSite(final IColonyView colony)
    {
        undoFoundingSite();
        final IBuildingView townHall = colony.getTownHall();
        if (!(townHall instanceof com.minecolonies.core.colony.buildings.views.AbstractBuildingView view))
        {
            return;
        }
        try
        {
            final java.lang.reflect.Field level = com.minecolonies.core.colony.buildings.views.AbstractBuildingView.class.getDeclaredField("buildingLevel");
            final java.lang.reflect.Field order = com.minecolonies.core.colony.buildings.views.AbstractBuildingView.class.getDeclaredField("workOrderLevel");
            level.setAccessible(true);
            order.setAccessible(true);
            final int savedLevel = level.getInt(view);
            final int savedOrder = order.getInt(view);
            level.setInt(view, 0);
            order.setInt(view, 1);
            final Map<java.util.UUID, net.minecraft.client.gui.components.LerpingBossEvent> bars =
              ((fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor) Minecraft.getInstance().gui.getBossOverlay()).interregne$events();
            final java.util.UUID id = java.util.UUID.randomUUID();
            // As ConstructionSite names it; a third of the way, so the bar and the time left both show
            bars.put(id, new net.minecraft.client.gui.components.LerpingBossEvent(id, Component.literal("⚒ Hôtel de ville · niveau 1"), 0.35F,
              net.minecraft.world.BossEvent.BossBarColor.WHITE, net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS, false, false, false));
            undoFoundingSite = () -> {
                bars.remove(id);
                try
                {
                    level.setInt(view, savedLevel);
                    order.setInt(view, savedOrder);
                }
                catch (final IllegalAccessException e)
                {
                    throw new IllegalStateException("town hall site: " + e);
                }
            };
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("town hall site: " + e);
        }
        if (!undoOnClose)
        {
            undoOnClose = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((final net.neoforged.neoforge.client.event.ScreenEvent.Closing event) -> {
                if (event.getScreen() instanceof ColonyHubScreen)
                {
                    undoFoundingSite();
                }
            });
        }
    }

    private static void undoFoundingSite()
    {
        if (undoFoundingSite != null)
        {
            final Runnable undo = undoFoundingSite;
            undoFoundingSite = null;
            undo.run();
        }
    }

    /**
     * The first building step of the course whose building the colony has none of: its catalogue guide shows (with one
     * already there, the step reads as a site under way and has no guide). The Poulailler when every one is there.
     */
    private static Parcours.Etape absentBuildingStep(final IColonyView colony)
    {
        final Set<String> present = firstOfEachType(colony).keySet();
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            if (etape.kind() == Parcours.Kind.BUILDING && etape.building() != null && !"townhall".equals(etape.building()) && !present.contains(etape.building()))
            {
                return etape;
            }
        }
        return Parcours.byId(Parcours.POULAILLER);
    }

    /**
     * The state of a player of this colony standing at {@code stepId}: every step before it done (objective and visit), and
     * this step's objective too when {@code objectiveDone} (a 2nd player, for whom only the visit is left).
     */
    public static Supplier<TutorialSyncPayload> at(final IColonyView colony, final String stepId, final boolean objectiveDone)
    {
        return () -> {
            final Set<String> objectifs = new HashSet<>();
            final Set<String> visites = new HashSet<>();
            for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
            {
                if (etape.id().equals(stepId))
                {
                    if (objectiveDone && etape.hasObjective())
                    {
                        objectifs.add(etape.id());
                    }
                    break;
                }
                if (etape.hasObjective())
                {
                    objectifs.add(etape.id());
                }
                if (etape.visit())
                {
                    visites.add(etape.id());
                }
            }
            return new TutorialSyncPayload(key(colony), true, false, objectifs, visites, ALL_SEEN, List.of(), 0);
        };
    }

    /**
     * The course done, every first-open tutorial seen but {@code id}: that one starts at the screen's first opening.
     */
    public static Supplier<TutorialSyncPayload> firstOpen(final IColonyView colony, final String id)
    {
        final Set<String> vus = new HashSet<>(ALL_SEEN);
        vus.remove(id);
        return () -> courseDone(colony, vus);
    }

    private static TutorialSyncPayload courseDone(final IColonyView colony, final Set<String> vus)
    {
        final Set<String> objectifs = new HashSet<>();
        final Set<String> visites = new HashSet<>();
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            if (etape.hasObjective())
            {
                objectifs.add(etape.id());
            }
            if (etape.visit())
            {
                visites.add(etape.id());
            }
        }
        return new TutorialSyncPayload(key(colony), true, false, objectifs, visites, vus, List.of(), 0);
    }

    private static String key(final IColonyView colony)
    {
        return RegionalTreasury.keyOf(colony.getDimension(), colony.getID());
    }

    /**
     * Opens Puffish Skills' tree as its key does, by reflection (not a compile dependency).
     */
    private static void openSkillTree()
    {
        try
        {
            final Class<?> mod = Class.forName("net.puffish.skillsmod.client.SkillsClientMod");
            final Object instance = mod.getMethod("getInstance").invoke(null);
            mod.getMethod("openScreen", Optional.class).invoke(instance, Optional.empty());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Puffish Skills' tree cannot be opened: " + e);
        }
    }

    /**
     * No screen, the player facing the step's world target ({@link Guides#worldTarget}), or turned right away from it.
     */
    private static void face(final boolean away)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        final BlockPos target = Guides.worldTarget();
        if (target == null || mc.player == null)
        {
            return;
        }
        TutoState.keepRotation();
        // The player's own view, as a player in the world has it
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        final net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
        final net.minecraft.world.phys.Vec3 tip = WorldArrows.arrowPoint(target);
        // Aimed between the hut and the arrow's tip, so both show
        final double dx = tip.x - eye.x;
        final double dy = (tip.y + target.getY()) / 2.0 - eye.y;
        final double dz = tip.z - eye.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        final float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        if (away)
        {
            yaw += 180f;
        }
        mc.player.setYRot(yaw);
        mc.player.setXRot(away ? 0f : pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = mc.player.getXRot();
        mc.player.setYHeadRot(yaw);
    }

    /**
     * The client's tutorial while UiShot runs. Ordinary captures suspend it ({@link ClientTutorial#setSuspended}); a
     * {@code tuto*} capture forces a state, cut off from the server's syncs, and nothing it does reaches the server: the
     * visits and « vu » the guides send are taken as already sent ({@code ClientTutorial.sent}), so a capture never moves
     * the test world's player on. Everything is put back by {@link #release}.
     */
    static final class TutoState
    {
        @Nullable
        private static java.util.function.Consumer<TutorialSyncPayload> savedSink;
        private static boolean forced;
        @Nullable
        private static float[] rotation;
        @Nullable
        private static net.minecraft.client.CameraType cameraType;

        private TutoState()
        {
        }

        /**
         * Forces this state on the client, from scratch: no guide memory, no signal, nothing « seen here ».
         */
        static void force(final TutorialSyncPayload state)
        {
            undoFoundingSite();
            if (!forced)
            {
                forced = true;
                savedSink = TutorialSyncPayload.clientSink;
                // The server's syncs keep arriving (lastReceived still records them): they must not undo the forced state
                TutorialSyncPayload.clientSink = p -> {
                };
            }
            ClientTutorial.setSuspended(false);
            forget();
            Signals.clear();
            ClientTutorial.apply(state);
            final Map<String, Long> sent = field("sent");
            for (final Parcours.Etape etape : Parcours.steps())
            {
                sent.put("visit:" + etape.id(), Long.MAX_VALUE);
            }
            for (final String id : FirstOpen.ALL)
            {
                sent.put("seen:" + id, Long.MAX_VALUE);
            }
            sent.put("fin", Long.MAX_VALUE);
        }

        /**
         * The player's rotation before an arrow target turned him: put back by {@link #release}.
         */
        static void keepRotation()
        {
            final Minecraft mc = Minecraft.getInstance();
            if (rotation == null && mc.player != null)
            {
                rotation = new float[] {mc.player.getYRot(), mc.player.getXRot()};
                cameraType = mc.options.getCameraType();
            }
        }

        /**
         * The server's state back, and the client's sync with it.
         */
        static void release()
        {
            undoFoundingSite();
            if (forced)
            {
                forced = false;
                TutorialSyncPayload.clientSink = savedSink != null ? savedSink : ClientTutorial::apply;
                forget();
                Signals.clear();
                ClientTutorial.apply(TutorialSyncPayload.lastReceived);
            }
            final Minecraft mc = Minecraft.getInstance();
            if (rotation != null && mc.player != null)
            {
                mc.player.setYRot(rotation[0]);
                mc.player.setXRot(rotation[1]);
                mc.player.yRotO = rotation[0];
                mc.player.xRotO = rotation[1];
            }
            if (cameraType != null)
            {
                mc.options.setCameraType(cameraType);
            }
            rotation = null;
            cameraType = null;
        }

        private static void forget()
        {
            final Map<String, Long> sent = field("sent");
            sent.clear();
            final Set<String> seenLocally = field("seenLocally");
            seenLocally.clear();
            try
            {
                final java.lang.reflect.Method reset = Guides.class.getDeclaredMethod("reset");
                reset.setAccessible(true);
                reset.invoke(null);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException("Guides.reset: " + e);
            }
        }

        @SuppressWarnings("unchecked")
        private static <T> T field(final String name)
        {
            try
            {
                final java.lang.reflect.Field field = ClientTutorial.class.getDeclaredField(name);
                field.setAccessible(true);
                return (T) field.get(null);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException("ClientTutorial." + name + ": " + e);
            }
        }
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
    private static void survival(final Minecraft mc)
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
    static void protectPlayer()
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
    private static void remember(final net.minecraft.server.level.ServerPlayer player)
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
        return Arrays.toString(new String[] {"hub:<page|all>", "hubtool:<tool|all>", "building:<type|all>", "citizen:<n>", "hud", "hud-war", "hud-caisses", "block:<name|all> (dont relais, relais-escorte, carte)", "catalogue", "tuto[:<guide>[:<sous-étape>]]", "creatif[:<onglet>]", "boutique[:<vendeur>] (-riche, -categorie, -revente, -fiche, -rachat ; palefrenier : -chevaux, -parade, -objets)", "services (hdv-achat, hdv-vente, -riche, -fiche, -rachat)", "casino", "inventaire", "conteneur"});
    }
}
