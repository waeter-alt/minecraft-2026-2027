package fr.kodistan.interregne.colony;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The founding rules on the server ({@link FondationLimites}): read from the config, checked against the saved city zone
 * and the live towns, and told to the clients ({@link FondationPayload}) at login and after each founding or deletion.
 * <p>
 * Every refusal path asks {@link #refus}: the build tool's placement (SurvivalHandlerMixin), the founding window
 * (GetColonyInfoMessageMixin), the founding itself (CreateColonyMessageMixin), whatever put the hut block down (a starting
 * camp or ship, a creative player). Creative players and Intendants are held to it too: only the config at 0 lifts a rule.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Fondation
{
    /** On a town hall put down by the wand, which takes no block from the player. */
    public static final String POSE_SANS_BLOC = "interregne_pose_sans_bloc";

    private static boolean subscribed;

    private Fondation()
    {
    }

    public static FondationLimites.Limites limites()
    {
        try
        {
            return new FondationLimites.Limites(Config.FONDATION_CITE_EXCLUSION.get(), Config.FONDATION_ESPACEMENT_VILLES.get(),
              Config.FONDATION_RAYON_ROYAUME.get());
        }
        catch (final IllegalStateException e)
        {
            // Config not loaded yet: its defaults
            return new FondationLimites.Limites(300, 900, 3000);
        }
    }

    /**
     * Every town's centre, but the one given (a town being deleted is still listed when its event comes).
     */
    public static List<FondationLimites.Centre> centres(@Nullable final IColony sauf)
    {
        final List<FondationLimites.Centre> out = new ArrayList<>();
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            if (colony == sauf || colony.getCenter() == null)
            {
                continue;
            }
            // A tutorial rival never keeps anyone from founding (tutorial.Rivale)
            if (colony.getWorld() != null && colony.getWorld().getServer() != null
                  && fr.kodistan.interregne.tutorial.Rivale.estRivale(colony.getWorld().getServer(), colony.getID()))
            {
                continue;
            }
            out.add(new FondationLimites.Centre(colony.getDimension().location().toString(), colony.getCenter().getX(), colony.getCenter().getZ()));
        }
        return out;
    }

    /**
     * Why a new town hall may not stand here, or null. A spot already inside a town is no founding (a town hall moved or put
     * back in its own town): MineColonies' rules are left to say what they will.
     */
    @Nullable
    public static FondationLimites.Refus refus(final Level level, final BlockPos pos)
    {
        final MinecraftServer server = level.getServer();
        if (server == null)
        {
            return null;
        }
        if (IColonyManager.getInstance().getColonyByPosFromWorld(level, pos) != null)
        {
            return null;
        }
        return FondationLimites.refus(Empire.get(server).cityZone(), level.dimension().location().toString(), pos.getX(), pos.getZ(), centres(null),
          limites());
    }

    public static void envoyer(final ServerPlayer player)
    {
        PacketDistributor.sendToPlayer(player, new FondationPayload(limites(), centres(null)));
    }

    private static void envoyerATous(@Nullable final IColony sauf)
    {
        PacketDistributor.sendToAllPlayers(new FondationPayload(limites(), centres(sauf)));
    }

    @SubscribeEvent
    public static void onServerStarting(final ServerStartingEvent event)
    {
        if (subscribed)
        {
            return;
        }
        subscribed = true;
        final var bus = IMinecoloniesAPI.getInstance().getEventBus();
        bus.subscribe(ColonyCreatedModEvent.class, event2 -> envoyerATous(null));
        bus.subscribe(ColonyDeletedModEvent.class, event2 -> envoyerATous(event2.getColony()));
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            envoyer(player);
        }
    }
}
