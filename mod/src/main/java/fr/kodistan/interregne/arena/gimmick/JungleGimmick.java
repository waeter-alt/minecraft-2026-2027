package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.level.levelgen.Heightmap;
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
 *   {@link #STUN_TICKS}, and the relic dropped. The relic's carrier is not aimed at first, and a bolt on them leaves
 *   their glider open. Nobody high enough: the bolt falls on one of the highest anchors, for the show. The summits
 *   become dangerous, the fights come down.</li>
 *   <li><b>The Relic of the Fromager</b> (objective {@code porteur}, run by {@link ArenaObjectives}): its carrier shines
 *   gold and has the <i>Blessing of the Fromager</i> (mod/docs/arenes-retours-1/2-relique.md): faster, higher jumps and
 *   a softer fall, a glider whose gauge never empties, light regeneration, a grapple without cooldown, and blows that
 *   throw further ({@link JungleParts}).</li>
 * </ul>
 * The glider is held shut by keeping its gauge (its damage) at the full mark, the one the {@code donjon} mod refuses to
 * take off with; the gauge is given back as it was when the hold ends. The mod is not a compile dependency: the glider
 * and the grapple are the items of the gimmick's {@code paravoile} and {@code grappin} fields (default
 * {@code donjon:paravoile}, {@code donjon:grappin}).
 */
public final class JungleGimmick implements ArenaGimmick
{
    public static final JungleGimmick INSTANCE = new JungleGimmick();
    /** The Blessing kept this long after the relic is taken: the carrier feels the capture, not only its Influence. */
    public static final int CAPTURE_BLESSING_TICKS = 10 * 20;

    static
    {
        ArenaObjectives.addCaptureListener(INSTANCE::onCapture);
    }

    public static final String STORM = "orage";
    /** The channel of the {@link ArenaFxPayload}s (the arena's id) and their kind for a bolt's flash. */
    public static final String FX_CHANNEL = "jungle";
    public static final String FX_BOLT = "eclair";
    /** Sent to the carrier alone when the blessing starts: a chime and a word ({@code JungleFx}). */
    public static final String FX_BLESSING = "benediction";
    public static final ResourceLocation DEFAULT_GLIDER = ResourceLocation.fromNamespaceAndPath("donjon", "paravoile");
    public static final ResourceLocation DEFAULT_GRAPPLE = ResourceLocation.fromNamespaceAndPath("donjon", "grappin");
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
    /** The jolt of a bolt: up, and a little aside. */
    static final double JOLT_UP = 0.6;
    static final double JOLT_ASIDE = 0.35;

    // The Blessing of the Fromager. Its modifiers are interregne:arene_… : ArenaSessions sweeps them at death and exit.
    public static final ResourceLocation BLESSING_SPEED = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_relique_vitesse");
    public static final ResourceLocation BLESSING_JUMP = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_relique_saut");
    public static final ResourceLocation BLESSING_FALL = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_relique_chute");
    /** +25 % walking speed. */
    static final double BLESSING_SPEED_BONUS = 0.25;
    /** Jump strength 0.42 → 0.73: about two blocks higher (1.25 → 3.35 blocks). */
    static final double BLESSING_JUMP_BONUS = 0.31;
    /** Enough safe fall for the blessed jumps and a little more: one's own jumps never hurt. */
    static final double BLESSING_SAFE_FALL = 4;
    /**
     * Regeneration I is given for {@link #REGEN_TICKS} and topped up when under {@link #REGEN_REFILL}: Regeneration I
     * heals when its time left is a multiple of 50, so a cycle of 200 ticks keeps its true pace (half a heart every
     * 2.5 s). Topped up every second with 3 s, it would heal every second, the pace of Regeneration II.
     */
    static final int REGEN_TICKS = 210;
    static final int REGEN_REFILL = 10;

    public static final SoundEvent STORM_SOUND = ArenaSounds.of("arene.jungle.orage");
    public static final SoundEvent BLESSING_SOUND = ArenaSounds.of("arene.jungle.benediction");
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.78F, 0.2F), 1.4F);

    /** Per player: the tick until which the glider stays folded after a bolt. */
    private final Map<UUID, Integer> stunned = new ConcurrentHashMap<>();
    /** Per player: the tick until which no bolt strikes them again. */
    private final Map<UUID, Integer> immune = new ConcurrentHashMap<>();
    /** Per player whose glider is held shut: its gauge before the hold, given back after. */
    private final Map<UUID, Integer> held = new ConcurrentHashMap<>();
    /** The players blessed now: the relic's carrier, until the tick that sees they no longer carry it. */
    private final Set<UUID> blessed = ConcurrentHashMap.newKeySet();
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
        grapple(data);
        data.number("orageMinY", DEFAULT_STORM_MIN_Y);
        data.text("relique", DEFAULT_RELIC);
    }

    static ResourceLocation glider(@Nullable final ArenaLayout.Gimmick data)
    {
        return item(data, "paravoile", DEFAULT_GLIDER);
    }

    static ResourceLocation grapple(@Nullable final ArenaLayout.Gimmick data)
    {
        return item(data, "grappin", DEFAULT_GRAPPLE);
    }

    private static ResourceLocation item(@Nullable final ArenaLayout.Gimmick data, final String field, final ResourceLocation fallback)
    {
        if (data == null || !data.has(field))
        {
            return fallback;
        }
        final ResourceLocation id = ResourceLocation.tryParse(data.text(field, fallback.toString()));
        if (id == null)
        {
            throw new IllegalArgumentException("« gimmick." + field + " » n'est pas un identifiant d'objet");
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
        blessed.clear();
        nextBolt = -1;
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        final ResourceLocation glider = glider(layout.gimmick());
        for (final ServerPlayer player : level.getServer().getPlayerList().getPlayers())
        {
            release(player, glider);
            if (blessed.contains(player.getUUID()))
            {
                unbless(player);
            }
        }
        held.clear();
        stunned.clear();
        immune.clear();
        blessed.clear();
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

        // The blessing: a former carrier (dropped, dead, gone) loses it all this tick, the carrier keeps it up
        for (final UUID id : List.copyOf(blessed))
        {
            if (!id.equals(carrier))
            {
                final ServerPlayer former = level.getServer().getPlayerList().getPlayer(id);
                // The relic just taken: the Blessing lasts a little after it (ArenaZoneBonuses ends it at a death)
                if (former != null && former.isAlive() && ArenaZoneBonuses.has(former, ArenaZoneBonuses.BLESSING))
                {
                    bless(former, layout, glider);
                    continue;
                }
                blessed.remove(id);
                if (former != null)
                {
                    unbless(former);
                }
            }
        }
        final ServerPlayer carrierPlayer = carrier == null ? null : level.getServer().getPlayerList().getPlayer(carrier);
        if (carrierPlayer != null && carrierPlayer.isAlive())
        {
            bless(carrierPlayer, layout, glider);
        }

        // The glider held shut: whoever a bolt struck a moment ago, never the blessed carrier
        stunned.entrySet().removeIf(entry -> entry.getValue() <= now);
        final Set<UUID> hold = new HashSet<>(stunned.keySet());
        hold.removeAll(blessed);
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
        if (carrierPlayer != null && carrierPlayer.level() == level && now % 4 == 0)
        {
            level.sendParticles(GOLD, carrierPlayer.getX(), carrierPlayer.getY() + 1.0, carrierPlayer.getZ(), 4, 0.35, 0.6, 0.35, 0);
            if (now % 12 == 0)
            {
                level.sendParticles(ParticleTypes.END_ROD, carrierPlayer.getX(), carrierPlayer.getY() + 2.2, carrierPlayer.getZ(), 2, 0.1, 0.4, 0.1, 0.06);
            }
        }

        if (nextBolt >= 0 && ArenaEvents.active(STORM) && now >= nextBolt)
        {
            nextBolt = now + BOLT_TICKS;
            strike(level, arena, layout, fighters);
        }
    }

    /** From {@link ArenaObjectives}: the relic taken, its carrier keeps the Blessing {@link #CAPTURE_BLESSING_TICKS} more. */
    void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        final ArenaLayout layout = ArenaLayouts.get(arena);
        if (Gimmicks.of(layout) != INSTANCE || !objective.id().equals(relic(layout)))
        {
            return;
        }
        for (final ServerPlayer winner : winners)
        {
            ArenaZoneBonuses.grant(winner, ArenaZoneBonuses.BLESSING, CAPTURE_BLESSING_TICKS);
            bless(winner, layout, glider(layout.gimmick()));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Blessing of the Fromager

    /** Whether this player has the blessing now (read by the knockback listener of {@link JungleParts}). */
    public boolean isBlessed(final Player player)
    {
        return blessed.contains(player.getUUID());
    }

    /** Keeps the carrier blessed, this tick: what wears off (gauge, cooldown, regeneration) is put back. */
    void bless(final ServerPlayer player, final ArenaLayout layout, final ResourceLocation glider)
    {
        if (blessed.add(player.getUUID()))
        {
            // A player still stunned who picks the relic up: the blessing opens the glider, no gauge to give back
            stunned.remove(player.getUUID());
            held.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, ArenaFxPayload.at(FX_CHANNEL, FX_BLESSING, player.position(), 0xFFC833, 40, 1F));
            InterregneMod.LOGGER.info("Arène : {} porte la relique, Bénédiction du Fromager", player.getGameProfile().getName());
        }
        modify(player, Attributes.MOVEMENT_SPEED, BLESSING_SPEED, BLESSING_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modify(player, Attributes.JUMP_STRENGTH, BLESSING_JUMP, BLESSING_JUMP_BONUS, AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.SAFE_FALL_DISTANCE, BLESSING_FALL, BLESSING_SAFE_FALL, AttributeModifier.Operation.ADD_VALUE);

        final MobEffectInstance regen = player.getEffect(MobEffects.REGENERATION);
        if (regen == null || (isOurs(regen) && regen.getDuration() <= REGEN_REFILL))
        {
            // ambient, no particles: the gold aura already says who carries the relic
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_TICKS, 0, true, false, true));
        }

        for (final ItemStack stack : gliders(player, glider))
        {
            if (stack.getMaxDamage() > 0 && stack.getDamageValue() > 0)
            {
                stack.setDamageValue(0);
            }
        }

        final ResourceLocation grappleId = grapple(layout.gimmick());
        if (BuiltInRegistries.ITEM.containsKey(grappleId))
        {
            final Item grapple = BuiltInRegistries.ITEM.get(grappleId);
            // removeCooldown sends a packet each time: only when there is one
            if (player.getCooldowns().isOnCooldown(grapple))
            {
                player.getCooldowns().removeCooldown(grapple);
            }
        }
    }

    /** Everything the blessing gave, taken back. The glider keeps its gauge as it is (full). */
    void unbless(final ServerPlayer player)
    {
        for (final Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.SAFE_FALL_DISTANCE))
        {
            final AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null)
            {
                instance.removeModifier(BLESSING_SPEED);
                instance.removeModifier(BLESSING_JUMP);
                instance.removeModifier(BLESSING_FALL);
            }
        }
        final MobEffectInstance regen = player.getEffect(MobEffects.REGENERATION);
        if (regen != null && isOurs(regen))
        {
            player.removeEffect(MobEffects.REGENERATION);
        }
    }

    /** The blessing's regeneration: level I, ambient, no particles. */
    private static boolean isOurs(final MobEffectInstance effect)
    {
        return effect.getAmplifier() == 0 && effect.isAmbient() && !effect.isVisible() && effect.getDuration() <= REGEN_TICKS;
    }

    private static void modify(final ServerPlayer player, final Holder<Attribute> attribute, final ResourceLocation id, final double amount,
      final AttributeModifier.Operation operation)
    {
        final AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && !instance.hasModifier(id))
        {
            instance.addTransientModifier(new AttributeModifier(id, amount, operation));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The bolts

    /**
     * Who the next bolt strikes among these fighters, null for nobody: the highest of those at {@code minY} or above and
     * not immune now. The relic's carrier has no priority.
     */
    @Nullable
    public static ServerPlayer target(final List<ServerPlayer> fighters, final int minY, final Map<UUID, Integer> immuneUntil, final int now)
    {
        ServerPlayer best = null;
        for (final ServerPlayer player : fighters)
        {
            if (player.getY() >= minY && immuneUntil.getOrDefault(player.getUUID(), Integer.MIN_VALUE) <= now)
            {
                if (best == null || player.getY() > best.getY()
                  || (player.getY() == best.getY() && player.getUUID().compareTo(best.getUUID()) < 0))
                {
                    best = player;
                }
            }
        }
        return best;
    }

    /**
     * Whether something stands over this player's head: a floor, a slab, the leaves of a tree, however high. A bolt used to
     * strike through any roof (retour S30 de Duncan). Not the sky light, which goes through glass.
     */
    public static boolean abrite(final ServerPlayer player)
    {
        final ServerLevel level = player.serverLevel();
        final BlockPos.MutableBlockPos pos = BlockPos.containing(player.getEyePosition()).mutable();
        final int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        for (pos.move(Direction.UP); pos.getY() < top; pos.move(Direction.UP))
        {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())
            {
                return true;
            }
        }
        return false;
    }

    /**
     * One bolt now: on its target (see {@link #target}) among those under the open sky, or on one of the highest anchors when nobody is high enough.
     * The blessed carrier struck keeps their glider open (no stun) but drops the relic, as anyone carrying it would.
     * Public for the GameTests and {@code /arene dev gimmick eclair}.
     *
     * @return the player struck, null for nobody
     */
    @Nullable
    public ServerPlayer strike(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final int now = level.getServer().getTickCount();
        final ServerPlayer target = target(fighters.stream().filter(player -> !abrite(player)).toList(), stormMinY(layout), immune, now);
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
        final boolean spared = blessed.contains(target.getUUID()) || target.getUUID().equals(ArenaObjectives.carrier(relic(layout)));
        immune.put(target.getUUID(), now + BOLT_IMMUNITY_TICKS);
        if (!spared)
        {
            stunned.put(target.getUUID(), now + STUN_TICKS);
            holdShut(target, glider(layout.gimmick()));
        }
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
        target.displayClientMessage((spared
          ? Component.translatableWithFallback("interregne.arena.jungle.struck_carrier", "Foudroyé ! Relique lâchée")
          : Component.translatableWithFallback("interregne.arena.jungle.struck", "Foudroyé ! Paravoile repliée"))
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

    /** For the GameTests: forgets every bolt, stun, hold and blessing (without giving any gauge or modifier back). */
    public void resetForTest()
    {
        stunned.clear();
        immune.clear();
        held.clear();
        blessed.clear();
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
