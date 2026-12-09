package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The gimmick of the Jungle suspendue (type {@code jungle}, mod/docs/arenes-gameplay.md, 4.3).
 * <ul>
 *   <li><b>The void and the air</b>: falling kills (the arena's {@code mortSous}) and the kill goes to the last hitter;
 *   everyone has the glider of the {@code donjon} mod (the arena file's {@code equipement}, given at each appearance).</li>
 *   <li><b>Storm</b> (event {@code orage}): the sky goes black, and every {@link #BOLT_TICKS} a bolt strikes the highest
 *   of {@link ArenaTargets#fighters} (never a player in a nest) who stands at {@code orageMinY} or above and was not
 *   struck in the last {@link #BOLT_IMMUNITY_TICKS}: damage, a jolt upwards, the glider folded for
 *   {@link #STUN_TICKS}, and the relic dropped. Its carrier is struck first when among the three highest. Nobody high
 *   enough: the bolt falls on one of the highest anchors, for the show. The summits become dangerous, the fights come
 *   down.</li>
 *   <li><b>The Relic of the Fromager</b> (objective {@code porteur}, run by {@link ArenaObjectives}): its carrier cannot
 *   open the glider and shines gold.</li>
 * </ul>
 * The glider is held shut by keeping its gauge (its damage) at the full mark, the one the {@code donjon} mod refuses to
 * take off with; the gauge is given back as it was when the hold ends. The mod is not a compile dependency: the glider
 * is the item of the gimmick's {@code paravoile} field (default {@code donjon:paravoile}).
 */
public final class JungleGimmick implements ArenaGimmick
{
    public static final JungleGimmick INSTANCE = new JungleGimmick();

    public static final String STORM = "orage";
    /** The channel of the {@link ArenaFxPayload}s (the arena's id) and their kind for a bolt's flash. */
    public static final String FX_CHANNEL = "jungle";
    public static final String FX_BOLT = "eclair";
    public static final ResourceLocation DEFAULT_GLIDER = ResourceLocation.fromNamespaceAndPath("donjon", "paravoile");
    public static final String DEFAULT_RELIC = "relique";
    /** Under this height (feet), the storm leaves a player alone: going down is the way out. */
    public static final int DEFAULT_STORM_MIN_Y = 265;

    /** One bolt every 3 s of an active storm, the first one a second after it starts. */
    public static final int BOLT_TICKS = 60;
    public static final int FIRST_BOLT_TICKS = 20;
    /** A player struck is not struck again before this: the next highest is. */
    public static final int BOLT_IMMUNITY_TICKS = 120;
    /** How long the glider of a player struck stays folded. */
    public static final int STUN_TICKS = 60;
    /** The carrier of the relic is struck first when among this many highest. */
    public static final int CARRIER_PRIORITY = 3;
    /** The jolt of a bolt: up, and a little aside. */
    static final double JOLT_UP = 0.6;
    static final double JOLT_ASIDE = 0.35;

    public static final SoundEvent STORM_SOUND = ArenaSounds.of("arene.jungle.orage");
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.78F, 0.2F), 1.4F);

    /** Per player: the tick until which the glider stays folded after a bolt. */
    private final Map<UUID, Integer> stunned = new ConcurrentHashMap<>();
    /** Per player: the tick until which no bolt strikes them again. */
    private final Map<UUID, Integer> immune = new ConcurrentHashMap<>();
    /** Per player whose glider is held shut: its gauge before the hold, given back after. */
    private final Map<UUID, Integer> held = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private int nextBolt = -1;

    private JungleGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        glider(data);
        data.number("orageMinY", DEFAULT_STORM_MIN_Y);
        data.text("relique", DEFAULT_RELIC);
    }

    static ResourceLocation glider(@Nullable final ArenaLayout.Gimmick data)
    {
        if (data == null || !data.has("paravoile"))
        {
            return DEFAULT_GLIDER;
        }
        final ResourceLocation id = ResourceLocation.tryParse(data.text("paravoile", DEFAULT_GLIDER.toString()));
        if (id == null)
        {
            throw new IllegalArgumentException("« gimmick.paravoile » n'est pas un identifiant d'objet");
        }
        return id;
    }

    static String relic(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? DEFAULT_RELIC : layout.gimmick().text("relique", DEFAULT_RELIC);
    }

    static int stormMinY(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? DEFAULT_STORM_MIN_Y : (int) Math.floor(layout.gimmick().number("orageMinY", DEFAULT_STORM_MIN_Y));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(STORM, Config.ARENA_JUNGLE_STORM_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_WARNING_SECONDS.get(), Config.ARENA_JUNGLE_STORM_DURATION.get()));
    }

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        stunned.clear();
        immune.clear();
        nextBolt = -1;
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        final ResourceLocation glider = glider(layout.gimmick());
        for (final ServerPlayer player : level.getServer().getPlayerList().getPlayers())
        {
            release(player, glider);
        }
        held.clear();
        stunned.clear();
        immune.clear();
        nextBolt = -1;
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!STORM.equals(event))
        {
            return;
        }
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(STORM_SOUND, SoundSource.WEATHER, 0.7F, 0.6F);
                }
            }
            case ACTIVE ->
            {
                nextBolt = level.getServer().getTickCount() + FIRST_BOLT_TICKS;
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(STORM_SOUND, SoundSource.WEATHER, 1F, 0.8F);
                }
            }
            case END ->
            {
                nextBolt = -1;
                immune.clear();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final int now = level.getServer().getTickCount();
        final ResourceLocation glider = glider(layout.gimmick());
        final UUID carrier = ArenaObjectives.carrier(relic(layout));

        // The glider held shut: the carrier, and whoever a bolt struck a moment ago
        final Set<UUID> hold = new HashSet<>();
        if (carrier != null)
        {
            hold.add(carrier);
        }
        stunned.entrySet().removeIf(entry -> entry.getValue() <= now);
        hold.addAll(stunned.keySet());
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (hold.contains(player.getUUID()))
            {
                holdShut(player, glider);
            }
            else if (held.containsKey(player.getUUID()))
            {
                release(player, glider);
            }
        }

        // The carrier shines gold, seen from everywhere
        if (carrier != null && now % 4 == 0)
        {
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(carrier);
            if (player != null && player.level() == level)
            {
                level.sendParticles(GOLD, player.getX(), player.getY() + 1.0, player.getZ(), 4, 0.35, 0.6, 0.35, 0);
                if (now % 12 == 0)
                {
                    level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 2.2, player.getZ(), 2, 0.1, 0.4, 0.1, 0.06);
                }
            }
        }

        if (nextBolt >= 0 && ArenaEvents.active(STORM) && now >= nextBolt)
        {
            nextBolt = now + BOLT_TICKS;
            strike(level, arena, layout, fighters);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The bolts

    /**
     * Who the next bolt strikes among these fighters, null for nobody: those at {@code minY} or above and not immune now,
     * the carrier when among the {@link #CARRIER_PRIORITY} highest, otherwise the highest.
     */
    @Nullable
    public static ServerPlayer target(final List<ServerPlayer> fighters, @Nullable final UUID carrier, final int minY,
      final Map<UUID, Integer> immuneUntil, final int now)
    {
        final List<ServerPlayer> high = new ArrayList<>();
        for (final ServerPlayer player : fighters)
        {
            if (player.getY() >= minY && immuneUntil.getOrDefault(player.getUUID(), Integer.MIN_VALUE) <= now)
            {
                high.add(player);
            }
        }
        if (high.isEmpty())
        {
            return null;
        }
        high.sort(Comparator.comparingDouble((ServerPlayer player) -> -player.getY()).thenComparing(ServerPlayer::getUUID));
        if (carrier != null)
        {
            for (int i = 0; i < Math.min(CARRIER_PRIORITY, high.size()); i++)
            {
                if (carrier.equals(high.get(i).getUUID()))
                {
                    return high.get(i);
                }
            }
        }
        return high.get(0);
    }

    /**
     * One bolt now: on its target (see {@link #target}), or on one of the highest anchors when nobody is high enough.
     * Public for the GameTests and {@code /arene dev gimmick eclair}.
     *
     * @return the player struck, null for nobody
     */
    @Nullable
    public ServerPlayer strike(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final int now = level.getServer().getTickCount();
        final ServerPlayer target = target(fighters, ArenaObjectives.carrier(relic(layout)), stormMinY(layout), immune, now);
        if (target == null)
        {
            final List<BlockPos> anchors = new ArrayList<>(layout.anchors());
            if (!anchors.isEmpty())
            {
                anchors.sort(Comparator.comparingInt((BlockPos pos) -> -pos.getY()));
                final BlockPos at = anchors.get(random.nextInt(Math.min(8, anchors.size())));
                bolt(level, Vec3.atBottomCenterOf(at.above()));
            }
            return null;
        }
        immune.put(target.getUUID(), now + BOLT_IMMUNITY_TICKS);
        stunned.put(target.getUUID(), now + STUN_TICKS);
        holdShut(target, glider(layout.gimmick()));
        final Vec3 at = target.position();
        bolt(level, at);
        if (ArenaObjectives.carries(target))
        {
            ArenaObjectives.drop(target);
        }
        target.invulnerableTime = 0;
        target.hurt(level.damageSources().lightningBolt(), Config.ARENA_JUNGLE_BOLT_DAMAGE.get());
        final double angle = random.nextDouble() * Math.PI * 2;
        target.setDeltaMovement(Math.cos(angle) * JOLT_ASIDE, JOLT_UP, Math.sin(angle) * JOLT_ASIDE);
        target.hurtMarked = true;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 1, at.z, 40, 0.4, 0.8, 0.4, 0.3);
        target.displayClientMessage(Component.translatableWithFallback("interregne.arena.jungle.struck", "Foudroyé ! Paravoile repliée")
          .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        InterregneMod.LOGGER.info("Arène {} : l'orage frappe {} en Y{}", arena.id(), target.getGameProfile().getName(), (int) Math.floor(at.y));
        return target;
    }

    private static void bolt(final ServerLevel level, final Vec3 at)
    {
        final LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null)
        {
            bolt.moveTo(at.x, at.y, at.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_BOLT, at, 0xE6F2FF, 6, 1F));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The glider held shut

    /** Every glider of the player: in the hands, the inventory, worn on the back (Accessories). */
    static List<ItemStack> gliders(final ServerPlayer player, final ResourceLocation glider)
    {
        final List<ItemStack> list = new ArrayList<>();
        for (final ItemStack stack : player.getInventory().items)
        {
            if (is(stack, glider))
            {
                list.add(stack);
            }
        }
        for (final ItemStack stack : player.getInventory().offhand)
        {
            if (is(stack, glider))
            {
                list.add(stack);
            }
        }
        if (ArenaAccessories.present())
        {
            final ItemStack worn = ArenaAccessories.get(player, "back");
            if (is(worn, glider))
            {
                list.add(worn);
            }
        }
        return list;
    }

    private static boolean is(final ItemStack stack, final ResourceLocation glider)
    {
        return !stack.isEmpty() && glider.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** The gauge at its full mark: the glider cannot open, and an open one folds within half a second. */
    void holdShut(final ServerPlayer player, final ResourceLocation glider)
    {
        for (final ItemStack stack : gliders(player, glider))
        {
            if (stack.getMaxDamage() <= 0)
            {
                continue;
            }
            final Integer before = held.get(player.getUUID());
            if (before == null || before < 0)
            {
                held.put(player.getUUID(), stack.getDamageValue());
            }
            if (stack.getDamageValue() < stack.getMaxDamage())
            {
                stack.setDamageValue(stack.getMaxDamage());
            }
        }
        if (!held.containsKey(player.getUUID()))
        {
            // No glider now (not given yet): nothing to give back later either
            held.put(player.getUUID(), -1);
        }
    }

    /** The gauge as it was before the hold. */
    void release(final ServerPlayer player, final ResourceLocation glider)
    {
        final Integer before = held.remove(player.getUUID());
        if (before == null || before < 0)
        {
            return;
        }
        for (final ItemStack stack : gliders(player, glider))
        {
            // the donjon mod may have recharged it a little in between: the fuller of the two
            if (stack.getMaxDamage() > 0)
            {
                stack.setDamageValue(Math.min(stack.getDamageValue(), before));
            }
        }
    }

    /** Whether this player's glider is held shut now. */
    public boolean isHeldShut(final ServerPlayer player)
    {
        return held.containsKey(player.getUUID());
    }

    /** For the GameTests: forgets every bolt, stun and hold (without giving any gauge back). */
    public void resetForTest()
    {
        stunned.clear();
        immune.clear();
        held.clear();
        nextBolt = -1;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // /arene dev gimmick eclair

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        if (!FX_BOLT.equals(what))
        {
            return false;
        }
        immune.clear();
        strike(level, arena, layout, ArenaTargets.fighters(level, arena));
        return true;
    }
}
