package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.mobs.RaiderMobUtils;
import com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard;
import fr.kodistan.interregne.garrison.FlecheTourelle;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonRoster;
import fr.kodistan.interregne.tutorial.Rivale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/**
 * How strong a soldier is, the same for the one who storms a town and the one who guards it: every figure of both is here, by
 * kind ({@link Garrison#LEGIONNAIRE}, {@link Garrison#ARCHERE}) and level 1 to 5. Table and reasons: docs/equilibrage.md.
 */
public final class Force
{
    private static final double[][] VIE = {{24, 28, 32, 36, 40}, {20, 22, 26, 30, 34}};
    private static final double[][] ARMURE = {{4, 8, 12, 16, 20}, {2, 4, 6, 8, 12}};
    /** A blow of the sword; for an arrow, the base vanilla multiplies by its speed when it lands. */
    private static final double[][] DEGATS = {{5, 6, 7, 8, 10}, {2, 2.5, 3, 3.5, 4}};

    /** Ticks between two blows of the sword, and between two arrows at a foe (not at a building: {@link AssaultRangedGoal}). */
    public static final int CADENCE_MELEE = 20;
    public static final int CADENCE_ARC = 40;
    private static final float VITESSE_FLECHE = 1.6F;
    private static final float ECART_FLECHE = 2.0F;

    private static final int NIVEAU_COUP_LARGE = 3;
    private static final int VOISINS_COUP_LARGE = 2;
    private static final double RAYON_COUP_LARGE = 2.5;
    private static final double PART_COUP_LARGE = 0.6;

    private static final int NIVEAU_LONGUE_PORTEE = 3;
    private static final double PORTEE = 16;
    private static final double LONGUE_PORTEE = 24;

    private static final int NIVEAU_FEU = 5;

    /**
     * The tutorial rival's guards: more health but no armour. At 24, against troops as sturdy as a garrison's, they fell in
     * fifteen seconds. Its own attack is the other exception ({@link #attaqueDeLaRivale}).
     */
    public static final double VIE_DEFENSEUR_RIVALE = 40;
    public static final double ARMURE_DEFENSEUR_RIVALE = 0;

    private Force()
    {
    }

    public static double vie(final int arme, final int niveau)
    {
        return VIE[arme][index(niveau)];
    }

    public static double armure(final int arme, final int niveau)
    {
        return ARMURE[arme][index(niveau)];
    }

    public static double degats(final int arme, final int niveau)
    {
        return DEGATS[arme][index(niveau)];
    }

    /** What a soldier learns at this very level, in two words for the screens, or null. */
    @Nullable
    public static String bonus(final int arme, final int niveau)
    {
        final boolean archere = arme == Garrison.ARCHERE;
        return niveau == (archere ? NIVEAU_LONGUE_PORTEE : NIVEAU_COUP_LARGE) ? archere ? "Longue portée" : "Coup large"
                 : niveau == (archere ? NIVEAU_FEU : Charge.NIVEAU) ? archere ? "Flèches enflammées" : "Charge" : null;
    }

    /** What the next level of their school gives all the soldiers of this kind. */
    public static List<String> gains(final int arme, final int niveau)
    {
        final String bonus = bonus(arme, niveau);
        final String effet = bonus == null ? null : arme == Garrison.ARCHERE
          ? niveau == NIVEAU_FEU ? "" : " : " + (int) PORTEE + " → " + (int) LONGUE_PORTEE + " blocs"
          : niveau == Charge.NIVEAU ? " : repousse l'ennemi" : " : " + (1 + VOISINS_COUP_LARGE) + " ennemis à la fois";
        return bonus == null ? List.of("+ Vie, armure, dégâts") : List.of("+ " + bonus + effet, "+ Vie, armure, dégâts");
    }

    private static int index(final int niveau)
    {
        return Math.max(1, Math.min(niveau, AssaultTroop.MAX_LEVEL)) - 1;
    }

    /**
     * The level a guard fights at: his own, which an ally's contingent keeps and which follows the town's school for the others
     * (GarrisonStats sets it with the health and the armour: the three never disagree).
     */
    public static int niveau(final ICitizenData citoyen)
    {
        final GarrisonRoster registre = GarrisonRoster.current();
        final GarrisonRoster.Guard garde = registre == null ? null : registre.of(citoyen.getColony(), citoyen);
        return garde != null ? garde.level() : Garrison.levelOf(citoyen.getColony(), Math.max(0, Garrison.kindOf(citoyen)));
    }

    /**
     * Arms a troop sent against {@code defenseure} like a guard of its level. Its pace and its sight stay those of MineColonies'
     * raiders, and so does everything else when the tutorial's rival attacks.
     */
    public static void equiper(final AssaultTroop troupe, final IColony defenseure)
    {
        RaiderMobUtils.setMobAttributes(troupe, defenseure);
        if (attaqueDeLaRivale(troupe, defenseure))
        {
            return;
        }
        final int arme = troupe instanceof EntArcher ? Garrison.ARCHERE : Garrison.LEGIONNAIRE;
        final int niveau = troupe.getTroopLevel();
        troupe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(vie(arme, niveau));
        troupe.getAttribute(Attributes.ARMOR).setBaseValue(armure(arme, niveau));
        troupe.getAttribute(RaiderMobUtils.MOB_ATTACK_DAMAGE).setBaseValue(degats(arme, niveau));
        troupe.setHealth(troupe.getMaxHealth());
    }

    /** The rival storms its player's town with weak troops: a defence hard to lose (Duncan, 2026-12-11). */
    private static boolean attaqueDeLaRivale(final AssaultTroop troupe, final IColony defenseure)
    {
        return troupe.getServer() != null && WarAssaults.running().stream()
          .anyMatch(camps -> camps[1].getID() == defenseure.getID() && Rivale.estRivale(troupe.getServer(), camps[0].getID()));
    }

    /**
     * Whether {@code frappeur} may reach this one without aiming at it, by a sweep, a charge or a stray arrow: for a troop, the
     * guards and the players who defend the town; for a guard, whoever he would attack by himself, and the troops storming his
     * town. Never one of its own side, an ally, a townsman nor an onlooker.
     */
    public static boolean ennemi(final LivingEntity frappeur, final Entity cible)
    {
        if (cible == frappeur || !(cible instanceof LivingEntity vivant) || !vivant.isAlive() || cible.isSpectator()
              || cible instanceof Player joueur && joueur.isCreative())
        {
            return false;
        }
        if (frappeur instanceof AssaultTroop troupe)
        {
            final IColony ville = troupe.getColony();
            if (ville == null)
            {
                return false;
            }
            return cible instanceof AbstractEntityCitizen habitant ? habitant.getCitizenColonyHandler().getColonyId() == ville.getID() && Garrison.kindOf(habitant.getCitizenData()) >= 0
                     : cible instanceof Player joueur && WarAssaults.combat(joueur, ville) && !WarAssaults.affronte(joueur, ville);
        }
        if (!(frappeur instanceof AbstractEntityCitizen garde) || garde.getCitizenData() == null)
        {
            return false;
        }
        if (cible instanceof AssaultTroop troupe)
        {
            return troupe.getColony() != null && troupe.getColony().getID() == garde.getCitizenColonyHandler().getColonyId();
        }
        return garde.getCitizenData().getWorkBuilding() != null && AbstractEntityAIGuard.isAttackableTarget(garde, vivant);
    }

    // --- légionnaire ---

    /** Level 3: a blow that lands on {@code cible} also reaches the two enemies closest to it. */
    public static void coupLarge(final LivingEntity frappeur, final LivingEntity cible, final int niveau, final DamageSource source, final float degats)
    {
        if (niveau < NIVEAU_COUP_LARGE || !(frappeur.level() instanceof ServerLevel level))
        {
            return;
        }
        final List<LivingEntity> voisins = level.getEntitiesOfClass(LivingEntity.class, cible.getBoundingBox().inflate(RAYON_COUP_LARGE),
            e -> e != cible && e.distanceToSqr(cible) <= RAYON_COUP_LARGE * RAYON_COUP_LARGE && ennemi(frappeur, e) && frappeur.hasLineOfSight(e))
          .stream().sorted(Comparator.comparingDouble(cible::distanceToSqr)).limit(VOISINS_COUP_LARGE).toList();
        if (voisins.isEmpty())
        {
            return;
        }
        voisins.forEach(voisin -> voisin.hurt(source, (float) (degats * PART_COUP_LARGE)));
        final Vec3 vers = cible.position().subtract(frappeur.position()).normalize();
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, frappeur.getX() + vers.x, frappeur.getY(0.5), frappeur.getZ() + vers.z, 1, 0, 0, 0, 0);
        level.playSound(null, frappeur.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, frappeur.getSoundSource(), 1.0F, 0.9F);
    }

    /** Level 5: a rush at a foe a few steps away, whose blow throws it back. One per légionnaire. */
    public static final class Charge
    {
        private static final int NIVEAU = 5;
        private static final double DE = 4;
        private static final double A = 10;
        private static final int RECHARGE = 20 * 10;
        private static final int DUREE = 40;
        /** Speed V: twice as fast, and it wears off by itself whatever becomes of the rush. */
        private static final int ELAN = 4;
        private static final double RECUL = 1.1;

        private long prochaine;
        private long fin;

        /** Starts the rush if {@code cible} is at the right distance, in sight and on about the same ground. */
        public boolean lancer(final Mob qui, final LivingEntity cible, final int niveau)
        {
            final long now = qui.level().getGameTime();
            final double distance = qui.distanceTo(cible);
            if (niveau < NIVEAU || now < prochaine || distance < DE || distance > A || Math.abs(qui.getY() - cible.getY()) > 2 || !qui.onGround()
                  || !ennemi(qui, cible) || !qui.hasLineOfSight(cible))
            {
                return false;
            }
            prochaine = now + RECHARGE;
            fin = now + DUREE;
            qui.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DUREE, ELAN, false, false));
            if (qui.level() instanceof ServerLevel level)
            {
                level.sendParticles(ParticleTypes.CLOUD, qui.getX(), qui.getY() + 0.1, qui.getZ(), 12, 0.3, 0.05, 0.3, 0.05);
                level.playSound(null, qui.blockPosition(), SoundEvents.RAVAGER_ROAR, qui.getSoundSource(), 0.5F, 1.4F);
            }
            return true;
        }

        /** A blow landed: the one that ends a rush throws its target back. */
        public void percuter(final Mob qui, final LivingEntity cible)
        {
            if (qui.level().getGameTime() > fin)
            {
                return;
            }
            fin = 0;
            qui.removeEffect(MobEffects.MOVEMENT_SPEED);
            // Not knockback(): MineColonies' entities ignore it for 3 s after any blow
            final Vec3 elan = new Vec3(cible.getX() - qui.getX(), 0, cible.getZ() - qui.getZ()).normalize()
              .scale(RECUL * Math.max(0, 1 - cible.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
            cible.setDeltaMovement(elan.x, elan.lengthSqr() > 0 ? 0.4 : cible.getDeltaMovement().y, elan.z);
            cible.hasImpulse = true;
            cible.hurtMarked = true;
            if (qui.level() instanceof ServerLevel level)
            {
                level.sendParticles(ParticleTypes.EXPLOSION, cible.getX(), cible.getY(0.5), cible.getZ(), 1, 0, 0, 0, 0);
                level.playSound(null, cible.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, qui.getSoundSource(), 1.2F, 0.8F);
            }
        }
    }

    // --- archère ---

    /** How far an archer shoots at {@code cible}; from above, the height is given back. */
    public static double portee(final int niveau, final LivingEntity tireuse, @Nullable final LivingEntity cible)
    {
        return (niveau >= NIVEAU_LONGUE_PORTEE ? LONGUE_PORTEE : PORTEE) + (cible == null ? 0 : Math.max(0, tireuse.getY() - cible.getY()));
    }

    /** An arrow at a foe, ready to leave. */
    public static Fleche fleche(final LivingEntity tireuse, final LivingEntity cible, final int niveau)
    {
        final Fleche fleche = new Fleche(tireuse.level(), tireuse, cible);
        fleche.setBaseDamage(degats(Garrison.ARCHERE, niveau));
        if (niveau >= NIVEAU_FEU)
        {
            fleche.igniteForSeconds(60);
        }
        return fleche;
    }

    /** Aims for the middle of {@code cible}, by the curve an arrow really flies: at 24 blocks a fixed lift fell short. */
    public static void tirer(final Fleche fleche, final LivingEntity cible)
    {
        final double dx = cible.getX() - fleche.getX();
        final double dz = cible.getZ() - fleche.getZ();
        final double loin = Math.sqrt(dx * dx + dz * dz);
        fleche.shoot(dx, hausse(loin, cible.getY(0.5) - fleche.getY()), dz, VITESSE_FLECHE, ECART_FLECHE);
        fleche.level().addFreshEntity(fleche);
    }

    /** The height to aim at, {@code loin} blocks away, for an arrow to pass {@code haut} blocks above its start there. */
    static double hausse(final double loin, final double haut)
    {
        double vise = haut;
        for (int essai = 0; loin > 0.5 && essai < 5; essai++)
        {
            vise += haut - hauteurA(loin, Math.atan2(vise, loin));
        }
        return vise;
    }

    /** Vanilla's flight of an arrow: it moves, then loses a hundredth of its speed and 0.05 of its rise. */
    private static double hauteurA(final double loin, final double angle)
    {
        double vx = VITESSE_FLECHE * Math.cos(angle);
        double vy = VITESSE_FLECHE * Math.sin(angle);
        double x = 0;
        double y = 0;
        for (int t = 0; t < 100 && x + vx < loin; t++)
        {
            x += vx;
            y += vy;
            vx *= 0.99;
            vy = vy * 0.99 - 0.05;
        }
        return y + vy * Mth.clamp((loin - x) / vx, 0, 1);
    }

    /** A soldier's arrow: it flies past everyone but the foe aimed at and its other enemies, and never harms a block. */
    public static final class Fleche extends Arrow
    {
        private final LivingEntity tireuse;
        /** Null for an arrow at a building: it hurts nobody, its blow is counted by {@link WarAssaults#onHit}. */
        @Nullable
        private final LivingEntity cible;

        Fleche(final Level level, final LivingEntity tireuse, @Nullable final LivingEntity cible)
        {
            super(level, tireuse, new ItemStack(Items.ARROW), null);
            this.tireuse = tireuse;
            this.cible = cible;
        }

        @Override
        protected boolean canHitEntity(final Entity entity)
        {
            return cible != null && super.canHitEntity(entity) && (entity == cible || ennemi(tireuse, entity));
        }

        /** The fire has no author: a troop that burns to death counts as the garrison's kill through the turrets' mark. */
        @Override
        public void onHitEntity(final EntityHitResult coup)
        {
            if (isOnFire() && coup.getEntity() instanceof AssaultTroop && tireuse instanceof AbstractEntityCitizen garde)
            {
                final CompoundTag marque = new CompoundTag();
                marque.putInt("colonie", garde.getCitizenColonyHandler().getColonyId());
                marque.putLong("quand", level().getGameTime());
                coup.getEntity().getPersistentData().put(FlecheTourelle.MARQUE, marque);
            }
            super.onHitEntity(coup);
        }

        /** Out before it touches a block: it would prime TNT and light campfires. */
        @Override
        protected void onHitBlock(final BlockHitResult coup)
        {
            clearFire();
            super.onHitBlock(coup);
        }

        @Override
        public boolean mayInteract(final Level level, final BlockPos pos)
        {
            return false;
        }

        @Override
        public boolean mayBreak(final Level level)
        {
            return false;
        }

        @Override
        public boolean shouldBeSaved()
        {
            return false;
        }
    }
}
