package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Client side of the pedestals' arena items (retours 1, point 10): the thrown items drawn as their item, the smoke cloud
 * drawn by its own particles only, and the last-chance totem's animation with our item (never the vanilla totem).
 */
public final class ItemClientParts
{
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
        GimmickFx.register(ArenaItemParts.FX_CHANNEL, ItemClientParts::onFx);
    }

    private static void onFx(final ArenaFxPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ArenaItemParts.TOTEM_KIND.equals(payload.kind()) || mc.player == null)
        {
            return;
        }
        mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.TOTEM_OF_UNDYING, 30);
        mc.gameRenderer.displayItemActivation(new ItemStack(ArenaItemParts.TOTEM.get()));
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
            default -> MobEffects.LUCK;
        };
    }
}
