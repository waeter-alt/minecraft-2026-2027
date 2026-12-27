package fr.kodistan.interregne.client;

import com.ldtteam.blockui.Color;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.DropDownList;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.WindowBuildBuilding;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import fr.kodistan.interregne.colony.TownHallCap;
import fr.kodistan.interregne.region.CrateRequirements;
import org.jetbrains.annotations.Nullable;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.Wallet;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import fr.kodistan.interregne.colony.Yields;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.util.constant.WindowConstants.*;

/**
 * The hut's build window lists the materials a builder would need. With instant building that list is wrong:
 * show the construction price instead, put it on the buttons, and disable what the player cannot afford.
 * Lives outside the mixin package because mixin packages may not hold classes referenced at runtime.
 */
public final class BuildWindowPricing
{
    private static final int WHITE = Color.getByName("white", 0);
    private static final int RED   = Color.getByName("red", 0);
    /** Written out: Structurize's colours have no « gold », and the default was black on this dark window. */
    private static final int GOLD  = 0xFFFFAA00;
    private static final int AQUA  = Color.getByName("aqua", 0);

    /**
     * Amount of an information row: no price, no icon.
     */
    private static final int INFO = -1;

    /**
     * Amount of a red warning row: no price, no icon.
     */
    private static final int WARNING = -2;

    /** A double click must not confirm what it has just asked. */
    private static final long DELAI_CONFIRMATION_MS = 400;

    /** The window whose « Démolir » was clicked once: the next click tears the building down. */
    @Nullable
    private static WindowBuildBuilding demolitionDemandee;
    private static long demandeeA;

    /**
     * « Démolir » was clicked: true once it may go, on the second click.
     */
    public static boolean confirmeDemolition(final WindowBuildBuilding window, final IBuildingView building)
    {
        final long now = net.minecraft.Util.getMillis();
        if (window == demolitionDemandee)
        {
            if (now - demandeeA < DELAI_CONFIRMATION_MS)
            {
                return false;
            }
            demolitionDemandee = null;
            return true;
        }
        demolitionDemandee = window;
        demandeeA = now;
        apply(window, building);
        return false;
    }

    /**
     * One line of the price list.
     */
    private record PriceRow(Component label, int amount, boolean affordable, ItemStack icon)
    {
        PriceRow(final Component label, final int amount, final boolean affordable)
        {
            this(label, amount, affordable, ItemStack.EMPTY);
        }
    }

    private BuildWindowPricing()
    {
    }

    /**
     * Server configs only exist on the client while connected; fall back to MineColonies' own window otherwise.
     */
    public static boolean enabled()
    {
        try
        {
            return Config.INSTANT_BUILD.get() && Minecraft.getInstance().player != null;
        }
        catch (final IllegalStateException e)
        {
            return false;
        }
    }

    public static void apply(final WindowBuildBuilding window, final IBuildingView building)
    {
        final Player player = Minecraft.getInstance().player;
        final Item payment = BuildCosts.paymentItem();
        final boolean free = player.isCreative();
        final long carried = Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
        // Regional treasury: constructions are paid from it first, so it counts towards what the player can afford
        final long treasury = ClientTreasury.of(building.getColony());
        final long owned = carried + treasury;
        final List<PriceRow> rows = new ArrayList<>();

        // No builders any more: the builder picker is meaningless
        window.findPaneOfTypeByID(DROPDOWN_BUILDER_ID, DropDownList.class).hide();
        // The town has one style: this picker only ever held the building's own, by its English name
        window.findPaneOfTypeByID("previousStyle", Button.class).hide();
        window.findPaneOfTypeByID("style", DropDownList.class).hide();
        window.findPaneOfTypeByID("nextStyle", Button.class).hide();
        // No hut blocks any more either: picking the hut back up as a block is meaningless
        window.findPaneOfTypeByID(BUTTON_PICKUP_BUILDING, Button.class).hide();

        final Button build = window.findPaneOfTypeByID(BUTTON_BUILD, Button.class);
        if (build.isVisible())
        {
            final int level = building.getBuildingLevel();
            final boolean repair = level == building.getBuildingMaxLevel();
            final int cost = repair ? BuildCosts.forRepair() : BuildCosts.forLevel(building.getBuildingType().getRegistryName().getPath(), level + 1);
            final String action = repair ? "Réparer" : level == 0 ? "Construire" : "Améliorer";
            // Sped up like the server's site while it is one of the tutorial's objectives
            final int seconds = repair ? BuildCosts.secondsForFlat()
              : TutorialSpeed.apply(BuildCosts.secondsForLevel(level + 1), ClientTutorial.isAccelerated(building.getBuildingType().getRegistryName().getPath(), level + 1));
            final String text = repair ? "Réparer"
                                  : level == 0 ? "Construire (niveau 1)"
                                      : "Améliorer au niveau " + (level + 1);
            final Component label = Component.literal(text + " · " + BuildCosts.formatSeconds(seconds));
            priceButton(build, action, cost, free, owned);
            rows.add(new PriceRow(label, cost, free || owned >= cost));
            final ITownHallView townHall = building.getColony().getTownHall();
            final boolean outside = !(building instanceof ITownHallView) && !building.getColony().isCoordInColony(Minecraft.getInstance().level, building.getPosition());
            final String refusal = outside ? TownHallCap.OUTSIDE : repair ? null
              : TownHallCap.refusal(building instanceof ITownHallView, level + 1, townHall == null ? 0 : townHall.getBuildingLevel());
            if (refusal != null)
            {
                build.setText(Component.literal(outside ? "Hors de la ville" : "Hôtel de ville niv. " + (level + 1) + " requis"));
                build.setEnabled(false);
                if (!outside)
                {
                    rows.add(0, new PriceRow(Component.literal(refusal), INFO, false));
                }
            }
        }

        // Regional crates the next level needs (red: not enough on the player)
        CrateRows.forBuilding(building, build.isVisible()).forEach(c -> rows.add(new PriceRow(c.label(), c.count(), c.available(), c.icon())));

        final Button repairButton = window.findPaneOfTypeByID(BUTTON_REPAIR, Button.class);
        if (repairButton.isVisible())
        {
            final int cost = BuildCosts.forRepair();
            final String action = building.isDeconstructed() ? "Reconstruire" : "Réparer";
            priceButton(repairButton, action, cost, free, owned);
            rows.add(new PriceRow(Component.literal(action + " · " + BuildCosts.formatSeconds(BuildCosts.secondsForFlat())), cost, free || owned >= cost));
        }

        final Button demolish = window.findPaneOfTypeByID(BUTTON_DECONSTRUCT_BUILDING, Button.class);
        if (building instanceof ITownHallView)
        {
            demolish.hide();
        }
        if (demolish.isVisible())
        {
            final int cost = Config.DEMOLITION_COST.get();
            final boolean confirm = window == demolitionDemandee;
            priceButton(demolish, confirm ? "Confirmer" : "Démolir", cost, free, owned);
            if (confirm)
            {
                // The question alone with its price: nothing to scroll, so it cannot be out of sight under « Confirmer »
                rows.clear();
                rows.add(new PriceRow(Component.literal("Démolir ce bâtiment ? Rien n'est remboursé."), WARNING, false));
            }
            rows.add(new PriceRow(Component.literal("Démolir · " + BuildCosts.formatSeconds(Config.DEMOLITION_SECONDS.get())), cost, free || owned >= cost));
        }

        if (window != demolitionDemandee)
        {
            addProductionRows(rows, building);
        }

        rows.add(new PriceRow(Component.literal("Trésor"), (int) Math.min(Integer.MAX_VALUE, treasury), true));
        rows.add(new PriceRow(free ? Component.literal("Mode créatif : gratuit") : Component.literal("Couronnes sur toi"), (int) Math.min(Integer.MAX_VALUE, carried), true));

        showRows(window, rows, payment);
        if (window == demolitionDemandee)
        {
            window.findPaneOfTypeByID(LIST_RESOURCES, ScrollingList.class).setScrollY(0);
        }
    }

    /**
     * The decoration build window: its price by size instead of the builder's material list.
     */
    public static void applyDecoration(final BOWindow window, final long blocks, @Nullable final IColonyView colony)
    {
        final Player player = Minecraft.getInstance().player;
        final boolean free = player.isCreative();
        final long carried = Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
        final long treasury = ClientTreasury.of(colony);
        final long owned = carried + treasury;
        final int cost = BuildCosts.forDecoration(blocks);
        final List<PriceRow> rows = new ArrayList<>();

        final DropDownList builders = window.findPaneOfTypeByID(DROPDOWN_BUILDER_ID, DropDownList.class);
        if (builders != null)
        {
            builders.hide();
        }
        final Button build = window.findPaneOfTypeByID(BUTTON_BUILD, Button.class);
        if (build != null)
        {
            priceButton(build, "Construire", cost, free, owned);
        }
        rows.add(new PriceRow(Component.literal("Décoration · " + BuildCosts.formatSeconds(BuildCosts.secondsForFlat())), cost, free || owned >= cost));
        CrateRows.forCrates(CrateRequirements.forDecoration(blocks)).forEach(c -> rows.add(new PriceRow(c.label(), c.count(), c.available(), c.icon())));
        rows.add(new PriceRow(Component.literal("Trésor"), (int) Math.min(Integer.MAX_VALUE, treasury), true));
        rows.add(new PriceRow(free ? Component.literal("Mode créatif : gratuit") : Component.literal("Couronnes sur toi"), (int) Math.min(Integer.MAX_VALUE, carried), true));
        showRows(window, rows, BuildCosts.paymentItem());
    }

    private static void showRows(final BOWindow window, final List<PriceRow> rows, final Item payment)
    {
        final ScrollingList list = window.findPaneOfTypeByID(LIST_RESOURCES, ScrollingList.class);
        list.enable();
        list.show();
        list.setDataProvider(new ScrollingList.DataProvider()
        {
            @Override
            public int getElementCount()
            {
                return rows.size();
            }

            @Override
            public void updateElement(final int index, @NotNull final Pane rowPane)
            {
                final PriceRow row = rows.get(index);
                final boolean last = index == rows.size() - 1;
                final Text name = rowPane.findPaneOfTypeByID(RESOURCE_NAME, Text.class);
                final Text quantity = rowPane.findPaneOfTypeByID(RESOURCE_QUANTITY_MISSING, Text.class);
                name.setText(row.label());
                if (row.amount() == WARNING)
                {
                    quantity.setText(Component.empty());
                    name.setColors(RED);
                    rowPane.findPaneOfTypeByID(RESOURCE_ICON, ItemIcon.class).setItem(ItemStack.EMPTY);
                    return;
                }
                if (row.amount() == INFO)
                {
                    quantity.setText(Component.empty());
                    name.setColors(AQUA);
                    rowPane.findPaneOfTypeByID(RESOURCE_ICON, ItemIcon.class).setItem(ItemStack.EMPTY);
                    return;
                }
                // Four digits fit the column: « 12490 » was cut to « 1249 »
                quantity.setText(Component.literal(row.amount() < 10_000 ? Integer.toString(row.amount()) : InterregneHud.compact(row.amount())));
                name.setColors(last ? GOLD : WHITE);
                quantity.setColors(row.affordable() ? (last ? GOLD : WHITE) : RED);
                rowPane.findPaneOfTypeByID(RESOURCE_ICON, ItemIcon.class).setItem(row.icon().isEmpty() ? new ItemStack(payment) : row.icon());
            }
        });
    }

    /**
     * Current production and speed, and what the next level brings: the reason to upgrade.
     */
    private static void addProductionRows(final List<PriceRow> rows, final IBuildingView building)
    {
        final int level = building.getBuildingLevel();
        final boolean producer = Yields.isRawProducer(building.getBuildingType());
        final boolean canUpgrade = level < building.getBuildingMaxLevel();
        if ("residence".equals(building.getBuildingType().getRegistryName().getPath()))
        {
            // No one works here: the level is the number of beds, as on the hut's sheet
            if (canUpgrade)
            {
                rows.add(new PriceRow(Component.literal("+ 1 lit"), INFO, true));
            }
            return;
        }
        if (producer)
        {
            final String now = level == 0 ? "—" : "×" + format(Yields.outputMultiplier(level));
            final String next = canUpgrade ? " → ×" + format(Yields.outputMultiplier(level + 1)) : "";
            rows.add(new PriceRow(Component.literal("Production " + now + next), INFO, true));
        }
        final String now = level == 0 ? "—" : "×" + format(Yields.speedMultiplier(level));
        final String next = canUpgrade ? " → ×" + format(Yields.speedMultiplier(level + 1)) : "";
        rows.add(new PriceRow(Component.literal("Vitesse de travail " + now + next), INFO, true));
    }

    private static String format(final double value)
    {
        return String.format(java.util.Locale.FRANCE, value == Math.floor(value) ? "%.0f" : "%.2f", value).replaceAll("0$", "");
    }

    private static void priceButton(final Button button, final String action, final int cost, final boolean free, final long owned)
    {
        button.setText(Component.literal(free || cost == 0 ? action : action + " (" + cost + ")"));
        button.setEnabled(free || owned >= cost);
    }
}
