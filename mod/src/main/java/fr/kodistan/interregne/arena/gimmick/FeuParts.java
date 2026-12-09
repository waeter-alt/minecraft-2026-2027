package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDamageRules;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaLavaBomb;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Registration of what the gimmick of Le Feu adds, called once from {@code ArenaRegistries}: the lava bomb (entity, and
 * the item it is drawn with), the damage rules (lava that throws back instead of burning, the Molten blade's extra
 * damage), the Forge's capture listener and the hooks that take the Molten blade away at a death or an exit. Its
 * {@code /arene dev} triggers go through {@code /arene dev gimmick bombe|montee|descente|fusion}
 * ({@link FeuGimmick#devTrigger}).
 */
public final class FeuParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Never saved: an unloaded bomb is gone. Moved by the server every tick, so it is sent every tick. */
    public static final Supplier<EntityType<ArenaLavaBomb>> LAVA_BOMB = ENTITIES.register("arena_lava_bomb",
      () -> EntityType.Builder.<ArenaLavaBomb>of(ArenaLavaBomb::new, MobCategory.MISC)
             .sized(0.8F, 0.8F)
             .clientTrackingRange(10)
             .updateInterval(1)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_lava_bomb"));

    /** Only for the look of the bomb: never given to a player. */
    public static final DeferredItem<Item> LAVA_BOMB_ITEM = ITEMS.registerSimpleItem("arena_lava_bomb");

    private FeuParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        ArenaDamageRules.addCancel(FeuGimmick::cancelsLava);
        ArenaDamageRules.addScale(FeuGimmick::moltenFactor);
        ArenaObjectives.addCaptureListener(FeuGimmick::onCapture);
        ArenaSessions.addDeathHook(FeuGimmick.INSTANCE::forget);
        ArenaSessions.addExitHook(FeuGimmick.INSTANCE::forget);
    }
}
