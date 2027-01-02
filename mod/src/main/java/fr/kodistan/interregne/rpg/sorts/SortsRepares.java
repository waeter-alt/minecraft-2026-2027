package fr.kodistan.interregne.rpg.sorts;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.spell_engine.entity.SpellProjectile;
import net.spell_engine.entity.SummonedEntity;
import net.spell_engine.entity.goal.DetectionRangeTargetGoal;
import net.spell_engine.internals.target.EntityRelation;
import net.spell_engine.internals.target.EntityRelations;

/**
 * Two spells that did less than they say, put right from the game's own events: no figure of theirs changes. The third,
 * the barrier, needs {@link PartieDome}. Spell Engine types: only reached from RpgCompat once the mod is known to be there.
 */
public final class SortsRepares
{
    private static final ResourceLocation PUITS = ResourceLocation.fromNamespaceAndPath("paladins", "lightwell");
    private static final ResourceLocation PROJECTILES_ARCANIQUES = ResourceLocation.fromNamespaceAndPath("wizards", "arcane_missile");
    /** How far around an entity the game lets a projectile touch it (ProjectileUtil). */
    private static final double MARGE = 0.3;

    private SortsRepares()
    {
    }

    public static void register()
    {
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (!event.getLevel().isClientSide && event.getEntity() instanceof SummonedEntity puits && PUITS.equals(EntityType.getKey(puits.getType())))
            {
                soignerLesAllies(puits);
            }
        });
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Pre.class, event -> {
            if (event.getEntity() instanceof SpellProjectile projectile && !projectile.level().isClientSide)
            {
                revenirAuBord(projectile);
            }
        });
    }

    /**
     * The well looks for its owner and for "friends"; the members of a team without friendly fire, as the camps of an
     * arena, are "allies", which its search forgets although its heal accepts them. Same search, for them.
     */
    private static void soignerLesAllies(final SummonedEntity puits)
    {
        puits.targetSelector.addGoal(4, new DetectionRangeTargetGoal<>(puits, Player.class, 10, true, false, blesse -> {
            final LivingEntity lanceur = puits.getOwner();
            return lanceur != null && blesse != lanceur && blesse.getHealth() < blesse.getMaxHealth()
              && EntityRelations.getRelation(lanceur, blesse) == EntityRelation.ALLY;
        }));
    }

    /**
     * A bolt looks for what it meets, then turns towards its target, then moves: that turn can take it inside the target
     * without a hit, and the next search, which starts from inside, sees nothing. It is put back where it came in.
     */
    private static void revenirAuBord(final SpellProjectile projectile)
    {
        final Entity visee = projectile.getFollowedTarget();
        if (visee == null || projectile.getSpellEntry() == null || !projectile.getSpellEntry().is(PROJECTILES_ARCANIQUES))
        {
            return;
        }
        final AABB contact = visee.getBoundingBox().inflate(MARGE);
        final Vec3 ici = projectile.position();
        final Vec3 pas = projectile.getDeltaMovement();
        if (!contact.contains(ici) || pas.lengthSqr() < 1.0E-6)
        {
            return;
        }
        // One step further than here: a bolt that stopped right on the edge has to find it too
        contact.clip(ici.subtract(pas), ici.add(pas)).map(entree -> entree.subtract(pas.normalize().scale(0.01)))
          // After a bounce the way back may go through the wall
          .filter(bord -> projectile.level().clip(new ClipContext(bord, ici, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile)).getType() == HitResult.Type.MISS)
          .ifPresent(projectile::setPos);
    }
}
