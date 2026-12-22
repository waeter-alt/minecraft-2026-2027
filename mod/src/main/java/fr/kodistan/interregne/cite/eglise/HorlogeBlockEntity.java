package fr.kodistan.interregne.cite.eglise;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A city clock's block entity: no data, no tick and no animation file; the client renderer turns the hands from the day
 * time ({@link Aiguilles}).
 */
public class HorlogeBlockEntity extends BlockEntity implements GeoBlockEntity
{
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public HorlogeBlockEntity(final BlockEntityType<?> type, final BlockPos pos, final BlockState state)
    {
        super(type, pos, state);
    }

    /**
     * Whether this is the bell-tower clock (hands only, on the dial piece) rather than the lantern's (dial and hands).
     */
    public boolean clocher()
    {
        return getBlockState().getBlock() instanceof HorlogeBlock h && !h.lanternon();
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }
}
