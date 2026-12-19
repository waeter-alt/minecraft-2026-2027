package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The server side of the paths traced by hand in the build mode: a colony member sends a few points, the server works the line
 * out again on the ground it sees, refuses what a path cannot cross, charges the length (treasury first, then the purse) and
 * starts the works. The price is never taken from the client.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class HandPaths
{
    /** How far from the town hall a point may lie. */
    private static final int REACH = 200;

    /** Colonies whose path is being laid: one site at a time each. */
    private static final Set<String> BUILDING = new HashSet<>();

    private HandPaths()
    {
    }

    public static void onBuild(final HandPathPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), level);
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.PLACE_BLOCKS))
        {
            return;
        }
        final String key = RegionalTreasury.keyOf(colony);
        if (BUILDING.contains(key))
        {
            refuse(player, "Un chemin est déjà en chantier.");
            return;
        }
        final List<Integer> flat = payload.points();
        if (flat.size() % 2 != 0 || flat.size() < 4 || flat.size() > 2 * HandPath.MAX_POINTS)
        {
            return;
        }
        final BlockPos centre = colony.getCenter();
        final List<int[]> points = new ArrayList<>();
        for (int i = 0; i < flat.size(); i += 2)
        {
            if (Math.abs(flat.get(i) - centre.getX()) > REACH || Math.abs(flat.get(i + 1) - centre.getZ()) > REACH)
            {
                refuse(player, "Le chemin s'éloigne trop de l'hôtel de ville.");
                return;
            }
            points.add(new int[] {flat.get(i), flat.get(i + 1)});
        }
        final HandPath.Claim claim = (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z));
        final HandPath.Ground ground = (x, z) -> Terrain.probe(level, x, z);
        final HandPath.Plan plan = HandPath.analyse(points, ground, claim);
        final String refusal = HandPath.refusal(plan);
        if (refusal != null)
        {
            refuse(player, refusal);
            return;
        }
        final long cost = player.isCreative() ? 0 : BuildCosts.forPath(plan.length());
        final TreasuryPayment payment = TreasuryPayment.pay(player, colony, cost);
        if (payment == null)
        {
            refuse(player, "Il te faut " + Wallet.couronnes(cost, null) + " pour ce chemin (trésor régional compris).");
            return;
        }
        final int seconds = HandPath.seconds(plan.length());
        BUILDING.add(key);
        RouteSite.launch(level, new PathWork(level, plan.cells(), claim, ground), seconds, Component.literal("Chemin"), () -> BUILDING.remove(key));
        fr.kodistan.interregne.tutorial.Tutorial.onChemin(colony, player);
        player.sendSystemMessage(Component.literal("Chantier du chemin : " + plan.length() + " blocs, " + seconds + " s"
                                                     + (cost > 0 ? ", payé " + payment.describe() : "") + ".").withStyle(ChatFormatting.GREEN));
    }

    private static void refuse(final ServerPlayer player, final String message)
    {
        player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.RED));
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        BUILDING.clear();
    }
}
