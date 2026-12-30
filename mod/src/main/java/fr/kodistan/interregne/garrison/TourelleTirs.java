package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.deplacement.RemappageMod;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Guard towers and barracks shoot at the foes in range ({@link Tourelle} holds the values and the targeting rule). One pass
 * every {@link Tourelle#PAS_TICKS} ticks over the loaded colonies; a turret only scans when its next shot is due, sleeps
 * with no player around, and its arrows in the air are capped per building and per colony.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TourelleTirs
{
    /** Where a turret stands in its cycle, by building. */
    private static final Map<BlockPos, Etat> ETATS = new HashMap<>();
    /** Arrows shot by colony, for the colony cap. */
    private static final Map<Integer, long[]> PAR_COLONIE = new HashMap<>();

    private static final class Etat
    {
        long prochainTir;
        long vu;
        int niveau = -1;
        long originesDu;
        List<Vec3> origines = List.of();
        final long[] tirs = new long[Tourelle.MAX_FLECHES_TOUR * Tourelle.MAX_TOURS];
    }

    /**
     * Dev only ({@code TourelleScenario}): a headless test server has no player, so the turrets would all sleep. Never set
     * outside a scenario.
     */
    private static boolean joueursIgnores;

    private TourelleTirs()
    {
    }

    public static void setJoueursIgnores(final boolean value)
    {
        joueursIgnores = value;
    }

    /** A moved turret keeps its place in the shooting cycle; where its arrows start is worked out again. */
    public static void transferer(final BlockPos before, final BlockPos after)
    {
        RemappageMod.transferer(ETATS, before.immutable(), after.immutable());
        final Etat etat = ETATS.get(after);
        if (etat != null)
        {
            etat.originesDu = 0;
            etat.origines = List.of();
        }
    }

    /** The arrow starts of a turret as last computed (for tests), empty when it never looked. */
    public static List<Vec3> originesConnues(final BlockPos building)
    {
        final Etat etat = ETATS.get(building);
        return etat == null ? List.of() : etat.origines;
    }

    /**
     * Whether this death is a turret's kill for this colony: the arrow itself, or the fire a level 5 arrow lit, within
     * {@link #CREDIT_FEU_TICKS} of its hit. Counted as the garrison's, like a guard's kill.
     */
    public static boolean tueeParTourelle(final LivingEntity victim, final net.minecraft.world.damagesource.DamageSource source, final int colonie)
    {
        if (source.getDirectEntity() instanceof FlecheTourelle arrow)
        {
            return arrow.colonie() == colonie;
        }
        if (!source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) || !victim.getPersistentData().contains(FlecheTourelle.MARQUE))
        {
            return false;
        }
        final net.minecraft.nbt.CompoundTag mark = victim.getPersistentData().getCompound(FlecheTourelle.MARQUE);
        return mark.getInt("colonie") == colonie && victim.level().getGameTime() - mark.getLong("quand") <= CREDIT_FEU_TICKS;
    }

    /** A flaming arrow lights its target for 5 s: a burn death this soon after the hit is the turret's. */
    private static final int CREDIT_FEU_TICKS = 20 * 8;

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % Tourelle.PAS_TICKS != 0 || !Config.TOURELLES.get())
        {
            return;
        }
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            if (!(colony.getWorld() instanceof ServerLevel level))
            {
                continue;
            }
            try
            {
                tickColony(level, colony);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Turrets failed for colony {}", colony.getID(), e);
            }
        }
        if (event.getServer().getTickCount() % 1200 == 0)
        {
            final long now = event.getServer().overworld().getGameTime();
            ETATS.values().removeIf(etat -> now - etat.vu > 1200);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        ETATS.clear();
        PAR_COLONIE.clear();
    }

    private static void tickColony(final ServerLevel level, final IColony colony)
    {
        // The tutorial's rival has its four guards: arrows from nowhere killed the band once they had fallen
        if (fr.kodistan.interregne.tutorial.Rivale.estRivale(level.getServer(), colony.getID()))
        {
            return;
        }
        final long now = level.getGameTime();
        IColony attaquant = null;
        Predicate<Entity> ennemi = null;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final int niveau = building.getBuildingLevel();
            if (!Tourelle.tire(niveau) || !Tourelle.BATIMENTS.contains(building.getBuildingType().getRegistryName().getPath()))
            {
                continue;
            }
            final BlockPos pos = building.getPosition();
            final Etat etat = ETATS.computeIfAbsent(pos, p -> new Etat());
            etat.vu = now;
            if (now < etat.prochainTir || !level.isPositionEntityTicking(pos)
                  || !joueursIgnores && !level.hasNearbyAlivePlayer(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, Tourelle.RAYON_JOUEUR))
            {
                continue;
            }
            // A tower brought down in an assault keeps its level until rebuilt: its ruin doesn't shoot
            if (WarAssaults.isRuined(level, pos))
            {
                etat.prochainTir = now + Tourelle.ATTENTE_SANS_CIBLE;
                continue;
            }
            if (Config.TOURELLE_GARDE_REQUISE.get() && building.getAllAssignedCitizen().isEmpty())
            {
                etat.prochainTir = now + Tourelle.ATTENTE_SANS_CIBLE;
                continue;
            }
            if (ennemi == null)
            {
                attaquant = attaquant(colony);
                ennemi = ennemi(colony, attaquant);
            }
            if (etat.niveau != niveau || now >= etat.originesDu)
            {
                // A tower's top only moves with an upgrade or a repair: looked at again now and then, not at every shot
                etat.niveau = niveau;
                etat.originesDu = now + 20 * 60;
                etat.origines = origines(level, building);
            }
            final long[] colonie = PAR_COLONIE.computeIfAbsent(colony.getID(), id -> new long[Tourelle.MAX_FLECHES_COLONIE]);
            boolean tire = false;
            final int plafond = Tourelle.MAX_FLECHES_TOUR * etat.origines.size();
            for (final Vec3 origine : etat.origines)
            {
                if (Tourelle.enVol(etat.tirs, now) >= plafond || Tourelle.enVol(colonie, now) >= Tourelle.MAX_FLECHES_COLONIE)
                {
                    break;
                }
                if (tirer(level, origine, niveau, ennemi, colony.getID(), pos) != null)
                {
                    Tourelle.noter(etat.tirs, now);
                    Tourelle.noter(colonie, now);
                    tire = true;
                }
            }
            etat.prochainTir = now + (tire ? Tourelle.cadence(niveau) : Tourelle.ATTENTE_SANS_CIBLE);
        }
    }

    /** The colony assaulting this one right now, or null. */
    @Nullable
    private static IColony attaquant(final IColony colony)
    {
        for (final IColony[] pair : WarAssaults.running())
        {
            if (pair[1].getID() == colony.getID())
            {
                return pair[0];
            }
        }
        return null;
    }

    /**
     * What an entity is to this colony ({@link Tourelle.Cible}). {@code attaquant} is the colony assaulting it now, or null.
     */
    public static Tourelle.Cible cible(final Entity entity, final IColony colony, @Nullable final IColony attaquant)
    {
        if (entity instanceof AbstractEntityCitizen)
        {
            return Tourelle.Cible.CITOYEN;
        }
        if (entity instanceof Player player)
        {
            return Tourelle.joueur(colony.getPermissions().isColonyMember(player), attaquant != null && attaquant.getPermissions().isColonyMember(player),
              attaquant != null);
        }
        if (entity instanceof AssaultTroop troop)
        {
            return Tourelle.troupe(troop.getColony() == null ? -1 : troop.getColony().getID(), colony.getID());
        }
        if (entity instanceof Enemy && !(entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null))
        {
            return Tourelle.Cible.MONSTRE;
        }
        return Tourelle.Cible.NEUTRE;
    }

    /** The foes of this colony: alive, attackable (no creative player), and an enemy by the rule. */
    public static Predicate<Entity> ennemi(final IColony colony, @Nullable final IColony attaquant)
    {
        return entity -> entity instanceof LivingEntity living && living.isAlive() && living.attackable() && !living.isSpectator()
                           && !(living instanceof Player player && (player.isCreative() || player.isSpectator()))
                           && Tourelle.ennemi(cible(entity, colony, attaquant));
    }

    /**
     * Shoots one arrow from {@code origine} at the nearest foe in range it can see, or returns null when there is none.
     */
    @Nullable
    public static FlecheTourelle tirer(final ServerLevel level, final Vec3 origine, final int niveau, final Predicate<Entity> ennemi, final int colonie,
      @Nullable final BlockPos batiment)
    {
        final double portee = Tourelle.portee(niveau);
        LivingEntity best = null;
        double bestDist = portee * portee;
        for (final LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(origine, origine).inflate(portee), ennemi::test))
        {
            final double dist = entity.distanceToSqr(origine);
            if (dist <= bestDist && voit(level, origine, entity))
            {
                best = entity;
                bestDist = dist;
            }
        }
        if (best == null)
        {
            return null;
        }
        final FlecheTourelle arrow = new FlecheTourelle(level, origine.x, origine.y, origine.z, ennemi, colonie, batiment);
        // Vanilla multiplies the base damage by the arrow's speed when it lands
        arrow.setBaseDamage(Tourelle.degats(niveau) / Tourelle.VITESSE);
        if (Tourelle.enflammee(niveau))
        {
            arrow.igniteForSeconds(Tourelle.DUREE_VIE_FLECHE / 20.0F + 1.0F);
        }
        final double dx = best.getX() - origine.x;
        final double dy = best.getY(0.5D) - origine.y;
        final double dz = best.getZ() - origine.z;
        final double horizontal = Math.sqrt(dx * dx + dz * dz);
        // Same lift as the assault archers' arrows: enough arc for the range, the drop is small at this speed
        arrow.shoot(dx, dy + horizontal * 0.1D, dz, Tourelle.VITESSE, Tourelle.IMPRECISION);
        level.addFreshEntity(arrow);
        level.playSound(null, origine.x, origine.y, origine.z, SoundEvents.ARROW_SHOOT, SoundSource.BLOCKS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
        return arrow;
    }

    private static boolean voit(final ServerLevel level, final Vec3 origine, final LivingEntity target)
    {
        final Vec3 eye = target.getEyePosition();
        return level.clip(new ClipContext(origine, eye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS
                 || level.clip(new ClipContext(origine, target.position().add(0, target.getBbHeight() * 0.5D, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
          CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    /**
     * Where the arrows leave: the top of the tower. A guard tower has one, the highest column of its plan; the barracks one per
     * tower, the highest column of each quarter of what is built of its plan (its towers stand in the corners). Plans are padded
     * to their level 5 size, so a low level only fills part of its box: the quarters are cut in the built part, and a quarter
     * with nothing {@link Tourelle#HAUTEUR_MIN_TOUR} above the hut has no tower, so no start.
     */
    static List<Vec3> origines(final ServerLevel level, final IBuilding building)
    {
        return origines(level, building.getPosition(), building.getCorners(), Caserne.is(building));
    }

    /** {@link #origines(ServerLevel, IBuilding)} from the hut, the plan's corners (lowest, highest) and whether it is the barracks. */
    public static List<Vec3> origines(final ServerLevel level, final BlockPos pos, @Nullable final Tuple<BlockPos, BlockPos> corners, final boolean caserne)
    {
        if (corners == null || corners.getA().equals(corners.getB()))
        {
            return List.of(depart(pos.getX(), pos.getZ(), Math.max(pos.getY() + 1, hauteur(level, pos.getX(), pos.getZ(), Integer.MAX_VALUE))));
        }
        final int x1 = Math.min(corners.getA().getX(), corners.getB().getX());
        final int x2 = Math.max(corners.getA().getX(), corners.getB().getX());
        final int z1 = Math.min(corners.getA().getZ(), corners.getB().getZ());
        final int z2 = Math.max(corners.getA().getZ(), corners.getB().getZ());
        final int top = Math.max(corners.getA().getY(), corners.getB().getY());
        // A box without height (not computed yet) can't cap the search: anything up to the build height then
        final int maxY = top - pos.getY() < 4 ? Integer.MAX_VALUE : top + 2;
        final int[][] h = new int[x2 - x1 + 1][z2 - z1 + 1];
        final int tall = pos.getY() + Tourelle.HAUTEUR_MIN_TOUR;
        int bx1 = Integer.MAX_VALUE;
        int bx2 = Integer.MIN_VALUE;
        int bz1 = Integer.MAX_VALUE;
        int bz2 = Integer.MIN_VALUE;
        for (int x = x1; x <= x2; x++)
        {
            for (int z = z1; z <= z2; z++)
            {
                final int y = hauteur(level, x, z, maxY);
                h[x - x1][z - z1] = y;
                if (y >= tall)
                {
                    bx1 = Math.min(bx1, x);
                    bx2 = Math.max(bx2, x);
                    bz1 = Math.min(bz1, z);
                    bz2 = Math.max(bz2, z);
                }
            }
        }
        if (bx1 > bx2)
        {
            // Nothing standing (a ruin, or not built yet): from just above the hut
            return List.of(depart(pos.getX(), pos.getZ(), pos.getY() + 1));
        }
        if (!caserne)
        {
            return List.of(plusHaut(h, x1, z1, bx1, bx2, bz1, bz2, Integer.MIN_VALUE));
        }
        final int mx = (bx1 + bx2) / 2;
        final int mz = (bz1 + bz2) / 2;
        final List<Vec3> tours = new ArrayList<>(Tourelle.MAX_TOURS);
        for (final int[] q : new int[][] {{bx1, mx, bz1, mz}, {mx + 1, bx2, bz1, mz}, {bx1, mx, mz + 1, bz2}, {mx + 1, bx2, mz + 1, bz2}})
        {
            final Vec3 start = plusHaut(h, x1, z1, q[0], q[1], q[2], q[3], tall);
            if (start != null)
            {
                tours.add(start);
            }
        }
        return tours;
    }

    /** First free height of a column, or MIN_VALUE when its chunk isn't loaded or it rises above {@code maxY} (not the tower). */
    private static int hauteur(final ServerLevel level, final int x, final int z, final int maxY)
    {
        if (!level.hasChunkAt(new BlockPos(x, 0, z)))
        {
            return Integer.MIN_VALUE;
        }
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return y <= maxY ? y : Integer.MIN_VALUE;
    }

    /** The highest column of a rectangle of {@code h} (at least {@code min}), or null; the arrow leaves a block above it. */
    @Nullable
    private static Vec3 plusHaut(final int[][] h, final int x0, final int z0, final int x1, final int x2, final int z1, final int z2, final int min)
    {
        int bestX = 0;
        int bestZ = 0;
        int bestY = Integer.MIN_VALUE;
        for (int x = x1; x <= x2; x++)
        {
            for (int z = z1; z <= z2; z++)
            {
                final int y = h[x - x0][z - z0];
                if (y >= min && y > bestY)
                {
                    bestX = x;
                    bestZ = z;
                    bestY = y;
                }
            }
        }
        return bestY == Integer.MIN_VALUE ? null : depart(bestX, bestZ, bestY);
    }

    /** Clear of the battlements: 1.2 above the first free block. */
    private static Vec3 depart(final int x, final int z, final int free)
    {
        return new Vec3(x + 0.5D, free + 1.2D, z + 0.5D);
    }
}
