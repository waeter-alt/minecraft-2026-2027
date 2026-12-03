package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * The counter clerk, for now: the vanilla humanoid body with a skin of ours (textures/entity/guichetier.png). Kept
 * apart from the entity so that the final Blockbench model (art/guichetier/guichetier.bbmodel, GeckoLib, lots 5-8)
 * replaces this class alone (mod/docs/mode-pvp.md, 4.1).
 */
public class VendorRenderer extends HumanoidMobRenderer<ArenaVendor, PlayerModel<ArenaVendor>>
{
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/guichetier.png");

    public VendorRenderer(final EntityRendererProvider.Context context)
    {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(final ArenaVendor vendor)
    {
        return TEXTURE;
    }
}
