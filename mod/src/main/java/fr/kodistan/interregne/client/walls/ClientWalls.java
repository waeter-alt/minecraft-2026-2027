package fr.kodistan.interregne.client.walls;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WallSyncPayload;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The colonies' walls as the server last told this client.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = fr.kodistan.interregne.InterregneMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class ClientWalls
{
    private static final Map<String, WallSyncPayload> WALLS = new HashMap<>();

    /** The towns that have had their free first wall; null until the server has said (then nothing is offered). */
    @Nullable
    private static java.util.Set<String> offersUsed;

    /** Blocks missing from each town's wall, as the server last counted them; absent until it answers. */
    private static final Map<String, fr.kodistan.interregne.walls.WallsNetwork.EtatPayload> MANQUES = new HashMap<>();

    /** How often an open planner asks whether the wall lost a block since. */
    private static final long RAPPEL_MS = 2000;
    private static long rappelA;

    private ClientWalls()
    {
    }

    /** Another world numbers its towns from 1 again: kept, its first town showed the previous world's. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onLogout(final net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event)
    {
        WALLS.clear();
        MANQUES.clear();
        offersUsed = null;
    }

    public static void put(final WallSyncPayload payload)
    {
        if (payload.points().isEmpty())
        {
            WALLS.remove(payload.colony());
            return;
        }
        WALLS.put(payload.colony(), payload);
        // The wall itself changed: what it missed before says nothing any more
        MANQUES.remove(payload.colony());
    }

    public static void etat(final fr.kodistan.interregne.walls.WallsNetwork.EtatPayload payload)
    {
        MANQUES.put(payload.colony(), payload);
    }

    /** Asks the server again what this town's wall misses: {@link #manque} is unknown until it answers. */
    static void demanderEtat(final IColonyView colony)
    {
        MANQUES.remove(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new fr.kodistan.interregne.walls.WallsNetwork.EtatDemandePayload(colony.getID(), -1));
        rappelA = net.minecraft.Util.getMillis();
    }

    /** The planner stays open while the wall is broken, or mended: the server answers only if something moved. */
    static void rappelerEtat(final IColonyView colony)
    {
        final var connu = MANQUES.get(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
        if (net.minecraft.Util.getMillis() - rappelA >= RAPPEL_MS)
        {
            rappelA = net.minecraft.Util.getMillis();
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new fr.kodistan.interregne.walls.WallsNetwork.EtatDemandePayload(colony.getID(), connu == null ? -1 : connu.trous()));
        }
    }

    /** Blocks this town's wall misses; -1 while the server has not said. */
    static int manque(final IColonyView colony)
    {
        final var connu = MANQUES.get(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
        return connu == null ? -1 : connu.manque();
    }

    public static void offers(final fr.kodistan.interregne.network.WallOfferPayload payload)
    {
        offersUsed = new java.util.HashSet<>(payload.used());
    }

    /**
     * Whether this town's first wall is still to come, so the server will build it for nothing, whatever its length
     * and its gates (creative or not): the planner shows « Offerte » in its button and never greys it for want of
     * Couronnes. False until the server has said so, once the town has launched a wall (even torn down since), and
     * while it has one: retouches, upgrades and later walls are paid. Known for every town from the login on, kept up
     * to date when a first site starts and when a town is deleted or founded.
     */
    public static boolean premiereOfferte(final IColonyView colony)
    {
        return premiereOfferte(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
    }

    /** Same, by the town's key ({@code RegionalTreasury.keyOf}). */
    public static boolean premiereOfferte(final String key)
    {
        return offersUsed != null && !offersUsed.contains(key) && !WALLS.containsKey(key);
    }

    /**
     * The server turned a wall order down: the planner writes why above its main button (it hides the chat) and stays
     * open, even during the course's step; with the planner closed the reason goes to the chat as before.
     */
    public static void refus(final fr.kodistan.interregne.network.WallRefusPayload payload)
    {
        fr.kodistan.interregne.client.ui.FermetureEtape.desarmer();
        final net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (!WallPlannerScreen.refus(payload.message()) && minecraft.player != null)
        {
            minecraft.player.displayClientMessage(net.minecraft.network.chat.Component.literal(payload.message()).withStyle(net.minecraft.ChatFormatting.RED), false);
        }
    }

    /**
     * The town wall one of whose gates has its passage here, or null: a block each way of its middle along the wall, as far
     * as its portcullis hangs across.
     */
    @Nullable
    static WallSyncPayload porte(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos)
    {
        final String dimension = level.dimension().location() + "|";
        for (final WallSyncPayload wall : WALLS.values())
        {
            if (wall.colony().startsWith(dimension) && milieu(wall, pos) != null)
            {
                return wall;
            }
        }
        return null;
    }

    /** The middle, on the wall's trace, of the gate whose passage this block is in. */
    @Nullable
    static net.minecraft.core.BlockPos milieu(final WallSyncPayload wall, final net.minecraft.core.BlockPos pos)
    {
        final int recul = fr.kodistan.interregne.walls.WallLevels.of(wall.level()).thickness() / 2;
        for (int i = 0; i + 1 < wall.gates().size(); i += 2)
        {
            final int dx = Math.abs(wall.gates().get(i) - pos.getX());
            final int dz = Math.abs(wall.gates().get(i + 1) - pos.getZ());
            if (Math.min(dx, dz) <= 1 && Math.max(dx, dz) <= recul)
            {
                return new net.minecraft.core.BlockPos(wall.gates().get(i), pos.getY(), wall.gates().get(i + 1));
            }
        }
        return null;
    }

    @Nullable
    public static WallSyncPayload of(final IColonyView colony)
    {
        return WALLS.get(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
    }
}
