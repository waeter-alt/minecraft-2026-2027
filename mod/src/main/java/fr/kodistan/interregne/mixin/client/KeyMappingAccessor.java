package fr.kodistan.interregne.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** So the pack's key rules are what "reset" in the controls screen gives back. */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor
{
    @Mutable
    @Accessor("defaultKey")
    void interregne$setDefaultKey(InputConstants.Key key);
}
