package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalQueues;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.economy.ImperialBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Builds the read payloads of /admin. Each request is checked for the operator again; a refusal sends nothing at all.
 */
public final class AdminSnapshots
{
    private AdminSnapshots()
    {
    }

    public static void onRequest(final ServerPlayer player, final AdminRequestPayload request)
    {
        if (!Admin.isAdmin(player))
        {
            InterregneMod.LOGGER.warn("[admin] lecture de la page {} refusée à {} : pas opérateur", request.page(), player.getGameProfile().getName());
            return;
        }
        send(player, request);
    }

    static void send(final ServerPlayer player, final AdminRequestPayload request)
    {
        final CustomPacketPayload payload = build(player, request);
        if (payload != null)
        {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /**
     * The answer to a request, null for none (not an operator, out of bounds, no town). Public for the GameTests.
     */
    @Nullable
    public static CustomPacketPayload build(final ServerPlayer player, final AdminRequestPayload request)
    {
        if (!Admin.isAdmin(player))
        {
            return null;
        }
        final MinecraftServer server = player.server;
        return switch (request.page())
        {
            case AdminRequestPayload.TESTS -> {
                final IColony colony = fr.kodistan.interregne.politics.Politics.resolveColony(server, request.arg());
                yield colony == null ? null : chantiers(colony);
            }
            case AdminRequestPayload.ARENE -> arene(server);
            case AdminRequestPayload.GUERRES -> guerres(server);
            case AdminRequestPayload.DONJONS -> donjons(server);
            case AdminRequestPayload.VILLES -> villes(server);
            case AdminRequestPayload.JOUEURS -> joueurs(server);
            case AdminRequestPayload.JOURNAL -> request.pageJournal() < 0 ? null : AdminJournal.get(server).page(request.pageJournal(), request.filtre());
            case AdminRequestPayload.SERVEUR -> Admin.header(player);
            case AdminRequestPayload.ECONOMIE -> economie(server);
            default -> null;
        };
    }

    /**
     * The « Économie » page: the imperial Treasury, the Hôtel des Ventes' day, its caravans on the road, its dearest lots.
     */
    public static fr.kodistan.interregne.admin.net.AdminEconomiePayload economie(final MinecraftServer server)
    {
        final var day = fr.kodistan.interregne.cite.services.HdvLedger.get(server).today();
        final List<fr.kodistan.interregne.admin.net.AdminEconomiePayload.CaravaneRow> caravanes = new ArrayList<>();
        final double pace = Math.max(0.01, fr.kodistan.interregne.Config.CARAVAN_BLOCKS_PER_SECOND.get());
        for (final fr.kodistan.interregne.commerce.Contract contract : fr.kodistan.interregne.commerce.Contracts.get(server).all())
        {
            if (!contract.hotelVentes() || contract.retourAVide())
            {
                continue;
            }
            final IColony seller = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(contract.seller, server.overworld());
            final int cells = Math.max(1, contract.path.length - 1);
            caravanes.add(new fr.kodistan.interregne.admin.net.AdminEconomiePayload.CaravaneRow(seller == null ? "?" : seller.getName(), contract.quantity,
              contract.total(), (int) Math.round(100.0 * contract.progress / cells), (long) Math.ceil((cells - contract.progress) / pace)));
        }
        final var shelves = fr.kodistan.interregne.cite.services.ResaleStock.get(server);
        final List<fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow> lots = new ArrayList<>();
        shelves.lots().stream()
          .sorted(Comparator.comparingLong((fr.kodistan.interregne.cite.services.ResaleStock.Lot lot) -> fr.kodistan.interregne.cite.services.Appraisal.resale(lot.item())).reversed())
          .limit(fr.kodistan.interregne.admin.net.AdminEconomiePayload.MAX_LOTS)
          .forEach(lot -> lots.add(new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow(
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(lot.item().getItem()).toString(), lot.item().getHoverName().getString(), lot.count(),
            fr.kodistan.interregne.cite.services.Appraisal.resale(lot.item()))));
        return new fr.kodistan.interregne.admin.net.AdminEconomiePayload(fr.kodistan.interregne.politics.Empire.get(server).treasury(), day.date(), day.boughtUnits(),
          day.boughtPaid(), day.soldUnits(), day.soldTaken(), day.margin(), caravanes, shelves.lots().size(), fr.kodistan.interregne.cite.services.ResaleStock.MAX_LOTS, lots);
    }

    static int warCount(final Wars wars)
    {
        return wars.all().size();
    }

    private static long seconds(final long ticks)
    {
        return (ticks + 19) / 20;
    }

    public static AdminVillesPayload villes(final MinecraftServer server)
    {
        final RegionalTreasury banks = RegionalTreasury.get(server);
        final Wars wars = Wars.get(server);
        final long now = server.overworld().getGameTime();
        final List<AdminVillesPayload.VilleRow> rows = new ArrayList<>();
        final List<IColony> colonies = new ArrayList<>(Membership.overworldColonies(server));
        colonies.sort(Comparator.comparingInt(IColony::getID));
        for (final IColony colony : colonies)
        {
            final IBuilding hall = colony.getBuildingManager().getTownHall();
            final int members = (int) colony.getPermissions().getPlayers().keySet().stream().filter(id -> Membership.isMember(colony, id)).count();
            final boolean atWar = wars.all().stream().anyMatch(w -> w.attacker() == colony.getID() || w.defender() == colony.getID());
            rows.add(new AdminVillesPayload.VilleRow(colony.getID(), colony.getName(), colony.getPermissions().getOwnerName(),
              hall == null ? 0 : hall.getBuildingLevel(), Influence.get(server, colony.getID()), banks.balance(colony), banks.capacity(colony), members,
              colony.getCitizenManager().getCurrentCitizenCount(), atWar, seconds(wars.shieldLeft(colony.getID(), now)),
              ConstructionManager.sitesOf(colony).size(), fr.kodistan.interregne.politics.membres.MembresData.get(server).places(colony.getID()),
              (int) colony.getCitizenManager().getCitizens().stream().filter(c -> c.getCitizenDiseaseHandler().isSick()).count(),
              (int) colony.getCitizenManager().getCitizens().stream()
                .filter(c -> c.getSaturation() < com.minecolonies.api.util.constant.CitizenConstants.LOW_SATURATION).count(),
              gens(colony)));
        }
        return new AdminVillesPayload(rows);
    }

    /** The members of a town, its owner first. */
    private static List<AdminVillesPayload.Membre> gens(final IColony colony)
    {
        final UUID owner = colony.getPermissions().getOwner();
        return Membership.members(colony).stream()
          .sorted(Comparator.comparing((com.minecolonies.api.colony.permissions.ColonyPlayer m) -> !m.getID().equals(owner)))
          .map(m -> new AdminVillesPayload.Membre(m.getID(), m.getName()))
          .toList();
    }

    private static long attente(final MinecraftServer server, final UUID id)
    {
        final long left = fr.kodistan.interregne.politics.membres.MembresData.get(server).attenteFin(id) - fr.kodistan.interregne.politics.membres.Membres.now();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    public static AdminJoueursPayload joueurs(final MinecraftServer server)
    {
        final ImperialBank bank = ImperialBank.get(server);
        final Empire empire = Empire.get(server);
        final List<AdminJoueursPayload.JoueurRow> rows = new ArrayList<>();
        final Set<UUID> seen = new HashSet<>();
        for (final ServerPlayer online : server.getPlayerList().getPlayers())
        {
            seen.add(online.getUUID());
            final IColony colony = Membership.colonyOf(server, online.getUUID());
            rows.add(new AdminJoueursPayload.JoueurRow(online.getUUID(), online.getGameProfile().getName(), colony == null ? "" : colony.getName(), true,
              Wallet.value(new PlayerMainInvWrapper(online.getInventory())), bank.balance(online.getUUID()), empire.isIntendant(online.getUUID()),
              place(server, online), attente(server, online.getUUID())));
        }
        final Map<UUID, String> offline = new LinkedHashMap<>();
        for (final IColony colony : Membership.overworldColonies(server))
        {
            colony.getPermissions().getPlayers().keySet().stream().filter(id -> !seen.contains(id) && Membership.isMember(colony, id))
              .forEach(id -> offline.putIfAbsent(id, nameOf(server, id)));
        }
        offline.forEach((id, name) -> {
            final IColony colony = Membership.colonyOf(server, id);
            rows.add(new AdminJoueursPayload.JoueurRow(id, name, colony == null ? "" : colony.getName(), false, -1, bank.balance(id),
              empire.isIntendant(id), "", attente(server, id)));
        });
        return new AdminJoueursPayload(rows);
    }

    private static String nameOf(final MinecraftServer server, final UUID id)
    {
        final GameProfile profile = server.getProfileCache() == null ? null : server.getProfileCache().get(id).orElse(null);
        return profile != null ? profile.getName() : id.toString().substring(0, 8);
    }

    private static String place(final MinecraftServer server, final ServerPlayer player)
    {
        final Level level = player.level();
        if (ArenaDimensions.isArena(level))
        {
            final String arena = ArenaSessions.arenaOf(player);
            final ArenaDefinition def = arena == null ? null : Arenas.get(arena);
            return "Arène : " + (def != null ? def.name() : "?");
        }
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (def.dungeon() && AdminActions.dedicated(server, def) == level)
            {
                return PortalConfig.name(def);
            }
        }
        if (level.dimension() == Level.OVERWORLD)
        {
            final var zone = Empire.get(server).cityZone();
            if (zone != null && zone.contains(level.dimension().location().toString(), player.getX(), player.getZ(), false))
            {
                return "Cité";
            }
            return "Monde";
        }
        return level.dimension().location().getPath();
    }

    public static AdminGuerresPayload guerres(final MinecraftServer server)
    {
        final Wars wars = Wars.get(server);
        final long now = server.overworld().getGameTime();
        final long notice = Diplomacy.noticeTicks();
        final List<AdminGuerresPayload.GuerreRow> rows = new ArrayList<>();
        for (final Wars.War war : wars.all())
        {
            final IColony defender = IColonyManager.getInstance().getColonyByWorld(war.defender(), server.overworld());
            final boolean assault = WarAssaults.assaulting(war.attacker(), war.defender());
            final long left = wars.noticeLeft(war.attacker(), war.defender(), now, notice);
            final float capture = assault && defender != null ? WarAssaults.captureProgress(defender) : -1F;
            rows.add(new AdminGuerresPayload.GuerreRow(war.attacker(), war.defender(), AdminJournal.townName(server, war.attacker()),
              AdminJournal.townName(server, war.defender()), left == 0, seconds(left), assault, assault && defender != null ? WarAssaults.secondsLeft(defender) : 0,
              capture < 0 ? 0 : Math.round(capture * 100), WarMarches.marching(war.attacker(), war.defender())));
        }
        final List<AdminGuerresPayload.BouclierRow> shields = new ArrayList<>();
        wars.shields().forEach((id, until) -> {
            final long left = Math.max(0, until - now);
            if (left > 0)
            {
                shields.add(new AdminGuerresPayload.BouclierRow(id, AdminJournal.townName(server, id), seconds(left)));
            }
        });
        final List<AdminGuerresPayload.AllianceRow> alliances = new ArrayList<>();
        for (final int[] pair : fr.kodistan.interregne.politics.Alliances.get(server).alliedPairs())
        {
            alliances.add(new AdminGuerresPayload.AllianceRow(pair[0], pair[1], AdminJournal.townName(server, pair[0]), AdminJournal.townName(server, pair[1])));
        }
        return new AdminGuerresPayload(rows, shields, alliances);
    }

    public static AdminArenePayload arene(final MinecraftServer server)
    {
        final ArenaRotation.Forcing forcing = ArenaState.get(server).forcing();
        final String open = ArenaRuntime.open();
        final byte statut = switch (ArenaRuntime.status())
        {
            case OPEN -> AdminArenePayload.STATUT_OUVERTE;
            case PREPARING -> AdminArenePayload.STATUT_POSE;
            case FAILED -> AdminArenePayload.STATUT_ECHEC;
            case CLOSED -> AdminArenePayload.STATUT_FERMEE;
        };
        final List<AdminArenePayload.ArenaRow> rows = new ArrayList<>();
        final List<ArenaDefinition> all = new ArrayList<>(Arenas.all());
        all.sort(Comparator.comparing(ArenaDefinition::id));
        for (final ArenaDefinition arena : all)
        {
            rows.add(new AdminArenePayload.ArenaRow(arena.id(), arena.name(), ArenaRuntime.openable(server, arena.id()),
              ArenaSessions.playersIn(server, arena.id()).size()));
        }
        final List<AdminArenePayload.EventRow> events = new ArrayList<>();
        final ArenaEventClock.Status now = ArenaEvents.status();
        for (final String id : ArenaEvents.eventIds())
        {
            final String phase = now.running() && now.event().equals(id) ? now.phase().name() : "";
            events.add(new AdminArenePayload.EventRow(id, EventNames.of(id), phase));
        }
        return new AdminArenePayload(Admin.mode(forcing), forcing.arena() == null ? "" : forcing.arena(), open == null ? "" : open, statut,
          portalLinked(), rows, events);
    }

    /** The church portal leads to the open arena (2026-12-16: it enters through ArenaSessions.enter). */
    private static boolean portalLinked()
    {
        return true;
    }

    public static AdminDonjonsPayload donjons(final MinecraftServer server)
    {
        final List<AdminDonjonsPayload.DonjonRow> rows = new ArrayList<>();
        final long now = server.overworld().getGameTime();
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (!def.dungeon())
            {
                continue;
            }
            final String line = PortalQueues.key(def);
            final List<AdminDonjonsPayload.FileRow> queue = new ArrayList<>();
            for (final UUID id : PortalService.QUEUES.peek(line))
            {
                final long since = PortalService.QUEUES.since(line, id);
                queue.add(new AdminDonjonsPayload.FileRow(nameOf(server, id), since < 0 ? 0 : seconds(Math.max(0, now - since))));
            }
            final PortalConfig.Destination d = PortalConfig.destination(def);
            final ServerLevel dedicated = AdminActions.dedicated(server, def);
            final List<String> inside = dedicated == null ? List.of() : dedicated.players().stream().map(p -> p.getGameProfile().getName()).toList();
            rows.add(new AdminDonjonsPayload.DonjonRow(def.id(), PortalConfig.name(def), d == null ? "" : d.dimension() + " " + (int) d.x() + " " + (int) d.y()
                                                                                                            + " " + (int) d.z(), dedicated != null, queue, inside));
        }
        return new AdminDonjonsPayload(rows);
    }

    public static AdminChantiersPayload chantiers(final IColony colony)
    {
        final List<AdminChantiersPayload.ChantierRow> rows = new ArrayList<>();
        for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(colony))
        {
            final byte genre = site.wall() ? AdminChantiersPayload.MURAILLE : site.demolition() ? AdminChantiersPayload.DEMOLITION : AdminChantiersPayload.BATIMENT;
            // The translation key, read by the client: a dedicated server has no mod language files (it sent the raw key, ADM-01)
            final String name = site.building() != null ? site.building().getBuildingDisplayName() : "Muraille";
            rows.add(new AdminChantiersPayload.ChantierRow(site.anchor().asLong(), genre, name, site.targetLevel(), Math.round(site.progress() * 100), true));
        }
        return new AdminChantiersPayload(colony.getID(), rows);
    }
}
