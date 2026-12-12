package fr.kodistan.interregne.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.network.ArenaStunPayload;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The stun of a giant's hammer, on any living entity (a player or the arena's Mannequin), docs/oneshot/arenes-geant-
 * conception.md 2.1 and 2.3. Slowed and no jump; red lies the victim down (swimming pose for a player, {@code LYING}
 * for the Mannequin) and stops it dead. Through attribute modifiers ({@code arene_…}, swept by the arena on leaving)
 * rather than potion effects, like every arena bonus.
 */
public final class ArenaStun
{
    public static final ResourceLocation SPEED = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_etourdi_vitesse");
    public static final ResourceLocation JUMP = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_etourdi_saut");

    /**
     * Cancels the hammer charge of a giant knocked to the ground. Set by ArenaGiant (this class must not depend on it);
     * a no-op until then.
     */
    public static volatile Consumer<ServerPlayer> cancelChargeHook = player -> {};

    /** @param until server tick count at which it ends */
    private record Stun(GiantNumbers.Tier tier, int until, boolean lying, ResourceKey<Level> level)
    {
    }

    private static final Map<UUID, Stun> STUNS = new ConcurrentHashMap<>();

    private ArenaStun()
    {
    }

    /**
     * Stuns the victim for {@code ticks}. Over a stun in progress the strongest wins (higher tier, later end). Nothing
     * on a dead, removed or arena-dead victim: a mortal hammer does not stun a corpse.
     */
    public static void apply(final LivingEntity victim, final GiantNumbers.Tier tier, final int ticks)
    {
        if (ticks <= 0 || !victim.isAlive() || victim.isRemoved() || arenaDead(victim) || !(victim.level() instanceof ServerLevel level))
        {
            return;
        }
        final int now = level.getServer().getTickCount();
        final Stun old = STUNS.get(victim.getUUID());
        final GiantNumbers.Tier strongest = old == null || tier.ordinal() > old.tier().ordinal() ? tier : old.tier();
        final int until = Math.max(now + ticks, old == null ? 0 : old.until());
        final boolean lying = GiantNumbers.lying(strongest);
        final Stun stun = new Stun(strongest, until, lying, level.dimension());
        STUNS.put(victim.getUUID(), stun);

        modify(victim, Attributes.MOVEMENT_SPEED, SPEED, lying ? -1 : GiantNumbers.slowFactor(strongest) - 1);
        modify(victim, Attributes.JUMP_STRENGTH, JUMP, -1);
        if (lying && (old == null || !old.lying()))
        {
            lieDown(victim);
        }
        send(victim, stun.until() - now, stun);
    }

    /** Ends the victim's stun now (death, leaving, logging out): modifiers off, standing again, clients told. */
    public static void clear(final LivingEntity victim)
    {
        final Stun stun = STUNS.remove(victim.getUUID());
        if (stun != null)
        {
            end(victim, stun);
        }
    }

    /** Server stopped: forgets every stun. */
    public static void clearAll()
    {
        STUNS.clear();
    }

    /**
     * Each server tick: ends the stuns whose time is up, and drops those whose entity is gone (unloaded, discarded when
     * the arena closed, dead). Found by level, since a Mannequin is not in the player list.
     */
    public static void tick(final MinecraftServer server)
    {
        if (STUNS.isEmpty())
        {
            return;
        }
        final int now = server.getTickCount();
        final Iterator<Map.Entry<UUID, Stun>> it = STUNS.entrySet().iterator();
        while (it.hasNext())
        {
            final Map.Entry<UUID, Stun> entry = it.next();
            final Stun stun = entry.getValue();
            final ServerLevel level = server.getLevel(stun.level());
            final Entity entity = level == null ? null : level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || living.isRemoved())
            {
                it.remove();
                continue;
            }
            if (!living.isAlive() || arenaDead(living) || now >= stun.until())
            {
                it.remove();
                end(living, stun);
            }
        }
    }

    @Nullable
    public static GiantNumbers.Tier tier(final Entity entity)
    {
        final Stun stun = STUNS.get(entity.getUUID());
        return stun == null ? null : stun.tier();
    }

    /** Ticks of stun left, 0 when not stunned. */
    public static int ticksLeft(final Entity entity)
    {
        final Stun stun = STUNS.get(entity.getUUID());
        if (stun == null || entity.getServer() == null)
        {
            return 0;
        }
        return Math.max(0, stun.until() - entity.getServer().getTickCount());
    }

    public static boolean lying(final Entity entity)
    {
        final Stun stun = STUNS.get(entity.getUUID());
        return stun != null && stun.lying();
    }

    public static boolean stunned(final Entity entity)
    {
        return STUNS.containsKey(entity.getUUID());
    }

    private static boolean arenaDead(final LivingEntity entity)
    {
        return entity instanceof ServerPlayer player && ArenaDeath.isDead(player);
    }

    /**
     * The forced pose is only read in {@code Player.tick}, which a GameTest's fake player never runs: the pose and the
     * box are set here too. A bow drawn or food being eaten is dropped.
     */
    private static void lieDown(final LivingEntity victim)
    {
        if (victim instanceof ServerPlayer player)
        {
            player.stopUsingItem();
            player.setForcedPose(Pose.SWIMMING);
            player.setPose(Pose.SWIMMING);
            player.refreshDimensions();
            cancelChargeHook.accept(player);
        }
        else if (victim instanceof ArenaMannequin mannequin)
        {
            mannequin.setLying(true);
        }
    }

    private static void end(final LivingEntity victim, final Stun stun)
    {
        removeModifier(victim, Attributes.MOVEMENT_SPEED, SPEED);
        removeModifier(victim, Attributes.JUMP_STRENGTH, JUMP);
        if (stun.lying())
        {
            if (victim instanceof ServerPlayer player)
            {
                player.setForcedPose(null);
                // Under a low ceiling the next Player.tick crouches or keeps it swimming: harmless
                player.setPose(Pose.STANDING);
                player.refreshDimensions();
            }
            else if (victim instanceof ArenaMannequin mannequin)
            {
                mannequin.setLying(false);
            }
        }
        send(victim, 0, stun);
    }

    private static void send(final LivingEntity victim, final int ticks, final Stun stun)
    {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(victim,
          new ArenaStunPayload(victim.getId(), ticks, stun.tier().ordinal(), stun.lying()));
    }

    private static void modify(final LivingEntity entity, final Holder<Attribute> attribute, final ResourceLocation id, final double amount)
    {
        final AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null)
        {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeModifier(final LivingEntity entity, final Holder<Attribute> attribute, final ResourceLocation id)
    {
        final AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null)
        {
            instance.removeModifier(id);
        }
    }
}
