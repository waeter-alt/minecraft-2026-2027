package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server side of the kingdom map: any player may ask where the colonies and the caravans are. A caravan walking on
 * paper (no player near it) is placed from its progress along the road, so the map is always complete.
 */
public final class KingdomMap
{
    /** A client asking more often than this (ticks) is ignored: the map refreshes once a second. */
    private static final int MIN_GAP = 8;

    private static final Map<UUID, Long> LAST = new HashMap<>();

    private KingdomMap()
    {
    }

    public static void onRequest(final MapRequestPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final long now = player.server.getTickCount();
        final Long last = LAST.put(player.getUUID(), now);
        if (last != null && now - last < MIN_GAP)
        {
            return;
        }
        PacketDistributor.sendToPlayer(player, snapshot(player.server));
        final MapTracesPayload traces = MapTraces.courant(player.server);
        if (traces.version() != payload.traces())
        {
            PacketDistributor.sendToPlayer(player, traces);
        }
    }

    /** The height of the imperial city's ground: its south gate's. */
    static int solDeLaCite(final MinecraftServer server)
    {
        for (final ImperialGate.Dock dock : ImperialGate.docks(server, BlockPos.ZERO))
        {
            if (dock.porteSud())
            {
                return dock.pos().getY();
            }
        }
        return server.overworld().getSeaLevel();
    }

    public static MapStatePayload snapshot(final MinecraftServer server)
    {
        final List<MapStatePayload.Colony> colonies = new ArrayList<>();
        final Map<Integer, String> names = new HashMap<>();
        for (final IColony colony : IColonyManager.getInstance().getColonies(server.overworld()))
        {
            colonies.add(new MapStatePayload.Colony(colony.getID(), colony.getName(), colony.getCenter().getX(), colony.getCenter().getY(), colony.getCenter().getZ(),
              colony.getCitizenManager().getCurrentCitizenCount()));
            names.put(colony.getID(), colony.getName());
        }
        final List<MapStatePayload.Place> places = new ArrayList<>();
        final CityZone cite = Empire.get(server).cityZone();
        if (cite != null && cite.dimension().equals(server.overworld().dimension().location().toString()))
        {
            final double[] box = cite.bounds();
            if (box[0] <= box[2])
            {
                places.add(new MapStatePayload.Place(MapStatePayload.CITE, "Cité impériale", solDeLaCite(server), (int) Math.floor(box[0]), (int) Math.floor(box[1]), (int) Math.ceil(box[2]),
                  (int) Math.ceil(box[3])));
            }
        }
        // Where the caravans to the Empire arrive (ImperialGate is the one place that knows it)
        for (final ImperialGate.Dock dock : ImperialGate.docks(server, BlockPos.ZERO))
        {
            final BlockPos pos = dock.pos();
            places.add(new MapStatePayload.Place(MapStatePayload.DOCK, dock.porteSud() ? ImperialGate.NOM_PORTE_SUD : "Entrepôts de la Couronne", pos.getY(), pos.getX(), pos.getZ(),
              pos.getX(), pos.getZ()));
        }
        final List<MapStatePayload.Caravan> caravans = new ArrayList<>();
        for (final Contract contract : Contracts.get(server).all())
        {
            if (contract.state == Contract.OFFER || contract.path.length < 2)
            {
                continue;
            }
            final double[] where = Contracts.where(contract);
            final Crate crate = Crate.byId(contract.crate);
            final String what = contract.quantity + " × " + (crate == null ? "?" : crate.displayName().toLowerCase());
            final String label = contract.achatImperial()
              ? contract.phase == Contract.ALLER ? names.getOrDefault(contract.buyer, "?") + " → l'Empire : achat de " + what : "l'Empire → " + names.getOrDefault(contract.buyer, "?") + " : " + what
              : contract.retourAVide()
              ? "l'Empire → " + names.getOrDefault(contract.seller, "?") + " : caravane vide"
              : contract.hotelVentes()
              ? names.getOrDefault(contract.seller, "?") + " → l'Hôtel des Ventes : " + contract.quantity + " objets"
              : names.getOrDefault(contract.seller, "?") + " → " + (contract.imperial() ? "l'Empire" : names.getOrDefault(contract.buyer, "?")) + " : " + what;
            final int percent = (int) Math.round(100.0 * contract.progress / (contract.path.length - 1));
            caravans.add(new MapStatePayload.Caravan(contract.id, contract.seller, contract.buyer, label, (int) Math.round(where[0]), (int) Math.round(where[1]),
              (int) Math.round(where[2]), (int) Math.round(where[3]), percent, contract.escort, contract.engaged));
        }
        return new MapStatePayload(colonies, places, caravans);
    }
}
