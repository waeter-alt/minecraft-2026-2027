package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteRegistry;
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
import java.util.List;
import java.util.UUID;

/**
 * Troops that left their colony's garrison for a war. The war says when they arrive ({@link Wars.War#arrivee}), road finished or
 * not, and the battle starts then. On the road they only show: on paper while nobody is near, as real (inert) soldiers when a
 * player is, on the last stretch they can walk before that time.
 * <p>
 * Marches live in memory: when the server stops, the soldiers on the road go back to their garrison.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class WarMarches
{
    private static final int CHECK_EVERY = 20;
    private static final String NAME_TAG = "interregne_war_march";
    /** The fastest the column walks, in blocks per tick. */
    private static final double PAS_MAX = 6 / 20.0;

    private static final class March
    {
        final int attacker;
        final int defender;
        final List<Integer> legion;
        final List<Integer> archers;
        @Nullable BlockPos[] path;
        double progress;
        /** Blocks per tick that bring it to the end of the road on time. */
        double pas;
        final List<UUID> puppets = new ArrayList<>();
        /** Set near its target, or as the player it waits for shows up. */
        @Nullable PointDeDepart.Approche approche;
        /** Fresh troops out of no garrison (Intendance, commands): none to go back to, and not shown on the road. */
        final boolean neuves;

        March(final int attacker, final int defender, final List<Integer> legion, final List<Integer> archers, final boolean neuves)
        {
            this.neuves = neuves;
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

    /** Soldiers on every march. */
    static int soldats()
    {
        return MARCHES.stream().mapToInt(March::size).sum();
    }

    /** Soldiers of this march, 0 without one. */
    public static int effectif(final int attacker, final int defender)
    {
        return MARCHES.stream().filter(m -> m.attacker == attacker && m.defender == defender).mapToInt(March::size).sum();
    }

    /** Same, with the troops offered against the tutorial's rival, who only join on arrival ({@link #arrive}). */
    public static int attendus(final MinecraftServer server, final int attacker, final int defender)
    {
        final boolean renforts = MARCHES.stream().anyMatch(m -> m.attacker == attacker && m.defender == defender && !m.neuves)
                                   && fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, attacker, defender);
        return effectif(attacker, defender)
                 + (renforts ? fr.kodistan.interregne.tutorial.Rivale.RENFORTS_LEGION.size() + fr.kodistan.interregne.tutorial.Rivale.RENFORTS_ARCHERES.size() : 0);
    }

    /** Whether troops march from or against this colony. */
    public static boolean involves(final int colony)
    {
        return MARCHES.stream().anyMatch(m -> m.attacker == colony || m.defender == colony);
    }

    /** These soldiers leave for the war just begun ({@link Guerres}), with their levels. */
    public static void partir(final int attacker, final int defender, final List<Integer> legion, final List<Integer> archers)
    {
        MARCHES.add(new March(attacker, defender, legion, archers, false));
    }

    /** Fresh troops, already there: the battle starts as soon as the ground is loaded and their place found. The war is open. */
    static void partirNeuves(final int attacker, final int defender, final List<Integer> legion, final List<Integer> archers)
    {
        MARCHES.add(new March(attacker, defender, legion, archers, true));
    }

    /** Troops out of nowhere before the defender as soon as its ground is loaded, for the GameTests and the benches: no garrison, no message. */
    public static void lancerEssai(final IColony attacker, final IColony defender, final List<Integer> legion, final List<Integer> archers)
    {
        lancerEssai(attacker, defender, legion, archers, 0);
    }

    /** Same, {@code ticks} from now. The war is begun too when there is none. */
    public static void lancerEssai(final IColony attacker, final IColony defender, final List<Integer> legion, final List<Integer> archers, final long ticks)
    {
        final MinecraftServer server = attacker.getWorld().getServer();
        final Wars wars = Wars.get(server);
        final long now = server.overworld().getGameTime();
        if (wars.declaredBy(attacker.getID(), defender.getID()))
        {
            wars.arriver(attacker.getID(), defender.getID(), now + ticks);
        }
        else
        {
            wars.ouvrir(attacker.getID(), defender.getID(), now, now + ticks, 0, 0);
        }
        partir(attacker.getID(), defender.getID(), legion, archers);
        Alliances.broadcast(server, attacker, defender);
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
        for (final March march : List.copyOf(MARCHES))
        {
            final IColony attacker = colony(server, march.attacker);
            final IColony defender = colony(server, march.defender);
            final Wars.War war = Wars.get(server).war(march.attacker, march.defender);
            if (attacker == null || defender == null || war == null)
            {
                MARCHES.remove(march);
                sendHome(level, march, attacker);
                continue;
            }
            final long now = level.getGameTime();
            if (war.arrivee() == Wars.SANS_ARRIVEE)
            {
                // The tutorial's troops wait for the player; those of a test, for its word
                if (fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(server, march.attacker, march.defender))
                {
                    guetter(level, march, attacker, defender);
                    if (check && fr.kodistan.interregne.tutorial.Rivale.joueurDevant(server, attacker, defender))
                    {
                        Wars.get(server).arriver(march.attacker, march.defender, now);
                    }
                }
                continue;
            }
            final long reste = war.arrivee() - now;
            if (march.approche == null && reste <= PointDeDepart.AVANCE)
            {
                march.approche = new PointDeDepart.Approche(level, attacker, defender);
            }
            if (march.approche != null && approcher(level, march, attacker, defender, war))
            {
                continue;
            }
            if (march.neuves)
            {
                continue;
            }
            avancer(server, march, reste, check);
            if (march.path == null)
            {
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

    /** Where the column is on its road: on the part it can walk before it arrives, at a steady pace. */
    private static void avancer(final MinecraftServer server, final March march, final long reste, final boolean check)
    {
        if (march.path == null)
        {
            final BlockPos[] road = check ? RouteRegistry.get(server).pathBetween(march.attacker, march.defender) : null;
            if (road == null || road.length < 2)
            {
                return;
            }
            march.path = road;
            march.pas = reste <= 0 ? 0 : Math.min(PAS_MAX, (road.length - 1) / (double) reste);
        }
        march.progress = Math.max(0, march.path.length - 1 - march.pas * Math.max(0, reste));
    }

    /**
     * Prepares the ground of the assault, and starts it once the troops are there and the ground ready: thirty seconds late
     * at most, or the war is called off.
     *
     * @return whether the march is over
     */
    private static boolean approcher(final ServerLevel level, final March march, final IColony attacker, final IColony defender, final Wars.War war)
    {
        final PointDeDepart.Approche.Etat etat = march.approche.avancer(PointDeDepart.BUDGET);
        if (level.getGameTime() < war.arrivee())
        {
            if (etat == PointDeDepart.Approche.Etat.PRETE && war.arrivee() - level.getGameTime() <= DefenseVille.AVANT_ARRIVEE)
            {
                rassembler(level, march, attacker, defender);
            }
            return false;
        }
        if (etat == PointDeDepart.Approche.Etat.PRETE)
        {
            arrive(level, march, attacker, defender, war);
            return true;
        }
        if (etat == PointDeDepart.Approche.Etat.IMPOSSIBLE || march.approche.tropTard(war.arrivee()))
        {
            InterregneMod.LOGGER.warn("[war] terrain de {} pas prêt ({}) : la marche de {} est annulée", defender.getName(), etat, attacker.getName());
            Guerres.annuler(level.getServer(), war, "Le terrain devant " + defender.getName() + " n'a pas pu se charger.");
            return true;
        }
        return false;
    }

    /** The rival's guards take their posts as soon as its ground is there, well before the player. */
    private static void guetter(final ServerLevel level, final March march, final IColony attacker, final IColony defender)
    {
        if (DefenseVille.active(defender.getID()) || !fr.kodistan.interregne.tutorial.Rivale.batie(level.getServer(), defender))
        {
            return;
        }
        if (march.approche == null)
        {
            march.approche = new PointDeDepart.Approche(level, attacker, defender);
        }
        if (march.approche.avancer(PointDeDepart.BUDGET) == PointDeDepart.Approche.Etat.PRETE)
        {
            fr.kodistan.interregne.tutorial.Rivale.garnir(level, defender);
            rassembler(level, march, attacker, defender);
        }
    }

    private static void rassembler(final ServerLevel level, final March march, final IColony attacker, final IColony defender)
    {
        if (!DefenseVille.active(defender.getID()))
        {
            DefenseVille.ouvrir(level, attacker.getID(), defender, march.approche.depart(march.legion.size(), march.archers.size()).etendard());
        }
    }

    private static void arrive(final ServerLevel level, final March march, final IColony attacker, final IColony defender, final Wars.War war)
    {
        clearPuppets(level, march);
        final boolean tuto = !march.neuves && fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(level.getServer(), attacker.getID(), defender.getID());
        final List<Integer> legion = tuto ? fr.kodistan.interregne.tutorial.Rivale.RENFORTS_LEGION : List.of();
        final List<Integer> archers = tuto ? fr.kodistan.interregne.tutorial.Rivale.RENFORTS_ARCHERES : List.of();
        final PointDeDepart.Depart depart = march.approche.depart(march.legion.size() + legion.size(), march.archers.size() + archers.size());
        if (tuto && !DefenseVille.active(defender.getID()))
        {
            fr.kodistan.interregne.tutorial.Rivale.garnir(level, defender);
        }
        final String refusal = WarAssaults.lancer(level, attacker, defender, null, march.legion, march.archers, depart, !march.neuves, legion, archers, true);
        if (refusal != null)
        {
            Guerres.annuler(level.getServer(), war, refusal);
            return;
        }
        MARCHES.remove(march);
        Diplomacy.notifyMembers(level.getServer(), attacker, "⚔ Tes troupes donnent l'assaut sur " + defender.getName() + " !");
        Alliances.broadcast(level.getServer(), attacker, defender);
    }

    /**
     * The troops still on the road go home; the war is the caller's business ({@link Guerres}).
     *
     * @return whether there were any
     */
    public static boolean recall(final MinecraftServer server, final IColony attacker, final int defender)
    {
        for (final March march : List.copyOf(MARCHES))
        {
            if (march.attacker == attacker.getID() && march.defender == defender)
            {
                MARCHES.remove(march);
                sendHome(server.overworld(), march, attacker);
                return true;
            }
        }
        return false;
    }

    private static void sendHome(final ServerLevel level, final March march, @Nullable final IColony attacker)
    {
        clearPuppets(level, march);
        DefenseVille.marcheFinie(march.attacker, march.defender);
        ZoneDeBataille.fermer(march.attacker, march.defender);
        if (attacker == null || march.neuves)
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
        if (march.size() > 0)
        {
            Diplomacy.notifyMembers(level.getServer(), attacker, "⚔ Tes troupes rentrent à la garnison." + (homeless > 0 ? " " + homeless + " sans place libre (perdus)." : ""));
        }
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
            sendHome(level, march, colony(event.getServer(), march.attacker));
        }
        MARCHES.clear();
        ticks = 0;
    }
}
