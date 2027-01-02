package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaLoadout;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The arena counter clerk (mod/docs/mode-pvp.md, 4.1): stands at each spawn point and opens the builds' screen on a right
 * click. Ours alone, nothing of a villager nor of a MineColonies citizen (those froze the 2025 server): it never moves,
 * takes no damage, only looks at the players nearby, and is never saved (put back by the arena's fixtures, see
 * {@code ArenaKitParts}).
 */
public class ArenaVendor extends PathfinderMob implements ArenaEntity
{
    public ArenaVendor(final EntityType<? extends ArenaVendor> type, final Level level)
    {
        super(type, level);
        setInvulnerable(true);
        setNoGravity(true);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.interregne.arena_vendor"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes()
    {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8));
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server)
        {
            ArenaLoadout.openCounter(server, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Only a kill command takes it away (and the arena closing, which discards it). */
    @Override
    public boolean isInvulnerableTo(final DamageSource source)
    {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.isCreativePlayer();
    }

    @Override
    public boolean isPushable()
    {
        return false;
    }

    @Override
    protected void doPush(final Entity entity)
    {
    }

    @Override
    public void push(final double x, final double y, final double z)
    {
    }

    @Override
    public void knockback(final double strength, final double x, final double z)
    {
    }

    @Override
    public void setDeltaMovement(final Vec3 movement)
    {
        super.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean removeWhenFarAway(final double distance)
    {
        return false;
    }
}
