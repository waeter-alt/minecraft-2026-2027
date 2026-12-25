package fr.kodistan.interregne.politics.membres;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.ColonyPlayer;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.ColonyGone;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The abandoned town (lot 4 of tuto-suite): the last member leaves, the people stay, the town belongs to no one. Anyone
 * may open its huts and chests and empty its treasury; no stranger breaks or places a block in it, nor leads it. Its
 * Influence is lost, its wars, alliances and contracts end, its roads stay, its guards no longer defend anything. A
 * player without a town (and past his 24 h of waiting) claims it from its town hall and becomes its one member.
 * <p>
 * Only our data and MineColonies' public API, all of it undone by a claim: {@code setOwnerAbandoned} (its stand-in owner
 * « [abandoned] », never a member), the Neutral rank of this town given the flags of a visitor who takes, the Hostile
 * rank's GUARDS_ATTACK taken off and its players made Neutral; the flags as they were are kept in {@link AbandonData}.
 * MineColonies' own « fully abandoned » mode is kept off: it lets anyone break the huts.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Abandon
{
    public static final String REFUS_ABANDONNEE = "Cette ville est abandonnée.";
    public static final String PAS_ABANDONNEE = "Cette ville n'est plus abandonnée.";

    /** What a stranger may do in an abandoned town: open, take, pick up. Never break, place, nor manage. */
    static final List<Action> OUVERTES = List.of(Action.ACCESS_HUTS, Action.OPEN_CONTAINER, Action.RIGHTCLICK_BLOCK, Action.RIGHTCLICK_ENTITY,
      Action.PICKUP_ITEM, Action.TOSS_ITEM, Action.ACCESS_TOGGLEABLES);

    /** The client's copy of the abandoned towns' ids (sent by {@link AbandonPaquets.Liste}). */
    private static volatile Set<Integer> vues = Set.of();

    private static boolean abonne;

    private Abandon()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // State

    /** Whether this town is abandoned; on the client, as the server last said. */
    public static boolean abandonnee(@Nullable final IColony colony)
    {
        if (colony == null)
        {
            return false;
        }
        final Level level = colony.getWorld();
        if (level == null || level.isClientSide())
        {
            return vues.contains(colony.getID());
        }
        return level.getServer() != null && Level.OVERWORLD.equals(colony.getDimension()) && AbandonData.get(level.getServer()).abandonnee(colony.getID());
    }

    /** Client: the list the server sent. */
    public static void vues(final List<Integer> ids)
    {
        vues = Set.copyOf(ids);
    }

    public static boolean vue(final int ville)
    {
        return vues.contains(ville);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Abandon

    /**
     * The last member leaves (after the three confirmations): the town is abandoned. He waits 24 h before founding or
     * joining a town, and is told so by a notice.
     */
    public static void abandonner(final MinecraftServer server, final IColony ville, final UUID partant)
    {
        final long now = Membres.now();
        final int id = ville.getID();
        final String nom = ville.getName();
        final IPermissions perms = ville.getPermissions();
        final Rank neutre = perms.getRankNeutral();
        final Rank hostile = perms.getRankHostile();
        final List<UUID> hostiles = perms.getPlayersByRank(hostile).stream().map(ColonyPlayer::getID).toList();
        AbandonData.get(server).abandonner(id, new AbandonData.Ville(nom, now, neutre.getPermissions(), hostile.getPermissions(), hostiles));

        perms.setOwnerAbandoned();
        for (final UUID joueur : List.copyOf(perms.getPlayers().keySet()))
        {
            // Whoever else still had a rank here (an old Friend) is a visitor like the others
            if (!joueur.equals(perms.getOwner()))
            {
                perms.removePlayer(joueur);
            }
        }
        for (final Action a : OUVERTES)
        {
            perms.setPermission(neutre, a, true);
        }
        perms.setPermission(hostile, Action.GUARDS_ATTACK, false);
        pasEntierementAbandonnee(perms);

        // Its rival goes with it; forgotten, so that whoever claims the town meets one of his own
        fr.kodistan.interregne.tutorial.Rivale.abandonner(server, ville);
        fr.kodistan.interregne.tutorial.RivaleData.get(server).oublier(id);
        ColonyGone.endRelations(server, id, i -> Membres.colonie(server, i), nom + " est abandonnée : la guerre prend fin.");

        final MembresData data = MembresData.get(server);
        data.preavis(id, null);
        for (final MembresData.Invitation i : data.sorties(id, now))
        {
            data.retirer(i.id);
            Membres.rafraichirInvitations(server, i.cible);
        }
        data.attendre(partant, now + Regles.ATTENTE);
        Membres.avis(server, partant, new MembresAvisPayload(MembresAvisPayload.T_QUITTE, null, "", nom + " est abandonnée",
          "", false, "", ""));
        Membres.synchroniser(server, ville, partant);
        suivre(server, partant);
        diffuser(server);
        InterregneMod.LOGGER.info("[ville abandonnée] #{} ({}) : guerres, alliances, contrats et Influence finis ; huttes et trésor ouverts à tous", id, nom);
    }

    /**
     * MineColonies sets its « fully abandoned » mode when the stand-in owner has no officer: every action but a few is
     * then granted to anyone on the server side, breaking huts included. Writing the stand-in owner again at the Owner
     * rank turns it off ({@code Permissions.addPlayer}); the flags of the ranks rule alone.
     */
    static void pasEntierementAbandonnee(final IPermissions perms)
    {
        final Rank neutre = perms.getRankNeutral();
        if ((neutre.getPermissions() & Action.BREAK_HUTS.getFlag()) == 0 && perms.hasPermission(neutre, Action.BREAK_HUTS))
        {
            perms.addPlayer(perms.getOwner(), Membership.ABANDONED_OWNER, perms.getRankOwner());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Claim

    /** Why this player may not claim this town now; null = he may. */
    @Nullable
    public static String refusRevendiquer(final MinecraftServer server, final UUID joueur, final int ville)
    {
        final IColony colonie = Membres.colonie(server, ville);
        if (colonie == null)
        {
            return Regles.VILLE_DISPARUE;
        }
        if (!AbandonData.get(server).abandonnee(ville))
        {
            return PAS_ABANDONNEE;
        }
        return Regles.refusFondation(Membership.colonyOf(server, joueur) != null, MembresData.get(server).attenteFin(joueur), Membres.now());
    }

    /** The player claims the abandoned town: its one member, the permissions as before the abandon. */
    @Nullable
    public static String revendiquer(final ServerPlayer joueur, final int id)
    {
        final MinecraftServer server = joueur.server;
        final String refus = refusRevendiquer(server, joueur.getUUID(), id);
        if (refus != null)
        {
            return refus;
        }
        final IColony ville = Membres.colonie(server, id);
        final AbandonData.Ville avant = AbandonData.get(server).retirer(id);
        final IPermissions perms = ville.getPermissions();
        perms.setOwner(joueur);
        if (avant != null)
        {
            remettre(perms, perms.getRankNeutral(), avant.neutre());
            remettre(perms, perms.getRankHostile(), avant.hostile());
            for (final UUID h : avant.hostiles())
            {
                if (!h.equals(joueur.getUUID()))
                {
                    perms.setPlayerRank(h, perms.getRankHostile(), server.overworld());
                }
            }
        }
        final MembresData data = MembresData.get(server);
        data.retirerToutes(joueur.getUUID());
        Membres.rafraichirInvitations(server, joueur.getUUID());
        final JoueursVus.Vu vu = JoueursVus.get(server).de(joueur.getUUID());
        Membres.avis(server, joueur.getUUID(), new MembresAvisPayload(MembresAvisPayload.T_REJOINT, joueur.getUUID(), joueur.getGameProfile().getName(),
          ville.getName() + " est à toi", "", true, vu == null ? "" : vu.texValeur(),
          vu == null ? "" : vu.texSignature()));
        Membres.synchroniser(server, ville, joueur.getUUID());
        suivre(server, joueur.getUUID());
        diffuser(server);
        InterregneMod.LOGGER.info("[ville revendiquée] #{} ({}) par {}", id, ville.getName(), joueur.getGameProfile().getName());
        return null;
    }

    private static void remettre(final IPermissions perms, final Rank rank, final long flags)
    {
        for (final Action a : Action.values())
        {
            perms.setPermission(rank, a, (flags & a.getFlag()) != 0);
        }
    }

    static void onRevendiquer(final AbandonPaquets.Revendiquer payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                final String refus = revendiquer(player, payload.ville());
                Membres.envoyer(player, new AbandonPaquets.Reponse(refus == null, refus == null ? "" : refus));
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The town hall clicked

    /** Our screen instead of MineColonies' refusal or the town hall's hub (the client stops its own side). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClic(final PlayerInteractEvent.RightClickBlock event)
    {
        if (!(event.getEntity() instanceof final ServerPlayer player) || event.getLevel().isClientSide())
        {
            return;
        }
        final BlockPos pos = event.getPos();
        if (event.getLevel().getBlockState(pos).getBlock() != ModBlocks.blockHutTownHall)
        {
            return;
        }
        final IColony ville = IColonyManager.getInstance().getIColony(event.getLevel(), pos);
        if (ville == null || !abandonnee(ville))
        {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        Membres.envoyer(player, ecran(player, ville));
    }

    public static AbandonPaquets.Ouvrir ecran(final ServerPlayer player, final IColony ville)
    {
        int niveau = 0;
        int habitants = 0;
        try
        {
            niveau = ville.getBuildingManager().getTownHall() == null ? 0 : ville.getBuildingManager().getTownHall().getBuildingLevel();
            habitants = ville.getCitizenManager().getCurrentCitizenCount();
        }
        catch (final RuntimeException e)
        {
            // A half-loaded town: the screen shows zero
        }
        final String refus = refusRevendiquer(player.server, player.getUUID(), ville.getID());
        return new AbandonPaquets.Ouvrir(ville.getID(), ville.getName(), niveau, habitants, RegionalTreasury.get(player.server).balance(ville), refus == null ? "" : refus);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Server life

    /** Sends the abandoned towns' ids to every player. */
    static void diffuser(final MinecraftServer server)
    {
        final AbandonPaquets.Liste liste = new AbandonPaquets.Liste(List.copyOf(AbandonData.get(server).ids()));
        for (final ServerPlayer p : server.getPlayerList().getPlayers())
        {
            Membres.envoyer(p, liste);
        }
    }

    /** The tutorial and the alliances of a player who just left or took a town follow (an ex-member has no town). */
    private static void suivre(final MinecraftServer server, final UUID joueur)
    {
        final ServerPlayer p = server.getPlayerList().getPlayer(joueur);
        if (p != null)
        {
            Tutorial.sync(p);
            Alliances.syncTo(p);
        }
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player && player.getServer() != null)
        {
            Membres.envoyer(player, new AbandonPaquets.Liste(List.copyOf(AbandonData.get(player.server).ids())));
        }
    }

    /**
     * Our own guard: nobody but an Intendant or an operator in creative breaks a block of an abandoned town, whatever
     * MineColonies' flags say. Its « fully abandoned » mode comes back on the instant a player is removed from the town,
     * and {@link #verifier} only turns it off a few seconds later: this closes that window (pré-test, 2026-12-22).
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCasse(final BlockEvent.BreakEvent event)
    {
        if (refuse(event.getPlayer(), event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.literal(REFUS_ABANDONNEE), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPose(final BlockEvent.EntityPlaceEvent event)
    {
        if (event.getEntity() instanceof final Player player && refuse(player, event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
            player.displayClientMessage(Component.literal(REFUS_ABANDONNEE), true);
        }
    }

    private static boolean refuse(@Nullable final Player player, final LevelAccessor level, final BlockPos pos)
    {
        if (player == null || player instanceof FakePlayer || !(level instanceof final Level monde) || monde.isClientSide() || CiteGarde.libre(player))
        {
            return false;
        }
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(monde, pos);
        if (ville == null || !abandonnee(ville))
        {
            return false;
        }
        pasEntierementAbandonnee(ville.getPermissions());
        return true;
    }

    /** Every few seconds, MineColonies' « fully abandoned » mode stays off (a removed player turns it back on). */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % 100 != 37)
        {
            return;
        }
        verifier(event.getServer());
    }

    /** Public for GameTests: the abandoned towns' permissions as they must be. */
    public static void verifier(final MinecraftServer server)
    {
        final AbandonData data = AbandonData.get(server);
        final List<Integer> disparues = new ArrayList<>();
        for (final int id : data.ids())
        {
            final IColony ville = Membres.colonie(server, id);
            if (ville == null)
            {
                continue;
            }
            final IPermissions perms = ville.getPermissions();
            if (!Membership.ABANDONED_OWNER.equals(perms.getOwnerName()) || !Membership.members(ville).isEmpty())
            {
                // Someone made it his by other means (an admin command): it is no longer ours to keep open
                disparues.add(id);
                continue;
            }
            pasEntierementAbandonnee(perms);
        }
        if (!disparues.isEmpty())
        {
            disparues.forEach(data::retirer);
            diffuser(server);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        if (!abonne)
        {
            abonne = true;
            // A deleted town is no longer abandoned, and an id handed to a new town starts clean
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyDeletedModEvent.class, e -> oublier(e.getColony()));
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyCreatedModEvent.class, e -> oublier(e.getColony()));
        }
    }

    private static void oublier(final IColony colony)
    {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && Level.OVERWORLD.equals(colony.getDimension()) && AbandonData.get(server).retirer(colony.getID()) != null)
        {
            diffuser(server);
        }
    }
}
