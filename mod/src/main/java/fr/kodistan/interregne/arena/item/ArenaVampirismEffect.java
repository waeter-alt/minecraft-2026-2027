package fr.kodistan.interregne.arena.item;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Vampirisme, the pedestals' effect whose hits heal (retours 1, point 10). The effect itself does nothing: the healing is
 * a listener of {@code ArenaItemParts}, which reads whether the hitter carries it. Its icon is
 * {@code textures/mob_effect/vampirisme.png}, drawn by the bonus HUD and the pedestal.
 */
public class ArenaVampirismEffect extends MobEffect
{
    public ArenaVampirismEffect()
    {
        super(MobEffectCategory.BENEFICIAL, 0xB0102A);
    }
}
