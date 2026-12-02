package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIBasic;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.IDLE;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

/**
 * The gold miner's day: walk to the mine and swing a pickaxe there. Only the look of the work: the production does not
 * depend on it ({@link MineProduction}), and the pickaxe is handed over, never requested, so the hut asks for nothing.
 * Hunger and sickness slow the swings down like any worker's (AbstractEntityAIBasicMixin).
 */
public class EntityAIMineCouronnes extends AbstractEntityAIBasic<JobMineCouronnes, BuildingMineCouronnes>
{
    private static final int SWING_DELAY = 40;

    private enum State implements IAIState
    {
        DIG;

        @Override
        public boolean isOkayToEat()
        {
            return true;
        }
    }

    public EntityAIMineCouronnes(@NotNull final JobMineCouronnes job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, this::start, 20),
          new AITarget(State.DIG, this::dig, 5));
    }

    @Override
    public Class<BuildingMineCouronnes> getExpectedBuildingClass()
    {
        return BuildingMineCouronnes.class;
    }

    private IAIState start()
    {
        return walkToBuilding() ? State.DIG : getState();
    }

    private IAIState dig()
    {
        if (!walkToBuilding())
        {
            setDelay(20);
            return getState();
        }
        if (worker.getMainHandItem().getItem() != Items.IRON_PICKAXE)
        {
            worker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        }
        worker.swing(InteractionHand.MAIN_HAND);
        world.playSound(null, worker.blockPosition(), SoundEvents.STONE_HIT, SoundSource.NEUTRAL, 0.5F, 0.9F + world.random.nextFloat() * 0.2F);
        worker.decreaseSaturationForAction();
        setDelay(SWING_DELAY);
        return getState();
    }
}
