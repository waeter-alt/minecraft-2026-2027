package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantAnimatable;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;

/**
 * The giant's model (docs/oneshot/arenes-geant-conception.md, 4.1 and 5): the Blockbench export, wearing the skin of
 * the player being drawn, each face on its part of the 64x64 skin. Translucent like the vanilla player, so the hat,
 * jacket and sleeve layers keep their holes.
 * <p>
 * Two exports of the same model: arms read 4 pixels wide ({@code geant}) or 3 ({@code geant_fin}), as the skin says. A
 * slim skin (Alex, Efe, Noor... half the default skins) read 4 pixels wide put the side of the arm on its front and an
 * empty column on its back: the arm showed holes and, through them, its own inner faces (Duncan, 2026-12-14).
 */
public final class GiantModel extends GeoModel<GiantAnimatable>
{
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/geant.geo.json");
    private static final ResourceLocation GEO_SLIM = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/geant_fin.geo.json");
    private static final ResourceLocation ANIMATIONS = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/geant.animation.json");
    private static final float DEG = (float) (Math.PI / 180.0D);

    @Override
    public ResourceLocation getModelResource(final GiantAnimatable animatable, final GeoRenderer<GiantAnimatable> renderer)
    {
        if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced && replaced.getCurrentEntity() instanceof AbstractClientPlayer player
          && player.getSkin().model() == PlayerSkin.Model.SLIM && !(player instanceof GiantPuppet puppet && puppet.wideModel()))
        {
            return GEO_SLIM;
        }
        return getModelResource(animatable);
    }

    @Override
    public ResourceLocation getModelResource(final GiantAnimatable animatable)
    {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(final GiantAnimatable animatable, final GeoRenderer<GiantAnimatable> renderer)
    {
        if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced && replaced.getCurrentEntity() instanceof AbstractClientPlayer player)
        {
            return player.getSkin().texture();
        }
        return getTextureResource(animatable);
    }

    /** Without a player being drawn, which never happens in game. */
    @Override
    public ResourceLocation getTextureResource(final GiantAnimatable animatable)
    {
        return DefaultPlayerSkin.getDefaultTexture();
    }

    @Override
    public ResourceLocation getAnimationResource(final GiantAnimatable animatable)
    {
        return ANIMATIONS;
    }

    @Override
    public RenderType getRenderType(final GiantAnimatable animatable, final ResourceLocation texture)
    {
        return RenderType.entityTranslucent(texture);
    }

    /** The player's look on top of the animated head, like the troops. */
    @Override
    public void setCustomAnimations(final GiantAnimatable animatable, final long instanceId, final AnimationState<GiantAnimatable> state)
    {
        super.setCustomAnimations(animatable, instanceId, state);
        final GeoBone head = getAnimationProcessor().getBone("tete");
        final EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head != null && look != null)
        {
            head.setRotX(head.getRotX() + look.headPitch() * DEG);
            head.setRotY(head.getRotY() + look.netHeadYaw() * DEG);
        }
    }
}
