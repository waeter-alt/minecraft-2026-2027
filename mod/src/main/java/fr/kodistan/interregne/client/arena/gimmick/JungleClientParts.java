package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.JungleGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.DustParticle;
import net.minecraft.client.particle.EndRodParticle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Predicate;

/**
 * Client side of the gimmick of Jungle suspendue: the bolts' flash ({@code GimmickFx} channel {@code jungle}) and the
 * black sky of the storm ({@link JungleFx}). Called once from {@code ArenaClientParts}, on a client only.
 * <p>
 * The gold aura of the Blessing of the Fromager is sent by the server to everyone, its carrier included: in first
 * person its big dust squares covered the carrier's own screen. The dust and end rod providers are wrapped so that,
 * in first person, what is born around one's own body while blessed is not drawn; everyone else still sees the aura.
 * The same dust filter hides the embers of the Forge ardente ({@link FeuClientParts}), dust too.
 */
public final class JungleClientParts
{
    /** How far around one's own body (horizontally) a particle of one's own aura is not drawn. */
    private static final double OWN_AURA_RADIUS = 1.6;
    /** Below this height over one's feet, a particle stays: the lava's smoke and spark under the Forge ardente's feet. */
    private static final double OWN_AURA_FLOOR = 0.3;
    /** Above this height over one's feet, a particle stays (the aura's rods rise to about 3 blocks). */
    private static final double OWN_AURA_TOP = 3.4;

    private JungleClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(JungleGimmick.FX_CHANNEL, JungleFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, JungleFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, JungleFx::onFogColor);
        modBus.addListener(RegisterParticleProvidersEvent.class, event -> {
            event.registerSpriteSet(ParticleTypes.DUST, sprites -> hiddenOnSelf(new DustParticle.Provider(sprites),
              player -> blessed(player) || FeuClientParts.forgeArdente(player)));
            event.registerSpriteSet(ParticleTypes.END_ROD, sprites -> hiddenOnSelf(new EndRodParticle.Provider(sprites), JungleClientParts::blessed));
        });
    }

    /** Whether the local player carries the relic now: its speed modifier is synced with the attributes. */
    static boolean blessed(final LocalPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(JungleGimmick.BLESSING_SPEED);
    }

    /** A provider that draws nothing for a particle of one's own aura (see {@link #ownAura}). */
    static <T extends ParticleOptions> ParticleProvider<T> hiddenOnSelf(final ParticleProvider<T> inner, final Predicate<LocalPlayer> wearing)
    {
        return (options, level, x, y, z, dx, dy, dz) -> ownAura(wearing, x, y, z) ? null : inner.createParticle(options, level, x, y, z, dx, dy, dz);
    }

    /**
     * True for a particle born around the local player's own body while they wear the aura, seen in first person from
     * their own eyes. In third person, or watching someone else, nothing is hidden.
     */
    static boolean ownAura(final Predicate<LocalPlayer> wearing, final double x, final double y, final double z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.getCameraEntity() != player || minecraft.options.getCameraType() != CameraType.FIRST_PERSON)
        {
            return false;
        }
        final double up = y - player.getY();
        if (up < OWN_AURA_FLOOR || up > OWN_AURA_TOP)
        {
            return false;
        }
        final double ox = x - player.getX();
        final double oz = z - player.getZ();
        return ox * ox + oz * oz <= OWN_AURA_RADIUS * OWN_AURA_RADIUS && wearing.test(player);
    }
}
