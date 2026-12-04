package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.region.Regions;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Test tool (operators): fills the reserves of the colony the player stands in, to try collecting and the mini-games
 * without waiting hours of production.
 * <ul>
 *   <li>{@code /remplir mine [couronnes]}: every mine of the colony, to its cap (or to that many Couronnes);</li>
 *   <li>{@code /remplir depot [caisses]}: the Dépôt régional's reserve, to its cap (or to that many crates).</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class FillCommands
{
    private FillCommands()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("remplir").requires(source -> source.hasPermission(2))
          .then(Commands.literal("mine")
                  .executes(context -> mines(context.getSource(), -1))
                  .then(Commands.argument("couronnes", IntegerArgumentType.integer(0))
                          .executes(context -> mines(context.getSource(), IntegerArgumentType.getInteger(context, "couronnes")))))
          .then(Commands.literal("depot")
                  .executes(context -> depot(context.getSource(), -1))
                  .then(Commands.argument("caisses", IntegerArgumentType.integer(0))
                          .executes(context -> depot(context.getSource(), IntegerArgumentType.getInteger(context, "caisses"))))));
    }

    @Nullable
    private static IColony here(final CommandSourceStack source)
    {
        if (!(source.getEntity() instanceof ServerPlayer player))
        {
            source.sendFailure(Component.literal("À lancer par un joueur, dans sa colonie."));
            return null;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(player.serverLevel(), player.blockPosition());
        if (colony == null)
        {
            source.sendFailure(Component.literal("Tu n'es dans aucune colonie."));
        }
        return colony;
    }

    private static int mines(final CommandSourceStack source, final int amount)
    {
        final IColony colony = here(source);
        if (colony == null)
        {
            return 0;
        }
        int filled = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof BuildingMineCouronnes mine && mine.getBuildingLevel() > 0)
            {
                final long couronnes = amount < 0 ? mine.cap() : amount;
                mine.setStockMilli(couronnes * MineTuning.MILLI);
                filled++;
                source.sendSuccess(() -> Component.literal("Mine en " + mine.getPosition().toShortString() + " : " + couronnes + " / " + mine.cap() + " couronnes.")
                                           .withStyle(ChatFormatting.GOLD), false);
            }
        }
        if (filled == 0)
        {
            source.sendFailure(Component.literal(colony.getName() + " n'a aucune mine à couronnes construite."));
        }
        return filled;
    }

    private static int depot(final CommandSourceStack source, final int amount)
    {
        final IColony colony = here(source);
        if (colony == null)
        {
            return 0;
        }
        final var built = DepotRegional.of(colony);
        if (built == null)
        {
            source.sendFailure(Component.literal(colony.getName() + " n'a pas de Dépôt régional construit."));
            return 0;
        }
        final RegionData data = RegionData.get(source.getServer());
        if (data.regionOf(colony) == null)
        {
            source.sendFailure(Component.literal(colony.getName() + " n'a pas encore de région : rien à produire."));
            return 0;
        }
        final RegionData.Comptoir comptoir = data.comptoir(colony);
        final int cap = Regions.reserveCap(built.getBuildingLevel());
        comptoir.stock = amount < 0 ? cap : amount;
        data.touch();
        source.sendSuccess(() -> Component.literal("Réserve du Dépôt de " + colony.getName() + " : " + comptoir.stock + " / " + cap + " caisses.")
                                   .withStyle(ChatFormatting.GOLD), false);
        return 1;
    }
}
