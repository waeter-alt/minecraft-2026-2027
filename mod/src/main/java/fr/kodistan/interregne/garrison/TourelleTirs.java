package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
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

    private TourelleTirs()
    {
    }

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
                  || !level.hasNearbyAlivePlayer(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, Tourelle.RAYON_JOUEUR))
            {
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
                if (tirer(level, origine, niveau, ennemi) != null)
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
    public static FlecheTourelle tirer(final ServerLevel level, final Vec3 origine, final int niveau, final Predicate<Entity> ennemi)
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
        final FlecheTourelle arrow = new FlecheTourelle(level, origine.x, origine.y, origine.z, ennemi);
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
     * Where the arrows leave: the top of the tower. A guard tower has one, the highest column of its footprint; the barracks
     * has four, the highest column of each quarter of its footprint (its towers stand in the corners of the plan).
     */
    static List<Vec3> origines(final ServerLevel level, final IBuilding building)
    {
        final BlockPos pos = building.getPosition();
        final Tuple<BlockPos, BlockPos> corners = building.getCorners();
        if (corners == null || corners.getA().equals(corners.getB()))
        {
            return List.of(sommet(level, pos.getX(), pos.getZ(), pos.getY()));
        }
        final int x1 = Math.min(corners.getA().getX(), corners.getB().getX());
        final int x2 = Math.max(corners.getA().getX(), corners.getB().getX());
        final int z1 = Math.min(corners.getA().getZ(), corners.getB().getZ());
        final int z2 = Math.max(corners.getA().getZ(), corners.getB().getZ());
        final int top = Math.max(corners.getA().getY(), corners.getB().getY());
        // A box without height (not computed yet) can't cap the search: anything up to the build height then
        final int maxY = top - pos.getY() < 4 ? Integer.MAX_VALUE : top + 2;
        if (!Caserne.is(building))
        {
            return List.of(plusHaut(level, x1, x2, z1, z2, pos.getY(), maxY));
        }
        final int mx = (x1 + x2) / 2;
        final int mz = (z1 + z2) / 2;
        final List<Vec3> tours = new ArrayList<>(Tourelle.MAX_TOURS);
        tours.add(plusHaut(level, x1, mx, z1, mz, pos.getY(), maxY));
        tours.add(plusHaut(level, mx + 1, x2, z1, mz, pos.getY(), maxY));
        tours.add(plusHaut(level, x1, mx, mz + 1, z2, pos.getY(), maxY));
        tours.add(plusHaut(level, mx + 1, x2, mz + 1, z2, pos.getY(), maxY));
        return tours;
    }

    /**
     * The highest column of a rectangle, sampled every other block, no higher than the plan's top (a tree or a neighbour's
     * roof is not the tower); the arrow leaves a block above it, clear of the battlements.
     */
    private static Vec3 plusHaut(final ServerLevel level, final int x1, final int x2, final int z1, final int z2, final int minY, final int maxY)
    {
        int bestX = (x1 + x2) / 2;
        int bestZ = (z1 + z2) / 2;
        int bestY = Integer.MIN_VALUE;
        for (int x = x1; x <= x2; x += 2)
        {
            for (int z = z1; z <= z2; z += 2)
            {
                if (!level.hasChunkAt(new BlockPos(x, minY, z)))
                {
                    continue;
                }
                final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y <= maxY && y > bestY)
                {
                    bestX = x;
                    bestZ = z;
                    bestY = y;
                }
            }
        }
        return new Vec3(bestX + 0.5D, Math.max(minY + 1, bestY == Integer.MIN_VALUE ? minY + 1 : bestY) + 1.2D, bestZ + 0.5D);
    }

    private static Vec3 sommet(final ServerLevel level, final int x, final int z, final int minY)
    {
        return plusHaut(level, x, x, z, z, minY, Integer.MAX_VALUE);
    }
}
