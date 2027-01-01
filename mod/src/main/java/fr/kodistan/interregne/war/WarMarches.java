package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Troops that left their colony's garrison for a war, walking the war road to the enemy, like a caravan: on paper while
 * nobody is near, as real (inert) soldiers when a player is. They wait for the road while it is being built; if none
 * can be traced they go straight to the enemy. At the end of the road the assault starts with them.
 * <p>
 * Marches live in memory: when the server stops, the soldiers on the road go back to their garrison.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class WarMarches
{
    private static final int CHECK_EVERY = 20;
    private static final String NAME_TAG = "interregne_war_march";

    private static final class March
    {
        final int attacker;
        final int defender;
        final List<Integer> legion;
        final List<Integer> archers;
        @Nullable BlockPos[] path;
        double progress;
        final List<UUID> puppets = new ArrayList<>();
        boolean announced;
        /** Set near its target, or as the player it waits for shows up. */
        @Nullable PointDeDepart.Approche approche;
        /** Game time at which it reached its target, or -1. */
        long arrivee = -1;

        March(final int attacker, final int defender, final List<Integer> legion, final List<Integer> archers)
        {
            this.attacker = attacker;
            this.defender = defender;
            this.legion = legion;
            this.archers = archers;
        }

        int size()
        {
            return legion.size() + archers.size();
        }
    }

    private static final List<March> MARCHES = new ArrayList<>();
    private static int ticks;

    private WarMarches()
    {
    }

    /**
     * Whether this entity shows a march on the road: never saved with its chunk, never hurt, and only in the world while
     * its march stands (see {@link #onJoin}).
     */
    public static boolean isPuppet(final Entity entity)
    {
        return entity instanceof AssaultTroop && entity.getTags().contains(NAME_TAG);
    }

    /**
     * A march puppet joins the world only when its march puts it there. One read back from a chunk (saved before puppets
     * were left out of the save, or by a crash) belongs to no march any more: it would stand on the road for good.
     */
    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && isPuppet(event.getEntity())
              && MARCHES.stream().noneMatch(march -> march.puppets.contains(event.getEntity().getUUID())))
        {
            event.setCanceled(true);
        }
    }

    public static boolean marching(final int attacker, final int defender)
    {
        return MARCHES.stream().anyMatch(m -> m.attacker == attacker && m.defender == defender);
    }

    /** The soldiers of one march shown on the road now, for the blue and red of {@link CampsSync}. */
    record Visibles(int attaquant, int defenseur, List<UUID> soldats) {}

    static List<Visibles> visibles()
    {
        return MARCHES.stream().filter(march -> !march.puppets.isEmpty())
          .map(march -> new Visibles(march.attacker, march.defender, List.copyOf(march.puppets))).toList();
    }

    /** Marches under way, for /admin. */
    public static int count()
    {
        return MARCHES.size();
    }

    /** Calls every march back home (the admin pause): the soldiers go back to their garrisons. */
    public static void recallAll(final MinecraftServer server)
    {
        for (final March march : new ArrayList<>(MARCHES))
        {
            final IColony attacker = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(march.attacker, server.overworld());
            MARCHES.remove(march);
            sendHome(server.overworld(), march, attacker, "⚔ Les troupes en marche sont rappelées : le jeu est en pause.");
        }
    }

    /** Whether troops on the march still have one of these cells ahead of them. */
    public static boolean parcourt(final java.util.function.Predicate<BlockPos> cellule)
    {
        for (final March march : MARCHES)
        {
            for (int i = (int) march.progress; march.path != null && i < march.path.length; i++)
            {
                if (cellule.test(march.path[i]))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether troops march from or against this colony. */
    public static boolean involves(final int colony)
    {
        return MARCHES.stream().anyMatch(m -> m.attacker == colony || m.defender == colony);
    }

    /**
     * Takes the chosen soldiers out of the attacker's garrison (best levels first) and sets them on the road.
     *
     * @return a human-readable refusal, or null when the troops are on their way.
     */
    @Nullable
    public static String start(final MinecraftServer server, final IColony attacker, final IColony defender, final int legionnaires, final int archers)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return fr.kodistan.interregne.admin.Pause.REFUS;
        }
        // Against the tutorial's rival, offered troops join: the player may send none of his own (tutorial.Rivale)
        final boolean tuto = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, attacker.getID(), defender.getID());
        if (legionnaires < 0 || archers < 0 || legionnaires + archers == 0 && !tuto)
        {
            return "Choisis au moins un soldat.";
        }
        if (!Diplomacy.mayAssault(server, attacker.getID(), defender.getID()))
        {
            return "Aucune guerre ouverte contre cette ville (ou préavis en cours).";
        }
        final String locked = fr.kodistan.interregne.politics.WarRules.lockRefusal(server, attacker.getID(), defender.getID());
        if (locked != null)
        {
            return locked;
        }
        if (marching(attacker.getID(), defender.getID()) || WarAssaults.assaulting(attacker.getID(), defender.getID()))
        {
            return "Tes troupes sont déjà en campagne contre cette ville.";
        }
        if (Garrison.available(server, attacker, Garrison.LEGIONNAIRE) < legionnaires
              || Garrison.available(server, attacker, Garrison.ARCHERE) < archers)
        {
            return "Pas assez de soldats dans la garnison.";
        }
        final List<Integer> legion = Garrison.depart(server, attacker, Garrison.LEGIONNAIRE, legionnaires);
        final List<Integer> bows = Garrison.depart(server, attacker, Garrison.ARCHERE, archers);
        MARCHES.add(new March(attacker.getID(), defender.getID(), legion, bows));
        if (tuto)
        {
            fr.kodistan.interregne.tutorial.Rivale.onDepart(server, attacker, defender);
        }
        if (tuto)
        {
            Diplomacy.notifyMembers(server, attacker, "⚔ Tes troupes t'attendent devant " + defender.getName() + ".");
        }
        else
        {
            Diplomacy.notifyMembers(server, attacker, "⚔ " + legion.size() + (legion.size() > 1 ? " légionnaires et " : " légionnaire et ") + bows.size()
              + (bows.size() > 1 ? " archères" : " archère") + " quittent la ville pour marcher sur " + defender.getName() + ".");
        }
        return null;
    }

    /** Troops out of nowhere on the road, for the GameTests and the pictures: no garrison, no message. */
    public static void lancerEssai(final IColony attacker, final IColony defender, final List<Integer> legion, final List<Integer> archers)
    {
        MARCHES.add(new March(attacker.getID(), defender.getID(), legion, archers));
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (MARCHES.isEmpty())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final ServerLevel level = server.overworld();
        final boolean check = ++ticks % CHECK_EVERY == 0;
        final Iterator<March> it = MARCHES.iterator();
        while (it.hasNext())
        {
            final March march = it.next();
            final IColony attacker = colony(server, march.attacker);
            final IColony defender = colony(server, march.defender);
            if (attacker == null || defender == null || !Diplomacy.mayAssault(server, march.attacker, march.defender))
            {
                it.remove();
                sendHome(level, march, attacker, "⚔ La guerre est finie : les troupes en marche rentrent à la garnison.");
                continue;
            }
            if (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, march.attacker, march.defender))
            {
                // The tutorial's assault waits for the player: fought without him, he would win a war he never saw
                if (march.approche == null && check && fr.kodistan.interregne.tutorial.Rivale.joueurDevant(server, attacker, defender))
                {
                    march.approche = new PointDeDepart.Approche(level, attacker, defender);
                    march.arrivee = level.getGameTime();
                }
                if (march.approche != null && approcher(level, march, attacker, defender))
                {
                    it.remove();
                }
                continue;
            }
            if (march.path == null)
            {
                if (check)
                {
                    march.path = pathFor(server, march, defender);
                }
                continue;
            }
            final double pas = Config.CARAVAN_BLOCKS_PER_SECOND.get() / 20.0;
            march.progress = Math.min(march.path.length - 1, march.progress + pas);
            if (march.approche == null && (march.path.length - 1 - march.progress) / pas <= PointDeDepart.AVANCE)
            {
                march.approche = new PointDeDepart.Approche(level, attacker, defender);
            }
            if (march.arrivee < 0 && march.progress >= march.path.length - 1)
            {
                march.arrivee = level.getGameTime();
            }
            if (march.approche != null && approcher(level, march, attacker, defender))
            {
                it.remove();
                continue;
            }
            if (check)
            {
                showOrHide(level, march);
            }
            else
            {
                movePuppets(level, march);
            }
        }
    }

    /**
     * The road to follow, or null while it is still being built. Without any possible road, the troops go straight
     * to the enemy.
     */
    @Nullable
    private static BlockPos[] pathFor(final MinecraftServer server, final March march, final IColony defender)
    {
        final BlockPos[] road = RouteRegistry.get(server).pathBetween(march.attacker, march.defender);
        if (road != null && road.length > 1)
        {
            if (!march.announced)
            {
                Diplomacy.notifyMembers(server, colony(server, march.attacker), "⚔ La troupe s'engage sur la route de guerre.");
                march.announced = true;
            }
            return road;
        }
        if (WarRoad.building(march.attacker, march.defender))
        {
            if (!march.announced)
            {
                Diplomacy.notifyMembers(server, colony(server, march.attacker), "⚔ La troupe attend la fin du chantier de la route de guerre.");
                march.announced = true;
            }
            return null;
        }
        // No road and none on the way: straight to the enemy
        return new BlockPos[] {defender.getCenter()};
    }

    /**
     * Prepares the ground of the assault, and starts it once the troops are there and the ground ready: thirty seconds late
     * at most, or they go home.
     *
     * @return whether the march is over
     */
    private static boolean approcher(final ServerLevel level, final March march, final IColony attacker, final IColony defender)
    {
        final PointDeDepart.Approche.Etat etat = march.approche.avancer(PointDeDepart.BUDGET);
        if (march.arrivee < 0)
        {
            return false;
        }
        if (etat == PointDeDepart.Approche.Etat.PRETE)
        {
            arrive(level, march, attacker, defender);
            return true;
        }
        if (etat == PointDeDepart.Approche.Etat.IMPOSSIBLE || march.approche.tropTard(march.arrivee))
        {
            InterregneMod.LOGGER.warn("[war] terrain de {} pas prêt ({}) : la marche de {} est annulée", defender.getName(), etat, attacker.getName());
            sendHome(level, march, attacker, "⚔ Le terrain devant " + defender.getName() + " n'a pas pu se charger : tes troupes rentrent à la garnison.");
            return true;
        }
        return false;
    }

    private static void arrive(final ServerLevel level, final March march, final IColony attacker, final IColony defender)
    {
        clearPuppets(level, march);
        final boolean tuto = fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(level.getServer(), attacker.getID(), defender.getID());
        final List<Integer> legion = tuto ? fr.kodistan.interregne.tutorial.Rivale.RENFORTS_LEGION : List.of();
        final List<Integer> archers = tuto ? fr.kodistan.interregne.tutorial.Rivale.RENFORTS_ARCHERES : List.of();
        final PointDeDepart.Depart depart = march.approche.depart(march.legion.size() + legion.size(), march.archers.size() + archers.size());
        if (tuto)
        {
            fr.kodistan.interregne.tutorial.Rivale.garnir(level, defender, depart.etendard());
        }
        final String refusal = WarAssaults.lancer(level, attacker, defender, null, march.legion, march.archers, depart, true, legion, archers);
        if (refusal != null)
        {
            sendHome(level, march, attacker, "⚔ Arrivées devant " + defender.getName() + ", les troupes ne peuvent pas attaquer. "
              + refusal + " Elles rentrent à la garnison.");
            return;
        }
        Diplomacy.notifyMembers(level.getServer(), attacker, "⚔ Tes troupes donnent l'assaut sur " + defender.getName() + " !");
        Alliances.broadcast(level.getServer(), attacker, defender);
    }

    /**
     * Calls back the troops still on the road.
     *
     * @return a human-readable refusal, or null when they were called back.
     */
    @Nullable
    public static String recall(final MinecraftServer server, final IColony attacker, final int defender)
    {
        final Iterator<March> it = MARCHES.iterator();
        while (it.hasNext())
        {
            final March march = it.next();
            if (march.attacker == attacker.getID() && march.defender == defender)
            {
                it.remove();
                sendHome(server.overworld(), march, attacker, "⚔ Les troupes en marche sont rappelées.");
                return null;
            }
        }
        return "Aucune troupe en marche contre elle.";
    }

    private static void sendHome(final ServerLevel level, final March march, @Nullable final IColony attacker, final String line)
    {
        clearPuppets(level, march);
        ZoneDeBataille.fermer(march.attacker, march.defender);
        if (attacker == null)
        {
            return;
        }
        fr.kodistan.interregne.tutorial.Rivale.onRetour(level.getServer(), attacker, march.defender);
        int homeless = 0;
        for (final int troopLevel : march.legion)
        {
            homeless += Garrison.welcomeBack(level.getServer(), attacker, Garrison.LEGIONNAIRE, troopLevel) ? 0 : 1;
        }
        for (final int troopLevel : march.archers)
        {
            homeless += Garrison.welcomeBack(level.getServer(), attacker, Garrison.ARCHERE, troopLevel) ? 0 : 1;
        }
        Diplomacy.notifyMembers(level.getServer(), attacker, line + (homeless > 0 ? " " + homeless + " sans place libre dans la garnison (perdus)." : ""));
        final IColony defender = colony(level.getServer(), march.defender);
        if (defender != null)
        {
            Alliances.broadcast(level.getServer(), attacker, defender);
        }
    }

    // ---- puppets: the march made visible, like the caravans ----

    private static void showOrHide(final ServerLevel level, final March march)
    {
        final BlockPos at = march.path[(int) march.progress];
        if (!playerNear(level, at) || !level.isLoaded(at))
        {
            clearPuppets(level, march);
            return;
        }
        march.puppets.removeIf(id -> {
            final Entity e = level.getEntity(id);
            return e == null || !e.isAlive();
        });
        while (march.puppets.size() < march.size())
        {
            final int slot = march.puppets.size();
            final boolean legion = slot < march.legion.size();
            final EntityType<? extends AssaultTroop> type = legion ? WarEntities.LEGIONNAIRE.get() : WarEntities.ARCHER.get();
            final AssaultTroop troop = type.create(level);
            if (troop == null)
            {
                break;
            }
            final int troopLevel = legion ? march.legion.get(slot) : march.archers.get(slot - march.legion.size());
            if (troopLevel > 0)
            {
                troop.setTroopLevel(troopLevel);
            }
            troop.setNoAi(true);
            troop.setSilent(true);
            troop.setInvulnerable(true);
            troop.addTag(NAME_TAG);
            final IColony attacker = colony(level.getServer(), march.attacker);
            if (attacker != null)
            {
                troop.setSenderColor(fr.kodistan.interregne.colony.ColonyColors.rgb(attacker));
            }
            if (attacker != null && slot == 0)
            {
                troop.setCustomName(Component.literal("⚔ Troupes de " + attacker.getName()).withColor(fr.kodistan.interregne.colony.ColonyColors.rgb(attacker)));
                troop.setCustomNameVisible(true);
            }
            // Outlined like the troops of an assault: the effect is what has to be applied (WarAssaults.spawnTroops)
            troop.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, true, false));
            place(troop, march, slot);
            // Listed before it joins: the join check lets in only the puppets of a march
            march.puppets.add(troop.getUUID());
            if (!level.addFreshEntity(troop))
            {
                march.puppets.remove(troop.getUUID());
                break;
            }
            CampsSync.presser();
        }
        movePuppets(level, march);
    }

    private static void movePuppets(final ServerLevel level, final March march)
    {
        for (int slot = 0; slot < march.puppets.size(); slot++)
        {
            final Entity troop = level.getEntity(march.puppets.get(slot));
            if (troop != null)
            {
                place(troop, march, slot);
            }
        }
    }

    /** In column, two abreast, each pair a block and a half behind the one before. */
    private static void place(final Entity troop, final March march, final int slot)
    {
        final double p = Math.max(0, march.progress - (slot / 2) * 1.5);
        final int index = (int) p;
        final BlockPos a = march.path[index];
        final BlockPos b = march.path[Math.min(index + 1, march.path.length - 1)];
        final double t = p - index;
        final double dx = b.getX() - a.getX();
        final double dz = b.getZ() - a.getZ();
        final double length = Math.max(1e-6, Math.sqrt(dx * dx + dz * dz));
        final double side = slot % 2 == 0 ? -0.6 : 0.6;
        final double x = a.getX() + 0.5 + dx * t - dz / length * side;
        final double z = a.getZ() + 0.5 + dz * t + dx / length * side;
        final float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        troop.setPos(x, a.getY() + 1.0, z);
        troop.setYRot(yaw);
        troop.setYHeadRot(yaw);
        troop.setYBodyRot(yaw);
        troop.setDeltaMovement(Vec3.ZERO);
        troop.fallDistance = 0;
    }

    private static void clearPuppets(final ServerLevel level, final March march)
    {
        for (final UUID id : march.puppets)
        {
            final Entity troop = level.getEntity(id);
            if (troop != null)
            {
                troop.discard();
            }
        }
        march.puppets.clear();
    }

    private static boolean playerNear(final ServerLevel level, final BlockPos at)
    {
        final double distance = Config.CARAVAN_SHOW_DISTANCE.get();
        for (final ServerPlayer player : level.players())
        {
            if (player.distanceToSqr(at.getX(), player.getY(), at.getZ()) < distance * distance)
            {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static IColony colony(final MinecraftServer server, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        final ServerLevel level = event.getServer().overworld();
        for (final March march : new ArrayList<>(MARCHES))
        {
            sendHome(level, march, colony(event.getServer(), march.attacker), "⚔ Marche interrompue (arrêt du serveur) : les troupes rentrent à la garnison.");
        }
        MARCHES.clear();
        ticks = 0;
    }
}
