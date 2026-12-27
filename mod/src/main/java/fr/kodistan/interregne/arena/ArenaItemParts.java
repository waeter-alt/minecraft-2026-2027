package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.MapCodec;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import fr.kodistan.interregne.arena.entity.ArenaThrownItem;
import fr.kodistan.interregne.arena.item.ArenaGadgetItem;
import fr.kodistan.interregne.arena.item.ArenaVampirismEffect;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaShakePayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

/**
 * The arena items and effects of the pedestals (retours 1, point 10, mod/docs/arenes-retours-1/10-socles-objets.md),
 * called once from {@link ArenaRegistries}: the five items and their creative tab « Arène », the thrown item and the
 * smoke cloud, the Vampirisme effect, and the rules around them: a grenade spares its thrower, the hits of a vampire
 * heal, the last-chance totem saves from one death ({@link #lastChance}, from {@code ArenaDeath.die}), the flying ones
 * go at the arena's closing, {@code /arene dev socle} shows a pedestal. The pedestals' draw is {@link ArenaPickups}.
 */
public final class ArenaItemParts
{
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, InterregneMod.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, InterregneMod.MODID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, InterregneMod.MODID);

    /** The client draws what this channel sends ({@code totem}: the animation of the saved player). */
    public static final String FX_CHANNEL = "objet";
    public static final String TOTEM_KIND = "totem";
    /** The grenade's burst (flash, sparks, debris, ring, lingering smoke), drawn by the client at the impact; the server adds {@link #GRENADE_WAVES}. */
    public static final String GRENADE_KIND = "grenade";

    public static final DeferredItem<ArenaGadgetItem> GRENADE = ITEMS.registerItem("arena_grenade", properties -> new ArenaGadgetItem(
      ArenaThrownItem.GRENADE, "Grenade", List.of("Se lance. Explose à l'impact,", "ou après 2 s. Ne casse rien."), properties));
    public static final DeferredItem<ArenaGadgetItem> SMOKE = ITEMS.registerItem("arena_smoke_bomb", properties -> new ArenaGadgetItem(
      ArenaThrownItem.SMOKE, "Fumigène", List.of("Se lance. Nuage de fumée de 8 s", "qui aveugle les ennemis."), properties));
    public static final DeferredItem<ArenaGadgetItem> LIGHTNING_FLASK = ITEMS.registerItem("arena_lightning_flask", properties -> new ArenaGadgetItem(
      ArenaThrownItem.FLASK, "Fiole de foudre", List.of("Se lance. La foudre frappe", "les ennemis au point d'impact."), properties));
    public static final DeferredItem<ArenaGadgetItem> JUMP_PEARL = ITEMS.registerItem("arena_jump_pearl", properties -> new ArenaGadgetItem(
      ArenaThrownItem.PEARL, "Perle de saut", List.of("Se lance. Te téléporte où elle", "tombe, 16 blocs au plus."), properties));
    public static final DeferredItem<ArenaGadgetItem> TOTEM = ITEMS.registerItem("arena_last_chance_totem", properties -> new ArenaGadgetItem(
      TOTEM_KIND, "Totem de dernière chance", List.of("À garder sur soi : te sauve", "une fois d'un coup mortel."), properties));

    /** Never saved: an unloaded one is gone. */
    public static final Supplier<EntityType<ArenaThrownItem>> THROWN = ENTITIES.register("arena_thrown_item",
      () -> EntityType.Builder.<ArenaThrownItem>of(ArenaThrownItem::new, MobCategory.MISC)
             .sized(0.25F, 0.25F)
             .clientTrackingRange(6)
             .updateInterval(10)
             .noSave()
             .noSummon()
             .build("arena_thrown_item"));
    public static final Supplier<EntityType<ArenaSmokeCloud>> SMOKE_CLOUD = ENTITIES.register("arena_smoke_cloud",
      () -> EntityType.Builder.<ArenaSmokeCloud>of(ArenaSmokeCloud::new, MobCategory.MISC)
             .sized(0.5F, 0.5F)
             .clientTrackingRange(8)
             .updateInterval(20)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_smoke_cloud"));

    /** A puff of the smoke bomb's cloud, with its own life and size (retours 2, conception 2.2). */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ArenaSmokeOptions>> SMOKE_PARTICLE = PARTICLES.register("arena_smoke",
      () -> new ParticleType<ArenaSmokeOptions>(true)
      {
          @Override
          public MapCodec<ArenaSmokeOptions> codec()
          {
              return ArenaSmokeOptions.CODEC;
          }

          @Override
          public StreamCodec<? super RegistryFriendlyByteBuf, ArenaSmokeOptions> streamCodec()
          {
              return ArenaSmokeOptions.STREAM_CODEC;
          }
      });

    public static final DeferredHolder<MobEffect, ArenaVampirismEffect> VAMPIRISM = EFFECTS.register("vampirisme", ArenaVampirismEffect::new);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("arene", () -> CreativeModeTab.builder()
      .title(Component.translatableWithFallback("itemGroup.interregne.arene", "Arène"))
      .icon(() -> GRENADE.get().getDefaultInstance())
      .displayItems((parameters, output) -> {
          output.accept(GRENADE.get());
          output.accept(SMOKE.get());
          output.accept(LIGHTNING_FLASK.get());
          output.accept(JUMP_PEARL.get());
          output.accept(TOTEM.get());
          output.accept(ArenaMannequins.EGG.get());
          output.accept(ArenaMannequins.HOSTILE_EGG.get());
      })
      .build());

    public static final SoundEvent GRENADE_SOUND = ArenaSounds.of("arene.objet.grenade");
    public static final SoundEvent GRENADE_LOW_SOUND = ArenaSounds.of("arene.objet.grenade_grave");
    public static final SoundEvent GRENADE_TAIL_SOUND = ArenaSounds.of("arene.objet.grenade_queue");
    public static final SoundEvent SMOKE_SOUND = ArenaSounds.of("arene.objet.fumigene");
    public static final SoundEvent LIGHTNING_SOUND = ArenaSounds.of("arene.objet.foudre");
    public static final SoundEvent PEARL_SOUND = ArenaSounds.of("arene.objet.perle");
    public static final SoundEvent TOTEM_SOUND = ArenaSounds.of("arene.objet.totem");

    /** The press of Le Piège (retours 1, point 4): a death the totem takes the player out of. */
    private static final ResourceKey<DamageType> PRESS = ResourceKey.create(Registries.DAMAGE_TYPE,
      ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_presse"));

    public static final float GRENADE_POWER = 2.5F;
    /** Players this close to a grenade feel it shake their camera (retours 2, conception 1.2). */
    public static final double GRENADE_SHAKE_RANGE = 14;
    public static final float GRENADE_SHAKE_MAX = 2.2F;
    public static final int GRENADE_SHAKE_TICKS = 10;
    /** Players this close see the grenade's burst. */
    public static final double GRENADE_FX_RANGE = 64;

    /**
     * One wave of the grenade's fireball, sent by the server to the players near on top of the client's spray (retours 2,
     * tour 1): the client's burst is over in a few ticks and was missed from 15 blocks (« un tout petit pet »), these
     * waves keep a flash, a fireball and a smoke that rises in sight for about a second.
     *
     * @param delay  ticks after the impact
     * @param count  particles of the wave, spread around the point by {@code spread} (half as much upright)
     * @param rise   height of the wave's centre above the impact
     * @param speed  random speed given to each particle
     */
    record BurstWave(int delay, ParticleOptions option, int count, double spread, double rise, double speed)
    {
    }

    /** Burning orange turning to soot: a fireball that becomes smoke. */
    private static final DustColorTransitionOptions FIREBALL = new DustColorTransitionOptions(new Vector3f(1.0F, 0.55F, 0.1F),
      new Vector3f(0.22F, 0.2F, 0.19F), 3.5F);
    /** Its yellow heart, smaller. */
    private static final DustColorTransitionOptions FIREBALL_HEART = new DustColorTransitionOptions(new Vector3f(1.0F, 0.9F, 0.45F),
      new Vector3f(0.35F, 0.3F, 0.28F), 2.5F);

    static final List<BurstWave> GRENADE_WAVES = List.of(
      // The flash and the blast (the client draws a flash and the vanilla blast of its own at the impact)
      new BurstWave(0, ParticleTypes.FLASH, 1, 0, 1.0, 0),
      new BurstWave(0, ParticleTypes.EXPLOSION, 8, 0.9, 0.6, 0),
      new BurstWave(0, FIREBALL_HEART, 25, 0.5, 0.6, 0.02),
      new BurstWave(0, FIREBALL, 30, 0.9, 0.7, 0.03),
      new BurstWave(0, ParticleTypes.FLAME, 50, 0.5, 0.5, 0.07),
      // The spray: sparks that fall and twinkle, embers
      new BurstWave(0, ParticleTypes.FIREWORK, 40, 0.2, 0.5, 0.35),
      new BurstWave(0, ParticleTypes.LAVA, 15, 0.3, 0.3, 0),
      // The fireball swells and climbs
      new BurstWave(2, ParticleTypes.FLASH, 1, 0, 1.2, 0),
      new BurstWave(2, ParticleTypes.EXPLOSION, 8, 1.3, 1.0, 0),
      new BurstWave(2, FIREBALL, 25, 1.2, 1.2, 0.02),
      new BurstWave(5, ParticleTypes.EXPLOSION, 6, 1.6, 1.6, 0),
      new BurstWave(5, FIREBALL, 20, 1.4, 1.8, 0.02),
      new BurstWave(5, ParticleTypes.FLAME, 25, 1.0, 1.4, 0.03),
      // The smoke that stays a moment
      new BurstWave(9, ParticleTypes.EXPLOSION, 4, 1.8, 2.2, 0),
      new BurstWave(9, ParticleTypes.LARGE_SMOKE, 30, 1.4, 1.6, 0.03),
      new BurstWave(9, ParticleTypes.CAMPFIRE_COSY_SMOKE, 10, 1.2, 1.2, 0.01),
      new BurstWave(14, ParticleTypes.LARGE_SMOKE, 20, 1.6, 2.2, 0.02));

    /** The bursts whose waves are still to come. */
    private static final List<Burst> BURSTS = new ArrayList<>();

    private static final class Burst
    {
        private final ServerLevel level;
        private final Vec3 at;
        private int age;

        private Burst(final ServerLevel level, final Vec3 at)
        {
            this.level = level;
            this.at = at;
        }
    }
    public static final float LIGHTNING_DAMAGE = 7;
    public static final double LIGHTNING_RADIUS = 2.5;
    /** Health left by the totem: one heart. */
    public static final float TOTEM_HEALTH = 2;

    private ArenaItemParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        EFFECTS.register(modBus);
        TABS.register(modBus);
        PARTICLES.register(modBus);

        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, ArenaItemParts::onDamage);
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, event -> event.addListener(new ArenaPickups.FixedReader()));
        ArenaDamageRules.addCancel(ArenaItemParts::sparesThrower);
        ArenaRuntime.addCloseHook(ArenaItemParts::removeFlying);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tickBursts());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> BURSTS.clear());
        ArenaKO.register();
        ArenaMannequins.register(modBus);

        ArenaCommands.addDev("socle", () -> Commands.literal("socle")
          .then(Commands.argument("pos", BlockPosArgument.blockPos())
            .then(Commands.argument("contenu", StringArgumentType.greedyString())
              .suggests((context, builder) -> SharedSuggestionProvider.suggest(contents(), builder))
              .executes(ArenaItemParts::showPedestal))));
        ArenaItemDev.register();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The items

    /** The item of a pedestal content {@code objet:<id>}, null for another content. */
    @Nullable
    public static Item item(final String content)
    {
        return switch (content)
        {
            case ArenaPickups.GRENADE -> GRENADE.get();
            case ArenaPickups.SMOKE -> SMOKE.get();
            case ArenaPickups.LIGHTNING_FLASK -> LIGHTNING_FLASK.get();
            case ArenaPickups.JUMP_PEARL -> JUMP_PEARL.get();
            case ArenaPickups.TOTEM -> TOTEM.get();
            default -> null;
        };
    }

    /**
     * Puts the item of {@code content} in a free slot of the hotbar (never {@code barre:7}, the grapple's), else of the
     * bag.
     *
     * @return false for a full bag or an unknown content: the item stays on its pedestal
     */
    public static boolean give(final ServerPlayer player, final String content)
    {
        final Item item = item(content);
        if (item == null || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return false;
        }
        final Inventory inventory = player.getInventory();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
        {
            if (slot != 7 && inventory.getItem(slot).isEmpty())
            {
                inventory.setItem(slot, new ItemStack(item));
                player.inventoryMenu.broadcastChanges();
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Landings

    /** What a thrown item does where it lands ({@link ArenaThrownItem#land}). */
    public static void impact(final ArenaThrownItem thrown, final Vec3 at)
    {
        if (!(thrown.level() instanceof ServerLevel level))
        {
            return;
        }
        switch (thrown.kind())
        {
            case ArenaThrownItem.GRENADE ->
            {
                // No block broken (ArenaWorldGuard keeps only the living among the entities); the thrower is spared by sparesThrower
                level.explode(thrown, thrown.damageSources().explosion(thrown, thrown.getOwner()), null, at.x, at.y, at.z, GRENADE_POWER, false,
                  Level.ExplosionInteraction.NONE);
                grenadeBurst(level, at);
            }
            case ArenaThrownItem.SMOKE ->
            {
                final ArenaSmokeCloud cloud = SMOKE_CLOUD.get().create(level);
                if (cloud != null)
                {
                    cloud.setup(thrown.getOwner() == null ? null : thrown.getOwner().getUUID(), thrown.colony(), at);
                    level.addFreshEntity(cloud);
                    cloud.pulse();
                }
                level.playSound(null, at.x, at.y, at.z, SMOKE_SOUND, SoundSource.PLAYERS, 1.5F, 1);
            }
            case ArenaThrownItem.FLASK -> lightning(level, thrown, at);
            case ArenaThrownItem.PEARL -> pearl(level, thrown, at);
            default ->
            {
            }
        }
    }

    /**
     * What makes a grenade felt (retours 2, conception 1.2), its damage left to {@code explode}: three sounds played
     * together (a capped volume is only louder by stacking, lower by pitch), the burst drawn by the players near, the
     * camera shaken for the closest, thrower included.
     */
    private static void grenadeBurst(final ServerLevel level, final Vec3 at)
    {
        level.playSound(null, at.x, at.y, at.z, GRENADE_SOUND, SoundSource.PLAYERS, 4, 0.6F);
        level.playSound(null, at.x, at.y, at.z, GRENADE_LOW_SOUND, SoundSource.PLAYERS, 3, 0.45F);
        level.playSound(null, at.x, at.y, at.z, GRENADE_TAIL_SOUND, SoundSource.PLAYERS, 1.2F, 1.6F);
        final ArenaFxPayload burst = ArenaFxPayload.at(FX_CHANNEL, GRENADE_KIND, at, 0xFFB040, 60, GRENADE_POWER);
        for (final ServerPlayer player : level.players())
        {
            final double distance = player.position().distanceTo(at);
            if (distance > GRENADE_FX_RANGE)
            {
                continue;
            }
            PacketDistributor.sendToPlayer(player, burst);
            final float shake = grenadeShake(distance);
            if (shake > 0)
            {
                PacketDistributor.sendToPlayer(player, new ArenaShakePayload(shake, GRENADE_SHAKE_TICKS));
            }
        }
        final Burst waves = new Burst(level, at);
        sendWaves(waves);
        BURSTS.add(waves);
    }

    private static void tickBursts()
    {
        final Iterator<Burst> bursts = BURSTS.iterator();
        while (bursts.hasNext())
        {
            final Burst burst = bursts.next();
            burst.age++;
            sendWaves(burst);
            if (burst.age >= grenadeBurstTicks())
            {
                bursts.remove();
            }
        }
    }

    /** The waves of this burst's age, to the players near (forced: seen past the 32 blocks of a common particle). */
    private static void sendWaves(final Burst burst)
    {
        for (final BurstWave wave : GRENADE_WAVES)
        {
            if (wave.delay() != burst.age)
            {
                continue;
            }
            for (final ServerPlayer player : burst.level.players())
            {
                if (player.position().distanceTo(burst.at) <= GRENADE_FX_RANGE)
                {
                    burst.level.sendParticles(player, wave.option(), true, burst.at.x, burst.at.y + wave.rise(), burst.at.z, wave.count(),
                      wave.spread(), wave.spread() * 0.5, wave.spread(), wave.speed());
                }
            }
        }
    }

    /** Ticks from the impact to the burst's last wave. */
    static int grenadeBurstTicks()
    {
        int last = 0;
        for (final BurstWave wave : GRENADE_WAVES)
        {
            last = Math.max(last, wave.delay());
        }
        return last;
    }

    /** The camera shake of a grenade at this distance: {@link #GRENADE_SHAKE_MAX} on it, none from {@link #GRENADE_SHAKE_RANGE}. */
    static float grenadeShake(final double distance)
    {
        if (distance >= GRENADE_SHAKE_RANGE)
        {
            return 0;
        }
        return (float) (GRENADE_SHAKE_MAX * (1 - Math.max(0, distance) / GRENADE_SHAKE_RANGE));
    }

    private static void lightning(final ServerLevel level, final ArenaThrownItem thrown, final Vec3 at)
    {
        final LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null)
        {
            // Seen and heard, no fire, no damage of its own
            bolt.moveTo(at.x, at.y, at.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.playSound(null, at.x, at.y, at.z, LIGHTNING_SOUND, SoundSource.PLAYERS, 2, 1);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5, at.z, 40, 1.2, 0.6, 1.2, 0.3);
        final DamageSource source = thrown.damageSources().thrown(thrown, thrown.getOwner());
        for (final ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(LIGHTNING_RADIUS + 1),
          player -> player.position().distanceTo(at) <= LIGHTNING_RADIUS || player.getEyePosition().distanceTo(at) <= LIGHTNING_RADIUS))
        {
            if (enemyOf(thrown, victim))
            {
                victim.invulnerableTime = 0;
                victim.hurt(source, LIGHTNING_DAMAGE);
                victim.knockback(0.8, at.x - victim.getX(), at.z - victim.getZ());
                victim.hurtMarked = true;
            }
        }
    }

    /** An arena player of another colony than the thrower's at the throw, alive. */
    private static boolean enemyOf(final ArenaThrownItem thrown, final ServerPlayer player)
    {
        final Integer colony = thrown.colony();
        return !ArenaIncognito.is(thrown.getOwner()) && (thrown.getOwner() == null || !thrown.getOwner().getUUID().equals(player.getUUID())) && ArenaCamps.hasSession(player)
          && !ArenaDeath.isDead(player) && !(colony != null && colony.equals(ArenaCamps.colonyOf(player)));
    }

    /**
     * The jump pearl: its thrower where it landed, without damage. Nothing happens (it bursts) for a thrower dead, out of
     * the game or in another arena since the throw, or for a landing out of the arena's box, under its death height or in
     * a safe zone.
     */
    private static void pearl(final ServerLevel level, final ArenaThrownItem thrown, final Vec3 at)
    {
        final String refusal = pearlRefusal(level, thrown, at);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 0.5, at.z, 30, 0.3, 0.5, 0.3, 0.05);
        if (refusal != null)
        {
            level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 10, 0.2, 0.2, 0.2, 0.02);
            InterregneMod.LOGGER.debug("Arène : perle de saut sans effet ({})", refusal);
            return;
        }
        final ServerPlayer player = (ServerPlayer) thrown.getOwner();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), PEARL_SOUND, SoundSource.PLAYERS, 1, 1);
        player.teleportTo(level, at.x, at.y, at.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        level.playSound(null, at.x, at.y, at.z, PEARL_SOUND, SoundSource.PLAYERS, 1, 1.2F);
    }

    /** Why a pearl does nothing, null when it takes its thrower there. */
    @Nullable
    static String pearlRefusal(final ServerLevel level, final ArenaThrownItem thrown, final Vec3 at)
    {
        if (!(thrown.getOwner() instanceof ServerPlayer player) || player.isRemoved())
        {
            return "lanceur parti";
        }
        if (ArenaDeath.isDead(player) || !player.isAlive() || !ArenaSessions.inGame(player))
        {
            return "lanceur mort ou hors partie";
        }
        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        if (arena == null || !arenaId.equals(thrown.arena()) || player.level() != level)
        {
            return "autre arène";
        }
        if (!AABB.of(arena.box()).contains(at) || at.y < arena.deathBelow())
        {
            return "hors de l'arène";
        }
        if (ArenaLayouts.get(arenaId).safeZones().stream().anyMatch(zone -> zone.contains(at)))
        {
            return "zone sûre";
        }
        return null;
    }

    /** The grenade spares its own thrower (the colony guard of ArenaCombat leaves the author alone); the push stays. */
    private static boolean sparesThrower(final ServerPlayer victim, final DamageSource source)
    {
        return source.getDirectEntity() instanceof ArenaThrownItem thrown && ArenaThrownItem.GRENADE.equals(thrown.kind())
          && ArenaCombat.author(source) == victim;
    }

    private static void removeFlying(final ServerLevel level, final ArenaDefinition arena)
    {
        final AABB box = AABB.of(arena.box()).inflate(16);
        level.getEntities(EntityTypeTest.forClass(ArenaThrownItem.class), box, entity -> true).forEach(ArenaThrownItem::discard);
        level.getEntities(EntityTypeTest.forClass(ArenaSmokeCloud.class), box, entity -> true).forEach(ArenaSmokeCloud::discard);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Vampirisme and the totem

    /** A hit given under Vampirisme heals its author by a share of the damage really done. */
    private static void onDamage(final LivingDamageEvent.Post event)
    {
        final ServerPlayer author = ArenaCombat.author(event.getSource());
        if (author == null || author == event.getEntity() || !author.hasEffect(VAMPIRISM) || ArenaDeath.isDead(author))
        {
            return;
        }
        final float heal = (float) (event.getNewDamage() * Config.ARENA_BONUSES_VAMPIRISM_SHARE.get());
        if (heal > 0)
        {
            author.heal(heal);
            author.serverLevel().sendParticles(ParticleTypes.DAMAGE_INDICATOR, author.getX(), author.getY() + 1.2, author.getZ(), 3, 0.3, 0.3, 0.3, 0);
        }
    }

    /**
     * The last-chance totem, first thing of an arena death ({@code ArenaDeath.die}): carried, it is used up and the player
     * lives on at one heart, rid of their harmful effects, with nobody credited. A fall under the arena, a press or a
     * trapdoor would kill again at once: the player goes to a spawn point then (the one an arena death would pick).
     *
     * @return whether the death was avoided
     */
    static boolean lastChance(final ServerPlayer player, final DamageSource source)
    {
        if (!ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return false;
        }
        final Inventory inventory = player.getInventory();
        int found = -1;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            if (inventory.getItem(slot).is(TOTEM.get()))
            {
                found = slot;
                break;
            }
        }
        if (found < 0)
        {
            return false;
        }
        inventory.getItem(found).shrink(1);
        player.inventoryMenu.broadcastChanges();

        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        final boolean away = source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(PRESS) || source.is(DamageTypes.LAVA) || player.isInLava()
          || arena != null && player.getY() < arena.deathBelow();

        player.setHealth(TOTEM_HEALTH);
        player.clearFire();
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        final List<MobEffectInstance> harmful = new ArrayList<>();
        for (final MobEffectInstance effect : player.getActiveEffects())
        {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
            {
                harmful.add(effect);
            }
        }
        harmful.forEach(effect -> player.removeEffect(effect.getEffect()));
        if (away && arena != null && level != null && !arena.spawns().isEmpty())
        {
            final ArenaDefinition.Placement spawn = arena.spawns().get(ArenaDeath.pickSpawn(player, arena, level));
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
            player.hurtMarked = true;
            // Sent there by us: without this the balcony takes them for an intruder and throws them back into the void
            ArenaSafeZones.appeared(player);
        }

        final ServerLevel here = player.serverLevel();
        here.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 60, 0.5, 0.9, 0.5, 0.5);
        here.playSound(null, player.getX(), player.getY(), player.getZ(), TOTEM_SOUND, SoundSource.PLAYERS, 1.5F, 1);
        PacketDistributor.sendToPlayer(player, ArenaFxPayload.at(FX_CHANNEL, TOTEM_KIND, player.position(), 0xFFD23F, 40, 1));
        ArenaHud.push(player);
        InterregneMod.LOGGER.info("Arène : {} sauvé par le totem de dernière chance{}", player.getGameProfile().getName(), away ? " (renvoyé à une apparition)" : "");
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // /arene dev socle

    private static List<String> contents()
    {
        final List<String> contents = new ArrayList<>(List.of(ArenaPedestalDraw.HEART, ArenaPedestalDraw.GOLDEN_HEART));
        contents.addAll(ArenaBonuses.TYPES);
        contents.addAll(ArenaPickups.ITEMS);
        return contents;
    }

    private static int showPedestal(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        final String content = StringArgumentType.getString(context, "contenu").trim();
        ArenaCommands.devLog(context.getSource(), "socle " + content + " en " + pos.toShortString());
        if (!ArenaPickups.showForDev(context.getSource().getLevel(), pos, content))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", String.join(", ", contents())));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Socle : " + content), false);
        return 1;
    }
}
