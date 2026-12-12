package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCombat;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaHud;
import fr.kodistan.interregne.arena.ArenaLaunch;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.entity.ArenaLavaBomb;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The gimmick of Le Feu (type {@code feu}, mod/docs/arenes-gameplay.md, 4.2): the lava rises, the Forge arms.
 * <ul>
 *   <li><b>Lava that throws back</b>: touching lava no longer burns slowly. It hits once ({@code feu.lavaBounce}),
 *   throws the player up and towards the nearest bank, and leaves them on fire for {@link #BOUNCE_FIRE_TICKS}. Pushed
 *   into a river and finished on the bounce: the kill goes to the last hitter (the kill credit's usual window).</li>
 *   <li><b>Eruption</b> (event {@code eruption}): announced by a rumble, then the volcano above the Forge spits
 *   {@link ArenaLavaBomb}s at the fighters and at random spots, each casting its shadow a second before it lands; the
 *   beds of lava of the file ({@code gimmick.lits}) rise, one layer every {@link #LAYER_TICKS} (rivers and pits +1, the
 *   underground lake +2), and fall back at its end. Out of the flooded cavern by the chimneys
 *   ({@code gimmick.cheminees}), which lift whoever steps in up to the surface, by the Forge.</li>
 *   <li><b>The Forge</b> (objective {@code zone}, id {@code gimmick.forge}): its capture gives every winner the Molten
 *   blade for {@link #MOLTEN_SECONDS}: their blows set on fire and hit harder ({@code feu.forgeDamage}), and flames
 *   wreathe them, seen from afar. For the same time, the Forge ardente: no damage from lava or fire, no bounce, they walk
 *   on the lava sources (effect {@code forge_ardente}, ArenaLavaWalkMixin), and a bomb only pushes them.</li>
 * </ul>
 * The lava it places is only ever put in the cells a bed can hold without anything flowing out ({@link #plan}, the same
 * computation as atelier/scripts/arene_pvp_feu.py, which checks the build), noted, and taken away at the end of the
 * Eruption, at the closing, at the server stop; the opening takes away any source left in a bed (a crash), in the loaded
 * chunks, and the placing of the arena at each opening covers the rest.
 */
public final class FeuGimmick implements ArenaGimmick
{
    public static final FeuGimmick INSTANCE = new FeuGimmick();

    public static final String TYPE = "feu";
    public static final String ERUPTION = "eruption";
    /** The channel of the {@link ArenaFxPayload}s, and their kinds. */
    public static final String FX_CHANNEL = "feu";
    public static final String FX_SHADOW = "ombre";
    public static final String FX_IMPACT = "impact";
    public static final String DEFAULT_FORGE = "forge";

    /** The Eruption is announced longer than the other events: a rumble, then the camera shakes. */
    public static final int ERUPTION_WARNING_SECONDS = 8;
    /** One more layer of every bed this often during an Eruption. */
    public static final int LAYER_TICKS = 50;
    /** A bomb every this many ticks with few fighters, down to {@link #BOMB_MIN_TICKS} with many. */
    public static final int BOMB_MAX_TICKS = 12;
    public static final int BOMB_MIN_TICKS = 5;
    /** Share of the bombs aimed at a fighter (the others fall anywhere in the arena). */
    public static final double BOMB_AIMED = 0.6;
    /** How far from its target an aimed bomb may land: standing still gets you hit, moving dodges. */
    public static final double BOMB_SPREAD = 1.5;
    public static final float BOMB_DAMAGE = 6F;
    public static final double BOMB_RADIUS = 2.5;
    /** Random spots: this far from the volcano at most. */
    public static final double BOMB_RANGE = 46;
    public static final int BOUNCE_COOLDOWN_TICKS = 10;
    public static final int BOUNCE_FIRE_TICKS = 60;
    static final double BOUNCE_UP = 1.1;
    static final double BOUNCE_ASIDE = 0.7;
    /** Speed up a chimney, then the pop at its top. */
    static final double CHIMNEY_LIFT = 0.9;
    static final double CHIMNEY_POP_UP = 0.7;
    static final double CHIMNEY_POP_ASIDE = 0.3;
    public static final int MOLTEN_SECONDS = 25;
    /** The Forge's end is announced this long before: whoever stands on the lava has time to reach a bank. */
    public static final int COOLING_WARNING_TICKS = 60;
    /** The type of the Forge's line among the HUD's bonuses. */
    public static final String HUD_BONUS = "forge_ardente";

    public static final SoundEvent ERUPTION_SOUND = ArenaSounds.of("arene.feu.eruption");
    public static final SoundEvent LAVA_SOUND = ArenaSounds.of("arene.feu.lave");
    public static final SoundEvent FORGE_ARDENTE_SOUND = ArenaSounds.of("arene.feu.forge_ardente");

    /** A bed of lava of the file: where the Eruption may add lava, and whether it may spread over the banks. */
    public record Bed(BoundingBox box, boolean flood)
    {
    }

    /** One layer of one bed: its cells, placed {@code step} × {@link #LAYER_TICKS} after the start. */
    public record Layer(int bed, int step, List<BlockPos> cells)
    {
    }

    /** The cells this gimmick filled with lava, in the order they were filled. */
    private final Set<BlockPos> placed = new LinkedHashSet<>();
    private final List<Layer> layers = new ArrayList<>();
    private final Map<UUID, Integer> lastBounce = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> molten = new ConcurrentHashMap<>();
    private final Set<UUID> climbing = ConcurrentHashMap.newKeySet();
    private final Random random = new Random();
    private int eruptionStart = -1;
    private int nextStep;
    private int nextBomb = -1;
    private int shadows;
    /** True while this class hurts a player with lava itself: its own cancel rule lets that one through. */
    private boolean bouncing;

    private FeuGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        if (data.has("volcan"))
        {
            data.pos("volcan");
        }
        beds(data);
        if (data.has("cheminees"))
        {
            data.boxes("cheminees");
        }
        data.text("forge", DEFAULT_FORGE);
    }

    static List<Bed> beds(@Nullable final ArenaLayout.Gimmick data)
    {
        final List<Bed> list = new ArrayList<>();
        if (data == null || !data.has("lits"))
        {
            return list;
        }
        for (final JsonObject bed : data.objects("lits"))
        {
            final BlockPos a = corner(bed, "de");
            final BlockPos b = corner(bed, "a");
            list.add(new Bed(BoundingBox.fromCorners(a, b), bed.has("inonde") && bed.get("inonde").getAsBoolean()));
        }
        return list;
    }

    private static BlockPos corner(final JsonObject bed, final String field)
    {
        final JsonElement element = bed.get(field);
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 3)
        {
            throw new IllegalArgumentException("« gimmick.lits." + field + " » doit être une position [x, y, z]");
        }
        final JsonArray array = element.getAsJsonArray();
        return new BlockPos(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
    }

    static List<BoundingBox> chimneys(final ArenaLayout layout)
    {
        return layout.gimmick() == null || !layout.gimmick().has("cheminees") ? List.of() : layout.gimmick().boxes("cheminees");
    }

    static String forge(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? DEFAULT_FORGE : layout.gimmick().text("forge", DEFAULT_FORGE);
    }

    /** The volcano: the gimmick's {@code volcan}, else above the first place of the Forge, else the arena's centre. */
    static Vec3 volcano(final ArenaLayout layout, final ArenaDefinition arena)
    {
        if (layout.gimmick() != null && layout.gimmick().has("volcan"))
        {
            return Vec3.atCenterOf(layout.gimmick().pos("volcan"));
        }
        final ArenaLayout.Objective forge = layout.objective(forge(layout));
        if (forge != null && !forge.positions().isEmpty())
        {
            return Vec3.atCenterOf(forge.positions().get(0).above(7));
        }
        return arena.box().getCenter().getCenter();
    }

    /** Whether this player plays in an arena whose gimmick is the Feu (the open one, or a GameTest's override). */
    static boolean playsFeu(final ServerPlayer player)
    {
        final String arena = ArenaSessions.arenaOf(player);
        if (arena == null)
        {
            return false;
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        return layout.gimmick() != null && TYPE.equals(layout.gimmick().type());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, the event

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(ERUPTION, Config.ARENA_FEU_ERUPTION_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Math.max(ERUPTION_WARNING_SECONDS, Config.ARENA_EVENT_WARNING_SECONDS.get()), Config.ARENA_FEU_ERUPTION_DURATION.get()));
    }

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        rest(level, layout);
        lastBounce.clear();
        coolAll(level);
        climbing.clear();
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        lower(level);
        removeBombs(level, arena);
        eruptionStart = -1;
        nextBomb = -1;
        coolAll(level);
        lastBounce.clear();
        climbing.clear();
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!ERUPTION.equals(event))
        {
            return;
        }
        final List<ServerPlayer> players = ArenaSessions.playersIn(level.getServer(), arena.id());
        final Vec3 volcano = volcano(layout, arena);
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : players)
                {
                    player.playNotifySound(ERUPTION_SOUND, SoundSource.AMBIENT, 0.7F, 0.45F);
                    player.playNotifySound(SoundEvents.AMBIENT_BASALT_DELTAS_MOOD.value(), SoundSource.AMBIENT, 1F, 0.6F);
                }
                forced(level, players, ParticleTypes.LARGE_SMOKE, volcano, 30, 0.6, 1.5, 0.6, 0.05);
            }
            case ACTIVE ->
            {
                startEruption(level, arena, layout);
                for (final ServerPlayer player : players)
                {
                    player.playNotifySound(ERUPTION_SOUND, SoundSource.AMBIENT, 1F, 0.6F);
                    player.playNotifySound(LAVA_SOUND, SoundSource.AMBIENT, 1F, 0.8F);
                }
                forced(level, players, ParticleTypes.LAVA, volcano, 40, 1, 1, 1, 0.2);
                forced(level, players, ParticleTypes.EXPLOSION_EMITTER, volcano, 1, 0, 0, 0, 0);
            }
            case END ->
            {
                lower(level);
                eruptionStart = -1;
                nextBomb = -1;
                for (final ServerPlayer player : players)
                {
                    player.playNotifySound(SoundEvents.LAVA_EXTINGUISH, SoundSource.AMBIENT, 0.8F, 0.7F);
                }
            }
        }
    }

    /** The Eruption starts now: the beds' plan from the world at rest, their first layer, the first bomb soon. */
    public void startEruption(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        lower(level);
        layers.clear();
        layers.addAll(plan(level, beds(layout.gimmick())));
        eruptionStart = level.getServer().getTickCount();
        nextStep = 0;
        raiseDue(level, eruptionStart);
        nextBomb = eruptionStart + 10;
        InterregneMod.LOGGER.info("Arène {} : Éruption, {} couche(s) de lave prévue(s), {} case(s)", arena.id(), layers.size(),
          layers.stream().mapToInt(layer -> layer.cells().size()).sum());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final int now = level.getServer().getTickCount();
        if (eruptionStart >= 0)
        {
            raiseDue(level, now);
        }
        final boolean erupting = ArenaEvents.running(ERUPTION);
        if (erupting && now % 3 == 0)
        {
            final List<ServerPlayer> players = ArenaSessions.playersIn(level.getServer(), arena.id());
            final Vec3 volcano = volcano(layout, arena);
            forced(level, players, ParticleTypes.LARGE_SMOKE, volcano.add(0, 1, 0), 4, 0.5, 1.2, 0.5, 0.04);
            if (ArenaEvents.active(ERUPTION))
            {
                forced(level, players, ParticleTypes.LAVA, volcano, 3, 0.4, 0.4, 0.4, 0.1);
                forced(level, players, ParticleTypes.FLAME, volcano.add(0, 0.5, 0), 6, 0.4, 0.8, 0.4, 0.06);
            }
        }
        if (nextBomb >= 0 && ArenaEvents.active(ERUPTION) && now >= nextBomb)
        {
            nextBomb = now + Math.max(BOMB_MIN_TICKS, Math.min(BOMB_MAX_TICKS, BOMB_MAX_TICKS + 2 - fighters.size()));
            launchBomb(level, arena, layout, fighters);
        }
        final List<BoundingBox> chimneys = chimneys(layout);
        if (now % 4 == 0)
        {
            for (final BoundingBox chimney : chimneys)
            {
                level.sendParticles(ParticleTypes.FLAME, chimney.minX() + 1, chimney.minY() + (chimney.maxY() - chimney.minY()) * random.nextDouble(),
                  chimney.minZ() + 1, 3, 0.4, 1.5, 0.4, 0.04);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, chimney.minX() + 1, chimney.maxY() - 1, chimney.minZ() + 1, 1, 0.3, 0.3, 0.3, 0.03);
            }
        }
        for (final ServerPlayer player : fighters)
        {
            if (player.level() != level)
            {
                continue;
            }
            if (isMolten(player))
            {
                ardent(level, player, now);
            }
            else if (touchesLava(level, player))
            {
                bounce(level, player);
            }
            else if (player.getRemainingFireTicks() > BOUNCE_FIRE_TICKS && now - lastBounce.getOrDefault(player.getUUID(), Integer.MIN_VALUE / 2) < 100)
            {
                // the lava sets 15 s of fire on its own: the bounce leaves only its 3
                player.setRemainingFireTicks(BOUNCE_FIRE_TICKS);
            }
            chimney(level, layout, arena, player, chimneys);
        }
        moltenTick(level, arena, now);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Lava that throws back

    /** Whether some lava touches this player's body (read from the blocks, not from the player's own fluid state). */
    public static boolean touchesLava(final ServerLevel level, final ServerPlayer player)
    {
        final AABB box = player.getBoundingBox().deflate(0.001);
        for (final BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
        {
            final FluidState fluid = level.getFluidState(pos);
            if (fluid.is(FluidTags.LAVA) && box.minY < pos.getY() + fluid.getHeight(level, pos))
            {
                return true;
            }
        }
        return false;
    }

    /** The damage rule: lava's own burn is replaced by the bounce in a Feu arena. */
    static boolean cancelsLava(final ServerPlayer victim, final DamageSource source)
    {
        return !INSTANCE.bouncing && source.is(DamageTypes.LAVA) && playsFeu(victim);
    }

    /** The damage rule of the Forge ardente: nothing that burns (lava, fire, on fire, magma) hurts the Forge's camp. */
    static boolean cancelsForgeFire(final ServerPlayer victim, final DamageSource source)
    {
        return source.is(DamageTypeTags.IS_FIRE) && INSTANCE.isMolten(victim);
    }

    /** A player of the Forge's camp, each tick: never on fire, and the lava smokes under their feet. */
    private void ardent(final ServerLevel level, final ServerPlayer player, final int now)
    {
        if (player.getRemainingFireTicks() > 0)
        {
            player.clearFire();
        }
        player.fallDistance = 0;
        if (now % 4 == 0 && touchesLava(level, player))
        {
            final Vec3 at = player.position();
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.1, at.z, 2, 0.3, 0.05, 0.3, 0.02);
            level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.x, at.y + 0.1, at.z, 1, 0.25, 0.05, 0.25, 0.01);
            if (now % 16 == 0)
            {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.LAVA_EXTINGUISH, SoundSource.PLAYERS, 0.25F, 1.6F + random.nextFloat() * 0.3F);
            }
        }
    }

    /**
     * One bounce, unless this player bounced less than {@link #BOUNCE_COOLDOWN_TICKS} ago: the lava's hit, the throw up
     * and towards the nearest bank, a short fire. Public for the GameTests.
     *
     * @return whether the player was thrown
     */
    public boolean bounce(final ServerLevel level, final ServerPlayer player)
    {
        final int now = level.getServer().getTickCount();
        final Integer last = lastBounce.get(player.getUUID());
        if (last != null && now - last < BOUNCE_COOLDOWN_TICKS)
        {
            return false;
        }
        lastBounce.put(player.getUUID(), now);
        bouncing = true;
        try
        {
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().lava(), Config.ARENA_FEU_LAVA_BOUNCE.get());
        }
        finally
        {
            bouncing = false;
        }
        final Vec3 at = player.position();
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 12, 0.4, 0.2, 0.4, 0.3);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.5, at.z, 16, 0.3, 0.4, 0.3, 0.08);
        level.playSound(null, at.x, at.y, at.z, LAVA_SOUND, SoundSource.PLAYERS, 1F, 1.3F);
        if (ArenaDeath.isDead(player))
        {
            return true;
        }
        final Vec3 bank = bank(level, player);
        final Vec3 aside = bank == null ? Vec3.ZERO : new Vec3(bank.x - at.x, 0, bank.z - at.z).normalize().scale(BOUNCE_ASIDE);
        player.setDeltaMovement(aside.x, BOUNCE_UP, aside.z);
        player.hurtMarked = true;
        player.fallDistance = 0;
        player.setRemainingFireTicks(BOUNCE_FIRE_TICKS);
        return true;
    }

    /** The nearest place to stand out of the lava within 5 blocks, null when none. */
    @Nullable
    static Vec3 bank(final ServerLevel level, final ServerPlayer player)
    {
        final BlockPos feet = player.blockPosition();
        Vec3 best = null;
        double bestDistance = Double.MAX_VALUE;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -5; dx <= 5; dx++)
        {
            for (int dz = -5; dz <= 5; dz++)
            {
                final double distance = dx * dx + dz * dz;
                if (distance >= bestDistance || distance > 25)
                {
                    continue;
                }
                for (int dy = -1; dy <= 2; dy++)
                {
                    pos.set(feet.getX() + dx, feet.getY() + dy, feet.getZ() + dz);
                    if (standable(level, pos))
                    {
                        best = Vec3.atBottomCenterOf(pos);
                        bestDistance = distance;
                        break;
                    }
                }
            }
        }
        return best;
    }

    /** A cell a player can stand in: a sturdy top under it, no lava, two cells free. */
    private static boolean standable(final ServerLevel level, final BlockPos pos)
    {
        final BlockPos below = pos.below();
        final BlockState ground = level.getBlockState(below);
        if (ground.getFluidState().is(FluidTags.LAVA) || !ground.isFaceSturdy(level, below, Direction.UP))
        {
            return false;
        }
        for (int dy = 0; dy <= 1; dy++)
        {
            final BlockPos cell = pos.above(dy);
            final BlockState state = level.getBlockState(cell);
            if (!state.getCollisionShape(level, cell).isEmpty() || state.getFluidState().is(FluidTags.LAVA))
            {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The chimneys

    private void chimney(final ServerLevel level, final ArenaLayout layout, final ArenaDefinition arena, final ServerPlayer player,
      final List<BoundingBox> chimneys)
    {
        BoundingBox inside = null;
        for (final BoundingBox chimney : chimneys)
        {
            if (AABB.of(chimney).inflate(0.2, 0, 0.2).contains(player.position()))
            {
                inside = chimney;
                break;
            }
        }
        final UUID id = player.getUUID();
        if (inside == null)
        {
            climbing.remove(id);
            return;
        }
        if (climbing.add(id))
        {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9F, 0.7F);
        }
        lift(level, player, inside, volcano(layout, arena));
    }

    /**
     * The chimney's breath on a player inside it: up at {@link #CHIMNEY_LIFT} blocks a tick, then a pop out of its top
     * towards the volcano, the landing cushioned. Public for the GameTests.
     *
     * @return true for the pop at the top
     */
    public boolean lift(final ServerLevel level, final ServerPlayer player, final BoundingBox chimney, final Vec3 towards)
    {
        player.fallDistance = 0;
        final Vec3 motion = player.getDeltaMovement();
        if (player.getY() < chimney.maxY() + 1 - 2.2)
        {
            player.setDeltaMovement(motion.x * 0.5, Math.max(motion.y, CHIMNEY_LIFT), motion.z * 0.5);
            player.hurtMarked = true;
            if (level.getServer().getTickCount() % 2 == 0)
            {
                level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY(), player.getZ(), 4, 0.3, 0.1, 0.3, 0.03);
            }
            return false;
        }
        final Vec3 aside = new Vec3(towards.x - player.getX(), 0, towards.z - player.getZ());
        final Vec3 push = aside.lengthSqr() < 1e-6 ? Vec3.ZERO : aside.normalize().scale(CHIMNEY_POP_ASIDE);
        player.setDeltaMovement(push.x, CHIMNEY_POP_UP, push.z);
        player.hurtMarked = true;
        ArenaLaunch.cushion(player);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY(), player.getZ(), 12, 0.4, 0.2, 0.4, 0.05);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8F, 1.2F);
        climbing.remove(player.getUUID());
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The beds of lava

    private static boolean isLava(final ServerLevel level, final BlockPos pos)
    {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.LAVA);
    }

    private static boolean fillable(final ServerLevel level, final BlockPos pos)
    {
        if (!level.isLoaded(pos))
        {
            return false;
        }
        final BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.LIGHT);
    }

    /** A cell lava placed next to cannot flow into (FlowingFluid.canHoldFluid): lava, a door, a sign, a ladder, a blocking block. */
    private static boolean holds(final ServerLevel level, final BlockPos pos)
    {
        if (!level.isLoaded(pos))
        {
            return true;
        }
        final BlockState state = level.getBlockState(pos);
        if (state.getFluidState().is(FluidTags.LAVA))
        {
            return true;
        }
        final Block block = state.getBlock();
        return block instanceof DoorBlock || block instanceof SignBlock || block == Blocks.LADDER || state.blocksMotion();
    }

    /**
     * The cells the Eruption fills, bed by bed, layer by layer, from the world as it is now (at rest): a cell over lava
     * (or over the layer below), spreading sideways over the banks in a flooding bed, and only where nothing can flow
     * out: a cell with an open side or nothing under it is dropped, and the drop spreads.
     */
    public static List<Layer> plan(final ServerLevel level, final List<Bed> beds)
    {
        final List<Layer> list = new ArrayList<>();
        for (int b = 0; b < beds.size(); b++)
        {
            final Bed bed = beds.get(b);
            final BoundingBox box = bed.box();
            Set<BlockPos> under = Set.of();
            for (int y = box.minY(); y <= box.maxY(); y++)
            {
                final Set<BlockPos> cells = new HashSet<>();
                final Deque<BlockPos> queue = new ArrayDeque<>();
                for (int x = box.minX(); x <= box.maxX(); x++)
                {
                    for (int z = box.minZ(); z <= box.maxZ(); z++)
                    {
                        final BlockPos pos = new BlockPos(x, y, z);
                        if (fillable(level, pos) && (isLava(level, pos.below()) || under.contains(pos.below())))
                        {
                            cells.add(pos);
                            queue.add(pos);
                        }
                    }
                }
                if (bed.flood())
                {
                    while (!queue.isEmpty())
                    {
                        final BlockPos from = queue.poll();
                        for (final Direction side : Direction.Plane.HORIZONTAL)
                        {
                            final BlockPos pos = from.relative(side);
                            if (cells.contains(pos) || pos.getX() < box.minX() || pos.getX() > box.maxX() || pos.getZ() < box.minZ()
                              || pos.getZ() > box.maxZ() || !fillable(level, pos))
                            {
                                continue;
                            }
                            final BlockPos below = pos.below();
                            if (isLava(level, below) || under.contains(below) || holds(level, below))
                            {
                                cells.add(pos);
                                queue.add(pos);
                            }
                        }
                    }
                }
                boolean changed = true;
                while (changed)
                {
                    changed = false;
                    for (final BlockPos pos : List.copyOf(cells))
                    {
                        final BlockPos below = pos.below();
                        boolean open = !(isLava(level, below) || under.contains(below) || holds(level, below));
                        for (final Direction side : Direction.Plane.HORIZONTAL)
                        {
                            final BlockPos next = pos.relative(side);
                            if (!open && !cells.contains(next) && !holds(level, next))
                            {
                                open = true;
                            }
                        }
                        if (open)
                        {
                            cells.remove(pos);
                            changed = true;
                        }
                    }
                }
                if (!cells.isEmpty())
                {
                    list.add(new Layer(b, y - box.minY(), List.copyOf(cells)));
                }
                under = cells;
            }
        }
        return list;
    }

    /** The layers whose time has come, placed. */
    private void raiseDue(final ServerLevel level, final int now)
    {
        if (eruptionStart < 0)
        {
            return;
        }
        int maxStep = -1;
        for (final Layer layer : layers)
        {
            maxStep = Math.max(maxStep, layer.step());
        }
        while (nextStep <= maxStep && now >= eruptionStart + nextStep * LAYER_TICKS)
        {
            for (final Layer layer : layers)
            {
                if (layer.step() == nextStep)
                {
                    place(level, layer);
                }
            }
            nextStep++;
        }
    }

    private void place(final ServerLevel level, final Layer layer)
    {
        final BlockState lava = Blocks.LAVA.defaultBlockState();
        for (final BlockPos pos : layer.cells())
        {
            if (fillable(level, pos))
            {
                level.setBlock(pos, lava, Block.UPDATE_CLIENTS);
                placed.add(pos);
            }
        }
        final List<ServerPlayer> players = level.players();
        if (!layer.cells().isEmpty())
        {
            for (int i = 0; i < 6; i++)
            {
                final BlockPos at = layer.cells().get(random.nextInt(layer.cells().size()));
                level.playSound(null, at, LAVA_SOUND, SoundSource.BLOCKS, 1F, 0.7F + random.nextFloat() * 0.3F);
                level.sendParticles(ParticleTypes.LAVA, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 6, 0.5, 0.2, 0.5, 0.2);
            }
        }
        InterregneMod.LOGGER.debug("Arène : couche {} du lit {} montée ({} cases, {} joueurs)", layer.step(), layer.bed(), layer.cells().size(), players.size());
    }

    /** Every cell this gimmick filled goes back to air (the top layers first); harmless when nothing was filled. */
    public void lower(final ServerLevel level)
    {
        final List<BlockPos> cells = new ArrayList<>(placed);
        for (int i = cells.size() - 1; i >= 0; i--)
        {
            final BlockPos pos = cells.get(i);
            if (level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.LAVA))
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        placed.clear();
        layers.clear();
        eruptionStart = -1;
    }

    /**
     * The beds at rest: what this gimmick remembers having filled, and any lava source left in a bed (a bed holds none at
     * rest, the generator checks it) in the loaded chunks.
     */
    public void rest(final ServerLevel level, final ArenaLayout layout)
    {
        lower(level);
        int removed = 0;
        for (final Bed bed : beds(layout.gimmick()))
        {
            for (final BlockPos pos : BlockPos.betweenClosed(bed.box().minX(), bed.box().minY(), bed.box().minZ(), bed.box().maxX(), bed.box().maxY(),
              bed.box().maxZ()))
            {
                if (level.isLoaded(pos))
                {
                    final FluidState fluid = level.getFluidState(pos);
                    if (fluid.is(FluidTags.LAVA) && fluid.isSource())
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        removed++;
                    }
                }
            }
        }
        if (removed > 0)
        {
            InterregneMod.LOGGER.info("Arène du Feu : {} source(s) de lave restée(s) dans les lits retirée(s) à l'ouverture", removed);
        }
    }

    /** How many cells hold this gimmick's lava now (the GameTests). */
    public int raisedCells()
    {
        return placed.size();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The bombs

    /**
     * One bomb from the volcano: at one of the fighters out in the open (a little aside) or at a random spot of the
     * arena. Only a landing the whole arc reaches through the air is taken: a fighter under a roof, in the cavern or on
     * the islet under the Forge is never aimed at, a bomb never goes through rock and is seen all the way down. Public
     * for the GameTests and {@code /arene dev gimmick bombe}.
     */
    @Nullable
    public ArenaLavaBomb launchBomb(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final Vec3 volcano = volcano(layout, arena);
        final Vec3 from = volcano.add(0, 1, 0);
        Vec3 target = null;
        if (!fighters.isEmpty() && random.nextDouble() < BOMB_AIMED)
        {
            final List<ServerPlayer> order = new ArrayList<>(fighters);
            Collections.shuffle(order, random);
            for (final ServerPlayer aimed : order)
            {
                final double angle = random.nextDouble() * Math.PI * 2;
                final double off = random.nextDouble() * BOMB_SPREAD;
                final Vec3 landing = ground(level, aimed.position().add(Math.cos(angle) * off, 0.5, Math.sin(angle) * off), 30);
                if (landing != null && clearFlight(level, from, landing))
                {
                    target = landing;
                    break;
                }
            }
        }
        for (int tries = 0; target == null && tries < 8; tries++)
        {
            final double angle = random.nextDouble() * Math.PI * 2;
            final double distance = 6 + random.nextDouble() * (BOMB_RANGE - 6);
            final Vec3 landing = ground(level, new Vec3(volcano.x + Math.cos(angle) * distance, volcano.y + 20, volcano.z + Math.sin(angle) * distance), 80);
            if (landing != null && clearFlight(level, from, landing))
            {
                target = landing;
            }
        }
        if (target == null)
        {
            return null;
        }
        return bomb(level, arena, from, target);
    }

    /** A bomb from {@code from} to {@code to}, its flight and arc after the distance. */
    public ArenaLavaBomb bomb(final ServerLevel level, final ArenaDefinition arena, final Vec3 from, final Vec3 to)
    {
        final ArenaLavaBomb bomb = FeuParts.LAVA_BOMB.get().create(level);
        if (bomb == null)
        {
            return null;
        }
        bomb.setup(arena.id(), from, to, rise(from, to), 30 + (int) Math.round(horizontal(from, to) / 2));
        level.addFreshEntity(bomb);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.2F, 0.6F + random.nextFloat() * 0.2F);
        return bomb;
    }

    private static double horizontal(final Vec3 from, final Vec3 to)
    {
        return Math.sqrt(Math.pow(to.x - from.x, 2) + Math.pow(to.z - from.z, 2));
    }

    private static double rise(final Vec3 from, final Vec3 to)
    {
        return 6 + horizontal(from, to) * 0.15;
    }

    /**
     * Whether a bomb's arc from {@code from} to {@code to} meets no block on its way: sampled every half block of its
     * length, the last half block above the landing left out (a slab or a carpet the bomb lands on).
     */
    public static boolean clearFlight(final ServerLevel level, final Vec3 from, final Vec3 to)
    {
        final double rise = rise(from, to);
        final double length = horizontal(from, to) + Math.abs(to.y - from.y) + 2 * rise;
        final int steps = Math.max(8, (int) Math.ceil(length * 2));
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 1; i < steps; i++)
        {
            final Vec3 at = ArenaLavaBomb.along(from, to, rise, i / (double) steps);
            if (at.distanceToSqr(to) < 0.36 || at.distanceToSqr(from) < 1)
            {
                continue;
            }
            pos.set(at.x, at.y, at.z);
            if (!level.isLoaded(pos))
            {
                return false;
            }
            final BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty())
            {
                return false;
            }
        }
        return true;
    }

    /** The first place to stand at or under {@code from}, within {@code depth} blocks: its foot level. */
    @Nullable
    static Vec3 ground(final ServerLevel level, final Vec3 from, final int depth)
    {
        final BlockPos.MutableBlockPos pos = BlockPos.containing(from).mutable();
        for (int i = 0; i <= depth; i++)
        {
            if (!level.isLoaded(pos))
            {
                return null;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.getFluidState().is(FluidTags.LAVA) || !state.getCollisionShape(level, pos).isEmpty())
            {
                final double top = state.getCollisionShape(level, pos).isEmpty() ? 0.9 : state.getCollisionShape(level, pos).max(Direction.Axis.Y);
                return new Vec3(from.x, pos.getY() + top, from.z);
            }
            pos.move(Direction.DOWN);
        }
        return null;
    }

    /** From the bomb, a second before it lands: its shadow drawn by everyone's client. */
    public static void shadow(final ArenaLavaBomb bomb, final int ticks)
    {
        if (bomb.level() instanceof ServerLevel level)
        {
            INSTANCE.shadows++;
            PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_SHADOW, bomb.landing(), 0x220800, Math.max(1, ticks),
              (float) BOMB_RADIUS));
        }
    }

    /** How many shadows were sent so far (the GameTests). */
    public int shadowsSent()
    {
        return shadows;
    }

    /**
     * The bomb lands: damage and a push to the fighters around, on fire; a burst for everyone. Never a block. The Forge's
     * camp is only pushed: neither hurt nor set on fire.
     */
    public static void impact(final ArenaLavaBomb bomb)
    {
        if (!(bomb.level() instanceof ServerLevel level))
        {
            return;
        }
        final Vec3 at = bomb.landing();
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 2, 0.5, 0.3, 0.5, 0);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 16, 0.6, 0.2, 0.6, 0.3);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.3, at.z, 30, 1.2, 0.3, 1.2, 0.08);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.5, at.z, 10, 0.8, 0.4, 0.8, 0.03);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.1F, 1.1F + INSTANCE.random.nextFloat() * 0.3F);
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_IMPACT, at, 0xFF5A0A, 8, (float) BOMB_RADIUS));
        final ArenaDefinition arena = Arenas.get(bomb.arena());
        if (arena == null)
        {
            return;
        }
        for (final ServerPlayer player : List.copyOf(level.players()))
        {
            final double distance = player.position().add(0, 0.5, 0).distanceTo(at);
            if (distance > BOMB_RADIUS || !ArenaTargets.isFighter(player, arena))
            {
                continue;
            }
            final boolean ardent = INSTANCE.isMolten(player);
            if (!ardent)
            {
                player.invulnerableTime = 0;
                player.hurt(level.damageSources().explosion(bomb, null), BOMB_DAMAGE);
                if (ArenaDeath.isDead(player))
                {
                    continue;
                }
            }
            final Vec3 away = new Vec3(player.getX() - at.x, 0, player.getZ() - at.z);
            final Vec3 push = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize().scale(0.9 * (1 - 0.5 * distance / BOMB_RADIUS));
            player.setDeltaMovement(push.x, 0.55, push.z);
            player.hurtMarked = true;
            if (!ardent)
            {
                player.igniteForSeconds(2);
            }
        }
    }

    private static void removeBombs(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ArenaLavaBomb bomb : level.getEntities(EntityTypeTest.forClass(ArenaLavaBomb.class), AABB.of(arena.box()).inflate(16), bomb -> true))
        {
            bomb.discard();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Forge and the Molten blade

    /** The capture listener: the Forge taken gives its winners the Molten blade. */
    static void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        final ArenaLayout layout = ArenaLayouts.get(arena);
        if (layout.gimmick() == null || !TYPE.equals(layout.gimmick().type()) || !forge(layout).equals(objective.id()))
        {
            return;
        }
        level.sendParticles(ParticleTypes.LAVA, where.x, where.y + 1, where.z, 30, 1.5, 0.5, 1.5, 0.3);
        level.sendParticles(ParticleTypes.FLAME, where.x, where.y + 1, where.z, 60, 2, 1, 2, 0.1);
        level.playSound(null, where.x, where.y, where.z, SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1.2F, 0.6F);
        for (final ServerPlayer winner : winners)
        {
            INSTANCE.giveMolten(winner);
        }
    }

    /** The Molten blade and the Forge ardente for {@link #MOLTEN_SECONDS} from now. Public for the GameTests and the dev command. */
    public void giveMolten(final ServerPlayer player)
    {
        giveMolten(player, MOLTEN_SECONDS * 20);
    }

    /** The Molten blade and the Forge ardente for {@code ticks} from now (the GameTests give a short one). */
    public void giveMolten(final ServerPlayer player, final int ticks)
    {
        molten.put(player.getUUID(), player.server.getTickCount() + ticks);
        ardentEffect(player, ticks);
        player.clearFire();
        player.playNotifySound(SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1F, 0.8F);
        player.playNotifySound(SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 1.4F);
        player.playNotifySound(FORGE_ARDENTE_SOUND, SoundSource.PLAYERS, 1F, 1F);
        player.displayClientMessage(Component.translatableWithFallback("interregne.arena.feu.molten", "Lame en fusion")
          .append(Component.literal(" : " + (ticks + 19) / 20 + " s"))
          .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        ArenaHud.push(player);
    }

    /**
     * The effect of the Forge ardente for exactly the time left of the Molten blade: never longer, or the mixin would
     * keep a player on the lava the cancel rule no longer protects. A shorter one already there is lengthened, a longer
     * one cannot be (the Forge only gives, it never shortens).
     */
    private static void ardentEffect(final ServerPlayer player, final int ticks)
    {
        if (ticks > 0)
        {
            player.addEffect(new MobEffectInstance(FeuParts.forgeArdente(), ticks, 0, true, false, true));
        }
    }

    /** The Forge ardente and the Molten blade end now for this player: the effect goes with them. Public for the GameTests. */
    public void cool(final ServerPlayer player)
    {
        molten.remove(player.getUUID());
        player.removeEffect(FeuParts.forgeArdente());
        ArenaHud.push(player);
    }

    /** Every Forge's camp cools at once (the opening, the closing): no effect is left on anyone. */
    private void coolAll(final ServerLevel level)
    {
        for (final UUID id : List.copyOf(molten.keySet()))
        {
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.removeEffect(FeuParts.forgeArdente());
            }
        }
        molten.clear();
    }

    /** The HUD provider: the Forge ardente among the bonuses, with its time left. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State hud)
    {
        final Integer until = INSTANCE.molten.get(player.getUUID());
        if (until == null)
        {
            return;
        }
        final int left = until - player.server.getTickCount();
        if (left > 0)
        {
            hud.bonuses.add(new ArenaStatePayload.Bonus(HUD_BONUS, left, MOLTEN_SECONDS * 20));
        }
    }

    public boolean isMolten(final ServerPlayer player)
    {
        final Integer until = molten.get(player.getUUID());
        return until != null && until > player.server.getTickCount();
    }

    /** The damage rule: a blow of a Molten blade sets on fire and hits harder. */
    static double moltenFactor(final ServerPlayer victim, final DamageSource source, final float amount)
    {
        final ServerPlayer author = ArenaCombat.author(source);
        if (author == null || author == victim || !INSTANCE.isMolten(author))
        {
            return 1;
        }
        victim.igniteForSeconds(3);
        return 1 + Config.ARENA_FEU_FORGE_DAMAGE.get();
    }

    /** The flames of the Molten blades, seen from afar; the countdown on the action bar; the end. */
    private void moltenTick(final ServerLevel level, final ArenaDefinition arena, final int now)
    {
        if (molten.isEmpty())
        {
            return;
        }
        final List<ServerPlayer> viewers = ArenaSessions.playersIn(level.getServer(), arena.id());
        for (final Map.Entry<UUID, Integer> entry : List.copyOf(molten.entrySet()))
        {
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null)
            {
                molten.remove(entry.getKey());
                continue;
            }
            if (entry.getValue() <= now)
            {
                cool(player);
                player.displayClientMessage(Component.translatableWithFallback("interregne.arena.feu.molten_end", "La lame refroidit")
                  .withStyle(ChatFormatting.GRAY), true);
                player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8F, 1F);
                continue;
            }
            if (player.level() != level)
            {
                continue;
            }
            final int ticksLeft = entry.getValue() - now;
            if (ticksLeft % 20 == 0)
            {
                // a respawn or a milk bucket takes the effect away: back for the time left
                ardentEffect(player, ticksLeft);
            }
            if (now % 2 == 0)
            {
                forced(level, viewers, ParticleTypes.FLAME, player.position().add(0, 1, 0), 3, 0.35, 0.6, 0.35, 0.02);
                // the embers of the Forge ardente, around the body and falling to the feet
                forced(level, viewers, ParticleTypes.SMALL_FLAME, player.position().add(0, 0.4, 0), 2, 0.45, 0.4, 0.45, 0.01);
            }
            if (now % 10 == 0)
            {
                forced(level, viewers, ParticleTypes.LAVA, player.position().add(0, 0.6, 0), 1, 0.3, 0.3, 0.3, 0);
            }
            final int left = (ticksLeft + 19) / 20;
            if (ticksLeft == COOLING_WARNING_TICKS)
            {
                player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 0.6F);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8F, 0.7F);
            }
            if (ticksLeft % 20 == 0 && left > 0)
            {
                final Component line = ticksLeft <= COOLING_WARNING_TICKS
                  ? Component.translatableWithFallback("interregne.arena.feu.forge_cools", "La forge refroidit")
                      .append(Component.literal(" : " + left + " s")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                  : Component.translatableWithFallback("interregne.arena.feu.molten", "Lame en fusion")
                      .append(Component.literal(" : " + left + " s")).withStyle(ChatFormatting.GOLD);
                player.displayClientMessage(line, true);
            }
        }
    }

    /** A death or an exit: the Molten blade, the Forge ardente and the bounce's memory go. */
    void forget(final ServerPlayer player)
    {
        if (molten.remove(player.getUUID()) != null)
        {
            player.removeEffect(FeuParts.forgeArdente());
        }
        lastBounce.remove(player.getUUID());
        climbing.remove(player.getUUID());
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Particles every player of the list sees whatever the distance (the volcano, the Molten blades). */
    private static void forced(final ServerLevel level, final List<ServerPlayer> players, final ParticleOptions particle, final Vec3 at, final int count,
      final double dx, final double dy, final double dz, final double speed)
    {
        for (final ServerPlayer player : players)
        {
            if (player.level() == level)
            {
                level.sendParticles(player, particle, true, at.x, at.y, at.z, count, dx, dy, dz, speed);
            }
        }
    }

    /** For the GameTests: everything forgotten, the lava placed taken away. */
    public void resetForTest(final ServerLevel level)
    {
        lower(level);
        lastBounce.clear();
        coolAll(level);
        climbing.clear();
        nextBomb = -1;
        shadows = 0;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // /arene dev gimmick bombe|montee|descente|fusion

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        switch (what)
        {
            case "bombe" ->
            {
                final List<ServerPlayer> fighters = ArenaTargets.fighters(level, arena);
                for (int i = 0; i < 6; i++)
                {
                    launchBomb(level, arena, layout, fighters);
                }
                return true;
            }
            case "montee" ->
            {
                startEruption(level, arena, layout);
                raiseDue(level, Integer.MAX_VALUE / 2);
                return true;
            }
            case "descente" ->
            {
                lower(level);
                return true;
            }
            case "fusion" ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    giveMolten(player);
                }
                return true;
            }
            default ->
            {
                return false;
            }
        }
    }
}
