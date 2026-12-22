package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.ImperialBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * The imperial tithe: every few days each colony owes a basket of crates of the other regions, delivered at the
 * Trône impérial. Paying earns the colony Influence; missing the deadline costs the colony Influence and a fine taken from its treasury.
 * The cycle runs on its own once launched (autopilot), so absent Intendants never stall it.
 */
public final class Tithe
{
    /** Couronnes owed to the Empire per crate missing at the deadline. */
    public static final long FINE_PER_CRATE = 100;

    private Tithe()
    {
    }

    public static String colonyKey(final IColony colony)
    {
        return colony.getDimension().location() + ":" + colony.getID();
    }

    /**
     * What a colony owes for the current tithe: two crates (by default) of each type except its own region's.
     */
    public static Map<Crate, Integer> basket(final MinecraftServer server, final IColony colony)
    {
        final Map<Crate, Integer> basket = new EnumMap<>(Crate.class);
        final Crate own = RegionData.get(server).regionOf(colony);
        final double factor = Empire.get(server).titheWeightInForce().factor();
        final int perType = Config.TITHE_PER_TYPE.get();
        for (final Crate crate : Crate.values())
        {
            if (crate != own && perType > 0)
            {
                basket.put(crate, Math.max(1, (int) Math.round(perType * factor)));
            }
        }
        return basket;
    }

    /**
     * Crates still owed by a colony for the current tithe.
     */
    public static Map<Crate, Integer> remaining(final MinecraftServer server, final IColony colony)
    {
        final Map<String, Integer> done = Empire.get(server).deliveredBy(colonyKey(colony));
        final Map<Crate, Integer> left = new EnumMap<>(Crate.class);
        basket(server, colony).forEach((crate, owed) -> {
            final int missing = owed - done.getOrDefault(crate.id(), 0);
            if (missing > 0)
            {
                left.put(crate, missing);
            }
        });
        return left;
    }

    /**
     * Take the crates the player's colony still owes from the player's inventory.
     */
    public static void deliver(final ServerPlayer player)
    {
        final MinecraftServer server = player.server;
        final Empire empire = Empire.get(server);
        final IColony colony = ImperialBank.colonyOf(player);
        if (!empire.titheActive())
        {
            player.sendSystemMessage(Component.literal("Aucune dîme n'est en cours.").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (colony == null)
        {
            player.sendSystemMessage(Component.literal("Tu n'appartiens à aucune ville.").withStyle(ChatFormatting.RED));
            return;
        }

        final Map<String, Integer> done = empire.deliveredBy(colonyKey(colony));
        final Inventory inventory = player.getInventory();
        int given = 0;
        for (final Map.Entry<Crate, Integer> owed : remaining(server, colony).entrySet())
        {
            int left = owed.getValue();
            for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++)
            {
                final ItemStack stack = inventory.getItem(slot);
                if (stack.is(owed.getKey().item()))
                {
                    final int taken = Math.min(left, stack.getCount());
                    stack.shrink(taken);
                    left -= taken;
                    given += taken;
                    done.merge(owed.getKey().id(), taken, Integer::sum);
                }
            }
        }
        empire.markDirty();

        if (given == 0)
        {
            player.sendSystemMessage(Component.literal("Tu ne portes aucune caisse due. Reste à livrer : " + describe(remaining(server, colony))).withStyle(ChatFormatting.GOLD));
            return;
        }
        if (colony.getDimension() == Level.OVERWORLD)
        {
            Influence.add(server, colony.getID(), (long) given * Config.TITHE_BONUS.get(), "dîme livrée");
        }
        player.playNotifySound(SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6F, 1.2F);
        final Map<Crate, Integer> left = remaining(server, colony);
        player.sendSystemMessage(Component.literal(given + (given > 1 ? " caisses livrées" : " caisse livrée") + " à l'Empire. "
                                                     + (left.isEmpty() ? "La dîme de " + colony.getName() + " est acquittée !" : "Reste : " + describe(left)))
                                   .withStyle(ChatFormatting.GOLD));
    }

    /**
     * Start a tithe now, due after the configured number of hours.
     */
    public static void launch(final MinecraftServer server)
    {
        Empire.get(server).startTithe(System.currentTimeMillis() + Config.TITHE_HOURS.get() * 3_600_000L);
        Proclamations.announce(server, "La dîme impériale est exigée. Chaque ville doit livrer ses caisses au Trône impérial avant "
                                         + Proclamations.formatDelay(Config.TITHE_HOURS.get() * 3_600_000L) + ".");
    }

    /**
     * Called regularly: settle the tithe at its deadline and start the next one.
     */
    public static void tick(final MinecraftServer server)
    {
        final Empire empire = Empire.get(server);
        if (!empire.titheActive() || System.currentTimeMillis() < empire.titheDueAt())
        {
            return;
        }
        // Only Overworld colonies hold Influence (Membership): a Nether colony's id would hit an Overworld reserve.
        for (final IColony colony : Membership.overworldColonies(server))
        {
            final Map<Crate, Integer> left = remaining(server, colony);
            if (left.isEmpty())
            {
                continue;
            }
            final int penalty = Config.TITHE_PENALTY.get();
            Influence.remove(server, colony.getID(), penalty, "dîme impayée");
            final long fine = fine(server, colony, left.values().stream().mapToInt(Integer::intValue).sum());
            server.getPlayerList().broadcastSystemMessage(Component.literal("⚜ " + colony.getName() + " n'a pas acquitté la dîme : la ville perd "
                                                                              + penalty + " d'Influence"
                                                                              + (fine > 0 ? " et " + Wallet.couronnes(fine, "versée") + " au trésor impérial." : ".")).withStyle(ChatFormatting.DARK_PURPLE), false);
        }
        empire.endTithe();
        launch(server);
    }

    /**
     * The late fine: {@link #FINE_PER_CRATE} per crate still owed, taken from the late town's treasury (as much as it
     * holds) and paid into the imperial treasury, never minted from nothing (Duncan, 2026-12-22). Returns what moved.
     */
    public static long fine(final MinecraftServer server, final IColony colony, final int missingCrates)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long taken = Math.min(FINE_PER_CRATE * Math.max(0, missingCrates), treasury.balance(colony));
        if (taken <= 0 || !treasury.spend(colony, taken))
        {
            return 0;
        }
        Empire.get(server).addTreasury(taken);
        return taken;
    }

    /**
     * "2 Caisse de bois, 1 Caisse de pierre"
     */
    public static String describe(final Map<Crate, Integer> crates)
    {
        if (crates.isEmpty())
        {
            return "rien";
        }
        final StringBuilder text = new StringBuilder();
        crates.forEach((crate, count) -> text.append(text.isEmpty() ? "" : ", ").append(count).append(" × ").append(crate.displayName()));
        return text.toString();
    }

    @Nullable
    public static IColony colonyOf(final ServerPlayer player)
    {
        return ImperialBank.colonyOf(player);
    }
}
