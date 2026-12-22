package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.kit.KitBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The cloth imperial banner's block entity: loops the Blockbench animation {@code ondule}, shifted by a phase drawn from
 * its position so two banners side by side never wave together. No data, no tick on the server.
 */
public class BanniereTissuBlockEntity extends BlockEntity implements GeoBlockEntity
{
    public static final RawAnimation ONDULE = RawAnimation.begin().thenLoop("animation.banniere_imperiale_tissu.ondule");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public BanniereTissuBlockEntity(final BlockPos pos, final BlockState state)
    {
        super(KitBlockEntities.BANNIERE_TISSU.get(), pos, state);
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
        controllers.add(new AnimationController<>(this, "ondule", 0, state -> state.setAndContinue(ONDULE)));
    }

    @Override
    public double getTick(final Object blockEntity)
    {
        return GeoBlockEntity.super.getTick(blockEntity) + Math.floorMod(getBlockPos().asLong() * 31L, 97L);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }
}
