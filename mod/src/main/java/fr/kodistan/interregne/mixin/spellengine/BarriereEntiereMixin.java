package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.rpg.sorts.PartieDome;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.PartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The barrier stops what comes from every side, wherever it is put: see {@link PartieDome}. */
@Mixin(targets = "net.paladins.entity.BarrierEntity", remap = false)
public abstract class BarriereEntiereMixin extends Entity
{
    @Unique
    private PartieDome[] interregne$parties;

    private BarriereEntiereMixin(final EntityType<?> type, final Level level)
    {
        super(type, level);
    }

    @Override
    public boolean isMultipartEntity()
    {
        return true;
    }

    // Made when first asked, as the barrier enters the world: it has its final number by then, on both sides
    @Override
    public PartEntity<?>[] getParts()
    {
        if (interregne$parties == null)
        {
            interregne$parties = new PartieDome[] {new PartieDome(this)};
        }
        return interregne$parties;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void interregne$suivre(final CallbackInfo ci)
    {
        ((PartieDome) getParts()[0]).suivre();
    }
}
