package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.ArenaGiant;
import fr.kodistan.interregne.network.ArenaShakePayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The pedestals' bonuses (mod/docs/mode-pvp.md, 5.3 and 5.4): Hâte, Bond, Rage and Bouclier, by attribute modifiers
 * whose ids are {@code interregne:arene_…}, never by potion effects: they are sure to go (the end, an arena death, the
 * exit; {@link ArenaSessions#removeArenaModifiers} sweeps them too), and the spells' effects never touch them. Timers
 * count server ticks, one per tick, here only: a bonus picked up again starts over.
 * <p>
 * The three effects of the retours 1 (point 10) are potion effects, timed here like the others and taken off with them:
 * Invisibilité (vanilla, the armour still shows), Vampirisme (ours, {@link ArenaItemParts#VAMPIRISM}: the hits heal)
 * and Peau de fer (vanilla Resistance II). An arena death clears every effect anyway.
 */
public final class ArenaBonuses
{
    public static final String HASTE = "hate";
    public static final String LEAP = "bond";
    public static final String RAGE = "rage";
    public static final String SHIELD = "bouclier";
    public static final String INVISIBILITY = "invisibilite";
    public static final String VAMPIRISM = "vampirisme";
    public static final String IRON_SKIN = "peau_de_fer";
    public static final List<String> TYPES = List.of(HASTE, LEAP, RAGE, SHIELD, INVISIBILITY, VAMPIRISM, IRON_SKIN);
    /** The bonuses that are potion effects. */
    public static final Set<String> EFFECTS = Set.of(INVISIBILITY, VAMPIRISM, IRON_SKIN);
    public static final Set<String> SMALL = Set.of(HASTE, LEAP);

    static final ResourceLocation HASTE_SPEED = id("arene_hate");
    static final ResourceLocation LEAP_JUMP = id("arene_bond");
    static final ResourceLocation LEAP_FALL = id("arene_bond_chute");
    public static final ResourceLocation RAGE_SIZE = id("arene_rage_taille");
    static final ResourceLocation RAGE_KNOCKBACK = id("arene_rage_recul");
    static final ResourceLocation RAGE_DAMAGE = id("arene_rage_degats");
    static final ResourceLocation SHIELD_ABSORPTION = id("arene_bouclier");

    /** Every modifier a bonus may put, for the checks of the GameTests. */
    public static final List<ResourceLocation> MODIFIERS = List.of(HASTE_SPEED, LEAP_JUMP, LEAP_FALL, RAGE_SIZE, RAGE_KNOCKBACK, RAGE_DAMAGE,
      SHIELD_ABSORPTION);

    private static final double HASTE_BONUS = 0.4;
    private static final double LEAP_BONUS = 1.51;
    private static final double LEAP_SAFE_FALL = 64;
    private static final double RAGE_KNOCKBACK_BONUS = 2.0;
    /** A heavy step every so many blocks walked. */
    private static final float RAGE_STRIDE = 1.6F;
    private static final double SHAKE_RANGE = 12;

    private static final class Active
    {
        int left;
        final int total;

        Active(final int total)
        {
            this.left = total;
            this.total = total;
        }
    }

    private static final class Player
    {
        final Map<String, Active> bonuses = new LinkedHashMap<>();
        double rageSize = 1;
        float lastWalk;
        int ticks;
    }

    private static final Map<UUID, Player> PLAYERS = new ConcurrentHashMap<>();

    private ArenaBonuses()
    {
    }

    private static ResourceLocation id(final String path)
    {
        return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, path);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reading

    /** Ticks left of a bonus, 0 when not active. */
    public static int left(final ServerPlayer player, final String type)
    {
        final Player state = PLAYERS.get(player.getUUID());
        final Active active = state == null ? null : state.bonuses.get(type);
        return active == null ? 0 : active.left;
    }

    public static boolean active(final ServerPlayer player, final String type)
    {
        return left(player, type) > 0;
    }

    /** The Rage's current size, 1 without it. */
    public static double rageSize(final ServerPlayer player)
    {
        final Player state = PLAYERS.get(player.getUUID());
        return state == null || !state.bonuses.containsKey(RAGE) ? 1 : state.rageSize;
    }

    /** The HUD part: each bonus, its ticks left and full duration. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State hud)
    {
        final Player state = PLAYERS.get(player.getUUID());
        if (state != null)
        {
            state.bonuses.forEach((type, active) -> hud.bonuses.add(new ArenaStatePayload.Bonus(type, active.left, active.total)));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Giving and taking away

    /** The bonus's full duration: 18 s for the small ones, 20 s for the big ones, the effects' own. */
    public static int duration(final String type)
    {
        return 20 * switch (type)
        {
            case INVISIBILITY -> Config.ARENA_BONUSES_INVISIBILITY_SECONDS.get();
            case VAMPIRISM -> Config.ARENA_BONUSES_VAMPIRISM_SECONDS.get();
            case IRON_SKIN -> Config.ARENA_BONUSES_IRON_SKIN_SECONDS.get();
            default -> SMALL.contains(type) ? Config.ARENA_SMALL_BONUS_SECONDS.get() : Config.ARENA_BIG_BONUS_SECONDS.get();
        };
    }

    /** The potion effect of an effect bonus, and its amplifier. */
    @Nullable
    private static MobEffectInstance effect(final String type, final int ticks)
    {
        final Holder<MobEffect> effect = switch (type)
        {
            case INVISIBILITY -> MobEffects.INVISIBILITY;
            case VAMPIRISM -> ArenaItemParts.VAMPIRISM;
            case IRON_SKIN -> MobEffects.DAMAGE_RESISTANCE;
            default -> null;
        };
        // Resistance II: -40 % damage
        return effect == null ? null : new MobEffectInstance(effect, ticks, IRON_SKIN.equals(type) ? 1 : 0, false, false, true);
    }

    private static void removeEffect(final ServerPlayer player, final String type)
    {
        final MobEffectInstance effect = effect(type, 1);
        if (effect != null)
        {
            player.removeEffect(effect.getEffect());
        }
    }

    /**
     * Gives a bonus to an arena player, from its start again if they had it already.
     *
     * @return false for an unknown type or a player out of the game
     */
    public static boolean apply(final ServerPlayer player, final String type)
    {
        return apply(player, type, -1);
    }

    /** {@link #apply(ServerPlayer, String)} for {@code ticks} instead of the bonus's own duration when positive (/essai). */
    static boolean apply(final ServerPlayer player, final String type, final int ticks)
    {
        if (!TYPES.contains(type) || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return false;
        }
        final Player state = PLAYERS.computeIfAbsent(player.getUUID(), uuid -> new Player());
        final int lasts = ticks > 0 ? ticks : duration(type);
        state.bonuses.put(type, new Active(lasts));
        switch (type)
        {
            case HASTE ->
            {
                modify(player, Attributes.MOVEMENT_SPEED, HASTE_SPEED, HASTE_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                sound(player, ArenaSounds.HASTE);
            }
            case LEAP ->
            {
                modify(player, Attributes.JUMP_STRENGTH, LEAP_JUMP, LEAP_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                modify(player, Attributes.SAFE_FALL_DISTANCE, LEAP_FALL, LEAP_SAFE_FALL, AttributeModifier.Operation.ADD_VALUE);
                player.fallDistance = 0;
                sound(player, ArenaSounds.LEAP);
            }
            case RAGE ->
            {
                modify(player, Attributes.ATTACK_KNOCKBACK, RAGE_KNOCKBACK, RAGE_KNOCKBACK_BONUS, AttributeModifier.Operation.ADD_VALUE);
                modify(player, Attributes.ATTACK_DAMAGE, RAGE_DAMAGE, Config.ARENA_RAGE_DAMAGE_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                state.lastWalk = player.walkDist;
                sound(player, ArenaSounds.RAGE_START);
                // Hands emptied: the giant only sweeps and slams (docs/oneshot/arenes-geant-conception.md, 2.3)
                ArenaGiant.onRageStart(player);
            }
            case SHIELD ->
            {
                final int amount = Config.ARENA_SHIELD_AMOUNT.get();
                modify(player, Attributes.MAX_ABSORPTION, SHIELD_ABSORPTION, amount, AttributeModifier.Operation.ADD_VALUE);
                player.setAbsorptionAmount(Math.min(player.getMaxAbsorption(), player.getAbsorptionAmount() + amount));
            }
            case INVISIBILITY, VAMPIRISM, IRON_SKIN ->
            {
                // A few ticks more than the timer: the timer takes it off, never a gap where the icon blinks out first
                player.addEffect(effect(type, lasts + 10));
                sound(player, ArenaSounds.BONUS_EFFECT);
            }
            default ->
            {
            }
        }
        ArenaHud.push(player);
        return true;
    }

    /** Every bonus of the player goes, at once and without sound: an arena death, the exit. Harmless when run twice. */
    public static void clear(final ServerPlayer player)
    {
        final Player state = PLAYERS.remove(player.getUUID());
        if (state != null && state.bonuses.containsKey(SHIELD))
        {
            player.setAbsorptionAmount(0);
        }
        if (state != null)
        {
            state.bonuses.keySet().stream().filter(EFFECTS::contains).forEach(type -> removeEffect(player, type));
        }
        for (final ResourceLocation modifier : MODIFIERS)
        {
            remove(player, modifier);
        }
        if (state != null)
        {
            ArenaHud.push(player);
        }
    }

    /** One bonus ends: its modifiers go, with its sound. */
    private static void end(final ServerPlayer player, final Player state, final String type, final boolean quietly)
    {
        state.bonuses.remove(type);
        switch (type)
        {
            case HASTE -> remove(player, HASTE_SPEED);
            case LEAP ->
            {
                remove(player, LEAP_JUMP);
                remove(player, LEAP_FALL);
                // The fall that began during the Bond does not hurt at its end either
                player.fallDistance = 0;
            }
            case RAGE ->
            {
                remove(player, RAGE_SIZE);
                remove(player, RAGE_KNOCKBACK);
                remove(player, RAGE_DAMAGE);
                state.rageSize = 1;
                ArenaGiant.onRageEnd(player, quietly);
                if (!quietly)
                {
                    sound(player, ArenaSounds.RAGE_POP);
                    player.serverLevel().sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 24, 0.6, 0.8, 0.6, 0.05);
                }
            }
            case SHIELD ->
            {
                remove(player, SHIELD_ABSORPTION);
                player.setAbsorptionAmount(Math.min(player.getAbsorptionAmount(), player.getMaxAbsorption()));
                if (!quietly)
                {
                    sound(player, ArenaSounds.SHIELD_BREAK);
                }
            }
            case INVISIBILITY, VAMPIRISM, IRON_SKIN -> removeEffect(player, type);
            default ->
            {
            }
        }
    }

    private static void modify(final ServerPlayer player, final Holder<Attribute> attribute, final ResourceLocation id, final double amount,
      final AttributeModifier.Operation operation)
    {
        final AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null)
        {
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
        }
    }

    private static void remove(final ServerPlayer player, final ResourceLocation id)
    {
        for (final Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.SAFE_FALL_DISTANCE,
          Attributes.SCALE, Attributes.ATTACK_KNOCKBACK, Attributes.ATTACK_DAMAGE, Attributes.MAX_ABSORPTION))
        {
            final AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null)
            {
                instance.removeModifier(id);
            }
        }
    }

    private static void sound(final ServerPlayer player, final SoundEvent sound)
    {
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1, 1);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ticking

    /** Every server tick (registered by {@link ArenaPickupParts}). */
    static void tick(final MinecraftServer server)
    {
        for (final Map.Entry<UUID, Player> entry : PLAYERS.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !ArenaSessions.inGame(player))
            {
                // Gone without the exit hook (it would have cleared it): nothing to take off a player who is not here
                PLAYERS.remove(entry.getKey());
                continue;
            }
            ArenaSessions.safely(player, "bonus d'arène", () -> ArenaIncognito.quietly(player, () -> tick(player, entry.getValue(), 1)));
        }
    }

    /** The GameTests' clock: {@code ticks} ticks of a player's bonuses at once. */
    public static void advanceForTest(final ServerPlayer player, final int ticks)
    {
        final Player state = PLAYERS.get(player.getUUID());
        if (state != null)
        {
            tick(player, state, ticks);
        }
    }

    private static void tick(final ServerPlayer player, final Player state, final int ticks)
    {
        state.ticks += ticks;
        boolean changed = false;
        for (final String type : List.copyOf(state.bonuses.keySet()))
        {
            final Active active = state.bonuses.get(type);
            active.left -= ticks;
            final boolean shieldGone = SHIELD.equals(type) && active.left < active.total - 1 && player.getAbsorptionAmount() <= 0;
            if (active.left <= 0 || shieldGone)
            {
                end(player, state, type, false);
                changed = true;
            }
        }
        if (state.bonuses.containsKey(RAGE))
        {
            rage(player, state);
        }
        if (state.ticks % 5 < ticks || ticks > 1)
        {
            aura(player, state);
        }
        if (state.bonuses.isEmpty())
        {
            PLAYERS.remove(player.getUUID(), state);
        }
        if (changed)
        {
            ArenaHud.push(player);
        }
    }

    /** The colour of each bonus: its aura, and the pedestal's display. */
    public static int color(final String type)
    {
        return switch (type)
        {
            case HASTE -> 0x5CD6FF;
            case LEAP -> 0x7CFF5C;
            case RAGE -> 0xFF4A2E;
            case SHIELD -> 0xFFD23F;
            case INVISIBILITY -> 0xC8D2E6;
            case VAMPIRISM -> 0xB0102A;
            case IRON_SKIN -> 0x9AA4AE;
            default -> 0xFFFFFF;
        };
    }

    private static void aura(final ServerPlayer player, final Player state)
    {
        if (state.bonuses.containsKey(INVISIBILITY))
        {
            // An aura would give the invisible away
            return;
        }
        final ServerLevel level = player.serverLevel();
        final double height = player.getBbHeight();
        for (final String type : state.bonuses.keySet())
        {
            final int color = color(type);
            final DustParticleOptions dust = new DustParticleOptions(new Vector3f((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F,
              (color & 0xFF) / 255F), 1.2F);
            level.sendParticles(dust, player.getX(), player.getY() + height * 0.5, player.getZ(), 3, player.getBbWidth() * 0.6, height * 0.4,
              player.getBbWidth() * 0.6, 0);
        }
        if (state.bonuses.containsKey(HASTE) && player.getDeltaMovement().horizontalDistanceSqr() > 0.002)
        {
            // The trail behind a hasted player
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 2, 0.15, 0.05, 0.15, 0.01);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Rage: grows by steps, never taller than the free height

    private static void rage(final ServerPlayer player, final Player state)
    {
        final double desired = Config.ARENA_RAGE_SCALE.get();
        // Read on the standing pose: a giant laid down by another giant's hammer (swimming box) keeps the Rage's ceiling
        final double base = player.getDimensions(Pose.STANDING).height() / Math.max(0.01, player.getScale());
        final double width = player.getDimensions(Pose.STANDING).width() / Math.max(0.01, player.getScale());
        double target = RageScale.target(desired, freeHeight(player, width * desired, base * desired), base);
        // The width grows too: never into a wall at the sides
        while (target > 1 && !fits(player, width * target, base * target))
        {
            target = Math.max(1, target - 0.05);
        }
        final double size = RageScale.step(state.rageSize, target, desired);
        if (Math.abs(size - state.rageSize) > 1e-6 || !hasModifier(player, Attributes.SCALE, RAGE_SIZE))
        {
            state.rageSize = size;
            modify(player, Attributes.SCALE, RAGE_SIZE, size - 1, AttributeModifier.Operation.ADD_VALUE);
        }
        heavySteps(player, state);
    }

    private static boolean hasModifier(final ServerPlayer player, final Holder<Attribute> attribute, final ResourceLocation id)
    {
        final AttributeInstance instance = player.getAttribute(attribute);
        return instance != null && instance.getModifier(id) != null;
    }

    /** Blocks free above the feet, in a column as wide as the player at the Rage's full size, up to that full height. */
    static double freeHeight(final ServerPlayer player, final double width, final double height)
    {
        final double feet = player.getY();
        final AABB column = new AABB(player.getX() - width / 2, feet, player.getZ() - width / 2, player.getX() + width / 2,
          feet + height + RageScale.MARGIN + 0.1, player.getZ() + width / 2);
        double free = height + RageScale.MARGIN + 0.1;
        for (final VoxelShape shape : player.level().getBlockCollisions(player, column))
        {
            for (final AABB box : shape.toAabbs())
            {
                if (box.maxY <= feet + 1e-4)
                {
                    // The ground under the feet
                    continue;
                }
                free = Math.min(free, Math.max(0, box.minY - feet));
            }
        }
        return free;
    }

    private static boolean fits(final ServerPlayer player, final double width, final double height)
    {
        final AABB box = new AABB(player.getX() - width / 2, player.getY() + 1e-3, player.getZ() - width / 2, player.getX() + width / 2,
          player.getY() + height, player.getZ() + width / 2);
        return player.level().noBlockCollision(player, box);
    }

    private static void heavySteps(final ServerPlayer player, final Player state)
    {
        if (player.walkDist - state.lastWalk < RAGE_STRIDE || !player.onGround())
        {
            return;
        }
        state.lastWalk = player.walkDist;
        final ServerLevel level = player.serverLevel();
        sound(player, ArenaSounds.RAGE_STEP);
        final BlockPos under = player.getOnPos();
        final BlockState ground = level.getBlockState(under);
        if (!ground.isAir())
        {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), player.getX(), player.getY() + 0.1, player.getZ(), 16,
              0.5, 0.05, 0.5, 0.1);
        }
        for (final ServerPlayer near : level.players())
        {
            final double distance = near.distanceTo(player);
            if (near != player && distance < SHAKE_RANGE && !ArenaIncognito.is(player))
            {
                PacketDistributor.sendToPlayer(near, new ArenaShakePayload((float) (1.6 * (1 - distance / SHAKE_RANGE)), 6));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Damage: no choking during the Rage, no fall during the Bond

    static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        final Player state = PLAYERS.get(player.getUUID());
        if (state == null)
        {
            return;
        }
        if (state.bonuses.containsKey(RAGE) && event.getSource().is(DamageTypes.IN_WALL))
        {
            event.setCanceled(true);
        }
        else if (state.bonuses.containsKey(LEAP) && event.getSource().is(DamageTypeTags.IS_FALL))
        {
            event.setCanceled(true);
        }
        else if (state.bonuses.containsKey(SHIELD) && player.getAbsorptionAmount() > 0)
        {
            sound(player, ArenaSounds.SHIELD_ABSORB);
        }
    }

    /** The bonuses the player carries now, null without any (the GameTests). */
    @Nullable
    public static List<String> activeTypes(final ServerPlayer player)
    {
        final Player state = PLAYERS.get(player.getUUID());
        return state == null ? null : new ArrayList<>(state.bonuses.keySet());
    }

    /** The bonuses' modifiers still on the player (the GameTests). */
    public static List<ResourceLocation> modifiersLeft(final ServerPlayer player)
    {
        final List<ResourceLocation> left = new ArrayList<>();
        for (final Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.SAFE_FALL_DISTANCE,
          Attributes.SCALE, Attributes.ATTACK_KNOCKBACK, Attributes.ATTACK_DAMAGE, Attributes.MAX_ABSORPTION))
        {
            final AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null)
            {
                continue;
            }
            for (final AttributeModifier modifier : instance.getModifiers())
            {
                if (MODIFIERS.contains(modifier.id()))
                {
                    left.add(modifier.id());
                }
            }
        }
        return left;
    }
}
