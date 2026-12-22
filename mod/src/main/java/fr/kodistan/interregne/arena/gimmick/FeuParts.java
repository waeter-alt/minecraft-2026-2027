package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDamageRules;
import fr.kodistan.interregne.arena.ArenaHud;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaLavaBomb;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Registration of what the gimmick of Le Feu adds, called once from {@code ArenaRegistries}: the lava bomb (entity, and
 * the item it is drawn with), the effect {@code forge_ardente} of the Forge's camp, the damage rules (lava that throws
 * back instead of burning, the Molten blade's extra damage, no fire at all for the Forge's camp), the HUD's line of the
 * Forge, the chimneys' mouths sent to the client, the Forge's capture listener and the hooks that take the Molten blade away at a death or an exit. Its
 * {@code /arene dev} triggers go through {@code /arene dev gimmick bombe|montee|descente|fusion|crue50}
 * ({@link FeuGimmick#devTrigger}).
 */
public final class FeuParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, InterregneMod.MODID);

    /**
     * The Forge ardente: the flag the client and the server share (effects are synced to their player), read by
     * ArenaLavaWalkMixin to stand on lava. It does nothing by itself; {@link FeuGimmick} gives it for exactly the time
     * left of the Molten blade and takes it away at its end.
     */
    public static final DeferredHolder<MobEffect, MobEffect> FORGE_ARDENTE = EFFECTS.register("forge_ardente",
      () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFF6A1A)
      {
      });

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

    /**
     * The registry's own holder of the effect, the one the effect maps of both sides hold as key: the DeferredHolder
     * does not hash like it, so a lookup with it misses on the client.
     */
    public static Holder<MobEffect> forgeArdente()
    {
        return FORGE_ARDENTE.getDelegate();
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        ArenaDamageRules.addCancel(FeuGimmick::cancelsLava);
        ArenaDamageRules.addCancel(FeuGimmick::cancelsForgeFire);
        ArenaHud.addProvider(FeuGimmick::fillHud);
        ArenaEvents.addStateProvider(FeuGimmick::fillState);
        ArenaDamageRules.addScale(FeuGimmick::moltenFactor);
        ArenaObjectives.addCaptureListener(FeuGimmick::onCapture);
        ArenaSessions.addDeathHook(FeuGimmick.INSTANCE::forget);
        ArenaSessions.addExitHook(FeuGimmick.INSTANCE::forget);
    }
}
