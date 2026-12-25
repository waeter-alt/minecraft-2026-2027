package fr.kodistan.interregne.pvp;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaCurios;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.economy.CoinItem;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.Montures;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Death in La Couronne Vacante: players keep armor, hotbar and inventory, but backpacks always fall with their contents,
 * and so does every Couronne carried, whatever the cause of the death: anyone may pick them up. In the void or in lava the
 * coins are destroyed at once instead of falling. Where nothing is lost ({@link SansPerte}: the dungeons), the player
 * keeps everything, worn accessories and experience included.
 * <p>
 * Kept items are lifted out of the inventory just before vanilla drops it, stashed in the dead player's
 * persistent data (so a logout on the death screen loses nothing), then put back in the same slots on respawn.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DeathRule
{
    public static final TagKey<Item> DROPS_ON_DEATH = ItemTags.create(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "drops_on_death"));

    private static final String STASH = "interregne_death_stash";
    /** Where nothing is lost: what the player wore in the Curios and Accessories slots, with STASH's fate. */
    private static final String STASH_CURIOS      = "interregne_death_curios";
    private static final String STASH_ACCESSORIES = "interregne_death_accessories";
    /** Set on a player who died where nothing is lost: the experience stays too. */
    private static final String KEEPS_XP = "interregne_death_keeps_xp";

    /**
     * Death summaries waiting for their player to respawn.
     */
    private static final Map<UUID, Component> SUMMARIES = new HashMap<>();

    private DeathRule()
    {
    }

    /**
     * Lowest priority: runs once nothing else will cancel the death (totems, other mods).
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(final LivingDeathEvent event)
    {
        // In a game of the arena death is cancelled, and a real one that gets through ends the game, which gives everything back
        if (!(event.getEntity() instanceof ServerPlayer player) || !Config.DEATH_RULE.get()
              || ArenaDimensions.isArena(player.level()) && ArenaSessions.inGame(player))
        {
            return;
        }
        final boolean sansPerte = SansPerte.est(player.level());
        final ServerPlayer killer = killerOf(player, event.getSource());
        final boolean coinsLost = !sansPerte && Config.COINS_DROP.get();
        final String destroyed = coinsLost ? destroyedBy(player, event.getSource()) : null;
        // With keepInventory on, vanilla drops nothing: drop the lost items ourselves
        final boolean keepInventory = player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);

        final Inventory inventory = player.getInventory();
        final ListTag stash = new ListTag();
        final List<String> backpacks = new ArrayList<>();
        long coins = loose(player, player.containerMenu.getCarried(), player.containerMenu::setCarried, destroyed != null);
        final CraftingContainer craft = player.inventoryMenu.getCraftSlots();
        for (int i = 0; i < craft.getContainerSize(); i++)
        {
            final int slot = i;
            coins += loose(player, craft.getItem(i), stack -> craft.setItem(slot, stack), destroyed != null);
        }
        int kept = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            final ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty())
            {
                continue;
            }
            final boolean backpack = !sansPerte && stack.is(DROPS_ON_DEATH);
            if (backpack || coinsLost && stack.getItem() instanceof CoinItem)
            {
                if (backpack)
                {
                    backpacks.add(stack.getHoverName().getString() + (stack.getCount() > 1 ? " ×" + stack.getCount() : ""));
                }
                else
                {
                    coins += Wallet.value(stack);
                    if (destroyed != null)
                    {
                        inventory.setItem(slot, ItemStack.EMPTY);
                        continue;
                    }
                }
                if (keepInventory)
                {
                    inventory.setItem(slot, ItemStack.EMPTY);
                    player.drop(stack, true, false);
                }
                continue;
            }
            if (!keepInventory && !sansPerte && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
            {
                // Curse of Vanishing: vanilla destroys it as usual
                continue;
            }
            final CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
            entry.put("Item", stack.save(player.registryAccess()));
            stash.add(entry);
            inventory.setItem(slot, ItemStack.EMPTY);
            kept++;
        }
        if (!stash.isEmpty())
        {
            player.getPersistentData().put(STASH, stash);
        }
        if (sansPerte)
        {
            player.getPersistentData().putBoolean(KEEPS_XP, true);
            stashWorn(player);
        }

        SUMMARIES.put(player.getUUID(), summary(player, killer, kept, backpacks, coins, destroyed, !keepInventory && !sansPerte));
    }

    /**
     * An item on the cursor or in the crafting grid, which vanilla throws to the ground when it closes the screen of a dead
     * player: back in the inventory, where the rule handles it. Coins to destroy go at once, full inventory or not.
     *
     * @return the value of the coins destroyed
     */
    private static long loose(final ServerPlayer player, final ItemStack stack, final Consumer<ItemStack> slot, final boolean destroyCoins)
    {
        if (stack.isEmpty())
        {
            return 0;
        }
        if (destroyCoins && stack.getItem() instanceof CoinItem)
        {
            final long value = Wallet.value(stack);
            slot.accept(ItemStack.EMPTY);
            return value;
        }
        player.getInventory().add(stack);
        slot.accept(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return 0;
    }

    /** The Curios and Accessories slots, which their mods would empty on the ground. */
    private static void stashWorn(final ServerPlayer player)
    {
        try
        {
            final ListTag curios = ArenaCurios.save(player);
            final ListTag accessories = ArenaAccessories.save(player);
            player.getPersistentData().put(STASH_CURIOS, curios);
            player.getPersistentData().put(STASH_ACCESSORIES, accessories);
            ArenaCurios.clear(player);
            ArenaAccessories.clear(player);
        }
        catch (final IllegalStateException e)
        {
            InterregneMod.LOGGER.error("Mort sans perte : accessoires de {} non mis à l'abri", player.getGameProfile().getName(), e);
        }
    }

    private static void restoreWorn(final ServerPlayer player)
    {
        final CompoundTag data = player.getPersistentData();
        final List<ItemStack> leftover = new ArrayList<>();
        if (data.contains(STASH_CURIOS))
        {
            final ListTag saved = data.getList(STASH_CURIOS, Tag.TAG_COMPOUND);
            data.remove(STASH_CURIOS);
            leftover.addAll(ArenaCurios.restore(player, saved));
        }
        if (data.contains(STASH_ACCESSORIES))
        {
            final ListTag saved = data.getList(STASH_ACCESSORIES, Tag.TAG_COMPOUND);
            data.remove(STASH_ACCESSORIES);
            leftover.addAll(ArenaAccessories.restore(player, saved));
        }
        for (final ItemStack stack : leftover)
        {
            if (!player.getInventory().add(stack))
            {
                player.drop(stack, false);
            }
        }
    }

    @SubscribeEvent
    public static void onExperience(final LivingExperienceDropEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && player.getPersistentData().getBoolean(KEEPS_XP))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClone(final PlayerEvent.Clone event)
    {
        if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player)
        {
            restore(event.getOriginal(), player, false);
            final CompoundTag from = event.getOriginal().getPersistentData();
            for (final String key : List.of(STASH_CURIOS, STASH_ACCESSORIES))
            {
                // Put back once the mods of these slots have set up the new player (onRespawn)
                if (from.contains(key))
                {
                    player.getPersistentData().put(key, from.get(key));
                }
            }
            if (from.getBoolean(KEEPS_XP))
            {
                player.experienceLevel = event.getOriginal().experienceLevel;
                player.experienceProgress = event.getOriginal().experienceProgress;
                player.totalExperience = event.getOriginal().totalExperience;
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            restoreWorn(player);
        }
        final Component summary = SUMMARIES.remove(event.getEntity().getUUID());
        if (summary != null)
        {
            final Component cheval = event.getEntity() instanceof ServerPlayer player ? Montures.apresLaMort(player) : null;
            event.getEntity().sendSystemMessage(cheval == null ? summary : summary.copy().append(
              Component.literal("\n  ").append(cheval).withStyle(style -> style.withBold(false).withColor(ChatFormatting.GREEN))));
        }
    }

    /**
     * Safety net: a stash left on a living player (death cancelled after us, inventory full on respawn) is given back.
     */
    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0 && !player.isDeadOrDying())
        {
            restore(player, player, true);
            restoreWorn(player);
            player.getPersistentData().remove(KEEPS_XP);
        }
    }

    /**
     * Put the stashed items back in their slots.
     *
     * @param drop whether items that no longer fit are dropped at the player's feet, else they stay stashed for later.
     */
    private static void restore(final Player from, final ServerPlayer to, final boolean drop)
    {
        final CompoundTag data = from.getPersistentData();
        if (!data.contains(STASH, Tag.TAG_LIST))
        {
            return;
        }
        final ListTag stash = data.getList(STASH, Tag.TAG_COMPOUND);
        data.remove(STASH);
        final Inventory inventory = to.getInventory();
        final ListTag leftover = new ListTag();
        for (int i = 0; i < stash.size(); i++)
        {
            final CompoundTag entry = stash.getCompound(i);
            final int slot = entry.getInt("Slot");
            final ItemStack stack = ItemStack.parseOptional(to.registryAccess(), entry.getCompound("Item"));
            if (stack.isEmpty())
            {
                continue;
            }
            if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty())
            {
                inventory.setItem(slot, stack);
            }
            else if (!inventory.add(stack))
            {
                if (drop)
                {
                    to.drop(stack, false);
                }
                else
                {
                    entry.put("Item", stack.save(to.registryAccess()));
                    leftover.add(entry);
                }
            }
        }
        if (!leftover.isEmpty())
        {
            to.getPersistentData().put(STASH, leftover);
        }
    }

    /**
     * The player behind this death, directly or through a projectile, or the last player who hurt the victim
     * (knocked into lava, off a cliff).
     */
    @Nullable
    private static ServerPlayer killerOf(final ServerPlayer victim, final DamageSource source)
    {
        if (source.getEntity() instanceof ServerPlayer killer && killer != victim)
        {
            return killer;
        }
        final LivingEntity credit = victim.getKillCredit();
        return credit instanceof ServerPlayer killer && killer != victim ? killer : null;
    }

    /**
     * What destroys the gold of this death, in the words of the summary; null where it falls to the ground.
     */
    @Nullable
    private static String destroyedBy(final ServerPlayer player, final DamageSource source)
    {
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || player.getY() < player.level().getMinBuildHeight())
        {
            return "dans le vide";
        }
        return source.is(DamageTypes.LAVA) || player.level().getFluidState(player.blockPosition()).is(FluidTags.LAVA) ? "par la lave" : null;
    }

    private static Component summary(final ServerPlayer player, @Nullable final ServerPlayer killer, final int kept, final List<String> backpacks,
      final long coins, @Nullable final String destroyed, final boolean xpPerdue)
    {
        final MutableComponent text = Component.literal("☠ Bilan de ta mort" + (killer == null ? "" : " (tué par " + killer.getGameProfile().getName() + ")"))
                                        .withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD);
        text.append(line("Conservé : armure, barre d'action et inventaire (" + kept + (kept > 1 ? " piles)" : " pile)"), ChatFormatting.GREEN));
        boolean lost = false;
        for (final String backpack : backpacks)
        {
            text.append(line("Perdu : " + backpack + " — tombé au sol avec son contenu", ChatFormatting.RED));
            lost = true;
        }
        if (coins > 0)
        {
            text.append(line("Perdu : " + (destroyed == null ? Wallet.couronnes(coins, "tombée") + " au sol, là où tu es mort"
              : Wallet.couronnes(coins, "détruite") + " " + destroyed), ChatFormatting.RED));
            lost = true;
        }
        if (xpPerdue && player.experienceLevel > 0)
        {
            text.append(line("Perdu : " + player.experienceLevel + (player.experienceLevel > 1 ? " niveaux" : " niveau") + " d'expérience", ChatFormatting.RED));
            lost = true;
        }
        if (!lost)
        {
            text.append(line("Rien d'autre n'a été perdu.", ChatFormatting.GREEN));
        }
        return text;
    }

    private static Component line(final String content, final ChatFormatting color)
    {
        return Component.literal("\n  " + content).withStyle(style -> style.withBold(false).withColor(color));
    }
}
