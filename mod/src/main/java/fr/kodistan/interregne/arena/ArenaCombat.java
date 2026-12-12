package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.entity.ArenaMannequin;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Damage between arena players (mod/docs/mode-pvp.md, 3.6 to 3.8): none within one colony (on top of the teams, which
 * arrows, Better Combat and Spell Engine already respect), none to or from the dead, none to a player under spawn
 * protection, which ends at their first hit given. Each hit is remembered for the kill credit.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaCombat
{
    private ArenaCombat()
    {
    }

    /** The player behind some damage: the attacker, a projectile's or a spell's caster, a soldier's owner. */
    @Nullable
    public static ServerPlayer author(final DamageSource source)
    {
        final ServerPlayer player = owner(source.getEntity());
        return player != null ? player : owner(source.getDirectEntity());
    }

    @Nullable
    private static ServerPlayer owner(@Nullable final Entity entity)
    {
        if (entity instanceof ServerPlayer player)
        {
            return player;
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwner() instanceof ServerPlayer player)
        {
            return player;
        }
        if (entity instanceof Projectile projectile && projectile.getOwner() instanceof ServerPlayer player)
        {
            return player;
        }
        if (entity instanceof TraceableEntity traceable && traceable.getOwner() instanceof ServerPlayer player)
        {
            return player;
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !ArenaCamps.hasSession(victim))
        {
            return;
        }
        if (ArenaDeath.isDead(victim))
        {
            event.setCanceled(true);
            return;
        }
        final ServerPlayer author = author(event.getSource());
        if (author != null && author != victim && ArenaCamps.hasSession(author))
        {
            if (ArenaDeath.isDead(author) || ArenaCamps.sameColony(victim, author))
            {
                event.setCanceled(true);
                return;
            }
            ArenaDeath.endProtection(author);
        }
        // The void still goes through: a protected player who falls must not hang there until the protection ends
        if (ArenaDeath.isProtected(victim) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
        {
            event.setCanceled(true);
            return;
        }
        // The lots 5 to 8 rules (safe zones, traps, gimmicks), which get the whole source
        if (ArenaDamageRules.cancel(victim, event.getSource()))
        {
            event.setCanceled(true);
            return;
        }
        final float scaled = ArenaDamageRules.scale(victim, event.getSource(), event.getAmount());
        if (scaled != event.getAmount())
        {
            event.setAmount(scaled);
        }
    }

    @SubscribeEvent
    public static void onDamage(final LivingDamageEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer victim && ArenaCamps.hasSession(victim))
        {
            final ServerPlayer author = author(event.getSource());
            if (author != null && author != victim && ArenaCamps.hasSession(author))
            {
                ArenaKillCredit.hit(victim, author);
                ArenaScoring.active(author);
            }
        }
        else if (event.getEntity() instanceof ArenaMannequin dummy)
        {
            // The training dummy takes a blow like a player of another colony: credit, activity, protection over
            final ServerPlayer author = author(event.getSource());
            if (author != null && ArenaCamps.hasSession(author))
            {
                ArenaKillCredit.hit(dummy, author);
                ArenaScoring.active(author);
                ArenaDeath.endProtection(author);
            }
        }
    }
}
