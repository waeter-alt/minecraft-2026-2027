package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.Arenas;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/**
 * Registration of what the gimmick of Ténèbres adds: the Flame (the relic's look, never given to a player), the noise
 * of a blow or a shot (the moves are read by the gimmick's tick), and who carries the Flame in each player's state, for
 * the client's light around them. Called once from {@code ArenaRegistries}.
 */
public final class TenebresParts
{
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredItem<Item> FLAME_ITEM = ITEMS.registerSimpleItem("arena_flame");

    private TenebresParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                heard(player, TenebresGimmick.Noise.BLOW);
            }
        });
        NeoForge.EVENT_BUS.addListener(ArrowLooseEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                heard(player, TenebresGimmick.Noise.SHOT);
            }
        });
        // The kits' spells (Spell Engine) fire neither event above: any hurt a player deals gives them away, so a
        // caster in the dark is heard like an archer. A hurt the arena cancels (safe zone, ally) never gets here.
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            final TenebresGimmick.Noise noise = noiseOf(event.getSource(), event.getEntity());
            if (noise != null && event.getSource().getEntity() instanceof ServerPlayer player)
            {
                heard(player, noise);
            }
        });
        ArenaEvents.addStateProvider((player, builder) -> {
            if (ArenaEvents.gimmick() != TenebresGimmick.INSTANCE || !(player.level() instanceof ServerLevel level))
            {
                return;
            }
            final ServerPlayer carrier = TenebresGimmick.flameCarrier(level);
            if (carrier != null)
            {
                builder.extra.putUUID(TenebresGimmick.EXTRA_CARRIER, carrier.getUUID());
            }
        });
    }

    /**
     * The noise a hurt makes for the player who dealt it: a blow when they hit with their own hand, a shot otherwise
     * (projectile, spell); null when no other player's hand is behind it.
     */
    @Nullable
    public static TenebresGimmick.Noise noiseOf(final DamageSource source, final LivingEntity victim)
    {
        final Entity attacker = source.getEntity();
        if (!(attacker instanceof ServerPlayer) || attacker == victim || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
        {
            return null;
        }
        return source.getDirectEntity() == attacker && source.is(DamageTypes.PLAYER_ATTACK) ? TenebresGimmick.Noise.BLOW : TenebresGimmick.Noise.SHOT;
    }

    /** A blow or a shot in the open Ténèbres: heard like a move, and never muffled. */
    private static void heard(final ServerPlayer player, final TenebresGimmick.Noise noise)
    {
        if (ArenaEvents.gimmick() != TenebresGimmick.INSTANCE)
        {
            return;
        }
        final ArenaDefinition arena = open(player);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        if (level != null && player.level() == level)
        {
            TenebresGimmick.INSTANCE.noise(level, arena, ArenaLayouts.get(arena), player, noise);
        }
    }

    @Nullable
    private static ArenaDefinition open(final ServerPlayer player)
    {
        final String id = ArenaRuntime.open();
        return id != null && id.equals(ArenaSessions.arenaOf(player)) ? Arenas.get(id) : null;
    }
}
