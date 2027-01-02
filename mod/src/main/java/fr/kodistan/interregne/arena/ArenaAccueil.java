package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.network.ArenaAccueilPayload;
import fr.kodistan.interregne.network.ArenaAccueilVuPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The arena's welcome: five staged shots the first time a player ever appears in an arena, whichever it is. The server
 * only says « play it » and remembers who has seen it; everything is drawn by that player's client.
 * <p>
 * Kept with the world, not with the player: neither the stash, a death nor a leaving of the arena touches it. Someone who
 * disconnects before the end sees it again.
 */
public final class ArenaAccueil
{
    /** Who has seen it (interregne_arenes_accueil). */
    public static final class Memoire extends SavedData
    {
        private static final String NAME = "interregne_arenes_accueil";
        private final Set<UUID> vus = new HashSet<>();

        public static Memoire get(final MinecraftServer server)
        {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Memoire::new, Memoire::load, null), NAME);
        }

        public static Memoire load(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final Memoire memoire = new Memoire();
            for (final Tag vu : tag.getList("vus", Tag.TAG_INT_ARRAY))
            {
                memoire.vus.add(NbtUtils.loadUUID(vu));
            }
            return memoire;
        }

        @Override
        public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final ListTag liste = new ListTag();
            vus.forEach(vu -> liste.add(NbtUtils.createUUID(vu)));
            tag.put("vus", liste);
            return tag;
        }

        public boolean vu(final UUID joueur)
        {
            return vus.contains(joueur);
        }

        /** @return whether that changes anything */
        public boolean noter(final UUID joueur, final boolean vu)
        {
            final boolean change = vu ? vus.add(joueur) : vus.remove(joueur);
            if (change)
            {
                setDirty();
            }
            return change;
        }
    }

    private ArenaAccueil()
    {
    }

    static void register()
    {
        ArenaSessions.addAppearHook(ArenaAccueil::proposer);
        ArenaCommands.addDev("accueil", () -> Commands.literal("accueil")
          .executes(context -> rejouer(context, 0, 0))
          .then(Commands.literal("oublier").executes(ArenaAccueil::oublier))
          .then(Commands.argument("plan", IntegerArgumentType.integer(1, 6))
            .then(Commands.argument("centiemes", IntegerArgumentType.integer(0, 100_000))
              .executes(context -> rejouer(context, IntegerArgumentType.getInteger(context, "plan"),
                IntegerArgumentType.getInteger(context, "centiemes"))))));
    }

    private static void proposer(final ServerPlayer player)
    {
        final ArenaLayout.SafeZone salle = ArenaSafeZones.zoneOf(player);
        if (salle == null || ArenaIncognito.is(player) || Memoire.get(player.server).vu(player.getUUID()))
        {
            return;
        }
        envoyer(player, salle.side(), 0, 0);
    }

    /**
     * {@code /tuto arenes}: forgotten, and filmed at once if the player stands in a departure room. Anywhere else it waits
     * for the next appearance: never a film in the middle of a fight.
     *
     * @return whether it plays now
     */
    public static boolean revoir(final ServerPlayer player)
    {
        Memoire.get(player.server).noter(player.getUUID(), false);
        final ArenaLayout.SafeZone salle = ArenaSafeZones.zoneOf(player);
        if (salle != null)
        {
            envoyer(player, salle.side(), 0, 0);
        }
        return salle != null;
    }

    private static void envoyer(final ServerPlayer player, final String cote, final int plan, final int instant)
    {
        PacketDistributor.sendToPlayer(player, new ArenaAccueilPayload(ArenaSessions.arenaOf(player), cote, plan, instant));
    }

    public static void onVu(final ArenaAccueilVuPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player && ArenaSessions.inGame(player))
        {
            if (Memoire.get(player.server).noter(player.getUUID(), true))
            {
                InterregneMod.LOGGER.info("Arène : {} a vu l'accueil", player.getGameProfile().getName());
            }
            // The film showed an objective of its own: the real state, with its countdowns, at once
            ArenaEvents.push(player);
        }
    }

    private static int rejouer(final CommandContext<CommandSourceStack> context, final int plan, final int instant)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final ArenaLayout.SafeZone salle = ArenaSafeZones.zoneOf(player);
        if (salle == null && plan == 0)
        {
            context.getSource().sendFailure(Component.literal("L'accueil se rejoue depuis une salle de départ."));
            return 0;
        }
        envoyer(player, salle == null ? "est" : salle.side(), plan, instant);
        ArenaCommands.devLog(context.getSource(), "accueil, plan " + plan + " à " + instant + " centièmes");
        return 1;
    }

    private static int oublier(final CommandContext<CommandSourceStack> context)
    {
        final ServerPlayer player = context.getSource().getPlayer();
        if (player == null)
        {
            return 0;
        }
        Memoire.get(player.server).noter(player.getUUID(), false);
        context.getSource().sendSuccess(() -> Component.literal("Accueil oublié : il reviendra à ta prochaine apparition en arène."), false);
        ArenaCommands.devLog(context.getSource(), "accueil oublié");
        return 1;
    }
}
