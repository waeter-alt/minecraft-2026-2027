package fr.kodistan.interregne.rpg.liaison;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.event.SpellBindingEvents;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.api.tags.SpellEngineItemTags;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server side of the Spell Binding Table (docs/rpg-liaison.md, « Prix »): the purse is checked before Spell Engine
 * binds (SpellBindingClickMixin, {@link #avantClic}), and the price is paid once the spell is really bound
 * ({@link SpellBindingEvents#SPELL_BOUND}). Only wired when Spell Engine is loaded (RpgCompat).
 * <p>
 * The decision taken at the click is kept per player, because the bound event does not say whether a scroll was used,
 * and the scroll is already consumed by then. Creative players never pay: Spell Engine already waives every
 * requirement for them, and that exemption stays.
 */
public final class LiaisonServeur
{
    /**
     * What the click check decided, read back by the bound event.
     *
     * @param containerId the Spell Binding menu it was taken in, to forget it when that menu closes
     * @param parchemin   one copy of the scroll the binding consumes, empty without one: given back if payment fails
     */
    record Decision(int containerId, ResourceLocation spellId, long prix, ItemStack parchemin)
    {
    }

    private static final Map<UUID, Decision> EN_ATTENTE = new ConcurrentHashMap<>();

    /**
     * The last spell each player bound, and the server tick it was bound at. A click sent twice (a double click, or
     * the second click leaving before the client heard of the first) reaches Spell Engine with the spell already
     * bound, which it unbinds, for free and giving nothing back: the price was paid for nothing (SAB-C01). The client
     * asks before a real unbinding, so an unbinding of the spell just bound, this soon, is always that echo.
     */
    record Lien(ResourceLocation spellId, int tick)
    {
    }

    private static final Map<UUID, Lien> DERNIER_LIEN = new ConcurrentHashMap<>();

    /** Ticks after a binding during which unbinding that spell is refused (1 s). */
    static final int ECHO_TICKS = 20;

    private LiaisonServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
        SpellBindingEvents.SPELL_BOUND.register(LiaisonServeur::lie);
        NeoForge.EVENT_BUS.addListener(PlayerContainerEvent.Close.class, event -> {
            final Decision decision = EN_ATTENTE.get(event.getEntity().getUUID());
            if (decision != null && decision.containerId() == event.getContainer().containerId)
            {
                EN_ATTENTE.remove(event.getEntity().getUUID());
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            EN_ATTENTE.remove(event.getEntity().getUUID());
            DERNIER_LIEN.remove(event.getEntity().getUUID());
        });
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
    }

    /**
     * Head of SpellBindingScreenHandler.clickMenuButton, on the server. Recomputes the offer the way Spell Engine does;
     * for a binding Spell Engine will apply, refuses it if the purse is short, otherwise remembers the price. Anything
     * else (unbinding, which stays free, a full weapon, a tier conflict, an unknown button) is left to Spell Engine.
     *
     * @return false to refuse the click
     */
    public static boolean avantClic(final SpellBindingScreenHandler menu, final ServerPlayer player, final int bouton)
    {
        EN_ATTENTE.remove(player.getUUID());
        if (bouton < 0 || bouton >= SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT || menu.getMode() != SpellBinding.Mode.SPELL)
        {
            return true;
        }
        final Optional<Holder.Reference<Spell>> sort = SpellRegistry.from(player.level()).getHolder(menu.spellId[bouton]);
        if (sort.isEmpty())
        {
            return true;
        }
        final ResourceLocation spellId = sort.get().key().location();
        final ItemStack arme = menu.getSlot(0).getItem();
        final ItemStack consommable = menu.getSlot(1).getItem();
        final SpellBinding.State etat = SpellBinding.State.of(player.level(), spellId, arme, 0, 0, 0);
        if (etat.state == SpellBinding.State.ApplyState.ALREADY_APPLIED && menu.allowUnbinding() && echo(player, spellId))
        {
            return false;
        }
        if (etat.state != SpellBinding.State.ApplyState.APPLICABLE || player.isCreative())
        {
            return true;
        }
        final long prix = CoutLiaison.prix(sort.get().value().tier);
        final long bourse = Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
        if (bourse < prix)
        {
            player.displayClientMessage(Component.literal("Il manque " + Wallet.couronnes(prix - bourse, null)), true);
            return false;
        }
        // Same test as Spell Engine's own when it consumes the scroll
        final ItemStack parchemin = consommable.is(SpellEngineItemTags.SPELL_BOOK_MERGEABLE) ? consommable.copyWithCount(1) : ItemStack.EMPTY;
        EN_ATTENTE.put(player.getUUID(), new Decision(menu.containerId, spellId, prix, parchemin));
        return true;
    }

    /** Whether unbinding this spell now would be the echo of the click that just bound it. */
    private static boolean echo(final ServerPlayer player, final ResourceLocation spellId)
    {
        final Lien lien = DERNIER_LIEN.get(player.getUUID());
        if (lien == null || !lien.spellId().equals(spellId))
        {
            return false;
        }
        // Negative after a restart of the server in the same game (solo): its tick count starts again from 0
        final int depuis = player.server.getTickCount() - lien.tick();
        return depuis >= 0 && depuis < ECHO_TICKS;
    }

    private static void lie(final SpellBindingEvents.SpellBound.Args args)
    {
        if (!(args.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Decision decision = EN_ATTENTE.remove(player.getUUID());
        final ResourceLocation spellId = args.spell().unwrapKey().map(ResourceKey::location).orElse(null);
        if (spellId != null)
        {
            DERNIER_LIEN.put(player.getUUID(), new Lien(spellId, player.server.getTickCount()));
        }
        if (decision == null || player.isCreative())
        {
            return;
        }
        if (!decision.spellId().equals(spellId))
        {
            InterregneMod.LOGGER.warn("Liaison de {} par {} sans décision de prix correspondante ({} attendu) : non facturée", spellId, player.getName().getString(),
              decision.spellId());
            return;
        }
        if (decision.prix() <= 0)
        {
            return;
        }
        if (Wallet.pay(new PlayerMainInvWrapper(player.getInventory()), decision.prix(), rendu -> player.drop(rendu, false)))
        {
            player.displayClientMessage(Component.literal("Sort lié : " + Wallet.couronnes(decision.prix(), "payée")), true);
            return;
        }
        // Checked a moment ago against the same purse, so this should not happen; never leave a spell bound unpaid
        SpellContainerHelper.removeSpell(args.world(), spellId, args.itemStack());
        if (!decision.parchemin().isEmpty())
        {
            rendre(player, decision.parchemin().copy());
        }
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(Component.literal("Liaison annulée : paiement impossible"), true);
        InterregneMod.LOGGER.warn("Liaison de {} annulée pour {} : paiement de {} couronnes impossible après le contrôle{}", spellId, player.getName().getString(),
          decision.prix(), decision.parchemin().isEmpty() ? "" : ", parchemin rendu");
    }

    private static void rendre(final Player player, final ItemStack stack)
    {
        if (!player.getInventory().add(stack))
        {
            player.drop(stack, false);
        }
    }
}
