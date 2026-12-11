package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaSmokeOptions;
import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side of the pedestals' arena items (retours 1, point 10; retours 2, points 1 and 2): the thrown items drawn as
 * their item, the grenade's burst, the smoke cloud drawn by its own particles and fogging the camera in it, and the
 * last-chance totem's animation with our item (never the vanilla totem).
 */
public final class ItemClientParts
{
    /** Fog end, in blocks, with the camera in the thick of a smoke cloud. */
    private static final float SMOKE_FOG_FAR = 2.5F;
    private static final float SMOKE_GREY = 0.62F;

    private ItemClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
            event.registerEntityRenderer(ArenaItemParts.THROWN.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(ArenaItemParts.SMOKE_CLOUD.get(), NoopRenderer::new);
        });
        modBus.addListener(RegisterParticleProvidersEvent.class,
          event -> event.registerSpriteSet(ArenaItemParts.SMOKE_PARTICLE.get(), ArenaSmokeParticle.Provider::new));
        ArenaSmokeCloud.setEmitter(ItemClientParts::puff);
        GimmickFx.register(ArenaItemParts.FX_CHANNEL, ItemClientParts::onFx);
        // After AbyssesFx, which cancels the fog: in the Abysses too, the smoke wins
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ViewportEvent.RenderFog.class, ItemClientParts::onRenderFog);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ViewportEvent.ComputeFogColor.class, ItemClientParts::onFogColor);
    }

    private static void onFx(final ArenaFxPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
        {
            return;
        }
        if (ArenaItemParts.GRENADE_KIND.equals(payload.kind()) && !payload.points().isEmpty())
        {
            grenade(mc.level, payload.points().getFirst());
            return;
        }
        if (ArenaItemParts.TOTEM_KIND.equals(payload.kind()))
        {
            mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.TOTEM_OF_UNDYING, 30);
            mc.gameRenderer.displayItemActivation(new ItemStack(ArenaItemParts.TOTEM.get()));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The grenade's burst (conception 1.2): about 160 vanilla particles, once

    private static void grenade(final ClientLevel level, final Vec3 at)
    {
        final RandomSource random = level.random;
        add(level, ParticleTypes.FLASH, at.add(0, 0.5, 0), Vec3.ZERO);
        add(level, ParticleTypes.EXPLOSION_EMITTER, at, Vec3.ZERO);
        // The spray: fire thrown all around
        for (int i = 0; i < 40; i++)
        {
            add(level, ParticleTypes.FLAME, at.add(0, 0.3, 0), sphere(random, 0.35 + random.nextDouble() * 0.25));
        }
        for (int i = 0; i < 25; i++)
        {
            add(level, ParticleTypes.LAVA, at.add(0, 0.3, 0), sphere(random, 0.35 + random.nextDouble() * 0.25));
        }
        // The debris: the ground it fell on, or bubbles in water
        final BlockPos impact = BlockPos.containing(at);
        final List<GrenadeFx.Probe> column = new ArrayList<>();
        for (int depth = 0; depth <= GrenadeFx.MAX_DEPTH; depth++)
        {
            final BlockState state = level.getBlockState(impact.below(depth));
            column.add(new GrenadeFx.Probe(state.isAir(), state.getRenderShape() == RenderShape.MODEL, state.is(Blocks.BARRIER),
              state.getBlock() instanceof LiquidBlock));
        }
        final GrenadeFx.Pick pick = GrenadeFx.debrisKind(!level.getFluidState(impact).isEmpty(), column);
        if (pick.debris() == GrenadeFx.Debris.WATER)
        {
            for (int i = 0; i < 30; i++)
            {
                add(level, ParticleTypes.BUBBLE, at.add(sphere(random, 1.2)), sphere(random, 0.15));
            }
            for (int i = 0; i < 12; i++)
            {
                add(level, ParticleTypes.SPLASH, at.add(sphere(random, 1.0)), new Vec3(0, 0.3, 0));
            }
        }
        else
        {
            final BlockState debris = pick.debris() == GrenadeFx.Debris.BLOCK ? level.getBlockState(impact.below(pick.depth())) : Blocks.STONE.defaultBlockState();
            final ParticleOptions option = new BlockParticleOption(ParticleTypes.BLOCK, debris);
            for (int i = 0; i < 30; i++)
            {
                final Vec3 out = sphere(random, 0.25 + random.nextDouble() * 0.3);
                add(level, option, at.add(0, 0.2, 0), new Vec3(out.x, Math.abs(out.y) + 0.25, out.z));
            }
        }
        // The ring on the ground
        for (int i = 0; i < 32; i++)
        {
            final double angle = Math.PI * 2 * i / 32;
            final double cos = Math.cos(angle);
            final double sin = Math.sin(angle);
            add(level, ParticleTypes.POOF, at.add(cos * 1.5, 0.1, sin * 1.5), new Vec3(cos * 0.25, 0.01, sin * 0.25));
        }
        // The smoke that stays a moment
        for (int i = 0; i < 18; i++)
        {
            add(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at.add(sphere(random, 1.2)).add(0, 0.5, 0), new Vec3(0, 0.02, 0));
        }
        for (int i = 0; i < 12; i++)
        {
            add(level, ParticleTypes.LARGE_SMOKE, at.add(sphere(random, 1.0)).add(0, 0.4, 0), sphere(random, 0.04));
        }
    }

    private static void add(final ClientLevel level, final ParticleOptions option, final Vec3 at, final Vec3 speed)
    {
        level.addAlwaysVisibleParticle(option, true, at.x, at.y, at.z, speed.x, speed.y, speed.z);
    }

    /** A vector of this length in a random direction. */
    private static Vec3 sphere(final RandomSource random, final double length)
    {
        final double y = random.nextDouble() * 2 - 1;
        final double angle = random.nextDouble() * Math.PI * 2;
        final double flat = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(angle) * flat * length, y * length, Math.sin(angle) * flat * length);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The smoke cloud

    /** The cloud's emitter: our particle, tied to its cloud so that it stops where aimed and fades when the cloud goes. */
    private static void puff(final ArenaSmokeCloud cloud, final ArenaSmokeOptions options, final double x, final double y,
      final double z, final double xd, final double yd, final double zd, final int glide)
    {
        final Particle particle = Minecraft.getInstance().particleEngine.createParticle(options, x, y, z, xd, yd, zd);
        if (particle instanceof ArenaSmokeParticle smoke)
        {
            smoke.tie(cloud, glide);
        }
    }

    /** How deep the camera is in smoke, 0 to 1. */
    private static float smokeAtCamera(final Vec3 camera)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
        {
            return 0;
        }
        float thickest = 0;
        for (final ArenaSmokeCloud cloud : mc.level.getEntitiesOfClass(ArenaSmokeCloud.class, new AABB(camera, camera).inflate(ArenaSmokeCloud.RADIUS + 1,
          ArenaSmokeCloud.HALF_HEIGHT + ArenaSmokeCloud.CENTER_HEIGHT + 1, ArenaSmokeCloud.RADIUS + 1)))
        {
            thickest = Math.max(thickest, cloud.thickness(camera));
        }
        return thickest;
    }

    private static void onRenderFog(final ViewportEvent.RenderFog event)
    {
        final float k = smokeAtCamera(event.getCamera().getPosition());
        if (k <= 0)
        {
            return;
        }
        event.setFarPlaneDistance(Mth.lerp(k, event.getFarPlaneDistance(), SMOKE_FOG_FAR));
        event.setNearPlaneDistance(Mth.lerp(k, event.getNearPlaneDistance(), 0));
        event.setCanceled(true);
    }

    private static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        final float k = smokeAtCamera(event.getCamera().getPosition());
        if (k <= 0)
        {
            return;
        }
        event.setRed(Mth.lerp(k, event.getRed(), SMOKE_GREY));
        event.setGreen(Mth.lerp(k, event.getGreen(), SMOKE_GREY));
        event.setBlue(Mth.lerp(k, event.getBlue(), SMOKE_GREY * 1.03F));
    }

    /** The icon of a bonus, as a potion effect's: the HUD's bonus stack and the pedestal draw the same. */
    public static Holder<MobEffect> bonusEffect(final String type)
    {
        return switch (type)
        {
            case ArenaBonuses.HASTE -> MobEffects.MOVEMENT_SPEED;
            case ArenaBonuses.LEAP -> MobEffects.JUMP;
            case ArenaBonuses.RAGE -> MobEffects.DAMAGE_BOOST;
            case ArenaBonuses.SHIELD -> MobEffects.ABSORPTION;
            case ArenaBonuses.INVISIBILITY -> MobEffects.INVISIBILITY;
            case ArenaBonuses.VAMPIRISM -> ArenaItemParts.VAMPIRISM;
            case ArenaBonuses.IRON_SKIN -> MobEffects.DAMAGE_RESISTANCE;
            // The zone bonuses (ArenaZoneBonuses, the Forge, the Surge): the vanilla effect closest to what they do
            case "forge_ardente" -> MobEffects.FIRE_RESISTANCE;
            case "chaleur" -> MobEffects.REGENERATION;
            case "coeur_abysses" -> MobEffects.CONDUIT_POWER;
            case "surcharge" -> MobEffects.DAMAGE_RESISTANCE;
            case "surtension" -> MobEffects.MOVEMENT_SPEED;
            case "flamme" -> MobEffects.NIGHT_VISION;
            case "benediction" -> MobEffects.JUMP;
            default -> MobEffects.LUCK;
        };
    }
}
