package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of what the gimmick of Jungle suspendue adds, called once from {@code ArenaRegistries}: the Relic of the
 * Fromager, the item its objective ({@code "objet": "interregne:arena_relic"}) shows on its base and on its carrier, and
 * the stronger knockback of its blessed carrier's blows. Its {@code /arene dev} trigger goes through
 * {@code /arene dev gimmick eclair} ({@link JungleGimmick#devTrigger}).
 */
public final class JungleParts
{
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Only for the look of the relic: never given to a player. */
    public static final DeferredItem<Item> RELIC = ITEMS.registerSimpleItem("arena_relic", new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    private JungleParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, JungleParts::onKnockBack);
    }

    /**
     * A blow of the blessed carrier throws a player in a game {@code jungle.blessingKnockback} times as far. The author is
     * the victim's last attacker, set by this very hit: {@code LivingEntity#hurt} sets it before the knockback, while
     * {@code getLastDamageSource} is only updated after it (it would still be the previous hit). A knockback from
     * anything else (a trap's push) this tick is not that hit's.
     */
    static void onKnockBack(final LivingKnockBackEvent event)
    {
        final LivingEntity victim = event.getEntity();
        if (!(victim instanceof ServerPlayer target) || ArenaSessions.arenaOf(target) == null)
        {
            return;
        }
        if (victim.getLastHurtByMobTimestamp() != victim.tickCount)
        {
            return;
        }
        if (victim.getLastHurtByMob() instanceof final ServerPlayer author && author != victim && JungleGimmick.INSTANCE.isBlessed(author))
        {
            event.setStrength((float) (event.getStrength() * Config.ARENA_JUNGLE_BLESSING_KNOCKBACK.get()));
        }
    }
}
