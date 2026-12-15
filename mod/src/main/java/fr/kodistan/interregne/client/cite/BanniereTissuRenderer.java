package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlock;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * The cloth imperial banner (GeckoLib geo and animation {@code ondule} made in Blockbench), seen from 256 blocks: about 5
 * blocks wide and 9 high under its block, or about 2 wide and 4 high for the medium size ({@link BanniereTissuBlock#TAILLE}).
 */
public final class BanniereTissuRenderer extends GeoBlockRenderer<BanniereTissuBlockEntity>
{
    /** The top of the rod in the model (block units): the medium banner shrinks toward it, so it still hangs from its block. */
    private static final double TRINGLE = 15 / 16.0;

    public BanniereTissuRenderer()
    {
        super(new DefaultedBlockGeoModel<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "banniere_imperiale_tissu")));
    }

    @Override
    protected void rotateBlock(final Direction facing, final PoseStack poseStack)
    {
        super.rotateBlock(facing, poseStack);
        final BanniereTissuBlockEntity banner = getAnimatable();
        final float s = banner == null ? 1 : BanniereTissuBlock.taille(banner.getBlockState()).echelle;
        if (s != 1)
        {
            // In the model's own frame, after the turn: width and height only, the depth kept so the cloth stays against the wall
            poseStack.translate(0, TRINGLE, 0);
            poseStack.scale(s, s, 1);
            poseStack.translate(0, -TRINGLE, 0);
        }
    }

    @Override
    public int getViewDistance()
    {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(final BanniereTissuBlockEntity banner)
    {
        return new AABB(banner.getBlockPos()).inflate(4, 0, 4).expandTowards(0, -10, 0).expandTowards(0, 1, 0);
    }
}
