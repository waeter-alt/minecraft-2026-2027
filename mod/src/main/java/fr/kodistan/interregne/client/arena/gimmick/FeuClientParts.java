package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.LavaParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Le Feu: the lava bomb drawn with its item model (big, full bright), the shadows and
 * the shake of the Eruption ({@code GimmickFx} channel {@code feu}, {@link FeuFx}). Called once from
 * {@code ArenaClientParts}, on a client only.
 * <p>
 * The flames of the Forge ardente are sent to every player, the wearer included: in first person they covered the
 * wearer's screen. The flame, small flame and lava providers hide, in first person, what is born around one's own body
 * while one has the Forge ardente ({@link JungleClientParts#ownAura}); the others still see the aura. Its embers are
 * dust: the dust filter of {@link JungleClientParts} hides them too.
 */
public final class FeuClientParts
{
    /** The bomb's size against an item on the ground. */
    private static final float BOMB_SCALE = 2.2F;

    private FeuClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(FeuParts.LAVA_BOMB.get(), context -> new ThrownItemRenderer<>(context, BOMB_SCALE, true)));
        modBus.addListener(RegisterParticleProvidersEvent.class, event -> {
            event.registerSpriteSet(ParticleTypes.FLAME,
              sprites -> JungleClientParts.hiddenOnSelf(new FlameParticle.Provider(sprites), FeuClientParts::forgeArdente));
            event.registerSpriteSet(ParticleTypes.SMALL_FLAME,
              sprites -> JungleClientParts.hiddenOnSelf(new FlameParticle.SmallFlameProvider(sprites), FeuClientParts::forgeArdente));
            event.registerSpriteSet(ParticleTypes.LAVA,
              sprites -> JungleClientParts.hiddenOnSelf(new LavaParticle.Provider(sprites), FeuClientParts::forgeArdente));
        });
        GimmickFx.register(FeuGimmick.FX_CHANNEL, FeuFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, FeuFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, FeuFx::onFogColor);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, FeuFx::onCamera);
    }

    /** Whether the local player has the Forge ardente now (the effect is synced to its wearer). */
    static boolean forgeArdente(final LocalPlayer player)
    {
        return player.hasEffect(FeuParts.forgeArdente());
    }
}
