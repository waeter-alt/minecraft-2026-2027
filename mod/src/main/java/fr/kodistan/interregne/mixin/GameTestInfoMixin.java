package fr.kodistan.interregne.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;
import java.util.concurrent.TimeUnit;

/**
 * A GameTest starts only once the ground around it is loaded, entities included. The runner lets go of every forced chunk
 * between two batches and then waits for the test's small template only, while the game loads the rest in the background as
 * the ticks fly by: on a busy machine, a test reaching past its template found no ground, no town claim, or an entity it had
 * just added nowhere to be found (seven tests at once on 2026-12-24). GameTests only: nothing else ever makes a GameTestInfo.
 */
@Mixin(GameTestInfo.class)
public abstract class GameTestInfoMixin
{
    /** Chunks around the test, each way, that must tick: the farthest set-ups reach some 100 blocks out. */
    @Unique
    private static final int INTERREGNE$REACH = 8;
    @Unique
    private static final long INTERREGNE$PATIENCE = TimeUnit.MINUTES.toNanos(2);
    @Unique
    private static final TicketType<ChunkPos> INTERREGNE$GROUND = TicketType.create("interregne_gametest", Comparator.comparingLong(ChunkPos::toLong));

    @Shadow
    @Final
    private ServerLevel level;
    @Shadow
    @Final
    private TestFunction testFunction;
    @Shadow
    @Nullable
    private BlockPos structureBlockPos;
    @Shadow
    private long startTick;
    @Shadow
    private boolean started;
    @Shadow
    private boolean done;

    @Unique
    @Nullable
    private ChunkPos interregne$held;
    @Unique
    private boolean interregne$ready;
    @Unique
    private long interregne$since;

    @Shadow
    public abstract void fail(Throwable error);

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void interregne$waitForGround(final GameTestRunner runner, final CallbackInfo ci)
    {
        if (interregne$ready || started || done || structureBlockPos == null)
        {
            return;
        }
        if (interregne$held == null)
        {
            interregne$held = new ChunkPos(structureBlockPos);
            interregne$since = System.nanoTime();
            // A chunk ticks its entities two rings inside its ticket
            level.getChunkSource().addRegionTicket(INTERREGNE$GROUND, interregne$held, INTERREGNE$REACH + 2, interregne$held);
        }
        for (int dx = -INTERREGNE$REACH; dx <= INTERREGNE$REACH; dx++)
        {
            for (int dz = -INTERREGNE$REACH; dz <= INTERREGNE$REACH; dz++)
            {
                final ChunkPos chunk = new ChunkPos(interregne$held.x + dx, interregne$held.z + dz);
                if (!level.isPositionEntityTicking(chunk.getWorldPosition()) || !level.areEntitiesLoaded(chunk.toLong()))
                {
                    ci.cancel();
                    if (System.nanoTime() - interregne$since > INTERREGNE$PATIENCE)
                    {
                        fail(new GameTestAssertException("terrain jamais chargé autour du test : chunk " + chunk));
                    }
                    return;
                }
            }
        }
        interregne$ready = true;
        // The test's own clock starts now: the wait is not taken off its time
        startTick = level.getGameTime() + testFunction.setupTicks();
    }

    @Inject(method = "finish", at = @At("HEAD"))
    private void interregne$letGo(final CallbackInfo ci)
    {
        if (interregne$held != null)
        {
            level.getChunkSource().removeRegionTicket(INTERREGNE$GROUND, interregne$held, INTERREGNE$REACH + 2, interregne$held);
            interregne$held = null;
        }
    }
}
