package fr.kodistan.interregne.mixin.combatroll;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Gate of interregne.combatroll.mixins.json: its mixins only apply when Combat Roll is loaded. The JUnit run and the
 * plain GameTest folder start without it, and a mixin on a missing class would fail there. Never reference a Combat
 * Roll type here: this class is loaded whether or not the mod is present.
 */
public final class CombatRollMixinPlugin implements IMixinConfigPlugin
{
    private boolean present;

    @Override
    public void onLoad(final String mixinPackage)
    {
        final LoadingModList mods = LoadingModList.get();
        present = mods != null && mods.getModFileById("combat_roll") != null;
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName)
    {
        return present;
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets)
    {
    }

    @Override
    public List<String> getMixins()
    {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo)
    {
    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo)
    {
    }
}
