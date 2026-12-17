package fr.kodistan.interregne.mixin;

import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Runs a founding's server side as the client's message would (GameTests of the founding rules, FondationTests). */
@Mixin(value = CreateColonyMessage.class, remap = false)
public interface CreateColonyMessageInvoker
{
    @Invoker("onExecute")
    void interregne$execute(IPayloadContext ctx, ServerPlayer sender);
}
