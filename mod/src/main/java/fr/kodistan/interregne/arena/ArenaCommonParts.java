package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaLifeShard;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.arena.gimmick.ArenaFrenzy;
import fr.kodistan.interregne.network.ArenaHitPayload;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Registration of the common items (mod/docs/arenes-gameplay.md, 5): arena equipment, bounty, series rewards, the
 * hearts (those of the dead and the models of the pedestals'), hit marker, Frenzy. Its DeferredRegisters and its hooks into the shared points, called once from
 * {@link ArenaRegistries}; the dev commands {@code /arene dev prime}, {@code serie <n>}, {@code eclat}.
 */
public final class ArenaCommonParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Never saved: an unloaded shard is gone. */
    public static final Supplier<EntityType<ArenaLifeShard>> LIFE_SHARD = ENTITIES.register("arena_life_shard",
      () -> EntityType.Builder.<ArenaLifeShard>of(ArenaLifeShard::new, MobCategory.MISC)
             .sized(0.5F, 0.5F)
             .clientTrackingRange(8)
             .updateInterval(10)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_life_shard"));

    /** Only for the look of the hearts and the leader's crown: never given to a player. */
    public static final DeferredItem<Item> HEART_ITEM = ITEMS.registerSimpleItem("arena_heart");
    public static final DeferredItem<Item> GOLDEN_HEART_ITEM = ITEMS.registerSimpleItem("arena_heart_gold");
    public static final DeferredItem<Item> CROWN_ITEM = ITEMS.registerSimpleItem("arena_crown");

    /** Where the hit markers go: the player's client, or a GameTest's list. */
    private static volatile BiConsumer<ServerPlayer, ArenaHitPayload> hitSink = (player, payload) -> PacketDistributor.sendToPlayer(player, payload);
    /** The tick of each player's last critical blow, to tell a critical hit marker from a normal one. */
    private static final Map<UUID, Integer> CRITICAL = new ConcurrentHashMap<>();

    private ArenaCommonParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);

        ArenaEquipment.register();
        ArenaBounty.register();
        ArenaStreakRewards.register();
        ArenaLifeShards.register();
        ArenaFrenzy.register();
        ArenaFaim.register();

        // The hit marker: a blow that really landed (one the arena cancels never gets here), then the « ding » of a kill
        NeoForge.EVENT_BUS.addListener(CriticalHitEvent.class, event -> {
            if (event.isCriticalHit() && event.getEntity() instanceof ServerPlayer player)
            {
                CRITICAL.put(player.getUUID(), player.server.getTickCount());
            }
        });
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, ArenaCommonParts::onDamage);
        ArenaScoring.addKillListener((victim, killer, result) -> {
            if (killer != null && killer != victim)
            {
                hit(killer, ArenaHitPayload.Kind.KILL, 0);
            }
        });
        ArenaSessions.addExitHook(player -> CRITICAL.remove(player.getUUID()));

        ArenaCommands.addDev("prime", () -> Commands.literal("prime").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "prime sur " + player.getGameProfile().getName());
            if (!ArenaBounty.force(player))
            {
                context.getSource().sendFailure(Component.literal("Pas de prime sur un joueur mort"));
                return 0;
            }
            context.getSource().sendSuccess(() -> Component.literal("Prime posée"), false);
            return 1;
        }));
        ArenaCommands.addDev("serie", () -> Commands.literal("serie")
          .then(Commands.argument("n", IntegerArgumentType.integer(1, 100)).executes(context -> {
              final ServerPlayer player = ArenaCommands.devPlayer(context);
              if (player == null)
              {
                  return 0;
              }
              final int n = IntegerArgumentType.getInteger(context, "n");
              ArenaCommands.devLog(context.getSource(), "récompense de série " + n + " pour " + player.getGameProfile().getName());
              final String reward = ArenaStreakRewards.reward(player, n);
              if (reward == null)
              {
                  context.getSource().sendFailure(Component.literal("Aucune récompense pour une série de " + n + " (streakRewards)"));
                  return 0;
              }
              context.getSource().sendSuccess(() -> Component.literal("Récompense de série : " + reward), false);
              return 1;
          })));
        ArenaCommands.addDev("eclat", () -> Commands.literal("eclat").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "éclat de vie devant " + player.getGameProfile().getName());
            final Vec3 look = player.getLookAngle();
            final Vec3 at = player.position().add(look.x * 3, 0, look.z * 3);
            if (ArenaLifeShards.drop(player.serverLevel(), at) == null)
            {
                context.getSource().sendFailure(Component.literal("Éclat de vie impossible ici"));
                return 0;
            }
            context.getSource().sendSuccess(() -> Component.literal("Éclat de vie posé"), false);
            return 1;
        }));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hit marker

    private static void onDamage(final LivingDamageEvent.Post event)
    {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker) || event.getNewDamage() <= 0 || !ArenaSessions.inGame(attacker))
        {
            return;
        }
        final LivingEntity victim = event.getEntity();
        if (victim == attacker)
        {
            return;
        }
        final boolean player = victim instanceof ServerPlayer target && ArenaSessions.inGame(target);
        if (!player && !(victim instanceof ArenaSoldier))
        {
            return;
        }
        if (victim.isDeadOrDying())
        {
            // A player's kill gets its « ding » from the score (the credited killer); a soldier's from here
            if (!player)
            {
                hit(attacker, ArenaHitPayload.Kind.KILL, event.getNewDamage());
            }
            return;
        }
        final Integer critical = CRITICAL.get(attacker.getUUID());
        final boolean crit = critical != null && critical == attacker.server.getTickCount() && event.getSource().getDirectEntity() == attacker;
        hit(attacker, crit ? ArenaHitPayload.Kind.CRITICAL : ArenaHitPayload.Kind.NORMAL, event.getNewDamage());
    }

    static void hit(final ServerPlayer attacker, final ArenaHitPayload.Kind kind, final float amount)
    {
        hitSink.accept(attacker, new ArenaHitPayload(kind, amount));
    }

    /** For the GameTests: the hit markers go to {@code sink} instead of the clients, until {@link #resetHitsForTest}. */
    public static void hitsForTest(final BiConsumer<ServerPlayer, ArenaHitPayload> sink)
    {
        hitSink = sink;
    }

    public static void resetHitsForTest()
    {
        hitSink = (player, payload) -> PacketDistributor.sendToPlayer(player, payload);
    }
}
