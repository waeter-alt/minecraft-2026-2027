package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.jobs.IJob;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.core.colony.buildings.modules.GuardBuildingModule;
import com.minecolonies.core.colony.jobs.JobKnight;
import com.minecolonies.core.colony.jobs.JobRanger;
import fr.kodistan.interregne.economy.TreasuryPayment;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Buying guards. Colonies no longer hire guards from their own population: a légionnaire is bought at the combat academy,
 * an archère at the archery, and both go to a free place in a guard tower or a barracks tower. The troop level is the level
 * of the hut that trains them, and sets the guard's skills and price.
 * <p>
 * A guard that leaves for a war stops being a citizen; {@link GarrisonRoster} keeps it as "at war" until it comes back or
 * falls, so a server that crashes meanwhile sends it home at the next start instead of losing it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Garrison
{
    /** Ticks after the start before the guards cut off by a crash come home: the colonies' buildings are read by then. */
    private static final int STRANDED_DELAY = 100;
    private static int strandedIn = -1;
    private static final int RELOGER = 100;

    public static final int LEGIONNAIRE = 0;
    public static final int ARCHERE = 1;

    /**
     * Price of one guard by troop level (1 to 5).
     */
    private static final long[] PRICE = {60, 120, 220, 360, 550};

    /**
     * Every skill of a bought guard starts at least here, by troop level.
     */
    private static final int[] SKILL = {10, 20, 30, 40, 50};

    private Garrison()
    {
    }

    /** Called once at common setup. A dead guard leaves the roster at once: the next citizen takes his number, and MineColonies draws the UUID from it. */
    public static void subscribe()
    {
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().subscribe(
          com.minecolonies.api.eventbus.events.colony.citizens.CitizenDiedModEvent.class, mort -> {
              final MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
              if (server != null && mort.getCitizen() instanceof ICitizenData garde && garde.getColony() != null)
              {
                  GarrisonRoster.get(server).remove(garde.getColony(), garde);
              }
          });
    }

    /**
     * {@link #LEGIONNAIRE} or {@link #ARCHERE} for a citizen working as knight or ranger, -1 otherwise.
     */
    public static int kindOf(@Nullable final ICitizenData citizen)
    {
        if (citizen == null)
        {
            return -1;
        }
        final IJob<?> job = citizen.getJob();
        return job instanceof JobKnight ? LEGIONNAIRE : job instanceof JobRanger ? ARCHERE : -1;
    }

    /**
     * The level a troop fights at: the current level of the hut that trains its kind, never below 1. A troop follows
     * every upgrade of that hut.
     */
    public static int levelOf(final IColony colony, final int kind)
    {
        return Math.max(1, troopLevel(colony, kind));
    }

    /** Why a school that fell in a battle recruits nobody; read on its button as well. */
    public static final String EN_RUINES = "En ruines : aucune recrue avant sa réparation.";

    /** Every figure of a soldier is in {@link fr.kodistan.interregne.war.Force}. */
    public static double health(final int kind, final int level)
    {
        return fr.kodistan.interregne.war.Force.vie(kind, level);
    }

    public static int skill(final int level)
    {
        return SKILL[clamp(level)];
    }

    private static int clamp(final int level)
    {
        return Math.max(1, Math.min(level, PRICE.length)) - 1;
    }

    public static String hut(final int kind)
    {
        return kind == ARCHERE ? "archery" : "combatacademy";
    }

    public static JobEntry job(final int kind)
    {
        return kind == ARCHERE ? ModJobs.archer.get() : ModJobs.knight.get();
    }

    /**
     * The school a troop is recruited at: it appears next to that hut block, then walks to its tower on its own.
     */
    @org.jetbrains.annotations.Nullable
    private static IBuilding school(final IColony colony, final int kind)
    {
        IBuilding best = null;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(hut(kind)) && (best == null || building.getBuildingLevel() > best.getBuildingLevel()))
            {
                best = building;
            }
        }
        return best;
    }

    public static int troopLevel(final IColony colony, final int kind)
    {
        int best = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(hut(kind)) && !fr.kodistan.interregne.colony.ConstructionManager.enDemolition(building))
            {
                best = Math.max(best, building.getBuildingLevel());
            }
        }
        return Math.min(best, PRICE.length);
    }

    public static long price(final int level)
    {
        return level <= 0 ? 0 : PRICE[Math.min(level, PRICE.length) - 1];
    }

    /** What this town pays for its next guard of that level. */
    public static long price(final IColony colony, final int level)
    {
        return fr.kodistan.interregne.tutorial.Tutorial.recrueOfferte(colony) ? 0 : price(level);
    }

    /**
     * Places in all guard and barracks towers. A tower's places are shared by its kinds.
     */
    public static int cap(final IColony colony)
    {
        int cap = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            int places = 0;
            for (final GuardBuildingModule module : building.getModulesByType(GuardBuildingModule.class))
            {
                places = Math.max(places, module.getModuleMax());
            }
            cap += places;
        }
        return cap;
    }

    /**
     * Guards in all towers, of one kind or (with -1) of all.
     */
    public static int count(final IColony colony, final int kind)
    {
        int count = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            for (final GuardBuildingModule module : building.getModulesByType(GuardBuildingModule.class))
            {
                if (kind < 0 || module.getJobEntry() == job(kind))
                {
                    count += module.getAssignedCitizen().size();
                }
            }
        }
        return count;
    }

    /**
     * A tower module of this kind with a free place, the least crowded tower first.
     */
    @Nullable
    private static GuardBuildingModule freePlace(final IColony colony, final int kind)
    {
        GuardBuildingModule best = null;
        int bestLoad = Integer.MAX_VALUE;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingLevel() <= 0)
            {
                continue;
            }
            for (final GuardBuildingModule module : building.getModulesByType(GuardBuildingModule.class))
            {
                final int load = building.getAllAssignedCitizen().size();
                if (module.getJobEntry() == job(kind) && !module.isFull() && load < bestLoad)
                {
                    best = module;
                    bestLoad = load;
                }
            }
        }
        return best;
    }

    /**
     * Buys one guard, or says why not.
     */
    @Nullable
    public static String buy(final ServerPlayer player, final IColony colony, final int kind)
    {
        // The garrison that defends is the one the colony had before: no topping it up mid-assault (stall rule).
        if (fr.kodistan.interregne.war.WarAssaults.hasAssault(colony))
        {
            return "Impossible pendant une bataille : la garnison est figée.";
        }
        final int level = troopLevel(colony, kind);
        if (level <= 0)
        {
            return kind == ARCHERE ? "Construis d'abord l'Archerie." : "Construis d'abord l'Académie de combat.";
        }
        if (colony.getBuildingManager().getBuildings().values().stream().noneMatch(b -> b.getBuildingLevel() > 0
              && b.getBuildingType().getRegistryName().getPath().equals(hut(kind)) && !fr.kodistan.interregne.war.WarAssaults.isRuined(player.server.overworld(), b.getID())))
        {
            return EN_RUINES;
        }
        final GuardBuildingModule module = freePlace(colony, kind);
        if (module == null)
        {
            return "Plus de place dans la garnison : construis une tour de garde ou agrandis la caserne.";
        }
        final TreasuryPayment payment = TreasuryPayment.pay(player, colony, price(colony, level));
        if (payment == null)
        {
            return "Pas assez de couronnes.";
        }
        if (enlist(player.server, colony, module, kind, level) == null)
        {
            payment.refund(player, colony);
            return "Recrutement impossible pour l'instant.";
        }
        fr.kodistan.interregne.tutorial.Tutorial.onRecrutement(colony, player);
        return null;
    }

    /**
     * A new guard of this kind and level in this tower, free of charge (the caller has paid, or the guard is a survivor
     * coming back from an assault); null if the colony cannot take one more citizen right now.
     */
    @Nullable
    private static ICitizenData enlist(final MinecraftServer server, final IColony colony, final GuardBuildingModule module, final int kind, final int level)
    {
        final ICitizenData citizen = colony.getCitizenManager().createAndRegisterCivilianData();
        if (citizen == null)
        {
            return null;
        }
        citizen.setGenderAndGenerateName(kind == ARCHERE);
        for (final Skill skill : Skill.values())
        {
            final int missing = SKILL[level - 1] - citizen.getCitizenSkillHandler().getLevel(skill);
            if (missing > 0)
            {
                citizen.getCitizenSkillHandler().incrementLevel(skill, missing);
            }
        }
        GarrisonRoster.get(server).add(colony, citizen, kind, level);
        module.assignCitizen(citizen);
        final IBuilding school = school(colony, kind);
        colony.getCitizenManager().spawnOrCreateCivilian(citizen, colony.getWorld(), (school != null ? school : module.getBuilding()).getPosition(), true);
        citizen.getEntity().ifPresent(entity -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity,
          new GuardLookPayload(entity.getId(), kind, level)));
        return citizen;
    }

    /**
     * A survivor of an assault takes back a place in the towers; false if there is no free place any more (the
     * survivor is then lost: the towers were given to new recruits meanwhile).
     */
    public static boolean welcomeBack(final MinecraftServer server, final IColony colony, final int kind, final int level)
    {
        // Home or lost for good: either way no longer at war (one save then holds the new citizen and the war's end together)
        GarrisonRoster.get(server).settle(colony.getID(), kind, level);
        final GuardBuildingModule module = freePlace(colony, kind);
        return module != null && enlist(server, colony, module, kind, level) != null;
    }

    /** A guard that marched out of this colony fell in the assault: it will not come back. */
    public static void fallen(final MinecraftServer server, final IColony colony, final int kind, final int level)
    {
        GarrisonRoster.get(server).settle(colony.getID(), kind, level);
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        // Marches and assaults live in memory: whoever is still at war in the record was cut off by a crash
        GarrisonRoster.get(event.getServer()).strandCampaigns();
        strandedIn = STRANDED_DELAY;
    }

    /** Bought guards whose tower is gone: paid for, and ready to march, but with no place to guard. */
    public static List<ICitizenData> sansPoste(final MinecraftServer server, final IColony colony)
    {
        final java.util.Set<Integer> loges = new java.util.HashSet<>();
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            building.getModulesByType(GuardBuildingModule.class).forEach(module -> module.getAssignedCitizen().forEach(c -> loges.add(c.getId())));
        }
        final List<ICitizenData> gardes = new ArrayList<>();
        for (final Integer id : GarrisonRoster.get(server).guardsOf(colony).keySet())
        {
            final ICitizenData citizen = colony.getCitizenManager().getCivilian(id);
            if (citizen != null && !loges.contains(id))
            {
                gardes.add(citizen);
            }
        }
        return gardes;
    }

    /** Those guards take the free places left, or the next ones built; never in the middle of a battle. */
    static void reloger(final MinecraftServer server, final IColony colony)
    {
        if (fr.kodistan.interregne.war.WarAssaults.hasAssault(colony))
        {
            return;
        }
        for (final ICitizenData citizen : sansPoste(server, colony))
        {
            final GarrisonRoster.Guard garde = GarrisonRoster.get(server).of(colony, citizen);
            final GuardBuildingModule place = garde == null || citizen.getWorkBuilding() != null ? null : freePlace(colony, garde.kind());
            if (place != null && place.assignCitizen(citizen))
            {
                InterregneMod.LOGGER.info("[garnison] {} : {} sans poste, logé en {}", colony.getName(), citizen.getName(), place.getBuilding().getPosition().toShortString());
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % RELOGER == 0)
        {
            IColonyManager.getInstance().getColonies(event.getServer().overworld()).forEach(colony -> reloger(event.getServer(), colony));
        }
        if (strandedIn < 0 || --strandedIn > 0)
        {
            return;
        }
        strandedIn = -1;
        bringBackStranded(event.getServer());
    }

    /**
     * Sends home the guards a crash cut off from their war. One already back among the citizens (the colony was saved
     * before it left, the record after) only gets its roster entry back: it never comes back twice.
     */
    static void bringBackStranded(final MinecraftServer server)
    {
        final GarrisonRoster roster = GarrisonRoster.get(server);
        for (final Map.Entry<Integer, List<GarrisonRoster.Campaigner>> entry : roster.takeStranded().entrySet())
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(entry.getKey(), server.overworld());
            if (colony == null)
            {
                continue;
            }
            int back = 0;
            int homeless = 0;
            for (final GarrisonRoster.Campaigner campaigner : entry.getValue())
            {
                final ICitizenData still = colony.getCitizenManager().getCivilian(campaigner.citizen());
                if (still != null && still.getUUID().equals(campaigner.uuid()))
                {
                    if (roster.of(colony, still) == null)
                    {
                        roster.add(colony, still, campaigner.kind(), campaigner.level());
                    }
                    continue;
                }
                final GuardBuildingModule module = freePlace(colony, campaigner.kind());
                if (module != null && enlist(server, colony, module, campaigner.kind(), campaigner.level()) != null)
                {
                    back++;
                }
                else
                {
                    homeless++;
                }
            }
            InterregneMod.LOGGER.info("[garnison] {} : {} soldat(s) rentré(s) d'une guerre coupée par un arrêt brutal, {} sans place libre",
              colony.getName(), back, homeless);
        }
    }

    /**
     * Bought guards of this kind available for an assault.
     */
    public static int available(final MinecraftServer server, final IColony colony, final int kind)
    {
        int count = 0;
        final fr.kodistan.interregne.politics.AllyAid aid = fr.kodistan.interregne.politics.AllyAid.get(server);
        for (final Map.Entry<Integer, GarrisonRoster.Guard> entry : GarrisonRoster.get(server).guardsOf(colony).entrySet())
        {
            if (entry.getValue().kind() == kind && !aid.isGuest(colony.getID(), entry.getKey(), entry.getValue().uuid()))
            {
                count++;
            }
        }
        return count;
    }

    /**
     * Takes {@code wanted} bought guards of this kind out of the colony (best levels first) to march on an enemy:
     * they leave their tower and the colony's citizens. Returns the levels of those who left.
     */
    public static List<Integer> depart(final MinecraftServer server, final IColony colony, final int kind, final int wanted)
    {
        final GarrisonRoster roster = GarrisonRoster.get(server);
        final fr.kodistan.interregne.politics.AllyAid aid = fr.kodistan.interregne.politics.AllyAid.get(server);
        final List<Map.Entry<Integer, GarrisonRoster.Guard>> pool = new ArrayList<>();
        for (final Map.Entry<Integer, GarrisonRoster.Guard> entry : roster.guardsOf(colony).entrySet())
        {
            // An ally's contingent defends this colony: it never marches for it
            if (entry.getValue().kind() == kind && !aid.isGuest(colony.getID(), entry.getKey(), entry.getValue().uuid()))
            {
                pool.add(entry);
            }
        }
        pool.sort((x, y) -> Integer.compare(y.getValue().level(), x.getValue().level()));
        final List<Integer> levels = new ArrayList<>();
        for (final Map.Entry<Integer, GarrisonRoster.Guard> entry : pool)
        {
            if (levels.size() >= wanted)
            {
                break;
            }
            final ICitizenData citizen = colony.getCitizenManager().getCivilian(entry.getKey());
            if (citizen == null)
            {
                continue;
            }
            roster.leave(colony, entry.getKey(), entry.getValue());
            dismiss(server, colony, citizen);
            levels.add(entry.getValue().level());
        }
        return levels;
    }

    /**
     * Takes a bought guard out of the colony for good: its entity, its tower place, its roster entry and its citizen.
     */
    public static void dismiss(final MinecraftServer server, final IColony colony, final ICitizenData citizen)
    {
        citizen.getEntity().ifPresent(entity -> entity.remove(Entity.RemovalReason.DISCARDED));
        final IBuilding tower = citizen.getWorkBuilding();
        if (tower != null)
        {
            for (final GuardBuildingModule module : tower.getModulesByType(GuardBuildingModule.class))
            {
                if (module.hasAssignedCitizen(citizen))
                {
                    module.removeCitizen(citizen);
                }
            }
        }
        GarrisonRoster.get(server).remove(colony, citizen);
        colony.getCitizenManager().removeCivilian(citizen);
    }

    /**
     * A soldier of an ally's contingent ({@code AllyAid}): a guest of this colony's towers of its kind, beyond their
     * capacity, appearing next to its tower. Null when the colony has no built tower for that kind.
     */
    @Nullable
    public static ICitizenData enlistGuest(final MinecraftServer server, final IColony colony, final int kind, final int level)
    {
        GuardBuildingModule best = null;
        int bestLoad = Integer.MAX_VALUE;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingLevel() <= 0)
            {
                continue;
            }
            for (final GuardBuildingModule module : building.getModulesByType(GuardBuildingModule.class))
            {
                final int load = building.getAllAssignedCitizen().size();
                if (module.getJobEntry() == job(kind) && load < bestLoad)
                {
                    best = module;
                    bestLoad = load;
                }
            }
        }
        if (best == null)
        {
            return null;
        }
        final ICitizenData citizen = colony.getCitizenManager().createAndRegisterCivilianData();
        if (citizen == null)
        {
            return null;
        }
        citizen.setGenderAndGenerateName(kind == ARCHERE);
        final int lvl = Math.max(1, Math.min(level, PRICE.length));
        for (final Skill skill : Skill.values())
        {
            final int missing = SKILL[lvl - 1] - citizen.getCitizenSkillHandler().getLevel(skill);
            if (missing > 0)
            {
                citizen.getCitizenSkillHandler().incrementLevel(skill, missing);
            }
        }
        GarrisonRoster.get(server).add(colony, citizen, kind, lvl);
        final boolean assigned;
        fr.kodistan.interregne.politics.AllyAid.enlisting(citizen);
        try
        {
            assigned = best.assignCitizen(citizen);
        }
        finally
        {
            fr.kodistan.interregne.politics.AllyAid.enlisting(null);
        }
        if (!assigned)
        {
            GarrisonRoster.get(server).remove(colony, citizen);
            colony.getCitizenManager().removeCivilian(citizen);
            return null;
        }
        colony.getCitizenManager().spawnOrCreateCivilian(citizen, colony.getWorld(), best.getBuilding().getPosition(), true);
        citizen.getEntity().ifPresent(entity -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity,
          new GuardLookPayload(entity.getId(), kind, lvl)));
        return citizen;
    }
}
