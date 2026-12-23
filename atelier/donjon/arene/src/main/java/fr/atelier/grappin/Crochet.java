// [claude-build] Le crochet (grappin 2 puis 3) : touche instantanement le point vise, dans la portee (Luca, 2026-12-21 : « fait que ce soit
// hitscan (trajet instant) » ; lancer), et ne s'accroche qu'a un point d'ancrage (tag donjon:ancrages) ; sur tout autre bloc il ne tient pas.
// Le vol pas a pas (tick) reste pour un crochet cree autrement. Accroche, il ne tire plus le joueur : le balancier est
// calcule chez le joueur (GrappinClient), comme tout mouvement de joueur dans Minecraft. Ici, cote serveur : decrocher quand le
// joueur s'accroupit ou s'eloigne, et pas de degats de chute tant qu'il est tenu par la corde (ils reviennent apres le lacher).
package fr.atelier.grappin;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Crochet extends ThrowableItemProjectile {
    private static final EntityDataAccessor<Boolean> ACCROCHE = SynchedEntityData.defineId(Crochet.class, EntityDataSerializers.BOOLEAN);

    private int tempsAccroche = 0;

    public Crochet(EntityType<? extends Crochet> type, Level level) {
        super(type, level);
    }

    public Crochet(Level level, LivingEntity lanceur) {
        super(Grappin.CROCHET.get(), lanceur, level);
    }

    /** Les crochets en jeu lances par ce joueur. */
    public static List<Crochet> crochetsDe(Player joueur) {
        double r = Reglages.PORTEE.get() + 20;
        return joueur.level().getEntitiesOfClass(Crochet.class, joueur.getBoundingBox().inflate(r), c -> c.getOwner() == joueur);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACCROCHE, false);
    }

    public boolean estAccroche() {
        return this.entityData.get(ACCROCHE);
    }

    private int accrocheA = -1;                 // cote client : tick ou le crochet s'est accroche (les griffes serrent alors l'ancrage)

    int accrocheA() {
        return accrocheA;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> donnee) {
        super.onSyncedDataUpdated(donnee);
        if (ACCROCHE.equals(donnee) && estAccroche() && accrocheA < 0) {
            accrocheA = this.tickCount;
        }
    }

    @Override
    protected Item getDefaultItem() {
        return Grappin.GRAPPIN.get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;                                     // le crochet file tout droit
    }

    @Override
    public void tick() {
        if (!estAccroche()) {
            Vec3 avant = position();
            super.tick();
            if (isRemoved() || estAccroche()) {
                return;
            }
            Entity lanceur = getOwner();
            if (!level().isClientSide) {
                if (aimanter(avant, position())) {
                    return;                             // il a frole un point d'ancrage : accroche
                }
                if (lanceur == null || lanceur.distanceTo(this) > Reglages.PORTEE.get()) {
                    discard();                          // trop loin sans trouver d'ancrage : le crochet revient
                }
            }
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            return;
        }
        Entity lanceur = getOwner();
        if (!(lanceur instanceof Player joueur) || !joueur.isAlive() || joueur.level() != level()
                || joueur.distanceTo(this) > Reglages.PORTEE.get() + 8) {
            discard();
            return;
        }
        tempsAccroche++;
        if (tempsAccroche > 4 && joueur.isShiftKeyDown()) {     // s'accroupir : lacher (la vitesse est gardee chez le joueur)
            rappeler();
            return;
        }
        if (tempsAccroche > 400) {                              // securite : une traction ne dure jamais 20 s
            rappeler();
            return;
        }
        joueur.fallDistance = 0;                        // tenu par la corde : la chute ne compte qu'a partir du lacher
    }

    /**
     * Le tir instantane : le trajet du regard jusqu'a la portee est parcouru d'un coup, avec les memes regles que le vol (un monstre sur le
     * trajet arrete le crochet, un point d'ancrage touche ou frole l'accroche, tout autre bloc le fait tomber). Le crochet n'apparait que
     * s'il tient, deja accroche : la traction commence au tick suivant, comme avant. Rend true s'il s'est accroche.
     */
    public static boolean lancer(Level level, Player joueur) {
        Vec3 oeil = joueur.getEyePosition();
        Vec3 fin = oeil.add(joueur.getLookAngle().scale(Reglages.PORTEE.get()));
        Crochet crochet = new Crochet(level, joueur);
        crochet.setPos(oeil.x, oeil.y, oeil.z);
        BlockHitResult bloc = level.clip(new ClipContext(oeil, fin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, crochet));
        Vec3 arret = bloc.getType() == HitResult.Type.MISS ? fin : bloc.getLocation();
        EntityHitResult cible = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level, crochet, oeil, arret,
                crochet.getBoundingBox().expandTowards(arret.subtract(oeil)).inflate(1.0), crochet::canHitEntity);
        if (cible != null) {
            arret = cible.getLocation();                                    // un monstre sur le trajet : le crochet ne passe pas
        }
        // Le premier ancrage le long du trajet gagne, touche en plein ou frole : le vol pas a pas d'avant prenait aussi le premier rencontre.
        Prise frolee = crochet.chercher(oeil, arret);
        boolean pleine = cible == null && bloc.getType() == HitResult.Type.BLOCK && level.getBlockState(bloc.getBlockPos()).is(Grappin.ANCRAGES);
        boolean tient = true;
        if (pleine && (frolee == null || oeil.distanceTo(bloc.getLocation()) <= frolee.t)) {
            crochet.accrocher(bloc.getLocation(), bloc.getBlockPos());
        } else if (frolee != null) {
            crochet.accrocher(frolee.point, frolee.pos);
        } else {
            tient = false;
        }
        if (!tient) {
            level.playSound(null, arret.x, arret.y, arret.z, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.8F, 1.6F);
            if (level instanceof net.minecraft.server.level.ServerLevel serveur) {
                serveur.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, arret.x, arret.y, arret.z, 6, 0.1, 0.1, 0.1, 0.05);
            }
            return false;
        }
        level.addFreshEntity(crochet);
        return true;
    }

    private void accrocher(Vec3 point, BlockPos ancrage) {
        setPos(point.x, point.y, point.z);
        setDeltaMovement(Vec3.ZERO);
        this.entityData.set(ACCROCHE, true);
        AnneauTraction.accroche(level(), ancrage);                          // un anneau de traction se tire quand on s'y accroche
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Un point d'ancrage frole : sa position, sa distance le long du trajet (t, en blocs), et le point de sa face ou poser le crochet. */
    private record Prise(BlockPos pos, double t, Vec3 point) {
    }

    /** Aide a la visee : si le trajet de ce tick passe pres d'un point d'ancrage visible, le crochet s'y accroche. */
    private boolean aimanter(Vec3 de, Vec3 a) {
        Prise p = chercher(de, a);
        if (p == null) {
            return false;
        }
        accrocher(p.point, p.pos);
        return true;
    }

    /** Le premier point d'ancrage visible que le trajet de..a frole (a moins de AIMANT blocs), ou null. */
    private Prise chercher(Vec3 de, Vec3 a) {
        double r = Reglages.AIMANT.get();
        if (r <= 0) {
            return null;
        }
        BlockPos meilleur = null;
        double tmin = Double.MAX_VALUE;
        Vec3 dir = a.subtract(de);
        double lg = dir.length();
        int n = (int) Math.ceil(r);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(Math.min(de.x, a.x) - n, Math.min(de.y, a.y) - n, Math.min(de.z, a.z) - n),
                BlockPos.containing(Math.max(de.x, a.x) + n, Math.max(de.y, a.y) + n, Math.max(de.z, a.z) + n))) {
            if (!level().getBlockState(p).is(Grappin.ANCRAGES)) {
                continue;
            }
            Vec3 c = Vec3.atCenterOf(p);
            double t = lg < 1.0E-6 ? 0 : Math.max(0, Math.min(1, c.subtract(de).dot(dir) / (lg * lg)));
            double d = c.distanceTo(de.add(dir.scale(t))) - 0.5;            // distance du trajet a la surface du bloc (a peu pres)
            if (d < r && t * lg < tmin) {
                ClipContext vue = new ClipContext(de.add(dir.scale(t)), c, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this);
                BlockHitResult h = level().clip(vue);
                if (h.getType() == HitResult.Type.MISS || h.getBlockPos().equals(p)) {     // pas de bloc entre les deux
                    tmin = t * lg;
                    meilleur = p.immutable();
                }
            }
        }
        if (meilleur == null) {
            return null;
        }
        Vec3 c = Vec3.atCenterOf(meilleur);
        Vec3 depuis = de.add(a.subtract(de).scale(lg < 1.0E-6 ? 0 : tmin / lg)).subtract(c);
        if (depuis.lengthSqr() < 1.0E-6) {
            depuis = de.subtract(c);
        }
        return new Prise(meilleur, tmin, c.add(depuis.normalize().scale(0.55)));     // sur la face tournee vers le trajet
    }

    @Override
    protected void onHitBlock(BlockHitResult touche) {
        super.onHitBlock(touche);
        if (level().isClientSide) {
            return;
        }
        if (!level().getBlockState(touche.getBlockPos()).is(Grappin.ANCRAGES)) {
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.8F, 1.6F);
            discard();                                  // pas un point d'ancrage : le crochet ne tient pas
            return;
        }
        Vec3 point = touche.getLocation();
        setPos(point.x, point.y, point.z);
        setDeltaMovement(Vec3.ZERO);
        this.entityData.set(ACCROCHE, true);
        AnneauTraction.accroche(level(), touche.getBlockPos());             // un anneau de traction se tire quand on s'y accroche
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Le golem du boss est trop grand pour qu'on tire autour : le crochet le traverse (il ne s'accroche qu'aux points d'ancrage). */
    @Override
    protected boolean canHitEntity(Entity cible) {
        return !(cible instanceof Golem) && !(cible instanceof GolemPiece) && super.canHitEntity(cible);
    }

    @Override
    protected void onHitEntity(EntityHitResult touche) {
        if (!level().isClientSide) {
            discard();                                  // le crochet ne blesse personne
        }
    }

    /** Decroche et fait disparaitre le crochet. */
    public void rappeler() {
        if (!level().isClientSide && estAccroche()) {
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6F, 1.2F);
        }
        discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;                                   // jamais enregistre avec le monde
    }
}
