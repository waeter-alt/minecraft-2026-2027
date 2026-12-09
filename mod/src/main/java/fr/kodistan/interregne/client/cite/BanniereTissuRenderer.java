package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * The cloth imperial banner (GeckoLib geo and animation {@code ondule} made in Blockbench): about 5 blocks wide and 9 high
 * under its block, seen from 256 blocks.
 */
public final class BanniereTissuRenderer extends GeoBlockRenderer<BanniereTissuBlockEntity>
{
    public BanniereTissuRenderer()
    {
        super(new DefaultedBlockGeoModel<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "banniere_imperiale_tissu")));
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
