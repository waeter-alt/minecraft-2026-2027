package fr.kodistan.interregne.pvp;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.entity.mobs.AbstractEntityMinecoloniesRaider;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.VueAeriennePayload;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Monsters leave alone a player who looks at his town from above: he cannot see them (T16, two deaths while placing a
 * building). The client only says the view is open; a monster stops at once, even one already
 * striking (Duncan, 2026-12-25); the server grants nothing to a player who walks, is at war, or stands outside the Overworld. Other players, soldiers, falls, lava or drowning always hurt.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class VueAerienne
{
    /** The view is closed when the client has not said it is open for this long. */
    static final long SILENCE = 40;
    /** After walking: the view is open on a player who stands still. */
    static final long APRES_PAS = 40;
    /** Blocks a player may drift (a current, a push, a blow) between two signals of his client, a second apart. */
    static final double DERIVE = 3;
    private static final double AUTOUR = 32;

    private record Vue(Vec3 ancre, long vue)
    {
    }

    private static final Map<UUID, Vue>  VUES  = new HashMap<>();
    private static final Map<UUID, Long> PAS   = new HashMap<>();

    private VueAerienne()
    {
    }

    /** The rule alone: view told open lately, standing still, at peace. */
    static boolean regle(final long depuisSignal, final long depuisPas, final double derive, final boolean enGuerre)
    {
        return depuisSignal <= SILENCE && depuisPas >= APRES_PAS && derive <= DERIVE && !enGuerre;
    }

    public static void recevoir(final VueAeriennePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            signaler(player, payload.ouverte());
            VueVille.regarder(player, payload.ouverte() ? new ChunkPos(payload.x(), payload.z()) : null);
        }
    }

    public static void signaler(final ServerPlayer player, final boolean ouverte)
    {
        if (!ouverte)
        {
            VUES.remove(player.getUUID());
            return;
        }
        final long now = now(player);
        final Vue avant = VUES.get(player.getUUID());
        final boolean suite = avant != null && now - avant.vue() <= SILENCE;
        if (suite && avant.ancre().distanceTo(player.position()) > DERIVE)
        {
            PAS.put(player.getUUID(), now);
        }
        VUES.put(player.getUUID(), new Vue(player.position(), now));
        if (protege(player))
        {
            // Those already after him give up
            for (final Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(AUTOUR), m -> monstre(m) && m.getTarget() == player))
            {
                mob.setTarget(null);
            }
        }
    }

    public static boolean protege(final ServerPlayer player)
    {
        final Vue vue = VUES.get(player.getUUID());
        if (vue == null || player.level().dimension() != Level.OVERWORLD)
        {
            return false;
        }
        final long now = now(player);
        final Long pas = PAS.get(player.getUUID());
        return regle(now - vue.vue(), pas == null ? Long.MAX_VALUE : now - pas, vue.ancre().distanceTo(player.position()), false) && !enGuerre(player);
    }

    private static boolean enGuerre(final ServerPlayer player)
    {
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        if (ville == null)
        {
            return false;
        }
        return Wars.get(player.server).all().stream().anyMatch(war -> war.attacker() == ville.getID() || war.defender() == ville.getID())
                 || WarAssaults.running().stream().anyMatch(pair -> pair[0].getID() == ville.getID() || pair[1].getID() == ville.getID());
    }

    /** A creature of the night, never a soldier of an assault. */
    private static boolean monstre(@Nullable final Entity entity)
    {
        return entity instanceof Enemy && !(entity instanceof AbstractEntityMinecoloniesRaider);
    }

    @SubscribeEvent
    public static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && monstre(event.getSource().getEntity()) && protege(player))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTarget(final LivingChangeTargetEvent event)
    {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && monstre(event.getEntity()) && protege(player))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        VUES.remove(event.getEntity().getUUID());
        PAS.remove(event.getEntity().getUUID());
        VueVille.oublier(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        VUES.clear();
        PAS.clear();
        VueVille.vider();
    }

    private static long now(final ServerPlayer player)
    {
        return player.server.overworld().getGameTime();
    }
}
