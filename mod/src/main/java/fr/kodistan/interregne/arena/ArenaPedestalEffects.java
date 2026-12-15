package fr.kodistan.interregne.arena;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a pedestal's content does to the player who passes over it (mod/docs/arenes-retours-3/coeurs.md), family by
 * family; {@link ArenaPedestalDraw} says which content. A heart is also what a death's shard gives
 * ({@link ArenaLifeShards}).
 */
public final class ArenaPedestalEffects
{
    /** Five hearts. */
    static final float HEART_HEAL = 10;
    static final int HEART_SATURATION = 8;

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

    /** The red heart: {@value #HEART_HEAL} health, a full hunger bar, {@value #HEART_SATURATION} saturation. */
    static void heart(final ServerPlayer player)
    {
        player.heal(HEART_HEAL);
        final FoodData food = player.getFoodData();
        food.setFoodLevel(20);
        food.setSaturation(Math.min(20, food.getSaturationLevel() + HEART_SATURATION));
    }

    /** The golden heart: what eating a golden apple does, read on the apple itself, without its eating noises. */
    private static void goldenHeart(final ServerPlayer player)
    {
        final FoodProperties apple = new ItemStack(Items.GOLDEN_APPLE).getFoodProperties(player);
        if (apple == null)
        {
            return;
        }
        player.getFoodData().eat(apple);
        for (final FoodProperties.PossibleEffect possible : apple.effects())
        {
            if (player.getRandom().nextFloat() < possible.probability())
            {
                player.addEffect(possible.effect());
            }
        }
    }
}
