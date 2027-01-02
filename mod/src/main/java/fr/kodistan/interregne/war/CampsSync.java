package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.CampsPayload;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Membership;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells each player on one side of a running assault, or of a march on its way to one, who his allies and enemies are, for the blue and red of
 * {@link Camps}. The same assault gives the two sides opposite lists; the tutorial's war and the wars between players go
 * through here alike. Costs nothing without either.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class CampsSync
{
    private static final int PAS = 10;

    /** What each player last received; a null value once his client dropped it (another world): sent again whatever it is. */
    private static final Map<UUID, CampsPayload> ENVOYES = new HashMap<>();
    private static boolean presse;

    /** A player's place in one assault; {@code tien}: a member of the attacking town, whose banner is his own. */
    private record Place(Camps.Camp camp, boolean tien) {}

    /** One running assault: the entities of each side and the online players' places; no banner yet for a march. */
    private record Front(int defenseur, boolean assaut, IntSet attaque, IntSet defense, Map<UUID, Place> places) {}

    private CampsSync()
    {
    }

    /** An assault just started: the lists go out on this tick or the next, or its troops would first show the attacker's colour. */
    static void presser()
    {
        presse = true;
    }

    /**
     * After {@link WarAssaults}, and on the same ticks as {@link SiegeBanners}: when an assault ends, its banner and its
     * colours leave the clients together, or the beam would turn to the attacker's colour before going out.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (!presse && server.getTickCount() % PAS != 0)
        {
            return;
        }
        presse = false;
        final List<Front> fronts = fronts(server);
        if (fronts.isEmpty() && ENVOYES.isEmpty())
        {
            return;
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final CampsPayload vue = vue(fronts, player);
            if (ENVOYES.containsKey(player.getUUID()) ? vue.equals(ENVOYES.get(player.getUUID())) : vue.vide())
            {
                continue;
            }
            PacketDistributor.sendToPlayer(player, vue);
            if (vue.vide())
            {
                ENVOYES.remove(player.getUUID());
            }
            else
            {
                ENVOYES.put(player.getUUID(), vue);
            }
        }
    }

    /** What this player should see now (GameTests). */
    public static CampsPayload vue(final ServerPlayer player)
    {
        return vue(fronts(player.server), player);
    }

    /** What this player was last sent, empty when nothing (GameTests). */
    public static CampsPayload envoye(final ServerPlayer player)
    {
        final CampsPayload envoye = ENVOYES.get(player.getUUID());
        return envoye == null ? CampsPayload.VIDE : envoye;
    }

    private static CampsPayload vue(final List<Front> fronts, final ServerPlayer player)
    {
        final IntSet allies = new IntOpenHashSet();
        final IntSet ennemis = new IntOpenHashSet();
        final Map<Integer, Camps.Etendard> etendards = new HashMap<>();
        for (final Front front : fronts)
        {
            final Place place = front.places().get(player.getUUID());
            if (place == null)
            {
                continue;
            }
            (Camps.vue(place.camp(), Camps.Camp.ATTAQUE) == Camps.Vue.ALLIE ? allies : ennemis).addAll(front.attaque());
            (Camps.vue(place.camp(), Camps.Camp.DEFENSE) == Camps.Vue.ALLIE ? allies : ennemis).addAll(front.defense());
            if (front.assaut())
            {
                etendards.put(front.defenseur(), Camps.etendard(place.camp(), place.tien()));
            }
        }
        // Two assaults at once can put someone on both lists: the one to beware of wins
        allies.removeAll(ennemis);
        allies.remove(player.getId());
        ennemis.remove(player.getId());
        return new CampsPayload(allies, ennemis, etendards);
    }

    private static List<Front> fronts(final MinecraftServer server)
    {
        final List<Front> fronts = new ArrayList<>();
        for (final IColony[] pair : WarAssaults.running())
        {
            fronts.add(front(server, pair[0], pair[1]));
        }
        for (final WarMarches.Visibles marche : WarMarches.visibles())
        {
            final IColony attaquant = IColonyManager.getInstance().getColonyByWorld(marche.attaquant(), server.overworld());
            final IColony defenseur = IColonyManager.getInstance().getColonyByWorld(marche.defenseur(), server.overworld());
            if (attaquant != null && defenseur != null)
            {
                fronts.add(marche(server, attaquant, defenseur, marche.soldats()));
            }
        }
        return fronts;
    }

    /** The soldiers only: nobody is fighting yet, and an enemy player's outline would tell where he goes about his business. */
    private static Front marche(final MinecraftServer server, final IColony attaquant, final IColony defenseur, final List<UUID> soldats)
    {
        final IntSet attaque = new IntOpenHashSet();
        for (final UUID id : soldats)
        {
            final Entity soldat = server.overworld().getEntity(id);
            if (soldat != null)
            {
                attaque.add(soldat.getId());
            }
        }
        final Map<UUID, Place> places = new HashMap<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final Place place = place(server, attaquant, defenseur, player);
            if (place.camp() != Camps.Camp.AUCUN)
            {
                places.put(player.getUUID(), place);
            }
        }
        return new Front(defenseur.getID(), false, attaque, new IntOpenHashSet(), places);
    }

    private static Front front(final MinecraftServer server, final IColony attaquant, final IColony defenseur)
    {
        final IntSet attaque = new IntOpenHashSet();
        final IntSet defense = new IntOpenHashSet();
        for (final AssaultTroop troop : WarAssaults.troopsOf(defenseur))
        {
            attaque.add(troop.getId());
        }
        for (final AbstractEntityCitizen garde : WarAssaults.guardsOf(defenseur))
        {
            defense.add(garde.getId());
        }
        if (attaquant.getID() != defenseur.getID())
        {
            for (final AbstractEntityCitizen garde : WarAssaults.guardsOf(attaquant))
            {
                attaque.add(garde.getId());
            }
        }
        final Map<UUID, Place> places = new HashMap<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final Place place = place(server, attaquant, defenseur, player);
            if (place.camp() == Camps.Camp.AUCUN)
            {
                continue;
            }
            places.put(player.getUUID(), place);
            // A player in an arena or a dungeon is not part of what the others see here
            if (player.level() == defenseur.getWorld() && !player.isSpectator())
            {
                (place.camp() == Camps.Camp.ATTAQUE ? attaque : defense).add(player.getId());
            }
        }
        return new Front(defenseur.getID(), true, attaque, defense, places);
    }

    /** The side of this player in an assault of one on the other, begun or on its way. */
    static Camps.Camp camp(final MinecraftServer server, final IColony attaquant, final IColony defenseur, final ServerPlayer player)
    {
        return place(server, attaquant, defenseur, player).camp();
    }

    /** Real members only: MineColonies' isColonyMember also counts a player registered as Neutral or Hostile. */
    private static Place place(final MinecraftServer server, final IColony attaquant, final IColony defenseur, final ServerPlayer player)
    {
        boolean attaque = Membership.isMember(attaquant, player) || player.getUUID().equals(WarAssaults.commandant(defenseur));
        boolean defense = Membership.isMember(defenseur, player);
        if (attaque != defense)
        {
            return new Place(Camps.camp(attaque, defense, false, false), attaque);
        }
        final IColony ville = Membership.colonyOf(server, player.getUUID());
        if (attaque)
        {
            // In both towns (an admin's test town): the one he plays decides
            defense = attaquant.getID() == defenseur.getID() || ville == null || ville.getID() != attaquant.getID();
            return new Place(Camps.camp(true, defense, false, false), !defense);
        }
        final Alliances alliances = Alliances.get(server);
        return new Place(Camps.camp(false, false, ville != null && alliances.areAllied(ville.getID(), attaquant.getID()),
          ville != null && alliances.areAllied(ville.getID(), defenseur.getID())), false);
    }

    /** The client empties its lists with the world it leaves. */
    private static void renvoyer(final PlayerEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && ENVOYES.containsKey(player.getUUID()))
        {
            ENVOYES.put(player.getUUID(), null);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        renvoyer(event);
    }

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        renvoyer(event);
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        ENVOYES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        ENVOYES.clear();
        presse = false;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Reseau
    {
        private Reseau()
        {
        }

        @SubscribeEvent
        public static void onRegister(final RegisterPayloadHandlersEvent event)
        {
            Net.toClient(event.registrar("1"), CampsPayload.TYPE, CampsPayload.STREAM_CODEC, p -> CampsVus.recevoir(p));
        }
    }
}
