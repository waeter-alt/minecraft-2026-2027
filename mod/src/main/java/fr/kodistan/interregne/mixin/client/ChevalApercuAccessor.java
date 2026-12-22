package fr.kodistan.interregne.mixin.client;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * What a horse drawn in a window, never ticked, needs set by hand: its saddle flag and how far it rears.
 */
@Mixin(AbstractHorse.class)
public interface ChevalApercuAccessor
{
    @Invoker("setFlag")
    void interregne$drapeau(int drapeau, boolean leve);

    @Accessor("standAnim")
    void interregne$cabre(float part);

    @Accessor("standAnimO")
    void interregne$cabreAvant(float part);
}
