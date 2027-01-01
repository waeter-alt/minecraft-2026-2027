package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.arena.build.ArenaBuildsData;
import fr.kodistan.interregne.arena.build.ArenaOwnGear;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaBuildActionPayload;
import fr.kodistan.interregne.network.ArenaBuildActionPayload.Action;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildStatePayload.Resultat;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.rpg.classes.ClassesData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * What each arena player wears, and the counter's rules (docs/oneshot/arenes-combat-conception.md, 5): a lent build, or
 * « Mon équipement ». The two builds of the player's class are theirs; the others are unlocked once and for all with
 * their town's Influence, as is the second level of each. Unlocking, improving and equipping are for the counter of
 * one's own starting room; taking the build off is allowed anywhere in the arena, fight included. The client is never
 * trusted: every check is made here at each request, the payment in the same call as the possession check.
 * <p>
 * While the kits are free (/arene freekit), and for a hidden admin, every build can be tried at both levels and nothing
 * is written: what is not owned is lost at the next appearance once they cost again.
 */
public final class ArenaLoadout
{
    /** Farthest a click on the clerk opens the counter from. */
    public static final double COUNTER_REACH = 4;
    /** Farthest a request at the counter is still taken from, once it is open. */
    public static final double COUNTER_KEEP = 6;
    /** A request closer than this to the last one taken is ignored: a double click, a modified client. */
    public static final int ACTION_TICKS = 10;
    private static final int ACCORD_TICKS = 20;

    private static final class Session
    {
        /** Id of the build worn, empty for « Mon équipement ». */
        String porte;
        /** Levels tried without paying (free kits, hidden admin): never written. */
        final Map<String, Integer> essais = new HashMap<>();
        /** Server tick of the entry: appearing there counts as a respawn for the counter. */
        final int enteredAt;
        /** Where the clerk last clicked stands, null before the first click and after a death. */
        @Nullable
        Vec3 guichet;
        /** Counter opened by /arene dev guichet: the room is not checked. */
        boolean sansSalle;
        /** Server tick of the last request taken, null before the first. */
        @Nullable
        Integer derniereAction;

        Session(final int enteredAt, final String porte)
        {
            this.enteredAt = enteredAt;
            this.porte = porte;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static volatile boolean freeKits;

    private ArenaLoadout()
    {
    }

    /** Nothing to pay: an evening of free kits, or an admin nobody sees. */
    private static boolean free(final ServerPlayer player)
    {
        return freeKits || ArenaIncognito.is(player);
    }

    /** The session of a player in a game, begun with the last build they equipped. */
    private static Session session(final ServerPlayer player)
    {
        return SESSIONS.computeIfAbsent(player.getUUID(),
          uuid -> new Session(player.server.getTickCount(), ArenaBuildsData.get(player.server).porte(uuid)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Possession

    /** The level the player owns: bought, or 1 for the builds of their class; 0 when locked. */
    public static int possede(final ServerPlayer player, final ArenaBuild build)
    {
        final ClassesData.Entree entree = ClassesData.get(player.server).si(player.getUUID());
        final boolean deSaClasse = entree != null && build.classe().id.equals(entree.classe());
        return Math.max(deSaClasse ? 1 : 0, ArenaBuildsData.get(player.server).niveau(player.getUUID(), build.id()));
    }

    /** The level the player may equip now: the one owned, or the one being tried while nothing costs. */
    public static int niveau(final ServerPlayer player, final ArenaBuild build)
    {
        final int possede = possede(player, build);
        if (!free(player))
        {
            return possede;
        }
        final Session session = SESSIONS.get(player.getUUID());
        return Math.max(Math.max(1, possede), session == null ? 0 : session.essais.getOrDefault(build.id(), 0));
    }

    /** Id of the build the player has, or gets at the next appearance; empty for their own equipment. */
    public static String porte(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        return session == null ? "" : session.porte;
    }

    public static boolean freeKits()
    {
        return freeKits;
    }

    /** /arene freekit, and false at the arena's closing. What was tried is taken back at the next appearance. */
    public static void setFreeKits(final MinecraftServer server, final boolean free)
    {
        if (freeKits == free)
        {
            return;
        }
        freeKits = free;
        for (final Map.Entry<UUID, Session> entry : SESSIONS.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !ArenaSessions.inGame(player))
            {
                continue;
            }
            if (!free(player))
            {
                entry.getValue().essais.clear();
            }
            ArenaSessions.safely(player, "état des builds", () -> envoyer(player, etat(player)));
        }
    }

    /** At the server stop: nothing lives on into the next start, in solo especially. */
    static void reset()
    {
        freeKits = false;
        SESSIONS.clear();
        ArenaOwnGear.reset();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Giving

    /** At the entry and at each respawn, on an empty inventory: what the player wears, new, at the level they still own. */
    public static void give(final ServerPlayer player)
    {
        final Session session = session(player);
        final ArenaBuild build = session.porte.isEmpty() ? null : ArenaBuilds.get(session.porte);
        final int niveau = build == null ? 0 : niveau(player, build);
        if (niveau > 0)
        {
            habiller(player, build, niveau);
        }
        else
        {
            session.porte = "";
            deshabiller(player);
        }
        ArenaStash.bestEffort(player, "état des builds envoyé", () -> envoyer(player, etat(player)));
    }

    private static void habiller(final ServerPlayer player, final ArenaBuild build, final int niveau)
    {
        ArenaOwnGear.clear(player);
        ArenaBuildLoan.apply(player, build, niveau);
    }

    /**
     * « Mon équipement »: the copies, with the base kit's weapons for who came in without one, or the whole base kit for
     * who had neither weapon nor armour.
     */
    private static void deshabiller(final ServerPlayer player)
    {
        ArenaBuildLoan.clear(player);
        boolean rendu = false;
        try
        {
            rendu = ArenaOwnGear.give(player, () -> placeBase(player, ArenaOwnGear::combat));
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : copie de l'équipement de {} impossible, kit de base donné", player.getGameProfile().getName(), e);
            ArenaOwnGear.clear(player);
        }
        if (!rendu)
        {
            placeBase(player, stack -> true);
        }
    }

    private static void placeBase(final ServerPlayer player, final Predicate<ItemStack> donnes)
    {
        final Inventory inventory = player.getInventory();
        for (final ArenaKit.Entry entry : ArenaKits.base().items())
        {
            final ItemStack stack = baseStack(player, entry);
            if (stack.isEmpty() || !donnes.test(stack))
            {
                continue;
            }
            // In the place of the player's own equipment, so taken back like it
            ArenaBuildItems.marquer(stack, ArenaBuildItems.PERSO);
            final ArenaKit.Slot slot = entry.slot();
            switch (slot.where())
            {
                case HOTBAR, BAG -> put(inventory, slot.inventoryIndex(), stack);
                case HEAD -> wear(player, EquipmentSlot.HEAD, stack);
                case CHEST -> wear(player, EquipmentSlot.CHEST, stack);
                case LEGS -> wear(player, EquipmentSlot.LEGS, stack);
                case FEET -> wear(player, EquipmentSlot.FEET, stack);
                case OFFHAND -> wear(player, EquipmentSlot.OFFHAND, stack);
                case ACCESSORY ->
                {
                    if (!ArenaAccessories.get(player, slot.accessory()).isEmpty() || !ArenaAccessories.put(player, slot.accessory(), stack))
                    {
                        // Never lost: in the bag, the player can still wear it by hand
                        InterregneMod.LOGGER.warn("Arène : emplacement Accessories « {} » introuvable ou pris, {} du kit de base mis dans le sac",
                          slot.accessory(), entry.item());
                        inventory.placeItemBackInInventory(stack);
                    }
                }
            }
        }
        player.inventoryMenu.broadcastChanges();
    }

    private static ItemStack baseStack(final ServerPlayer player, final ArenaKit.Entry entry)
    {
        try
        {
            return ArenaKits.stack(entry, player.registryAccess());
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : objet {} du kit de base illisible, pas donné", entry.item(), e);
            return ItemStack.EMPTY;
        }
    }

    private static void put(final Inventory inventory, final int index, final ItemStack stack)
    {
        if (inventory.getItem(index).isEmpty())
        {
            inventory.setItem(index, stack);
        }
        else
        {
            inventory.placeItemBackInInventory(stack);
        }
    }

    private static void wear(final ServerPlayer player, final EquipmentSlot slot, final ItemStack stack)
    {
        if (player.getItemBySlot(slot).isEmpty())
        {
            player.setItemSlot(slot, stack);
        }
        else
        {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The counter

    /**
     * A right click on the clerk: opens the builds' screen, if the player is in their starting room and stands close
     * enough.
     *
     * @return the translation key of the refusal, null when the screen opened
     */
    @Nullable
    public static String openCounter(final ServerPlayer player, final ArenaVendor vendor)
    {
        final String refusal = counterRefusal(player, vendor.position());
        if (refusal != null)
        {
            player.sendSystemMessage(Component.translatable(refusal).withStyle(ChatFormatting.RED));
            return refusal;
        }
        open(player, vendor.position(), false);
        return null;
    }

    private static void open(final ServerPlayer player, final Vec3 guichet, final boolean sansSalle)
    {
        final Session session = session(player);
        session.guichet = guichet;
        session.sansSalle = sansSalle;
        PacketDistributor.sendToPlayer(player, new ArenaBuildsPayload(ArenaBuildFiches.fiches(player.server), etat(player)));
    }

    @Nullable
    private static String counterRefusal(final ServerPlayer player, final Vec3 vendor)
    {
        if (!ArenaSessions.inGame(player))
        {
            return "interregne.arena.builds.refused.unknown";
        }
        if (ArenaDeath.isDead(player))
        {
            return "interregne.arena.builds.refused.dead";
        }
        if (!counterRule.test(player))
        {
            return "interregne.arena.builds.refused.room";
        }
        if (player.position().distanceTo(vendor) > COUNTER_REACH)
        {
            return "interregne.arena.builds.refused.far";
        }
        return null;
    }

    /** Who may use the counter, besides standing close enough: {@link #justAppeared} until a feature sets another. */
    private static volatile Predicate<ServerPlayer> counterRule = ArenaLoadout::justAppeared;

    /**
     * Replaces the rule of who may use the counter (the safe zones: a player who appeared in it and is still there). The
     * distance to the clerk still holds.
     */
    public static void setCounterRule(final Predicate<ServerPlayer> rule)
    {
        counterRule = rule;
    }

    /** Under spawn protection, or within the same time of the entry (appearing at a spawn point too). */
    public static boolean justAppeared(final ServerPlayer player)
    {
        if (ArenaDeath.isProtected(player))
        {
            return true;
        }
        final Session session = SESSIONS.get(player.getUUID());
        return session != null && player.server.getTickCount() - session.enteredAt < Config.ARENA_SPAWN_PROTECTION_TICKS.get();
    }

    /** /arene dev guichet: the counter opened where the player stands, outside of their room too. */
    public static void openCounterForDev(final ServerPlayer player)
    {
        open(player, player.position(), true);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Requests

    private record Refus(String cle, Object... args)
    {
    }

    /** A request of the client ({@code ArenaBuildActions}): done or refused, the state goes back either way. */
    public static void onAction(final ServerPlayer player, final ArenaBuildActionPayload payload)
    {
        envoyer(player, agir(player, payload.action(), payload.build()));
    }

    /** Does what is asked, if it is allowed now. Returns the answer for the client, with what was done or why not. */
    public static ArenaBuildStatePayload agir(final ServerPlayer player, final Action action, final String id)
    {
        if (!ArenaSessions.inGame(player))
        {
            return etat(player);
        }
        final Session session = session(player);
        final int now = player.server.getTickCount();
        if (session.derniereAction != null && now - session.derniereAction < ACTION_TICKS)
        {
            return etat(player);
        }
        session.derniereAction = now;
        if (ArenaDeath.isDead(player))
        {
            return refus(player, id, new Refus("interregne.arena.builds.refused.dead"));
        }
        if (action == Action.RETIRER)
        {
            retirer(player, session);
            return etat(player, Resultat.RETIRE, "", null);
        }
        final ArenaBuild build = ArenaBuilds.get(id);
        if (build == null)
        {
            return refus(player, "", new Refus("interregne.arena.builds.refused.unknown"));
        }
        final Refus loin = auGuichet(player, session);
        final Refus refus = loin != null ? loin : switch (action)
        {
            case DEBLOQUER -> debloquer(player, build);
            case AMELIORER -> ameliorer(player, session, build);
            default -> equiper(player, session, build);
        };
        if (refus != null)
        {
            return refus(player, build.id(), refus);
        }
        return etat(player, switch (action)
        {
            case DEBLOQUER -> Resultat.DEBLOQUE;
            case AMELIORER -> Resultat.AMELIORE;
            default -> Resultat.EQUIPE;
        }, build.id(), null);
    }

    @Nullable
    private static Refus auGuichet(final ServerPlayer player, final Session session)
    {
        if (!session.sansSalle && !counterRule.test(player))
        {
            return new Refus("interregne.arena.builds.refused.room");
        }
        if (session.guichet == null || player.position().distanceTo(session.guichet) > COUNTER_KEEP)
        {
            return new Refus("interregne.arena.builds.refused.far");
        }
        return null;
    }

    /** Does not put the build on: unlocking and equipping are two gestures. */
    @Nullable
    private static Refus debloquer(final ServerPlayer player, final ArenaBuild build)
    {
        if (niveau(player, build) > 0)
        {
            return new Refus("interregne.arena.builds.refused.owned");
        }
        final Refus impaye = payer(player, Config.ARENA_BUILD_UNLOCK_PRICE.get(), "build d'arène débloqué : " + build.id());
        if (impaye != null)
        {
            return impaye;
        }
        ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), build.id(), 1);
        return null;
    }

    /** Worn, the build is put on again at its second level: the screen has no other button left for it. */
    @Nullable
    private static Refus ameliorer(final ServerPlayer player, final Session session, final ArenaBuild build)
    {
        final int niveau = niveau(player, build);
        if (niveau == 0)
        {
            return new Refus("interregne.arena.builds.refused.locked");
        }
        if (niveau >= ArenaBuild.NIVEAU_MAX)
        {
            return new Refus("interregne.arena.builds.refused.max");
        }
        if (free(player))
        {
            session.essais.put(build.id(), ArenaBuild.NIVEAU_MAX);
        }
        else
        {
            final Refus impaye = payer(player, Config.ARENA_BUILD_UPGRADE_PRICE.get(), "build d'arène amélioré : " + build.id());
            if (impaye != null)
            {
                return impaye;
            }
            ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), build.id(), ArenaBuild.NIVEAU_MAX);
        }
        if (session.porte.equals(build.id()))
        {
            habiller(player, build, ArenaBuild.NIVEAU_MAX);
        }
        return null;
    }

    @Nullable
    private static Refus equiper(final ServerPlayer player, final Session session, final ArenaBuild build)
    {
        final int niveau = niveau(player, build);
        if (niveau == 0)
        {
            return new Refus("interregne.arena.builds.refused.locked");
        }
        final ArenaBuildLoan.Porte porte = ArenaBuildLoan.worn(player);
        if (porte == null || !porte.build().id().equals(build.id()) || porte.niveau() != niveau)
        {
            habiller(player, build, niveau);
        }
        session.porte = build.id();
        // A build only tried is never written: it would come back at the next entry
        if (!ArenaIncognito.is(player) && possede(player, build) > 0)
        {
            ArenaBuildsData.get(player.server).setPorte(player.getUUID(), build.id());
        }
        ArenaHud.push(player);
        return null;
    }

    private static void retirer(final ServerPlayer player, final Session session)
    {
        if (session.porte.isEmpty() && ArenaBuildLoan.worn(player) == null)
        {
            return;
        }
        session.porte = "";
        deshabiller(player);
        if (!ArenaIncognito.is(player))
        {
            ArenaBuildsData.get(player.server).setPorte(player.getUUID(), "");
        }
        ArenaHud.push(player);
    }

    /**
     * All or nothing, from the town read at the entry; any of its members may spend (the rule of the old kits). Nothing
     * is charged when the kits are free, so no town is needed then.
     */
    @Nullable
    private static Refus payer(final ServerPlayer player, final int prix, final String raison)
    {
        if (prix <= 0)
        {
            return null;
        }
        final Integer ville = ArenaCamps.colonyOf(player);
        if (ville == null)
        {
            return new Refus("interregne.arena.builds.refused.town");
        }
        return Influence.trySpend(player.server, ville, prix, raison) ? null
          : new Refus("interregne.arena.builds.refused.influence", ArenaScoring.colonyInfluence(player), prix);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What the client is told

    /** Where the player stands now, nothing asked. */
    public static ArenaBuildStatePayload etat(final ServerPlayer player)
    {
        return etat(player, Resultat.AUCUN, "", null);
    }

    private static ArenaBuildStatePayload refus(final ServerPlayer player, final String build, final Refus refus)
    {
        return etat(player, Resultat.REFUS, build, Component.translatable(refus.cle(), refus.args()));
    }

    private static ArenaBuildStatePayload etat(final ServerPlayer player, final Resultat resultat, final String build, @Nullable final Component refus)
    {
        if (!ArenaSessions.inGame(player))
        {
            return ArenaBuildStatePayload.VIDE;
        }
        final Map<String, Integer> niveaux = new HashMap<>();
        for (final ArenaBuild un : ArenaBuilds.all())
        {
            final int niveau = niveau(player, un);
            if (niveau > 0)
            {
                niveaux.put(un.id(), niveau);
            }
        }
        final ClassesData.Entree entree = ClassesData.get(player.server).si(player.getUUID());
        final String porte = porte(player);
        final boolean gratuit = free(player);
        return new ArenaBuildStatePayload(niveaux, porte, entree == null || entree.classe() == null ? "" : entree.classe(),
          ArenaCamps.colonyOf(player) != null, ArenaScoring.colonyInfluence(player), gratuit ? 0 : Config.ARENA_BUILD_UNLOCK_PRICE.get(),
          gratuit ? 0 : Config.ARENA_BUILD_UPGRADE_PRICE.get(), ArenaSessions.combatLockTicks(player), porte.isEmpty() ? List.of() : perso(player),
          resultat, build, Optional.ofNullable(refus));
    }

    /** What « Mon équipement » would give: the player's own, or the base kit without one. */
    private static List<ItemStack> perso(final ServerPlayer player)
    {
        final List<ItemStack> propres = ArenaOwnGear.apercu(player);
        if (!propres.isEmpty())
        {
            if (ArenaOwnGear.desarme(player))
            {
                ArenaKits.base().items().stream().filter(entry -> entry.slot().where() == ArenaKit.Where.HOTBAR).map(entry -> baseStack(player, entry))
                  .filter(ArenaOwnGear::combat).findFirst().ifPresent(arme -> propres.set(4, arme));
            }
            return propres;
        }
        final ItemStack[] piles = new ItemStack[6];
        java.util.Arrays.fill(piles, ItemStack.EMPTY);
        for (final ArenaKit.Entry entry : ArenaKits.base().items())
        {
            final int place = switch (entry.slot().where())
            {
                case HEAD -> 0;
                case CHEST -> 1;
                case LEGS -> 2;
                case FEET -> 3;
                case HOTBAR -> entry.slot().index() == 0 ? 4 : -1;
                case OFFHAND -> 5;
                default -> -1;
            };
            if (place >= 0)
            {
                piles[place] = baseStack(player, entry);
            }
        }
        return new ArrayList<>(List.of(piles));
    }

    static void envoyer(final ServerPlayer player, final ArenaBuildStatePayload etat)
    {
        PacketDistributor.sendToPlayer(player, etat);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hooks (registered by ArenaKitParts)

    /** Once a second: nobody keeps a lent item of another build than the one they wear. */
    static void tick(final MinecraftServer server)
    {
        if (server.getTickCount() % ACCORD_TICKS != 0)
        {
            return;
        }
        for (final UUID uuid : SESSIONS.keySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && ArenaSessions.inGame(player) && !ArenaDeath.isDead(player))
            {
                ArenaSessions.safely(player, "objets prêtés accordés", () -> ArenaOwnGear.accorder(player));
            }
        }
    }

    /** At an arena death: the counter closes, the clerk is to be clicked again. */
    static void onDeath(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        if (session != null)
        {
            session.guichet = null;
            session.sansSalle = false;
        }
    }

    /** At the exit: the session goes, the builds bought stay. */
    static void forget(final ServerPlayer player)
    {
        SESSIONS.remove(player.getUUID());
        ArenaOwnGear.forget(player);
        envoyer(player, ArenaBuildStatePayload.VIDE);
    }

    /** /arene dev builds debloquer|oublier: forgets or gives builds, then tells the client. */
    static void devBuilds(final ServerPlayer player, final int niveau)
    {
        final ArenaBuildsData data = ArenaBuildsData.get(player.server);
        data.oublier(player.getUUID());
        if (niveau > 0)
        {
            ArenaBuilds.all().forEach(build -> data.setNiveau(player.getUUID(), build.id(), niveau));
        }
        if (ArenaSessions.inGame(player))
        {
            session(player).essais.clear();
            envoyer(player, etat(player));
        }
    }

    /** What the HUD's state says of the kit: the build's id, empty for the player's own equipment. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State state)
    {
        state.kit = porte(player);
    }
}
