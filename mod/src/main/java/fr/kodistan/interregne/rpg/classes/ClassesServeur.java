package fr.kodistan.interregne.rpg.classes;

import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.network.ClasseChoisirPayload;
import fr.kodistan.interregne.network.ClasseEtatPayload;
import fr.kodistan.interregne.network.ClasseGuideVuPayload;
import fr.kodistan.interregne.network.ClassePlusTardPayload;
import fr.kodistan.interregne.network.ClasseReponsePayload;
import fr.kodistan.interregne.network.Net;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.function.BiPredicate;

/**
 * Server side of the class screen: the one free outfit per player, « Plus tard », the items owed when the inventory is
 * full, and the state sent to the client. Nothing here writes in the chat: the screen shows every answer.
 * <p>
 * The outfit is decided and saved BEFORE any item is handed over, all on the server thread: a second packet, a
 * reconnection, a death or a forged id finds the class already recorded and gets nothing.
 */
public final class ClassesServeur
{
    public static final String REFUS_INCONNUE = "Cette classe n'existe pas.";
    public static final String REFUS_DEJA = "Tu as déjà reçu ton équipement de classe.";
    public static final String REFUS_ARENE = "Pas pendant une partie d'arène : reviens une fois sorti.";
    public static final String REFUS_TIR = "Pas pendant une partie au stand de tir.";
    public static final String REFUS_MORT = "Pas tant que tu es mort.";
    public static final String REFUS_SPECTATEUR = "Pas en spectateur.";

    /** Owed items are retried this often (ticks), besides at login and right after the gift. */
    private static final int PERIODE_LIVRAISON = 40;

    /** Test hook: sees every payload before it is sent; returning true swallows it. */
    public static volatile BiPredicate<ServerPlayer, CustomPacketPayload> envoiPourTest;

    private ClassesServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(ClassesServeur::onLogin);
        NeoForge.EVENT_BUS.addListener(ClassesServeur::onTick);
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
        registrar.playToServer(ClasseChoisirPayload.TYPE, ClasseChoisirPayload.STREAM_CODEC, ClassesServeur::onChoisir);
        registrar.playToServer(ClassePlusTardPayload.TYPE, ClassePlusTardPayload.STREAM_CODEC, ClassesServeur::onPlusTard);
        registrar.playToServer(ClasseGuideVuPayload.TYPE, ClasseGuideVuPayload.STREAM_CODEC, ClassesServeur::onGuideVu);
        Net.toClient(registrar, ClasseEtatPayload.TYPE, ClasseEtatPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.rpg.classes.ClientClasses.recevoir(p));
        Net.toClient(registrar, ClasseReponsePayload.TYPE, ClasseReponsePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.rpg.classes.ClientClasses.recevoir(p));
    }

    private static void onChoisir(final ClasseChoisirPayload payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                choisir(player, payload.id());
            }
        });
    }

    private static void onPlusTard(final ClassePlusTardPayload payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                plusTard(player);
            }
        });
    }

    private static void onGuideVu(final ClasseGuideVuPayload payload, final IPayloadContext context)
    {
        context.enqueueWork(() -> {
            if (context.player() instanceof final ServerPlayer player)
            {
                guideVu(player, payload.quoi());
            }
        });
    }

    /** Remembers that a bubble of the skill tree was dismissed for good ({@link ClasseGuideVuPayload} constants), and resends the state. */
    public static void guideVu(final ServerPlayer player, final int quoi)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return;
        }
        final ClassesData data = ClassesData.get(server);
        final ClassesData.Entree entree = data.de(player.getUUID());
        if (quoi == ClasseGuideVuPayload.TARD_COMPRIS && !entree.tardCompris)
        {
            entree.tardCompris = true;
            data.setDirty();
        }
        else if (quoi == ClasseGuideVuPayload.OUVERTE_VUE && !entree.ouverteVue)
        {
            entree.ouverteVue = true;
            data.setDirty();
        }
        envoyer(player, etat(player));
    }

    /**
     * Why this player can't receive items now, null when he can. In an arena (PvP included) or at the archery range the
     * inventory is a lent one; dead or spectating, there is no body to equip.
     */
    @Nullable
    public static String refus(final ServerPlayer player)
    {
        if (ArenaSessions.inGame(player))
        {
            return REFUS_ARENE;
        }
        if (ArcheryGame.of(player.getUUID()) != null)
        {
            return REFUS_TIR;
        }
        if (!player.isAlive() || player.isDeadOrDying())
        {
            return REFUS_MORT;
        }
        if (player.isSpectator())
        {
            return REFUS_SPECTATEUR;
        }
        return null;
    }

    /**
     * The whole choice, on the server thread. Answers the client and returns the same answer (for GameTests).
     */
    public static ClasseReponsePayload choisir(final ServerPlayer player, final String id)
    {
        final ClasseReponsePayload reponse = decider(player, id);
        envoyer(player, reponse);
        if (reponse.ok())
        {
            envoyer(player, etat(player));
        }
        return reponse;
    }

    private static ClasseReponsePayload decider(final ServerPlayer player, final String id)
    {
        final MinecraftServer server = player.getServer();
        final ClasseRpg classe = ClasseRpg.parId(id);
        if (server == null || classe == null)
        {
            return new ClasseReponsePayload(false, id == null ? "" : id, REFUS_INCONNUE);
        }
        final ClassesData data = ClassesData.get(server);
        final ClassesData.Entree entree = data.de(player.getUUID());
        if (entree.classe != null)
        {
            return new ClasseReponsePayload(false, classe.id, REFUS_DEJA);
        }
        final String refus = refus(player);
        if (refus != null)
        {
            return new ClasseReponsePayload(false, classe.id, refus);
        }
        // Recorded first, items owed in the same step: from here on the gift can only be delivered, never repeated
        entree.classe = classe.id;
        entree.plusTard = false;
        for (final ItemStack stack : classe.kit())
        {
            if (!stack.isEmpty())
            {
                entree.du.add(stack);
            }
        }
        data.setDirty();
        livrer(player);
        return new ClasseReponsePayload(true, classe.id, "");
    }

    public static void plusTard(final ServerPlayer player)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return;
        }
        final ClassesData data = ClassesData.get(server);
        final ClassesData.Entree entree = data.de(player.getUUID());
        if (entree.classe == null && !entree.plusTard)
        {
            entree.plusTard = true;
            data.setDirty();
        }
        envoyer(player, etat(player));
    }

    /**
     * Hands over what is owed, as far as there is room: armour into its empty armour slot, the rest into the inventory,
     * never on the ground. Not while {@link #refus} holds (a lent inventory would swallow it). Returns the number of
     * stacks still owed.
     */
    public static int livrer(final ServerPlayer player)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return 0;
        }
        final ClassesData data = ClassesData.get(server);
        final ClassesData.Entree entree = data.si(player.getUUID());
        if (entree == null || entree.du.isEmpty())
        {
            return 0;
        }
        if (refus(player) != null)
        {
            return entree.du.size();
        }
        boolean change = false;
        final Iterator<ItemStack> it = entree.du.iterator();
        while (it.hasNext())
        {
            final ItemStack stack = it.next();
            final int avant = stack.getCount();
            ranger(player, stack);
            if (stack.isEmpty())
            {
                it.remove();
                change = true;
            }
            else if (stack.getCount() != avant)
            {
                change = true;
            }
        }
        if (change)
        {
            data.setDirty();
            player.inventoryMenu.broadcastChanges();
        }
        return entree.du.size();
    }

    /** Puts what fits of {@code stack} on the player, shrinking it by that much. */
    private static void ranger(final ServerPlayer player, final ItemStack stack)
    {
        final EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(slot).isEmpty())
        {
            player.setItemSlot(slot, stack.copy());
            stack.setCount(0);
            return;
        }
        final Inventory inv = player.getInventory();
        // Checked first: Inventory.add empties the stack of a creative player when nothing fits
        if (inv.getFreeSlot() < 0 && inv.getSlotWithRemainingSpace(stack) < 0)
        {
            return;
        }
        inv.add(stack);
    }

    public static ClasseEtatPayload etat(final ServerPlayer player)
    {
        final MinecraftServer server = player.getServer();
        final ClassesData.Entree entree = server == null ? null : ClassesData.get(server).si(player.getUUID());
        if (entree == null)
        {
            return new ClasseEtatPayload("", false, false, false);
        }
        return new ClasseEtatPayload(entree.classe == null ? "" : entree.classe, entree.plusTard, entree.tardCompris, entree.ouverteVue);
    }

    private static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            envoyer(player, etat(player));
            livrer(player);
        }
    }

    private static void onTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % PERIODE_LIVRAISON != 0)
        {
            return;
        }
        final ClassesData data = ClassesData.get(server);
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final ClassesData.Entree entree = data.si(player.getUUID());
            if (entree != null && !entree.du.isEmpty())
            {
                livrer(player);
            }
        }
    }

    private static void envoyer(final ServerPlayer player, final CustomPacketPayload payload)
    {
        final BiPredicate<ServerPlayer, CustomPacketPayload> test = envoiPourTest;
        if (test != null && test.test(player, payload))
        {
            return;
        }
        if (player instanceof FakePlayer || !player.connection.hasChannel(payload.type()))
        {
            return;
        }
        PacketDistributor.sendToPlayer(player, payload);
    }
}
