package fr.kodistan.interregne.mixin.spellengine;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Gate of interregne.spellengine.mixins.json: its mixins only apply when Spell Engine is loaded. The JUnit run and the
 * plain GameTest folder start without it, and a mixin on a missing class would fail there. Never reference a Spell
 * Engine type here: this class is loaded whether or not the mod is present.
 */
public final class SpellEngineMixinPlugin implements IMixinConfigPlugin
{
    private boolean present;
    /** Priests and Paladins, of the same family: one of the mixins is on its barrier. */
    private boolean paladins;

    @Override
    public void onLoad(final String mixinPackage)
    {
        final LoadingModList mods = LoadingModList.get();
        present = mods != null && mods.getModFileById("spell_engine") != null;
        paladins = present && mods.getModFileById("paladins") != null;
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName)
    {
        return targetClassName.startsWith("net.paladins.") ? paladins : present;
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
