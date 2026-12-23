package fr.kodistan.interregne.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** When the next tick is due: read and moved by {@link GameTestServerMixin} only. */
@Mixin(MinecraftServer.class)
public interface MinecraftServerTickAccessor
{
    @Accessor("nextTickTimeNanos")
    long interregne$nextTick();

    @Accessor("nextTickTimeNanos")
    void interregne$setNextTick(long nanos);
}
