package fr.kodistan.interregne.ecurie;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.economy.CitePayment;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The life of the players' horses. A horse has one record ({@link Monture}) and at most one entity, the active one's: putting it
 * away, calling it from afar or wounding it takes the entity out of the world and keeps its picture, and whatever older copy a
 * chunk brings back later is turned away by its generation. It never dies: it goes back to its box and rests.
 * <p>
 * Every method that answers a String answers why it did nothing, or null when it did it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Montures
{
    private static final String TAG        = "interregne_monture";
    private static final String PROPRIO    = "proprietaire";
    private static final String GENERATION = "generation";

    /** Closer than this a called horse walks; farther, it is brought beside its owner. */
    private static final double PROCHE_SQ = 32 * 32;

    private static final String SANS_MOD = "Les écuries sont fermées : le mod des chevaux n'est pas installé.";
    private static final String INCONNU  = "Ce cheval n'est plus à toi.";

    private Montures()
    {
    }

    public static boolean disponible()
    {
        return ModList.get().isLoaded("icys_better_horses");
    }

    private static long maintenant(final MinecraftServer server)
    {
        return server.overworld().getGameTime();
    }

    /** The level of the stables of the player's city, 0 without a city or without stables. */
    public static int niveauEcurie(final ServerPlayer player)
    {
        return niveauEcurie(player.server, player.getUUID());
    }

    /** The same for a player who may be offline: a horse wounded while its owner is away rests as long as their stables say. */
    public static int niveauEcurie(final MinecraftServer server, final UUID joueur)
    {
        return niveau(Membership.colonyOf(server, joueur));
    }

    /**
     * The highest built level among the city's Écuries: there is only one, but an old world or a test command may have left two,
     * and the best one counts.
     */
    public static int niveau(@Nullable final IColony ville)
    {
        if (ville == null)
        {
            return 0;
        }
        int niveau = 0;
        for (final IBuilding building : ville.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType() == EcurieHutte.ENTRY.get())
            {
                niveau = Math.max(niveau, building.getBuildingLevel());
            }
        }
        return Math.min(niveau, Ecuries.NIVEAU_MAX);
    }

    // ------------------------------------------------------------------------------------------------ The first horse

    /**
     * Gives this player the right to a first horse at the dealer's (an Icelandic, free). For the tutorial to call; false when the
     * gift was already given.
     */
    public static boolean offrirPremier(final ServerPlayer player)
    {
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        if (ecurie.cadeauPris)
        {
            return false;
        }
        ecurie.cadeau = true;
        data.setDirty();
        return true;
    }

    // ------------------------------------------------------------------------------------------------ At the stables

    public record Achat(@Nullable Monture monture, @Nullable String refus)
    {
    }

    public static Achat acheter(final ServerPlayer player, final Race race, final Style demande, final int vu)
    {
        if (!disponible())
        {
            return new Achat(null, SANS_MOD);
        }
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        final Style style = demande.propre(race, ville != null);
        final boolean cadeau = ecurie.cadeau && race == Race.ISLANDAIS;
        final int cout = Ecuries.total(race, style, cadeau);
        if (ecurie.montures.size() >= Ecuries.places(niveau(ville)))
        {
            return new Achat(null, "Tes box sont pleins.");
        }
        if (cout != vu)
        {
            return new Achat(null, "Le prix a changé.");
        }
        final AbstractHorse horse = MontureEntites.creer(player.serverLevel(), race);
        if (horse == null)
        {
            return new Achat(null, SANS_MOD);
        }
        if (!payer(player, cout))
        {
            return new Achat(null, CitePurse.of(player).refusal(cout));
        }
        final Monture monture = mettreAuBox(player, data, ecurie, horse, race, style, cadeau, ville);
        if (cadeau)
        {
            ecurie.cadeau = false;
            ecurie.cadeauPris = true;
        }
        return new Achat(monture, null);
    }

    /** A horse of this breed, free, in the player's boxes as far as their places go: the test command's. */
    public static Achat donner(final ServerPlayer player, final Race race)
    {
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        if (ecurie.montures.size() >= Ecuries.places(niveau(ville)))
        {
            return new Achat(null, "Tes box sont pleins.");
        }
        final AbstractHorse horse = disponible() ? MontureEntites.creer(player.serverLevel(), race) : null;
        if (horse == null)
        {
            return new Achat(null, SANS_MOD);
        }
        return new Achat(mettreAuBox(player, data, ecurie, horse, race, Style.neuf(race).propre(race, ville != null), false, ville), null);
    }

    private static Monture mettreAuBox(final ServerPlayer player, final EcurieData data, final EcurieData.Ecurie ecurie, final AbstractHorse horse, final Race race,
      final Style style, final boolean cadeau, @Nullable final IColony ville)
    {
        final Monture monture = new Monture(UUID.randomUUID(), race, style, cadeau);
        horse.setUUID(monture.id);
        MontureEntites.seller(horse, player.getUUID());
        MontureEntites.habiller(horse, null, style, ville == null ? null : ville.getColonyFlag());
        photographier(monture, horse);
        MontureEntites.oublier(horse);
        ecurie.montures.add(monture);
        if (ecurie.active() == null)
        {
            ecurie.active = monture.id;
        }
        data.setDirty();
        return monture;
    }

    /** One cart of this kind out of the player's inventory. */
    private static ItemStack prendre(final ServerPlayer player, final EcurieStatePayload.Charrette charrette)
    {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (EcurieStatePayload.Charrette.de(player.getInventory().getItem(i)) == charrette)
            {
                return player.getInventory().removeItem(i, 1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Into the player's inventory, at their feet what does not fit. */
    private static void rendre(final ServerPlayer player, final List<ItemStack> objets)
    {
        for (final ItemStack stack : objets)
        {
            if (!stack.isEmpty() && !player.getInventory().add(stack))
            {
                player.drop(stack, false);
            }
        }
    }

    /** A stable follows the city's rule wherever it stands, a player's town included: never the regional treasury. */
    private static boolean payer(final ServerPlayer player, final long cout)
    {
        return CitePayment.pay(player, cout) != null;
    }

    /** Makes this horse the player's mount: the former one goes back to its box. */
    @Nullable
    public static String choisir(final ServerPlayer player, final UUID id)
    {
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        final Monture monture = ecurie.monture(id);
        if (monture == null)
        {
            return INCONNU;
        }
        if (monture.reste(maintenant(player.server)) > 0)
        {
            return seRepose(monture, player.server);
        }
        final Monture avant = ecurie.active();
        if (avant != null && avant != monture)
        {
            final AbstractHorse dehors = trouver(player.server, avant);
            if (dehors != null && MontureEntites.attele(dehors))
            {
                return avant.nom() + " est attelé : détache d'abord sa charrette.";
            }
            rentrer(player.server, avant);
        }
        ecurie.active = monture.id;
        data.setDirty();
        return null;
    }

    /** Leaves the stables in the saddle of this horse, at {@code ou} (beside the player when null). */
    @Nullable
    public static String partir(final ServerPlayer player, final UUID id, final java.util.function.Function<AbstractHorse, Vec3> ou, final float lacet)
    {
        return partir(player, id, ou, lacet, EcurieStatePayload.Charrette.AUCUNE, 0);
    }

    /**
     * Leaves in the saddle as above, the horse hitched to {@code charrette}: one the player carries, or else one bought at
     * {@code vu} (the price they saw), paid as the stables are. Everything that can refuse is checked before the cart is taken
     * or paid for; once it is, a departure that fails after all gives the cart's item back. A cart still in the horse's harness
     * (it was wounded while hitched) goes back to the player: the departure says what the horse pulls.
     */
    @Nullable
    public static String partir(final ServerPlayer player, final UUID id, final java.util.function.Function<AbstractHorse, Vec3> ou, final float lacet,
      final EcurieStatePayload.Charrette charrette, final int vu)
    {
        final String refus = choisir(player, id);
        if (refus != null)
        {
            return refus;
        }
        final Monture monture = EcurieData.get(player.server).de(player.getUUID()).monture(id);
        final AbstractHorse dehors = trouver(player.server, monture);
        if (dehors != null && MontureEntites.attele(dehors))
        {
            return monture.nom() + " est attelé : détache d'abord sa charrette.";
        }
        final boolean attelage = charrette != EcurieStatePayload.Charrette.AUCUNE;
        final boolean porte = attelage && charrette.dans(player.getInventory()) > 0;
        if (attelage)
        {
            // A horse of its breed for its kind only: never put in the world
            final AbstractHorse gabarit = disponible() ? MontureEntites.creer(player.serverLevel(), monture.race) : null;
            if (gabarit == null)
            {
                return SANS_MOD;
            }
            final String non = MontureEntites.refusAttelage(gabarit, charrette);
            MontureEntites.oublier(gabarit);
            if (non != null)
            {
                return non;
            }
            if (!porte && vu != charrette.prix)
            {
                return "Le prix a changé.";
            }
            if (!porte && !payer(player, charrette.prix))
            {
                return CitePurse.of(player).refusal(charrette.prix);
            }
        }
        final ItemStack objet = !attelage ? ItemStack.EMPTY : porte ? prendre(player, charrette) : MontureEntites.objet(charrette);
        rentrer(player.server, monture);
        final AbstractHorse horse = preparer(player, monture);
        if (horse == null)
        {
            rendre(player, List.of(objet));
            return SANS_MOD;
        }
        if (MontureEntites.attele(horse))
        {
            rendre(player, MontureEntites.deteler(horse));
        }
        if (attelage)
        {
            MontureEntites.harnacher(horse, objet);
        }
        player.stopRiding();
        final Vec3 rue = ou.apply(horse);
        final Vec3 place = rue == null ? MontureEntites.place(horse, player.blockPosition()) : rue;
        final Vec3 pieds = place == null ? player.position() : place;
        horse.moveTo(pieds.x, pieds.y, pieds.z, lacet, 0);
        horse.setYHeadRot(lacet);
        horse.setYBodyRot(lacet);
        if (!player.serverLevel().addFreshEntity(horse))
        {
            if (attelage)
            {
                rendre(player, MontureEntites.deteler(horse));
            }
            return "Ton cheval ne peut pas sortir ici.";
        }
        if (attelage)
        {
            MontureEntites.atteler(horse);
        }
        monture.dehors = true;
        EcurieData.get(player.server).setDirty();
        player.teleportTo(player.serverLevel(), pieds.x, pieds.y, pieds.z, lacet, 0);
        if (player.startRiding(horse, true))
        {
            horse.positionRider(player);
        }
        return null;
    }

    @Nullable
    public static String changerStyle(final ServerPlayer player, final UUID id, final Style demande, final int vu)
    {
        final EcurieData data = EcurieData.get(player.server);
        final Monture monture = data.de(player.getUUID()).monture(id);
        if (monture == null || !disponible())
        {
            return monture == null ? INCONNU : SANS_MOD;
        }
        final AbstractHorse dehors = trouver(player.server, monture);
        final AbstractHorse horse = dehors != null ? dehors : reconstruire(player.serverLevel(), monture);
        if (horse == null)
        {
            return SANS_MOD;
        }
        // Read again from the horse: the player may have changed its gear by hand since the window opened
        final Style avant = MontureEntites.style(horse, monture.style);
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        final Style style = demande.propre(monture.race, ville != null || avant.banniere());
        String refus = null;
        if (avant.sacoches() && !style.sacoches() && !MontureEntites.sacochesVides(horse))
        {
            refus = "Vide d'abord ses sacoches.";
        }
        else if (Ecuries.changement(avant, style) != vu)
        {
            refus = "Le prix a changé.";
        }
        else if (!payer(player, vu))
        {
            refus = CitePurse.of(player).refusal(vu);
        }
        else
        {
            MontureEntites.habiller(horse, avant, style, ville == null ? null : ville.getColonyFlag());
            // The coat is only known here: a photograph reads everything else from the horse
            monture.style = style;
            photographier(monture, horse);
            data.setDirty();
        }
        if (dehors == null)
        {
            MontureEntites.oublier(horse);
        }
        return refus;
    }

    /** Pays for its care: its rest ends now. */
    @Nullable
    public static String soigner(final ServerPlayer player, final UUID id)
    {
        final EcurieData data = EcurieData.get(player.server);
        final Monture monture = data.de(player.getUUID()).monture(id);
        if (monture == null)
        {
            return INCONNU;
        }
        if (monture.reste(maintenant(player.server)) == 0)
        {
            return null;
        }
        if (!payer(player, Ecuries.SOIN))
        {
            return CitePurse.of(player).refusal(Ecuries.SOIN);
        }
        monture.reposFin = 0;
        data.setDirty();
        return null;
    }

    @Nullable
    public static String revendre(final ServerPlayer player, final UUID id)
    {
        final EcurieData data = EcurieData.get(player.server);
        final EcurieData.Ecurie ecurie = data.de(player.getUUID());
        final Monture monture = ecurie.monture(id);
        if (monture == null || !disponible())
        {
            return monture == null ? INCONNU : SANS_MOD;
        }
        if (monture.offert)
        {
            return "Ton premier cheval ne se revend pas.";
        }
        final AbstractHorse dehors = trouver(player.server, monture);
        if (dehors != null && MontureEntites.attele(dehors))
        {
            return monture.nom() + " est attelé : détache d'abord sa charrette.";
        }
        rentrer(player.server, monture);
        final AbstractHorse horse = reconstruire(player.serverLevel(), monture);
        if (horse == null)
        {
            return SANS_MOD;
        }
        for (final ItemStack stack : MontureEntites.vider(horse))
        {
            if (!player.getInventory().add(stack))
            {
                player.drop(stack, false);
            }
        }
        MontureEntites.oublier(horse);
        ecurie.montures.remove(monture);
        if (monture.id.equals(ecurie.active))
        {
            final long t = maintenant(player.server);
            ecurie.active = ecurie.montures.isEmpty() ? null : ecurie.montures.stream().filter(m -> m.reste(t) == 0).findFirst().orElse(ecurie.montures.get(0)).id;
        }
        data.setDirty();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), Ecuries.revente(monture.race), change -> player.drop(change, false));
        return null;
    }

    /**
     * Puts the active horse, which is out, back in its box at the city's stables; it stays the player's mount. Hitched, its
     * cart is unhitched and given to the player, unless its chest holds something. When its body
     * cannot be found (an unloaded chunk, or removed by something else than this class), the box takes its last picture back:
     * that body is already stale by its generation, but a cart still harnessed to it is not brought back.
     */
    @Nullable
    public static String ranger(final ServerPlayer player)
    {
        if (!disponible())
        {
            return SANS_MOD;
        }
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).trouver(player.getUUID());
        final Monture monture = ecurie == null ? null : ecurie.active();
        if (monture == null)
        {
            return "Tu n'as pas encore de monture.";
        }
        if (!monture.dehors)
        {
            return monture.nom() + " est déjà dans son box.";
        }
        final AbstractHorse dehors = trouver(player.server, monture);
        if (dehors != null && MontureEntites.attele(dehors))
        {
            // At the stable-master's the cart is unhitched for the player, as long as nothing would be lost with it
            if (!MontureEntites.coffreCharretteVide(dehors))
            {
                return monture.nom() + " est attelé et le coffre de sa charrette n'est pas vide : vide-le d'abord.";
            }
            rendre(player, MontureEntites.deteler(dehors));
            player.displayClientMessage(Component.literal("Sa charrette est dans ton inventaire."), true);
        }
        rentrer(player.server, monture);
        return null;
    }

    // ------------------------------------------------------------------------------------------------ Freshly shod

    /** The speed bonus of a horse leaving the city's stables from level {@link Ecuries#NIVEAU_FERRE}: one id, easy to take out. */
    private static final ResourceLocation FERRE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ferre_de_frais");
    private static final double FERRE_BONUS = 0.10;
    /** Overworld game time the bonus ends at, in the horse's persistent data: a body brought back by its chunk gets it again. */
    private static final String FERRE_FIN = "interregne_ferre_fin";
    private static final int FERRE_VERIFICATION = 20;

    /** Shod horses in the world and when their bonus ends; a body not loaded any more is dropped and checked again as it joins. */
    private static final Map<UUID, Long> FERRES = new HashMap<>();

    /** Freshly shod: +10 % speed for {@link Ecuries#FERRE_MINUTES} minutes. For the city's stables to call as a horse leaves them. */
    public static void ferrer(final AbstractHorse horse)
    {
        final MinecraftServer server = horse.getServer();
        if (server == null)
        {
            return;
        }
        final long fin = maintenant(server) + Ecuries.FERRE_MINUTES * 60 * 20L;
        horse.getPersistentData().putLong(FERRE_FIN, fin);
        appliquerFerre(horse, fin);
    }

    public static boolean ferre(final AbstractHorse horse)
    {
        final AttributeInstance vitesse = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        return vitesse != null && vitesse.hasModifier(FERRE);
    }

    private static void appliquerFerre(final AbstractHorse horse, final long fin)
    {
        final AttributeInstance vitesse = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        if (vitesse != null)
        {
            // Transient: never in a saved body, so a picture or a chunk never keeps it past its end
            vitesse.addOrUpdateTransientModifier(new AttributeModifier(FERRE, FERRE_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            FERRES.put(horse.getUUID(), fin);
        }
    }

    private static void deferrer(final AbstractHorse horse)
    {
        horse.getPersistentData().remove(FERRE_FIN);
        final AttributeInstance vitesse = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        if (vitesse != null)
        {
            vitesse.removeModifier(FERRE);
        }
    }

    /** Takes the bonus off every horse whose time is up at {@code t}. */
    public static void finirFerres(final MinecraftServer server, final long t)
    {
        FERRES.entrySet().removeIf(e -> {
            if (e.getValue() > t)
            {
                return false;
            }
            for (final ServerLevel level : server.getAllLevels())
            {
                if (level.getEntity(e.getKey()) instanceof AbstractHorse horse)
                {
                    deferrer(horse);
                }
            }
            return true;
        });
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (!FERRES.isEmpty() && event.getServer().getTickCount() % FERRE_VERIFICATION == 0)
        {
            finirFerres(event.getServer(), maintenant(event.getServer()));
        }
    }

    // ------------------------------------------------------------------------------------------------ The whistle

    /** Why no horse can come to this player here (arena, assault, dungeon), or null. */
    @Nullable
    public static String interdit(final ServerPlayer player)
    {
        if (ArenaSessions.inGame(player) || ArenaDimensions.isArena(player.level()))
        {
            return "Ta monture ne peut pas te rejoindre dans l'arène.";
        }
        if (enAssaut(player))
        {
            return "Ta monture ne peut pas te rejoindre pendant une bataille.";
        }
        final var dimension = player.level().dimension();
        // The dungeons are dimensions of their own, as the arenas are: a horse only comes in the three worlds of the game
        if (dimension != Level.OVERWORLD && dimension != Level.NETHER && dimension != Level.END)
        {
            return "Ta monture ne peut pas te rejoindre ici.";
        }
        return null;
    }

    /** Is this player one of the two sides of a running assault, or on the ground of the besieged city? */
    public static boolean enAssaut(final ServerPlayer player)
    {
        final List<IColony[]> assauts = WarAssaults.running();
        if (assauts.isEmpty())
        {
            return false;
        }
        for (final IColony[] camps : assauts)
        {
            if (Membership.isMember(camps[0], player) || Membership.isMember(camps[1], player) || camps[1].isCoordInColony(player.level(), player.blockPosition()))
            {
                return true;
            }
        }
        return false;
    }

    public static boolean enCombat(final Entity entity)
    {
        return entity instanceof ServerPlayer player && (ArenaSessions.inGame(player) || ArenaDimensions.isArena(player.level()) || enAssaut(player));
    }

    /** The player whistles: the answer is said to them. */
    public static void siffler(final ServerPlayer player)
    {
        final String refus = appeler(player);
        if (refus != null)
        {
            player.displayClientMessage(Component.literal(refus), true);
        }
    }

    /** The whistle; the horses shown in the town's boxes follow when the horse comes. */
    @Nullable
    public static String appeler(final ServerPlayer player)
    {
        final String refus = venir(player);
        if (refus == null)
        {
            EcurieVille.envoyer(player);
        }
        return refus;
    }

    private static boolean atteint(final AbstractHorse horse, final ServerPlayer player)
    {
        if (horse.distanceToSqr(player) < 16)
        {
            return true;
        }
        final var chemin = horse.getNavigation().createPath(player, 2);
        return chemin != null && chemin.canReach();
    }

    @Nullable
    private static String venir(final ServerPlayer player)
    {
        if (!disponible())
        {
            return SANS_MOD;
        }
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).de(player.getUUID());
        final Monture monture = ecurie.active();
        if (monture == null)
        {
            return "Tu n'as pas encore de monture.";
        }
        final String refus = interdit(player);
        if (refus != null)
        {
            return refus;
        }
        if (monture.reste(maintenant(player.server)) > 0)
        {
            return seRepose(monture, player.server);
        }
        final AbstractHorse horse = trouver(player.server, monture);
        if (horse != null)
        {
            if (player.getVehicle() == horse)
            {
                return null;
            }
            if (MontureEntites.attele(horse))
            {
                return monture.nom() + " est attelé : détache d'abord sa charrette.";
            }
            // Behind a fence (the town hall founded from the saddle closes on it), it would follow without ever coming: it is fetched
            if (horse.level() == player.level() && horse.distanceToSqr(player) <= PROCHE_SQ && atteint(horse, player))
            {
                horse.ejectPassengers();
                MontureEntites.suivre(horse);
                return null;
            }
        }
        final AbstractHorse venu = preparer(player, monture);
        if (venu == null)
        {
            return SANS_MOD;
        }
        if (MontureEntites.attele(venu))
        {
            // Still harnessed in its box (wounded while hitched): it comes without its cart, which goes back to its owner
            rendre(player, MontureEntites.deteler(venu));
        }
        final Vec3 place = MontureEntites.place(venu, player.blockPosition());
        if (place == null)
        {
            return monture.nom() + " n'a pas la place de te rejoindre ici.";
        }
        if (horse != null)
        {
            rentrer(player.server, monture);
            return sortir(player, monture, place);
        }
        return sortir(player, monture, venu, place);
    }

    @Nullable
    private static String sortir(final ServerPlayer player, final Monture monture, final Vec3 place)
    {
        final AbstractHorse horse = preparer(player, monture);
        return horse == null ? SANS_MOD : sortir(player, monture, horse, place);
    }

    @Nullable
    private static String sortir(final ServerPlayer player, final Monture monture, final AbstractHorse horse, final Vec3 place)
    {
        horse.moveTo(place.x, place.y, place.z, player.getYRot(), 0);
        if (!player.serverLevel().addFreshEntity(horse))
        {
            return monture.nom() + " n'a pas la place de te rejoindre ici.";
        }
        monture.dehors = true;
        EcurieData.get(player.server).setDirty();
        MontureEntites.suivre(horse);
        return null;
    }

    /** What became of their horse, for a player who wakes after a death; null without one. */
    @Nullable
    public static Component apresLaMort(final ServerPlayer player)
    {
        final Monture monture = disponible() ? EcurieData.get(player.server).de(player.getUUID()).active() : null;
        if (monture == null)
        {
            return null;
        }
        if (monture.reste(maintenant(player.server)) > 0)
        {
            return Component.literal(seRepose(monture, player.server));
        }
        // During an assault the whistle is refused
        return interdit(player) != null ? Component.literal(monture.nom() + " est sauf.")
                 : Component.literal(monture.nom() + " est sauf : siffle-le, touche ").append(Component.keybind("key.icys-better-horses.call")).append(".");
    }

    private static String seRepose(final Monture monture, final MinecraftServer server)
    {
        return monture.nom() + " se repose encore : " + Ecuries.duree((monture.reste(maintenant(server)) + 19) / 20) + ".";
    }

    // ------------------------------------------------------------------------------------------------ The entity

    @Nullable
    public static AbstractHorse trouver(final MinecraftServer server, final Monture monture)
    {
        for (final ServerLevel level : server.getAllLevels())
        {
            if (level.getEntity(monture.id) instanceof AbstractHorse horse && !horse.isRemoved())
            {
                return horse;
            }
        }
        return null;
    }

    /** Puts the active horse to rest as a wound would, for tests. */
    static boolean reposer(final ServerPlayer player, final int secondes)
    {
        final Monture monture = EcurieData.get(player.server).de(player.getUUID()).active();
        if (monture == null)
        {
            return false;
        }
        monture.blesse = true;
        monture.reposDuree = secondes * 20L;
        monture.reposFin = maintenant(player.server) + monture.reposDuree;
        rentrer(player.server, monture);
        return true;
    }

    /** Takes the horse out of the world, if it is there, keeping its picture. */
    static void rentrer(final MinecraftServer server, final Monture monture)
    {
        final AbstractHorse horse = trouver(server, monture);
        if (horse != null)
        {
            horse.ejectPassengers();
            horse.dropLeash(true, true);
            // Its cart leaves the world with it, or it would stay behind for good; the harness keeps it for the next way out
            MontureEntites.retirerCharrette(horse);
            photographier(monture, horse);
        }
        // Loaded or not, the body that is out there is no longer the right one
        monture.generation++;
        monture.dehors = false;
        EcurieData.get(server).setDirty();
        if (horse != null)
        {
            horse.discard();
        }
    }

    private static void photographier(final Monture monture, final AbstractHorse horse)
    {
        monture.style = MontureEntites.style(horse, monture.style);
        monture.lien = MontureEntites.lien(horse);
        final CompoundTag corps = horse.saveWithoutId(new CompoundTag());
        corps.remove("Passengers");
        corps.remove("leash");
        monture.corps = corps;
        monture.apparence = MontureEntites.apparence(horse);
    }

    /** The horse as its last picture shows it, not in the world. */
    @Nullable
    private static AbstractHorse reconstruire(final ServerLevel level, final Monture monture)
    {
        final AbstractHorse horse = MontureEntites.creer(level, monture.race);
        if (horse != null)
        {
            horse.load(monture.corps);
            horse.setUUID(monture.id);
        }
        return horse;
    }

    /** The horse ready to come out: the body that now counts, healed if it has rested. */
    @Nullable
    private static AbstractHorse preparer(final ServerPlayer player, final Monture monture)
    {
        final AbstractHorse horse = reconstruire(player.serverLevel(), monture);
        if (horse == null)
        {
            return null;
        }
        if (monture.blesse)
        {
            horse.removeAllEffects();
            horse.clearFire();
            horse.setHealth(horse.getMaxHealth());
        }
        horse.setDeltaMovement(Vec3.ZERO);
        horse.fallDistance = 0;
        final CompoundTag tag = new CompoundTag();
        tag.putUUID(PROPRIO, player.getUUID());
        tag.putInt(GENERATION, monture.generation);
        horse.getPersistentData().put(TAG, tag);
        return horse;
    }

    /** The record of this entity when it is the body that counts; null for any other horse and for an old copy. */
    @Nullable
    public static Monture de(final Entity entity)
    {
        final MinecraftServer server = entity.getServer();
        if (server == null || !(entity instanceof AbstractHorse) || !entity.getPersistentData().contains(TAG))
        {
            return null;
        }
        final CompoundTag tag = entity.getPersistentData().getCompound(TAG);
        final EcurieData.Ecurie ecurie = EcurieData.get(server).trouver(tag.getUUID(PROPRIO));
        final Monture monture = ecurie == null ? null : ecurie.monture(entity.getUUID());
        return monture != null && monture.generation == tag.getInt(GENERATION) ? monture : null;
    }

    /** Fired after the horse mod's own order at the dismount: the one chosen in the saddle has the last word. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDescente(final EntityMountEvent event)
    {
        if (event.isDismounting() && !event.getLevel().isClientSide() && event.getEntityMounting() instanceof ServerPlayer
              && event.getEntityBeingMounted() instanceof AbstractHorse horse && disponible())
        {
            MontureEntites.rendreOrdre(horse);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractHorse horse && horse.getPersistentData().contains(TAG))
        {
            final Monture monture = de(horse);
            if (monture == null)
            {
                event.setCanceled(true);
            }
            else
            {
                if (monture.blesse)
                {
                    monture.blesse = false;
                    EcurieData.get(horse.getServer()).setDirty();
                }
                if (horse.getPersistentData().contains(FERRE_FIN))
                {
                    final long fin = horse.getPersistentData().getLong(FERRE_FIN);
                    if (fin > maintenant(horse.getServer()))
                    {
                        appliquerFerre(horse, fin);
                    }
                    else
                    {
                        deferrer(horse);
                    }
                }
            }
        }
    }

    /** Its chunk unloads, its rider logs out: the picture is taken then, so a whistle can bring it back from anywhere. */
    @SubscribeEvent
    public static void onLeave(final EntityLeaveLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractHorse horse)
        {
            final Monture monture = de(horse);
            if (monture != null)
            {
                photographier(monture, horse);
                EcurieData.get(horse.getServer()).setDirty();
            }
        }
    }

    /** A horse does not die: wounded, it goes back to its box and rests. Nothing falls, nothing is lost. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(final LivingDeathEvent event)
    {
        final Monture monture = event.getEntity().level().isClientSide() ? null : de(event.getEntity());
        if (monture == null)
        {
            return;
        }
        event.setCanceled(true);
        final MinecraftServer server = event.getEntity().getServer();
        final UUID proprietaire = event.getEntity().getPersistentData().getCompound(TAG).getUUID(PROPRIO);
        event.getEntity().setHealth(1);
        monture.blesse = true;
        final ServerPlayer player = server.getPlayerList().getPlayer(proprietaire);
        monture.reposDuree = Ecuries.repos(niveauEcurie(server, proprietaire)) * 20L;
        monture.reposFin = maintenant(server) + monture.reposDuree;
        rentrer(server, monture);
        if (player != null)
        {
            EcurieVille.envoyer(player);
            player.displayClientMessage(Component.literal(monture.nom() + " est blessé : il se repose " + Ecuries.duree(monture.reposDuree / 20) + " à l'écurie."), true);
        }
    }
}
