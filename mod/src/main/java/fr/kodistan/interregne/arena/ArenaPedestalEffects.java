package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * What a pedestal's content does to the player who passes over it (docs/oneshot/arenes-retours-2-conception.md, 7.3),
 * family by family; {@link ArenaPedestalDraw} says which content and whether it is wanted.
 */
public final class ArenaPedestalEffects
{
    static final float LIFE_SMALL_HEAL = 6;
    static final float LIFE_LARGE_HEAL = 12;
    /** Two hearts of absorption (level I) with the large shard. */
    static final int LIFE_LARGE_ABSORPTION_TICKS = 10 * 20;
    static final int RATION_SATURATION = 8;
    static final int RATION_REGENERATION_TICKS = 3 * 20;
    static final int BOOST_SPEED_TICKS = 4 * 20;
    /** Saturation from which a fed player leaves the ration on its pedestal. */
    static final float FULL_SATURATION = 10;

    public static final ResourceLocation RATION_ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_ration");
    /** The ration's item, only for the look of a Hunger pedestal: never given to a player. Set at the registration. */
    private static Item ration;

    private ArenaPedestalEffects()
    {
    }

    /** The ration's item; registered here rather than with the other pedestal items, whose class is outside this task. */
    public static Item ration()
    {
        return ration;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration
    {
        private Registration()
        {
        }

        @SubscribeEvent
        public static void onRegister(final RegisterEvent event)
        {
            event.register(Registries.ITEM, helper -> {
                ration = new Item(new Item.Properties());
                helper.register(RATION_ID, ration);
            });
        }
    }

    /** Whether the player is both fed and saturated: a ration would be spent for nothing. */
    public static boolean fullHunger(final ServerPlayer player)
    {
        final FoodData food = player.getFoodData();
        return food.getFoodLevel() >= 20 && food.getSaturationLevel() >= FULL_SATURATION;
    }

    /**
     * Gives a content to a player.
     *
     * @return whether it was taken: false when not wanted (a Life pedestal at full health, a ration to a fed player),
     *   a full bag for an item, an unknown content; the pedestal then keeps it
     */
    public static boolean apply(final ServerPlayer player, final String content)
    {
        final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
        if (family == null
          || !ArenaPedestalDraw.wanted(family, player.getHealth() >= player.getMaxHealth(), fullHunger(player)))
        {
            return false;
        }
        switch (family)
        {
            case VIE ->
            {
                final boolean large = ArenaPedestalDraw.LIFE_LARGE.equals(content);
                player.heal(large ? LIFE_LARGE_HEAL : LIFE_SMALL_HEAL);
                if (large)
                {
                    player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, LIFE_LARGE_ABSORPTION_TICKS, 0, false, true, true));
                }
                return true;
            }
            case FAIM ->
            {
                final FoodData food = player.getFoodData();
                food.setFoodLevel(20);
                food.setSaturation(Math.min(20, food.getSaturationLevel() + RATION_SATURATION));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, RATION_REGENERATION_TICKS, 0, false, true, true));
                return true;
            }
            case BOOST ->
            {
                boost(player, ArenaPedestalDraw.BOOST_LARGE.equals(content));
                return true;
            }
            case OBJET ->
            {
                return ArenaItemParts.give(player, content);
            }
            default ->
            {
                return ArenaBonuses.apply(player, content);
            }
        }
    }

    /**
     * A Boost: the running cooldowns shortened ({@code boostCooldownSmall}, half of what is left) or cleared
     * ({@code boostCooldownLarge}), and Speed I or II for 4 s. Also what a crystal on the ground gives.
     */
    public static void boost(final ServerPlayer player, final boolean large)
    {
        ArenaCooldowns.reduce(player, large ? Config.ARENA_BOOST_COOLDOWN_LARGE.get() : Config.ARENA_BOOST_COOLDOWN_SMALL.get());
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BOOST_SPEED_TICKS, large ? 1 : 0, false, true, true));
    }
}
