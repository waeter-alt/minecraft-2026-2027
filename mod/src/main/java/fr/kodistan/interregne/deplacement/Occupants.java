package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Habitants, bêtes, joueurs et objets au sol des deux emprises. Qui était dans le bâtiment part avec lui, à la même place, s'il
 * y tient ; sinon, comme celui qui se trouvait à l'arrivée, il est posé sur le sol libre le plus proche, dehors.
 *
 * <p>{@link #reveiller} avant {@link CaptureBatiment#lire} (un dormeur quitte son lit, qui change), {@link #relever} avant
 * {@link CaptureBatiment#retirer}, {@link #placer} une fois tout posé. Personne n'est recréé : mêmes entités, déplacées.
 */
public final class Occupants
{
    /** Autour des emprises, le sol automatique peut monter sur quelqu'un. */
    private static final int ALENTOURS = 24;
    private static final int RAYON = 64;
    /** Un sol dégagé plus bas ou plus haut compte comme plus loin. */
    private static final int POIDS_HAUTEUR = 2;
    /** De quoi se tenir debout : au plus une petite chute, sans dégâts. */
    private static final double CHUTE = 3;
    /** Autour de l'ancienne emprise, une cave dont la sortie passait par le bâtiment. */
    private static final int CAVE = 8;
    /** Au-delà, une grotte ou une galerie est assez grande pour ne pas être une cellule. */
    private static final int CELLULE = 4096;

    private record Occupant(Entity entite, @Nullable Vec3 vers, float angle, boolean dansLePuits)
    {
    }

    private final Transformation t;
    private final List<BoundingBox> interdites;
    private final List<Occupant> occupants;
    private final Set<Entity> libres;
    /** Sous terre près de l'ancienne emprise, avec une sortie : ils doivent encore en avoir une après. */
    private final Set<Entity> souterrains = new HashSet<>();
    private final Set<ChunkPos> chunks = new HashSet<>();
    private int degages;

    private Occupants(final Transformation t, final List<BoundingBox> interdites, final List<Occupant> occupants, final Set<Entity> libres)
    {
        this.t = t;
        this.interdites = interdites;
        this.occupants = occupants;
        this.libres = libres;
    }

    private static AABB boite(final BoundingBox b)
    {
        return AABB.of(b);
    }

    private static boolean compte(final Entity e)
    {
        return e.isAlive() && !e.isSpectator() && !CaptureBatiment.fixe(e);
    }

    /** Dormeurs réveillés, passagers descendus, marches arrêtées, dans les deux emprises. */
    public static void reveiller(final ServerLevel level, final Transformation t)
    {
        final Set<Entity> tous = new HashSet<>(level.getEntities((Entity) null, boite(t.emprise()), Occupants::compte));
        tous.addAll(level.getEntities((Entity) null, boite(t.empriseArrivee()), Occupants::compte));
        for (final Entity e : tous)
        {
            e.ejectPassengers();
            e.stopRiding();
            if (e instanceof AbstractEntityCitizen habitant)
            {
                habitant.getCitizenSleepHandler().onWakeUp();
            }
            if (e instanceof ServerPlayer joueur && joueur.isSleeping())
            {
                joueur.stopSleepInBed(true, true);
            }
            else if (e instanceof LivingEntity vivant && vivant.isSleeping())
            {
                vivant.stopSleeping();
            }
            if (e instanceof Mob mob)
            {
                mob.getNavigation().stop();
            }
        }
    }

    /** Qui est où, sans rien changer. */
    public static Occupants relever(final ServerLevel level, final Transformation t, final SousSol sousSol)
    {
        final BoundingBox arrivee = t.empriseArrivee();
        final AABB zone = boite(t.emprise()).inflate(ALENTOURS);
        final AABB zoneArrivee = boite(arrivee).inflate(ALENTOURS);
        final Set<Entity> proches = new HashSet<>(level.getEntities((Entity) null, zone, Occupants::compte));
        proches.addAll(level.getEntities((Entity) null, zoneArrivee, Occupants::compte));
        for (final BoundingBox b : sousSol.anciennes())
        {
            proches.addAll(level.getEntities((Entity) null, boite(b), Occupants::compte));
        }
        final List<Occupant> occupants = new ArrayList<>();
        final Set<Entity> libres = new HashSet<>();
        for (final Entity e : proches)
        {
            if (sousSol.contient(e))
            {
                occupants.add(new Occupant(e, sousSol.versArrivee(e.position()), t.tourner(e.getYRot()), true));
            }
            else if (t.contient(e.position()))
            {
                occupants.add(new Occupant(e, t.deplacer(e.position()), t.tourner(e.getYRot()), false));
            }
            else if (boite(arrivee).intersects(e.getBoundingBox()) || sousSol.arrivees().stream().anyMatch(b -> boite(b).intersects(e.getBoundingBox())))
            {
                occupants.add(new Occupant(e, null, e.getYRot(), false));
            }
            else if (tient(level, e, e.position()))
            {
                libres.add(e);
            }
        }
        final List<BoundingBox> interdites = new ArrayList<>(sousSol.arrivees());
        interdites.add(arrivee);
        final Occupants o = new Occupants(t, interdites, occupants, libres);
        final AABB cave = boite(t.emprise()).inflate(CAVE);
        final Cavites cavites = new Cavites();
        libres.stream().filter(e -> e instanceof LivingEntity && cave.intersects(e.getBoundingBox().expandTowards(0, 2 * CAVE, 0)) && !enferme(level, e, cavites))
          .forEach(o.souterrains::add);
        return o;
    }

    /** Vrai si aucun passage, porte comprise, ne mène de cette entité au ciel. */
    private static boolean enferme(final ServerLevel level, final Entity e, final Cavites cavites)
    {
        final Set<BlockPos> vus = new HashSet<>();
        final boolean ferme = explorer(level, e.blockPosition(), vus, cavites);
        (ferme ? cavites.fermees : cavites.ouvertes).addAll(vus);
        return ferme;
    }

    /** Un troupeau dans la même grotte ne la fait explorer qu'une fois. */
    private static final class Cavites
    {
        private final Set<BlockPos> ouvertes = new HashSet<>();
        private final Set<BlockPos> fermees = new HashSet<>();
    }

    private static boolean explorer(final ServerLevel level, final BlockPos depart, final Set<BlockPos> vus, final Cavites cavites)
    {
        final Deque<BlockPos> file = new ArrayDeque<>(List.of(depart));
        vus.add(depart);
        while (!file.isEmpty() && vus.size() < CELLULE)
        {
            final BlockPos p = file.poll();
            if (cavites.ouvertes.contains(p) || cavites.fermees.contains(p))
            {
                return cavites.fermees.contains(p);
            }
            if (p.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()))
            {
                return false;
            }
            for (final Direction d : Direction.values())
            {
                final BlockPos q = p.relative(d);
                if (level.hasChunkAt(q) && passe(level, q, level.getBlockState(q)) && vus.add(q))
                {
                    file.add(q);
                }
            }
        }
        return file.isEmpty();
    }

    private static boolean passe(final ServerLevel level, final BlockPos p, final BlockState s)
    {
        return s.getCollisionShape(level, p).isEmpty() || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.CLIMBABLE);
    }

    /** Met chacun à sa place, une fois le bâtiment posé. */
    public void placer(final ServerLevel level)
    {
        for (final Occupant o : occupants)
        {
            final Entity e = o.entite();
            if (!e.isAlive())
            {
                continue;
            }
            chunks.add(e.chunkPosition());
            if (o.vers() != null && peutAller(level, e, o.vers()))
            {
                aller(level, e, o.vers(), o.angle());
            }
            else if (!(e instanceof WaterAnimal && level.getFluidState(e.blockPosition()).isSource() && tient(level, e, e.position())))
            {
                degager(level, e, o.vers() == null ? depart(e) : o.vers(), interdites);
                degages++;
            }
            chunks.add(e.chunkPosition());
        }
        // Le sol a pu monter autour des deux emprises, ou refermer la seule sortie d'une cave
        final Cavites cavites = new Cavites();
        for (final Entity e : libres)
        {
            if (e.isAlive() && (!tient(level, e, e.position()) || souterrains.contains(e) && enferme(level, e, cavites)))
            {
                chunks.add(e.chunkPosition());
                degager(level, e, e.position(), interdites);
                chunks.add(e.chunkPosition());
                degages++;
            }
        }
        for (final Entity e : level.getAllEntities())
        {
            if (e instanceof Mob mob && mob.hasRestriction() && t.contient(mob.getRestrictCenter()))
            {
                mob.restrictTo(t.deplacer(mob.getRestrictCenter()), Math.round(mob.getRestrictRadius()));
            }
        }
    }

    /** Une galerie de mine perdue : on remonte près de la nouvelle mine, pas au-dessus de l'ancienne. */
    private Vec3 depart(final Entity e)
    {
        return interdites.getLast().inflatedBy(ALENTOURS).isInside(e.blockPosition()) ? e.position() : Vec3.atBottomCenterOf(t.nouvelleAncre());
    }

    private static boolean peutAller(final ServerLevel level, final Entity e, final Vec3 vers)
    {
        if (!tient(level, e, vers))
        {
            return false;
        }
        if (e instanceof WaterAnimal)
        {
            return !level.getFluidState(BlockPos.containing(vers)).isEmpty();
        }
        // Un oiseau en vol ou un objet qui tombe n'a pas besoin de sol
        return !(e instanceof LivingEntity) || e.isNoGravity() || e instanceof Player p && p.getAbilities().flying
                 || !level.noCollision(e, boiteEn(e, vers).expandTowards(0, -CHUTE, 0)) || !e.onGround();
    }

    /** Vrai si l'entité n'est prise dans aucun bloc à cette place. */
    static boolean tient(final ServerLevel level, final Entity e, final Vec3 vers)
    {
        return e.noPhysics || !level.getBlockCollisions(e, boiteEn(e, vers).deflate(1.0E-3)).iterator().hasNext();
    }

    private static AABB boiteEn(final Entity e, final Vec3 vers)
    {
        return e.getBoundingBox().move(vers.subtract(e.position()));
    }

    static void aller(final ServerLevel level, final Entity e, final Vec3 vers, final float angle)
    {
        if (e instanceof ServerPlayer joueur)
        {
            joueur.teleportTo(level, vers.x, vers.y, vers.z, angle, joueur.getXRot());
        }
        else
        {
            e.moveTo(vers.x, vers.y, vers.z, angle, e.getXRot());
            e.setYHeadRot(angle);
            e.setYBodyRot(angle);
        }
        e.fallDistance = 0;
    }

    /** Pose l'entité sur le sol naturel à ciel ouvert le plus proche, hors des boîtes interdites. */
    static void degager(final ServerLevel level, final Entity e, final Vec3 depuis, final Collection<BoundingBox> interdites)
    {
        final BlockPos centre = BlockPos.containing(depuis);
        Vec3 meilleur = null;
        double cout = Double.MAX_VALUE;
        // Une bête large ne doit pas dépasser dans le mur
        final int marge = Mth.ceil(e.getBbWidth() / 2);
        for (final boolean naturel : new boolean[] {true, false})
        {
            for (int r = 0; r <= RAYON && r * r <= cout; r++)
            {
                for (int dx = -r; dx <= r; dx++)
                {
                    for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : Math.max(1, 2 * r))
                    {
                        final int x = centre.getX() + dx;
                        final int z = centre.getZ() + dz;
                        if (!level.hasChunk(x >> 4, z >> 4) || interdites.stream().anyMatch(b -> x >= b.minX() - marge && x <= b.maxX() + marge
                                                                                                && z >= b.minZ() - marge && z <= b.maxZ() + marge))
                        {
                            continue;
                        }
                        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                        final double c = dx * dx + dz * dz + Mth.square(POIDS_HAUTEUR * (y - depuis.y));
                        final BlockPos sol = new BlockPos(x, y - 1, z);
                        if (c >= cout || y <= level.getMinBuildHeight() || !level.getFluidState(sol).isEmpty() || !level.getFluidState(sol.above()).isEmpty()
                              || naturel && !Terrain.natural(level.getBlockState(sol)))
                        {
                            continue;
                        }
                        final double dessus = level.getBlockState(sol).getCollisionShape(level, sol).max(net.minecraft.core.Direction.Axis.Y);
                        final Vec3 place = new Vec3(x + 0.5, y - 1 + Math.max(dessus, 0), z + 0.5);
                        if (tient(level, e, place))
                        {
                            meilleur = place;
                            cout = c;
                        }
                    }
                }
            }
            if (meilleur != null)
            {
                break;
            }
        }
        if (meilleur == null)
        {
            final BlockPos toit = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, centre);
            meilleur = Vec3.atBottomCenterOf(toit);
            InterregneMod.LOGGER.warn("Déplacement : aucun sol libre pour {} autour de {}, posé en {}", e, centre.toShortString(), toit.toShortString());
        }
        aller(level, e, meilleur, e.getYRot());
    }

    /** Combien ont été mis dehors, le bâtiment ne pouvant pas les garder. */
    public int degages()
    {
        return degages;
    }

    /** Les chunks quittés ou rejoints par quelqu'un, pour la copie de secours. */
    public Set<ChunkPos> chunks()
    {
        return Set.copyOf(chunks);
    }
}
