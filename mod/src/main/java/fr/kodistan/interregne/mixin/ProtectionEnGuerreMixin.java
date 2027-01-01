package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.ColonyPermissionEventHandler;
import fr.kodistan.interregne.politics.WarRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * MineColonies forbids a stranger to eat or drink in a town, and throws him in the air (Lévitation, 10 s) after ten
 * refusals: an attacker fell from there with 2.5 hearts left. Eating and drinking are free everywhere, and a player at war
 * with the town is refused what stays forbidden without being thrown up.
 */
@Mixin(value = ColonyPermissionEventHandler.class, remap = false)
public abstract class ProtectionEnGuerreMixin
{
    @Shadow
    @Final
    private Colony colony;

    @Inject(method = "onPlayerInteract", at = @At("HEAD"), cancellable = true)
    private void interregne$mangerPartout(final PlayerInteractEvent event, final CallbackInfo ci)
    {
        final UseAnim usage = event.getItemStack().getUseAnimation();
        // A thrown potion counts as a drink for the game: it is a weapon, and stays refused
        if (usage != UseAnim.EAT && usage != UseAnim.DRINK || event.getItemStack().getItem() instanceof net.minecraft.world.item.ThrowablePotionItem)
        {
            return;
        }
        if (event instanceof PlayerInteractEvent.RightClickItem)
        {
            ci.cancel();
        }
        else if (event instanceof PlayerInteractEvent.RightClickBlock clic && colony.isCoordInColony(clic.getLevel(), clic.getPos())
                   && !interregne$toutPermis(clic.getEntity()))
        {
            // The block aimed at stays shut, the food is eaten
            clic.setUseBlock(TriState.FALSE);
            // Nor used on that block: a water bottle turns earth into mud, a carrot is planted
            clic.setUseItem(TriState.FALSE);
            ci.cancel();
        }
    }

    /** The players of both sides of an assault strike each other: MineColonies saw a stranger hitting « an entity » in the town. */
    @Inject(method = "on(Lnet/neoforged/neoforge/event/entity/player/AttackEntityEvent;)V", at = @At("HEAD"), cancellable = true)
    private void interregne$coupsEntreJoueurs(final AttackEntityEvent event, final CallbackInfo ci)
    {
        final Player vise = event.getTarget() instanceof Player joueur ? joueur : event.getTarget().getFirstPassenger() instanceof Player cavalier ? cavalier : null;
        if (vise != null && fr.kodistan.interregne.war.WarAssaults.adversaires(event.getEntity(), vise, colony))
        {
            ci.cancel();
        }
    }

    /** Storming a town, a blow that misses a guard hits the scenery: refused, but not told at each swing. */
    @WrapWithCondition(method = "cancelEvent(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/entity/Entity;Lcom/minecolonies/core/colony/Colony;Lcom/minecolonies/api/colony/permissions/Action;Lnet/minecraft/core/BlockPos;Ljava/util/function/Consumer;)V",
      at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/util/MessageUtils$MessageBuilder;sendTo([Lnet/minecraft/world/entity/player/Player;)V"))
    private boolean interregne$refusMuetEnAssaut(final com.minecolonies.api.util.MessageUtils.MessageBuilder message, final Player[] players)
    {
        return players.length == 0 || !fr.kodistan.interregne.war.WarAssaults.affronte(players[0], colony);
    }

    /** Every right MineColonies asks for before a right-click on some block: a hut, a chest, any other. */
    @Unique
    private boolean interregne$toutPermis(final Player player)
    {
        final var droits = colony.getPermissions();
        return droits.hasPermission(player, Action.RIGHTCLICK_BLOCK) && droits.hasPermission(player, Action.ACCESS_HUTS)
                 && droits.hasPermission(player, Action.OPEN_CONTAINER) && droits.hasPermission(player, Action.RIGHTCLICK_ENTITY);
    }

    @WrapWithCondition(method = "cancelEvent(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/entity/Entity;Lcom/minecolonies/core/colony/Colony;Lcom/minecolonies/api/colony/permissions/Action;Lnet/minecraft/core/BlockPos;Ljava/util/function/Consumer;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private boolean interregne$pasDeLevitationEnGuerre(final LivingEntity entity, final MobEffectInstance effect)
    {
        // Solo : client and server share the event bus, and an effect the client gives itself never ends (nobody removes it)
        if (entity.level().isClientSide)
        {
            return false;
        }
        // The town he stands in, not this handler's: a town hall struck wakes the handler of every town, his own included
        final IColony ici = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByPosFromWorld(entity.level(), entity.blockPosition());
        // Under assault, nobody is thrown up: an ally who came to help is no intruder either
        return !(ici != null && entity instanceof Player player
                   && (WarRules.enGuerreContre(player, ici) || fr.kodistan.interregne.war.WarAssaults.hasAssault(ici)
                         || player.getServer() != null && fr.kodistan.interregne.tutorial.Rivale.estRivale(player.getServer(), ici.getID())));
    }
}
