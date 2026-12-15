package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.arena.item.ArenaBannerItem;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * The reinforcement banner and the arena soldiers (T11, mod/docs/mode-pvp.md, 5.6): their entity types and item, the
 * soldiers' timing and side checks ({@link ArenaReinforcements}) hooked to the server tick, the session's exit and the
 * arena's closing, the banner as a rare item ({@link ArenaRewards}) and {@code /arene dev donner banniere}.
 */
public final class ArenaReinforcementParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Never saved, never summoned by command: a soldier without its banner would have no owner. */
    public static final Supplier<EntityType<ArenaSoldier>> SOLDIER = ENTITIES.register("arena_soldier",
      () -> EntityType.Builder.<ArenaSoldier>of(ArenaSoldier::new, MobCategory.MISC)
             .sized(0.6F, 1.95F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .build("arena_soldier"));

    public static final Supplier<EntityType<ArenaArcher>> ARCHER = ENTITIES.register("arena_archer",
      () -> EntityType.Builder.<ArenaArcher>of(ArenaArcher::new, MobCategory.MISC)
             .sized(0.6F, 1.95F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .build("arena_archer"));

    public static final Supplier<EntityType<ArenaBannerEntity>> BANNER = ENTITIES.register("arena_banner",
      () -> EntityType.Builder.<ArenaBannerEntity>of(ArenaBannerEntity::new, MobCategory.MISC)
             .sized(0.6F, 2.5F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_banner"));

    public static final Supplier<Item> BANNER_ITEM = ITEMS.register("arena_banner",
      () -> new ArenaBannerItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    private ArenaReinforcementParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, event -> {
            event.put(SOLDIER.get(), ArenaSoldier.attributes().build());
            event.put(ARCHER.get(), ArenaArcher.attributes().build());
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaReinforcements.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaReinforcements.clear());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, LivingIncomingDamageEvent.class, ArenaReinforcements::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, LivingIncomingDamageEvent.class, ArenaReinforcements::onIncomingDamageWhileOwnerDead);

        ArenaSessions.addExitHook(ArenaReinforcements::dismiss);
        ArenaRuntime.addCloseHook(ArenaReinforcements::removeAll);
        ArenaRewards.register("banniere", () -> new ItemStack(BANNER_ITEM.get()));
        // Keyed apart from the bat's « donner batte »: Brigadier merges the two « donner » literals into one node
        ArenaCommands.addDev("donner banniere", () -> Commands.literal("donner").then(Commands.literal("banniere").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "bannière de renforts donnée à " + player.getGameProfile().getName());
            final ItemStack banner = ArenaRewards.get("banniere");
            final Component name = banner.getHoverName();
            if (!player.getInventory().add(banner))
            {
                player.drop(banner, false);
            }
            context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.given", name), false);
            return 1;
        })));
    }
}
