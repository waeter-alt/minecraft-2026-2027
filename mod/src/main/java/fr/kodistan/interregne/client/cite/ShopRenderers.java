package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.kit.KitBlockEntities;
import fr.kodistan.interregne.cite.kit.KitEntities;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Vendors wear a player skin: textures/entity/vendeur/&lt;vendor id&gt;.png (64 x 64, the classic wide-arm layout, made
 * in Blockbench) when the resource pack has one, else one of the game's default player skins, picked from the vendor
 * id so a given vendor always looks the same.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ShopRenderers
{
    private ShopRenderers()
    {
    }

    @SubscribeEvent
    public static void onRenderers(final EntityRenderersEvent.RegisterRenderers event)
    {
        event.registerEntityRenderer(ShopEntities.VENDEUR.get(), Vendor::new);
        event.registerEntityRenderer(KitEntities.SIEGE.get(), NoopRenderer::new);
        event.registerEntityRenderer(fr.kodistan.interregne.admin.tablette.Tablette.SIEGE_ESTRADE.get(), NoopRenderer::new);
        event.registerBlockEntityRenderer(KitBlockEntities.AMPOULE.get(), AmpouleRenderer::new);
        event.registerBlockEntityRenderer(KitBlockEntities.HORLOGE_CLOCHER.get(), context -> new HorlogeRenderer(true));
        event.registerBlockEntityRenderer(KitBlockEntities.HORLOGE_LANTERNON.get(), context -> new HorlogeRenderer(false));
        event.registerBlockEntityRenderer(KitBlockEntities.BANNIERE_TISSU.get(), context -> new BanniereTissuRenderer());
    }

    /**
     * The casino bulbs' globes, drawn by {@link AmpouleRenderer} and not by any blockstate.
     */
    @SubscribeEvent
    public static void onModels(final ModelEvent.RegisterAdditional event)
    {
        event.register(AmpouleRenderer.ALLUME);
        event.register(AmpouleRenderer.ETEINT);
    }

    private static final class Vendor extends HumanoidMobRenderer<ShopkeeperEntity, PlayerModel<ShopkeeperEntity>>
    {
        private record Skin(ResourceLocation texture, boolean slim)
        {
        }

        private final Map<String, Skin> skins = new HashMap<>();
        private final PlayerModel<ShopkeeperEntity> wide;
        private final PlayerModel<ShopkeeperEntity> slim;
        /** The palace guards wear their own model, not a skin. */
        private final GardePalaisRenderer gardePalais;

        private Vendor(final EntityRendererProvider.Context context)
        {
            super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
            this.wide = this.model;
            this.slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            this.gardePalais = new GardePalaisRenderer(context);
        }

        private Skin skin(final String vendor)
        {
            return skins.computeIfAbsent(vendor, id -> {
                final ResourceLocation own = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/vendeur/" + id + ".png");
                if (Minecraft.getInstance().getResourceManager().getResource(own).isPresent())
                {
                    return new Skin(own, false);
                }
                final PlayerSkin fallback = DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)));
                return new Skin(fallback.texture(), fallback.model() == PlayerSkin.Model.SLIM);
            });
        }

        @Override
        public void render(final ShopkeeperEntity entity, final float yaw, final float partialTick, final PoseStack pose, final MultiBufferSource buffers, final int light)
        {
            if (GardePalaisRenderer.ROLE.equals(entity.vendor()))
            {
                gardePalais.render(entity, yaw, partialTick, pose, buffers, light);
                return;
            }
            this.model = skin(entity.vendor()).slim() ? slim : wide;
            super.render(entity, yaw, partialTick, pose, buffers, light);
        }

        /** A named mob shows its name under the crosshair even when it is not always visible: not the crowd. */
        @Override
        protected boolean shouldShowName(final ShopkeeperEntity entity)
        {
            return !entity.anonyme() && super.shouldShowName(entity);
        }

        @Override
        protected void renderNameTag(final ShopkeeperEntity entity, final Component name, final PoseStack pose, final MultiBufferSource buffers, final int light, final float partialTick)
        {
            EtiquetteVendeur.dessiner(entity, name, pose, buffers, partialTick);
        }

        @Override
        public ResourceLocation getTextureLocation(final ShopkeeperEntity entity)
        {
            return skin(entity.vendor()).texture();
        }
    }
}
