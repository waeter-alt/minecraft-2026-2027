package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The gimmick of the Croissant de glace (type {@code glace}, mod/docs/arenes-gameplay.md, 4.1): slide, push, hold the fire.
 * <ul>
 *   <li><b>Momentum and knockback</b>: the knockback a player takes is multiplied by {@code glace.knockback} (1.8); a
 *   player who sprints on blue ice (the slide tracks, the slides of the bastions, the tower's ramp) goes
 *   {@code glace.iceSpeed} faster, by the attribute modifier {@link #SPEED_ID} ({@code interregne:arene_…}, taken away at
 *   death and exit with the others).</li>
 *   <li><b>Blizzard</b> (event {@code blizzard}): white fog close in (client, {@code GlaceFx}), and the cold for every
 *   fighter out of reach of a brazier: slowed after {@link #SLOW_TICKS}, frozen after {@link #FREEZE_TICKS} (vanilla
 *   frost on the screen, {@link #FREEZE_DAMAGE} every {@link #FREEZE_EVERY_TICKS}). Near a brazier ({@code rayon} of the
 *   gimmick, 5): no cold and {@link #HEAT_HEAL} every {@link #HEAT_HEAL_TICKS}. The braziers become the hot spots
 *   everyone fights for.</li>
 *   <li><b>Le Feu de la tour</b> (objective {@code zone}, run by {@code ArenaObjectives}): taking it lights the great fire
 *   at the top of the tower, seen from the whole arena, and the side that took it feels no cold for
 *   {@link #WARM_TICKS}.</li>
 * </ul>
 * Its clock is its own count of ticks (the gimmick only ticks while someone plays), so a GameTest drives it by calling
 * {@link #tick} itself.
 */
public final class CroissantGimmick implements ArenaGimmick
{
    public static final CroissantGimmick INSTANCE = new CroissantGimmick();

    public static final String TYPE = "glace";
    public static final String BLIZZARD = "blizzard";
    /** The channel of the {@link ArenaFxPayload}s (the arena's id) and the kind of the fire's flash. */
    public static final String FX_CHANNEL = "croissant";
    public static final String FX_FIRE = "feu";
    public static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_glace_vitesse");
    public static final String DEFAULT_OBJECTIVE = "feu_tour";
    public static final double DEFAULT_RADIUS = 5;
    /** How far above or below a brazier its heat still reaches. */
    public static final double HEAT_HEIGHT = 3;

    /** Out of the heat this long: slowed. */
    public static final int SLOW_TICKS = 20;
    /** Out of the heat this long: frozen (the conception's « gel au bout de 6 s dehors »). */
    public static final int FREEZE_TICKS = 120;
    public static final int FREEZE_EVERY_TICKS = 40;
    public static final float FREEZE_DAMAGE = 1F;
    public static final int HEAT_HEAL_TICKS = 40;
    public static final float HEAT_HEAL = 1F;
    /** The side that took the Feu de la tour feels no cold this long, and the fire burns as long. */
    public static final int WARM_TICKS = 30 * 20;
    /**
     * The great fire lit by {@code /arene dev gimmick feu} burns longer, for the captures (up to 35 s a pose) and the
     * testers to find it lit. Opening the arena puts it out: the command goes after the opening, which waits for the build.
     */
    public static final int DEV_FIRE_TICKS = 10 * 60 * 20;
    /** A frozen player is kept just under the vanilla freezing mark: the frost shows, but the damage is ours alone. */
    private static final int FROST_MARGIN = 1;

    public static final SoundEvent BLIZZARD_SOUND = ArenaSounds.of("arene.glace.blizzard");

    /** Per fighter: ticks spent out of the heat during the current Blizzard. */
    private final Map<UUID, Integer> cold = new ConcurrentHashMap<>();
    /** Per player, per colony: the tick of this gimmick's clock until which they feel no cold. */
    private final Map<UUID, Integer> warmPlayers = new ConcurrentHashMap<>();
    private final Map<Integer, Integer> warmColonies = new ConcurrentHashMap<>();
    private volatile boolean blizzard;
    private int clock;
    /** The tick until which the great fire burns, -1 while it is out. */
    private int fireUntil = -1;

    private CroissantGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        if (data.positions("braseros").isEmpty())
        {
            throw new IllegalArgumentException("« gimmick.braseros » : aucun brasero (le Blizzard n'aurait aucun abri)");
        }
        if (data.has("feu"))
        {
            data.positions("feu");
        }
        if (data.number("rayon", DEFAULT_RADIUS) <= 0)
        {
            throw new IllegalArgumentException("« gimmick.rayon » doit être positif");
        }
        data.text("objectif", DEFAULT_OBJECTIVE);
    }

    static List<BlockPos> braziers(final ArenaLayout layout)
    {
        return layout.gimmick() == null || !layout.gimmick().has("braseros") ? List.of() : layout.gimmick().positions("braseros");
    }

    static List<BlockPos> fires(final ArenaLayout layout)
    {
        return layout.gimmick() == null || !layout.gimmick().has("feu") ? List.of() : layout.gimmick().positions("feu");
    }

    static double radius(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? DEFAULT_RADIUS : layout.gimmick().number("rayon", DEFAULT_RADIUS);
    }

    static String objective(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? DEFAULT_OBJECTIVE : layout.gimmick().text("objectif", DEFAULT_OBJECTIVE);
    }

    /** Whether this arena (by id) plays the Croissant's gimmick now. */
    static boolean mine(@Nullable final String arenaId)
    {
        return arenaId != null && Gimmicks.of(ArenaLayouts.get(arenaId)) == INSTANCE;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, events

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(BLIZZARD, Config.ARENA_GLACE_BLIZZARD_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_WARNING_SECONDS.get(), Config.ARENA_GLACE_BLIZZARD_DURATION.get()));
    }

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        reset();
        setFire(level, layout, false);
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            removeSpeed(player);
        }
        setFire(level, layout, false);
        reset();
    }

    private void reset()
    {
        cold.clear();
        warmPlayers.clear();
        warmColonies.clear();
        blizzard = false;
        fireUntil = -1;
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!BLIZZARD.equals(event))
        {
            return;
        }
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(BLIZZARD_SOUND, SoundSource.WEATHER, 0.6F, 0.7F);
                }
            }
            case ACTIVE ->
            {
                blizzard = true;
                cold.clear();
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(BLIZZARD_SOUND, SoundSource.WEATHER, 1F, 1F);
                }
            }
            case END ->
            {
                blizzard = false;
                cold.clear();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        if (Gimmicks.of(layout) != this)
        {
            // the arena's file was read again without this gimmick (or a GameTest's layout): nothing of ours to run
            return;
        }
        clock++;
        final Set<UUID> fighting = new HashSet<>();
        for (final ServerPlayer player : fighters)
        {
            fighting.add(player.getUUID());
        }
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (ArenaIncognito.is(player))
            {
                ArenaIncognito.quietly(player, () -> updateSpeed(level, player));
            }
            else if (fighting.contains(player.getUUID()))
            {
                updateSpeed(level, player);
                // the warmth belongs to the colony and outlives a death, the HUD line does not: given back with its time left
                final int warmLeft = warmTicksLeft(player);
                if (clock % 20 == 0 && warmLeft > 0 && !ArenaZoneBonuses.has(player, ArenaZoneBonuses.WARMTH))
                {
                    ArenaZoneBonuses.grant(player, ArenaZoneBonuses.WARMTH, warmLeft, WARM_TICKS);
                }
            }
            else
            {
                removeSpeed(player);
            }
        }

        if (fireUntil >= 0)
        {
            if (clock >= fireUntil)
            {
                fireUntil = -1;
                setFire(level, layout, false);
            }
            else if (clock % 4 == 0)
            {
                fireShow(level, arena, layout);
            }
        }

        if (!blizzard)
        {
            return;
        }
        final List<BlockPos> braziers = braziers(layout);
        final double radius = radius(layout);
        if (clock % 10 == 0)
        {
            for (final BlockPos brazier : braziers)
            {
                heatRing(level, brazier, radius);
            }
        }
        cold.keySet().retainAll(fighting);
        for (final ServerPlayer player : fighters)
        {
            final boolean near = nearBrazier(player.position(), braziers, radius);
            if (near || isWarm(player))
            {
                cold.remove(player.getUUID());
                if (near && clock % HEAT_HEAL_TICKS == 0 && player.getHealth() < player.getMaxHealth())
                {
                    player.heal(HEAT_HEAL);
                    level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 2.1, player.getZ(), 1, 0.2, 0.1, 0.2, 0);
                }
                if (!near && clock % 6 == 0)
                {
                    level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.3, 0.5, 0.3, 0.01);
                }
                continue;
            }
            chill(level, player, cold.merge(player.getUUID(), 1, Integer::sum));
        }
    }

    /** One more tick out of the heat for this fighter ({@code ticks} in all). */
    private void chill(final ServerLevel level, final ServerPlayer player, final int ticks)
    {
        final int required = player.getTicksRequiredToFreeze();
        player.setTicksFrozen(Math.max(player.getTicksFrozen(), Math.min(required - FROST_MARGIN, ticks * required / FREEZE_TICKS)));
        if (ticks >= SLOW_TICKS && ticks % 10 == 0)
        {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, true, true));
        }
        if (ticks >= FREEZE_TICKS && (ticks - FREEZE_TICKS) % FREEZE_EVERY_TICKS == 0)
        {
            player.hurt(level.damageSources().freeze(), FREEZE_DAMAGE);
            level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        }
        if (ticks % 20 == 0)
        {
            player.displayClientMessage(Component.translatableWithFallback(ticks >= FREEZE_TICKS ? "interregne.arena.glace.frozen"
              : "interregne.arena.glace.cold", ticks >= FREEZE_TICKS ? "Tu gèles ! Vite, un brasero" : "Froid ! Rejoins un brasero")
              .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    /** Whether a point is within the heat of a brazier: {@code radius} around it, {@link #HEAT_HEIGHT} above or below. */
    public static boolean nearBrazier(final Vec3 at, final List<BlockPos> braziers, final double radius)
    {
        for (final BlockPos brazier : braziers)
        {
            final double dx = at.x - (brazier.getX() + 0.5);
            final double dz = at.z - (brazier.getZ() + 0.5);
            if (dx * dx + dz * dz <= radius * radius && Math.abs(at.y - brazier.getY()) <= HEAT_HEIGHT)
            {
                return true;
            }
        }
        return false;
    }

    /** Whether the Feu de la tour keeps this player from the cold now (their own capture, or their colony's). */
    public boolean isWarm(final ServerPlayer player)
    {
        if (warmPlayers.getOrDefault(player.getUUID(), -1) > clock)
        {
            return true;
        }
        final Integer colony = ArenaCamps.colonyOf(player);
        return colony != null && warmColonies.getOrDefault(colony, -1) > clock;
    }

    /** The ticks of warmth this player has left (their own capture or their colony's), 0 when cold. */
    public int warmTicksLeft(final ServerPlayer player)
    {
        int until = warmPlayers.getOrDefault(player.getUUID(), -1);
        final Integer colony = ArenaCamps.colonyOf(player);
        if (colony != null)
        {
            until = Math.max(until, warmColonies.getOrDefault(colony, -1));
        }
        return Math.max(0, until - clock);
    }

    /** Ticks this fighter has spent out of the heat in the current Blizzard. */
    public int coldTicks(final ServerPlayer player)
    {
        return cold.getOrDefault(player.getUUID(), 0);
    }

    public boolean blizzard()
    {
        return blizzard;
    }

    public boolean fireLit()
    {
        return fireUntil >= 0;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Speed on blue ice

    /**
     * Sprinting on blue ice: the modifier on. Off the ice, or no longer sprinting: off. In the air (a jump, the end of a
     * slide), it stays as it was: the slide's momentum is the point.
     */
    private static void updateSpeed(final ServerLevel level, final ServerPlayer player)
    {
        final BlockState under = level.getBlockState(BlockPos.containing(player.getX(), player.getY() - 0.3, player.getZ()));
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null)
        {
            return;
        }
        final boolean has = speed.hasModifier(SPEED_ID);
        final boolean airborne = under.isAir();
        final boolean want = player.isSprinting() && (under.is(Blocks.BLUE_ICE) || airborne && has);
        if (want && !has)
        {
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, Config.ARENA_GLACE_ICE_SPEED.get(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        else if (!want && has)
        {
            speed.removeModifier(SPEED_ID);
        }
        if (want && player.tickCount % 3 == 0)
        {
            level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 0.1, player.getZ(), 2, 0.2, 0.05, 0.2, 0.01);
        }
    }

    static void removeSpeed(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.hasModifier(SPEED_ID))
        {
            speed.removeModifier(SPEED_ID);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Knockback

    /** Every knockback taken by a player of the Croissant, out of the safe zones, is stronger. */
    static void onKnockBack(final LivingKnockBackEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player && mine(ArenaSessions.arenaOf(player)) && !ArenaTargets.inSafeZone(player))
        {
            event.setStrength((float) (event.getStrength() * Config.ARENA_GLACE_KNOCKBACK.get()));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le Feu de la tour

    /** From {@code ArenaObjectives}: the Feu de la tour taken, the fire lit and the winners' side warm. */
    void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        final ArenaLayout layout = ArenaLayouts.get(arena);
        if (Gimmicks.of(layout) != INSTANCE || !objective.id().equals(objective(layout)))
        {
            return;
        }
        final int until = clock + WARM_TICKS;
        for (final ServerPlayer winner : winners)
        {
            warmPlayers.put(winner.getUUID(), until);
            final Integer colony = ArenaCamps.colonyOf(winner);
            if (colony != null)
            {
                warmColonies.put(colony, until);
            }
        }
        light(level, arena, layout, WARM_TICKS);
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (isWarm(player))
            {
                ArenaZoneBonuses.grant(player, ArenaZoneBonuses.WARMTH, WARM_TICKS);
                player.displayClientMessage(Component.translatable("interregne.arena.glace.warm").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                  true);
            }
        }
        InterregneMod.LOGGER.info("Arène {} : Feu de la tour pris par {}", arena.id(),
          winners.stream().map(player -> player.getGameProfile().getName()).toList());
    }

    /** The great fire lit for {@code ticks}: the blocks, a roar for everyone, a warm flash on every screen. */
    private void light(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final int ticks)
    {
        fireUntil = clock + ticks;
        setFire(level, layout, true);
        for (final BlockPos fire : fires(layout))
        {
            final Vec3 at = Vec3.atCenterOf(fire);
            for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
            {
                player.playNotifySound(ArenaSounds.BEACON_FIRE, SoundSource.MASTER, 1F, 1F);
                player.playNotifySound(ArenaSounds.BEACON_FIRE_ROAR, SoundSource.MASTER, 0.8F, 1F);
                level.sendParticles(player, ParticleTypes.FLAME, true, at.x, at.y + 0.5, at.z, 120, 1.2, 2.5, 1.2, 0.15);
                level.sendParticles(player, ParticleTypes.LAVA, true, at.x, at.y + 0.5, at.z, 30, 0.8, 0.8, 0.8, 0);
            }
            PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_FIRE, at, 0xFF8A2A, 14, 1F));
        }
    }

    /** While it burns: a pillar of flames and signal smoke over the tower, sent to everyone whatever the distance. */
    private void fireShow(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        for (final BlockPos fire : fires(layout))
        {
            final Vec3 at = Vec3.atCenterOf(fire);
            for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
            {
                level.sendParticles(player, ParticleTypes.FLAME, true, at.x, at.y + 1.5, at.z, 24, 0.8, 1.8, 0.8, 0.05);
                // the signal smoke rises some twenty blocks: the column that is seen from the whole arena
                level.sendParticles(player, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, at.x, at.y + 2, at.z, 4, 0.5, 0.6, 0.5, 0.03);
                if (clock % 8 == 0)
                {
                    level.sendParticles(player, ParticleTypes.LAVA, true, at.x, at.y + 1, at.z, 3, 0.5, 0.4, 0.5, 0);
                }
            }
        }
    }

    /** The great fire's braziers lit or put out (only the positions of the file, only loaded ones). */
    private static void setFire(final ServerLevel level, final ArenaLayout layout, final boolean lit)
    {
        for (final BlockPos fire : fires(layout))
        {
            if (!level.isLoaded(fire))
            {
                continue;
            }
            final BlockState state = level.getBlockState(fire);
            if (state.is(CroissantParts.BRAZIER.get()) && state.getValue(CroissantParts.BrazierBlock.LIT) != lit)
            {
                level.setBlock(fire, state.setValue(CroissantParts.BrazierBlock.LIT, lit), Block.UPDATE_ALL);
            }
        }
    }

    /** The reach of a brazier's heat drawn on the ground during the Blizzard: a ring of small flames. */
    private static void heatRing(final ServerLevel level, final BlockPos brazier, final double radius)
    {
        final double cx = brazier.getX() + 0.5;
        final double cz = brazier.getZ() + 0.5;
        final int points = 20;
        for (int i = 0; i < points; i++)
        {
            final double angle = Math.PI * 2 * i / points;
            level.sendParticles(ParticleTypes.SMALL_FLAME, cx + Math.cos(angle) * radius, brazier.getY() + 0.2, cz + Math.sin(angle) * radius, 1, 0, 0.05,
              0, 0);
        }
        level.sendParticles(ParticleTypes.FLAME, cx, brazier.getY() + 1.1, cz, 6, 0.25, 0.4, 0.25, 0.03);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // /arene dev gimmick feu, GameTests

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        if (!FX_FIRE.equals(what))
        {
            return false;
        }
        light(level, arena, layout, DEV_FIRE_TICKS);
        return true;
    }

    /** For the GameTests: forgets the Blizzard, the cold, the warmth and the fire (without touching the blocks). */
    public void resetForTest()
    {
        reset();
    }
}
