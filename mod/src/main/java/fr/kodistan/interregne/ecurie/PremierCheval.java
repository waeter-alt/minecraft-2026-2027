package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.foule.CiteFoule;
import fr.kodistan.interregne.cite.foule.FouleZones;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The tutorial's stop at the stables: before leaving the city to found their town, the player collects a first horse, free.
 * <p>
 * It is not one of the course's objectives, which belong to the town: there is none yet. It is a card shown before « Fonde ta
 * ville », for each player, and it never holds anyone: the client shows it inside the walls only, and without a dealer there is
 * no step at all.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PremierCheval
{
    public static final int RIEN    = 0;
    public static final int PARLER  = 1;
    public static final int CHOISIR = 2;
    public static final int MONTER  = 3;

    private static final int    EVERY  = 10;
    /** This close, the dealer is loaded: if nobody is there, the step is dropped. */
    private static final double PROCHE = 24;

    private static final Map<UUID, PremierChevalPayload> ENVOYES = new HashMap<>();
    private static final Set<UUID>                       PARLE   = new HashSet<>();

    private PremierCheval()
    {
    }

    /** The dealer's window opened: the step moves on to the choice. */
    static void parle(final ServerPlayer player)
    {
        PARLE.add(player.getUUID());
    }

    /**
     * Where this player stands, the gift offered on the way if they never had it. Riding one of their horses ends it for good.
     */
    public static int etape(final ServerPlayer player)
    {
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        if (ecurie.monte)
        {
            return RIEN;
        }
        if (player.getVehicle() != null && ecurie.monture(player.getVehicle().getUUID()) != null)
        {
            ecurie.monte = true;
            data.setDirty();
            return RIEN;
        }
        if (ecurie.active() != null)
        {
            // Horses of their own already: nothing more to fetch, only to ride
            return MONTER;
        }
        if (!ecurie.cadeau && !Montures.offrirPremier(player))
        {
            return RIEN;
        }
        return PARLE.contains(player.getUUID()) ? CHOISIR : PARLER;
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % EVERY != 0)
        {
            return;
        }
        for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers())
        {
            final BlockPos marchand = Montures.disponible() && Tutorial.suitSansVille(player) ? marchand(player) : null;
            final int etape = marchand == null ? RIEN : etape(player);
            final PremierChevalPayload payload = new PremierChevalPayload(etape, etape == RIEN ? BlockPos.ZERO : marchand);
            final PremierChevalPayload avant = ENVOYES.put(player.getUUID(), payload);
            if (!payload.equals(avant) && (avant != null || etape != RIEN))
            {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    /**
     * Where the dealer stands: himself once loaded, else his marker in the city's plan, else the stable-master's, who faces him
     * (a city built before the dealer: he appears when the stables load). Null without a city here, or when he is not there.
     */
    @Nullable
    private static BlockPos marchand(final ServerPlayer player)
    {
        final ServerLevel level = player.serverLevel();
        final CiteFoule foule = CiteFoule.get(player.server);
        if (!foule.dimension().equals(level.dimension().location().toString()))
        {
            return null;
        }
        BlockPos repere = repere(foule.reperes(), Ecuries.MARCHAND);
        if (repere == null)
        {
            repere = repere(foule.reperes(), SudShops.STABLE);
        }
        if (repere == null)
        {
            return null;
        }
        if (level.isPositionEntityTicking(repere))
        {
            final List<ShopkeeperEntity> la = level.getEntitiesOfClass(ShopkeeperEntity.class, new AABB(repere).inflate(PROCHE),
              e -> Ecuries.MARCHAND.equals(e.vendor()));
            if (!la.isEmpty())
            {
                return la.getFirst().blockPosition();
            }
            if (player.distanceToSqr(repere.getCenter()) < PROCHE * PROCHE)
            {
                return null;
            }
        }
        return repere;
    }

    @Nullable
    private static BlockPos repere(final List<FouleZones.Repere> reperes, final String id)
    {
        return reperes.stream().filter(r -> r.vendeur() && r.cle().endsWith("/" + id)).findFirst().map(r -> new BlockPos(r.x(), r.y(), r.z())).orElse(null);
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        ENVOYES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        ENVOYES.clear();
        PARLE.clear();
    }
}
