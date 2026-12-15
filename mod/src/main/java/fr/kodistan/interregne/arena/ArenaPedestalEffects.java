package fr.kodistan.interregne.arena;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodData;

/**
 * What a pedestal's content does to the player who passes over it (mod/docs/arenes-retours-3/coeurs.md), family by
 * family; {@link ArenaPedestalDraw} says which content. A heart is also what a death's shard gives
 * ({@link ArenaLifeShards}).
 */
public final class ArenaPedestalEffects
{
    static final float HEART_HEAL = 6;
    static final int HEART_SATURATION = 8;
    static final int HEART_REGENERATION_TICKS = 3 * 20;
    static final float GOLDEN_HEART_HEAL = 12;
    /** Two hearts of absorption (level I). */
    static final int GOLDEN_HEART_ABSORPTION_TICKS = 10 * 20;
    static final int SPEED_TICKS = 4 * 20;
    /** Share of the running cooldowns each heart takes off. */
    static final double HEART_COOLDOWN = 0.5;
    static final double GOLDEN_HEART_COOLDOWN = 1.0;

    private ArenaPedestalEffects()
    {
    }

    /**
     * Gives a content to a player. A heart is taken even by a player at full health and fed.
     *
     * @return whether it was taken: false for a full bag (an item), a bonus refused, an unknown content; the pedestal
     *   then keeps it
     */
    public static boolean apply(final ServerPlayer player, final String content)
    {
        final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
        if (family == null)
        {
            return false;
        }
        return switch (family)
        {
            case COEUR ->
            {
                if (ArenaPedestalDraw.GOLDEN_HEART.equals(content))
                {
                    goldenHeart(player);
                }
                else
                {
                    heart(player);
                }
                yield true;
            }
            case OBJET -> ArenaItemParts.give(player, content);
            case BONUS, GRAND_BONUS -> ArenaBonuses.apply(player, content);
        };
    }

    /**
     * The red heart: {@value #HEART_HEAL} health, a full hunger bar, {@value #HEART_SATURATION} saturation, a short
     * regeneration, the running cooldowns halved and Speed I.
     */
    static void heart(final ServerPlayer player)
    {
        player.heal(HEART_HEAL);
        final FoodData food = player.getFoodData();
        food.setFoodLevel(20);
        food.setSaturation(Math.min(20, food.getSaturationLevel() + HEART_SATURATION));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, HEART_REGENERATION_TICKS, 0, false, true, true));
        boost(player, HEART_COOLDOWN, 0);
    }

    /** The golden heart: {@value #GOLDEN_HEART_HEAL} health, absorption, the cooldowns cleared and Speed II. */
    private static void goldenHeart(final ServerPlayer player)
    {
        player.heal(GOLDEN_HEART_HEAL);
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, GOLDEN_HEART_ABSORPTION_TICKS, 0, false, true, true));
        boost(player, GOLDEN_HEART_COOLDOWN, 1);
    }

    private static void boost(final ServerPlayer player, final double cooldown, final int speed)
    {
        ArenaCooldowns.reduce(player, cooldown);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_TICKS, speed, false, true, true));
    }
}
