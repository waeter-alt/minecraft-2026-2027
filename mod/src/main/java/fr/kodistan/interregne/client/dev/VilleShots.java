package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.colony.IntendanceDesk;
import fr.kodistan.interregne.network.IntendanceQuotePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * UiShot targets of the town's windows: the Intendance tab's red dot, and the warehouse from afar and on the spot.
 */
final class VilleShots
{
    private VilleShots()
    {
    }

    // --- Intendance's dot ---

    static void pastille(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        final int id = colony.getID();
        final var care = new IntendanceQuotePayload.Care(1, "Jehanne Beaumanoir", true, 120);
        final var planks = new IntendanceQuotePayload.Supply(new ItemStack(Items.OAK_PLANKS, 64), Component.literal("Bûcheron"), 96, 171);
        final var diamond = new IntendanceQuotePayload.Supply(new ItemStack(Items.DIAMOND, 2), Component.literal("Forgeron"), -1, 175);
        final java.util.Map<String, IntendanceQuotePayload> quotes = new java.util.LinkedHashMap<>();
        quotes.put("soin", new IntendanceQuotePayload(id, List.of(care), 120, 3, List.of(), 0, 0, 90));
        quotes.put("fourniture", new IntendanceQuotePayload(id, List.of(), 0, 0, List.of(planks), 96, 2, 90));
        quotes.put("rien", new IntendanceQuotePayload(id, List.of(), 0, 0, List.of(), 0, 0, 90));
        quotes.put("rare", new IntendanceQuotePayload(id, List.of(), 0, 0, List.of(diamond), 0, 0, 90));
        quotes.forEach((name, quote) -> {
            for (final boolean onglet : new boolean[] {false, true})
            {
                targets.add(new UiScenarios.Target("pastille-" + name + (onglet ? "-onglet" : ""), 0, () -> {
                    DevOverrides.quote = quote;
                    DevOverrides.treasury = 12_500L;
                    ColonyHubScreen.openDev(colony.getTownHall(), onglet ? "intendance" : "overview", 0);
                }));
            }
        });
        // The real quote, the hub never closed between the change on the server and the capture
        targets.add(new UiScenarios.Target("pastille-direct-1", 80, () -> direct(colony, false)));
        targets.add(new UiScenarios.Target("pastille-direct-2", 80, () -> direct(colony, true)));
        targets.add(new UiScenarios.Target("pastille-direct-3", 80, () -> direct(colony, false)));
    }

    private static void direct(final IColonyView colony, final boolean hungry)
    {
        ColonyHubScreen.openDev(colony.getTownHall(), "buildings", 0);
        surServeur((player, town) -> {
            town.getCitizenManager().getCitizens().forEach(citizen -> {
                citizen.getCitizenDiseaseHandler().cure();
                citizen.setSaturation(20);
            });
            if (hungry)
            {
                town.getCitizenManager().getCitizens().getFirst().setSaturation(0);
            }
            final IntendanceQuotePayload quote = IntendanceDesk.quote(town);
            InterregneMod.LOGGER.info("VilleShots pastille : soins {} ({}), fournitures {} ({}), à régler {}", quote.care().size(), quote.careGold(),
              quote.supplies().size(), quote.supplyGold(), quote.aRegler());
        }, colony.getID());
    }

    // --- Warehouse ---

    static void entrepot(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        final IBuildingView warehouse = colony.getBuildings().stream().filter(HutScreen::isWarehouse).findFirst()
          .orElseThrow(() -> new IllegalArgumentException("No warehouse in this colony"));
        final BlockPos hut = warehouse.getPosition();
        final BlockPos far = hut.offset(44, 2, 0);
        final BlockPos here = hut.above();
        targets.add(new UiScenarios.Target("entrepot-loin", 60, () -> {
            aller(far, colony.getID());
            ColonyHubScreen.open(colony.getTownHall());
            HutScreen.openWith(warehouse, Minecraft.getInstance().screen);
            UiScenarios.apresCapture(() -> cliquerPartout("loin", colony.getID()));
        }));
        targets.add(new UiScenarios.Target("entrepot-loin-longue", 60, () -> {
            aller(far, colony.getID());
            DevOverrides.stock = longue();
            HutScreen.open(warehouse);
            defiler();
        }));
        targets.add(new UiScenarios.Target("entrepot-loin-vide", 60, () -> {
            aller(far, colony.getID());
            DevOverrides.stock = List.of();
            HutScreen.open(warehouse);
        }));
        targets.add(new UiScenarios.Target("entrepot-tres-loin", 100, () -> {
            aller(hut.offset(600, 40, 0), colony.getID());
            HutScreen.open(warehouse);
        }));
        targets.add(new UiScenarios.Target("entrepot-pres", 100, () -> {
            aller(here, colony.getID());
            HutScreen.open(warehouse);
            UiScenarios.apresCapture(() -> cliquerPartout("pres", colony.getID()));
        }));
        targets.add(new UiScenarios.Target("entrepot-pres-longue", 60, () -> {
            aller(here, colony.getID());
            DevOverrides.stock = longue();
            HutScreen.open(warehouse);
            defiler();
        }));
        targets.add(new UiScenarios.Target("entrepot-sans-coins", 60, () -> {
            aller(hut.offset(12, 1, 0), colony.getID());
            if (Minecraft.getInstance().level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding tile)
            {
                final var corners = tile.getSchematicCorners();
                tile.setSchematicCorners(BlockPos.ZERO, BlockPos.ZERO);
                UiScenarios.apresCapture(() -> tile.setSchematicCorners(corners.getA(), corners.getB()));
            }
            HutScreen.open(warehouse);
        }));
    }

    /** Scrolls the list once it has been drawn: its height is only known then. */
    private static void defiler()
    {
        final Screen screen = Minecraft.getInstance().screen;
        final long at = net.minecraft.Util.getMillis() + 1500;
        new Thread(() -> {
            try
            {
                Thread.sleep(Math.max(0, at - net.minecraft.Util.getMillis()));
            }
            catch (final InterruptedException e)
            {
                return;
            }
            Minecraft.getInstance().execute(() -> screen.mouseScrolled(0, 0, 0, -10));
        }, "VilleShots").start();
    }

    private static List<ItemStorage> longue()
    {
        final List<ItemStorage> stock = new java.util.ArrayList<>();
        BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).skip(20).limit(40).forEach(item -> {
            final ItemStorage storage = new ItemStorage(new ItemStack(item));
            storage.setAmount(stock.size() % 5 == 0 ? 12_345 : 7 + stock.size() * 13);
            stock.add(storage);
        });
        return stock;
    }

    /** Clicks every 5 px of the middle column, through the screen's own path, and logs what the bag gained. */
    private static void cliquerPartout(final String nom, final int colony)
    {
        final Screen screen = Minecraft.getInstance().screen;
        final Anchors.Rect r = Anchors.get(Anchors.HUT_BODY);
        if (screen == null || r == null)
        {
            InterregneMod.LOGGER.error("VilleShots entrepot {} : colonne introuvable", nom);
            return;
        }
        surServeur((player, town) -> InterregneMod.LOGGER.info("VilleShots entrepot {} : sac avant = {}", nom, sac(player)), colony);
        int clics = 0;
        for (int y = r.y() + 2; y < r.y() + r.height(); y += 5)
        {
            for (int x = r.x() + 2; x < r.x() + r.width(); x += 5)
            {
                SimulatedMouse.click(screen, x, y);
                clics++;
            }
        }
        InterregneMod.LOGGER.info("VilleShots entrepot {} : {} clics", nom, clics);
        // Read when the next target moves the player, the packets long handled
        apres = nom;
    }

    @org.jetbrains.annotations.Nullable
    private static String apres;

    private static int sac(final ServerPlayer player)
    {
        return player.getInventory().items.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void aller(final BlockPos to, final int colony)
    {
        final String nom = apres;
        apres = null;
        surServeur((player, town) -> {
            if (nom != null)
            {
                InterregneMod.LOGGER.info("VilleShots entrepot {} : sac après = {}", nom, sac(player));
            }
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        }, colony);
    }

    private static void surServeur(final BiConsumer<ServerPlayer, IColony> action, final int colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final var server = mc.getSingleplayerServer();
        final java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            action.accept(player, IColonyManager.getInstance().getColonyByWorld(colony, player.serverLevel()));
        });
    }
}
