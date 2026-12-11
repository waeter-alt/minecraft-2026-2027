package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;

/**
 * Bows and crossbows shoot without arrows in a game (Duncan, 2026-12-11: no more ammunition in the arena): a player in
 * a game whose weapon finds no projectile is handed an intangible arrow, never taken from the bag and never picked up
 * once shot (vanilla makes an intangible projectile's arrow creative-only). Asked on both sides: the client must also
 * believe there is an arrow, or the bow never starts drawing.
 * <p>
 * Spell Engine's item costs (the Archère's {@code barrage} and {@code magic_arrow}) do not go through this event: they
 * are off for the whole game through {@code spell_cost_item_allowed: false} in env/config/spell_engine/server.json5
 * (checked by SpellCostTests), so nothing here depends on runes.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaInfiniteArrows
{
    private ArenaInfiniteArrows()
    {
    }

    @SubscribeEvent
    public static void onGetProjectile(final LivingGetProjectileEvent event)
    {
        if (!(event.getEntity() instanceof Player player) || !event.getProjectileItemStack().isEmpty()
          || !(event.getProjectileWeaponItemStack().getItem() instanceof ProjectileWeaponItem) || !inGame(player))
        {
            return;
        }
        event.setProjectileItemStack(arrow());
    }

    /** The arrow handed over: intangible, so that a shot neither spends nor drops one. */
    public static ItemStack arrow()
    {
        final ItemStack arrow = new ItemStack(Items.ARROW);
        arrow.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
        return arrow;
    }

    private static boolean inGame(final Player player)
    {
        if (player.level().isClientSide())
        {
            return Client.inArena();
        }
        return player instanceof ServerPlayer server && ArenaSessions.inGame(server) && !ArenaDeath.isDead(server);
    }

    /** Loaded only on the client side, where the arena state lives. */
    private static final class Client
    {
        static boolean inArena()
        {
            return fr.kodistan.interregne.client.arena.ClientArena.inArena();
        }
    }
}
