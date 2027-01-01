package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonStats;
import fr.kodistan.interregne.politics.AllyAid;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.DefenseVille;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /war mesure <attaquante> <défenseure>} : ce que valent vraiment une troupe d'assaut et un garde du même niveau. À chaque
 * niveau, un duel en boîte fermée au-dessus de la ville (légionnaire contre légionnaire, puis archère contre archère), mené par
 * leurs vraies IA ; un dernier passage oppose des troupes de niveau 5 au contingent d'une alliée de niveau 5, dans une ville aux
 * écoles de niveau 1. Les deux camps sont soignés à chaque tick, et chaque coup se lit sur la vie perdue : armure, plafonds et
 * temps d'invulnérabilité compris. Table dans {@code releves/mesure-troupes.csv} et {@code .txt} du dossier du serveur.
 * <p>
 * Dev seulement, sur un monde de test : les gardes déjà en place ne sont pas touchés, les écoles retrouvent leur niveau.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MesureTroupes
{
    private static final int NIVEAUX = 5;
    /** Le contingent d'une alliée : son niveau à lui, dans une ville dont les écoles sont au niveau 1. */
    private static final int NIVEAU_CONTINGENT = 5;
    private static final int ECHAUFFEMENT = 80;
    private static final int DUREE = 1200;
    /** Au-dessus du centre de la ville : assez haut pour ses toits, assez bas pour la zone que ses gardes tiennent. */
    private static final int HAUTEUR = 34;
    /** Demi-largeur intérieure et longueur de chaque boîte : au contact pour l'épée, à portée pour l'arc. */
    private static final int LARGE = 3;
    private static final int[] LONG = {7, 13};
    /** Dix fois la vitesse normale : au-delà, les chemins, calculés à part, arrivent en retard et un duel au contact s'étire. */
    private static final float TICKS_PAR_SECONDE = 200;
    /** Demi-largeur du tirage vanilla d'une flèche, en radians, par point d'écart ({@code Projectile#getMovementToShoot}). */
    private static final double TRIANGLE = 0.0172275;

    /** Un combattant : ce qu'il encaisse et ce qu'il tire. */
    private static final class Camp
    {
        final LivingEntity qui;
        double pv;
        double armure;
        /** Coups de l'adversaire arrivés sur lui, avant armure (après le plafond de 20 % d'un habitant). */
        double porte;
        int arrives;
        /** Vie perdue sous ces coups. */
        double perdu;
        int touches;
        double autres;
        boolean frappe;
        final List<Integer> instants = new ArrayList<>();
        final List<Integer> tirs = new ArrayList<>();
        final List<Double> ecarts = new ArrayList<>();
        double vitesse;
        int sorties;
        int mortels;

        Camp(final LivingEntity qui)
        {
            this.qui = qui;
        }
    }

    /** @param arme {@link Garrison#LEGIONNAIRE} ou {@link Garrison#ARCHERE} */
    private record Duel(int arme, BlockPos sol, Camp attaque, Camp defense)
    {
    }

    /** Ce que faisait une tour avant que ses gardes tiennent les boîtes. */
    private record Poste(@Nullable BlockPos pos, String tache)
    {
    }

    /** Une ligne de la table : ce combattant face à son égal d'en face. */
    private record Ligne(int niveau, int arme, String camp, Camp lui, Camp autre)
    {
        double parCoup()
        {
            return autre.touches == 0 ? 0 : autre.perdu / autre.touches;
        }

        /** Ticks entre deux coups portés : entre deux flèches pour une archère, entre deux coups arrivés pour un légionnaire. */
        double cadence()
        {
            final List<Integer> t = arme == Garrison.ARCHERE ? lui.tirs : autre.instants;
            return t.size() < 2 ? 0 : (t.getLast() - t.getFirst()) / (double) (t.size() - 1);
        }

        double parSeconde()
        {
            return autre.perdu * 20 / DUREE;
        }

        /** Écart horizontal moyen de ses flèches autour de la cible, en degrés. */
        double visee()
        {
            return Math.toDegrees(Math.sqrt(lui.ecarts.stream().mapToDouble(e -> e * e).average().orElse(0)));
        }

        /** Le même, dans l'unité de {@code AbstractArrow.shoot} : 2,0 pour une troupe d'assaut le 31/12. */
        double inaccuracy()
        {
            return Math.toRadians(visee()) * Math.sqrt(6) / TRIANGLE;
        }

        double precision()
        {
            return lui.tirs.isEmpty() ? 0 : Math.min(1, autre.arrives / (double) lui.tirs.size());
        }
    }

    private static final class Mesure
    {
        final ServerLevel level;
        final IColony attaquante;
        final IColony ville;
        final Map<IBuilding, Integer> ecoles = new HashMap<>();
        final Map<BlockPos, BlockState> avant = new HashMap<>();
        final List<Ligne> lignes = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        final Map<AbstractBuildingGuards, Poste> postes = new HashMap<>();
        final List<ICitizenData> engages = new ArrayList<>();
        final BlockPos sol;
        final float vitesse;
        @Nullable
        Duel duel;
        /** Deux par niveau, une arme à la fois (une archère vise tout ce qu'elle sait à portée), puis deux pour le contingent. */
        int manche = -1;
        int tick = -1;
        int attente;
        boolean guerreOuverte;

        Mesure(final ServerLevel level, final IColony attaquante, final IColony ville)
        {
            this.level = level;
            this.attaquante = attaquante;
            this.ville = ville;
            this.sol = ville.getCenter().above(HAUTEUR);
            this.vitesse = level.getServer().tickRateManager().tickrate();
        }

        boolean contingent()
        {
            return manche / 2 >= NIVEAUX;
        }

        int niveau()
        {
            return contingent() ? NIVEAU_CONTINGENT : manche / 2 + 1;
        }

        int arme()
        {
            return manche % 2;
        }

        @Nullable
        Camp camp(@Nullable final Entity qui)
        {
            return duel == null || qui == null ? null : duel.attaque().qui == qui ? duel.attaque() : duel.defense().qui == qui ? duel.defense() : null;
        }

        Camp autre(final Camp camp)
        {
            return camp == duel.attaque() ? duel.defense() : duel.attaque();
        }
    }

    @Nullable
    private static Mesure mesure;

    private MesureTroupes()
    {
    }

    /** Vrai pendant une mesure : ses duels ne sont pas une bataille ({@link ReleveBataille}). */
    public static boolean enCours()
    {
        return mesure != null;
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        // Même mot que WarCommands : Brigadier réunit les deux branches
        event.getDispatcher().register(Commands.literal("war").requires(source -> source.hasPermission(2))
          .then(Commands.literal("mesure")
            .then(Commands.argument("attaquante", IntegerArgumentType.integer(1))
              .then(Commands.argument("defenseure", IntegerArgumentType.integer(1))
                .executes(ctx -> lancer(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "attaquante"), IntegerArgumentType.getInteger(ctx, "defenseure")))))));
    }

    private static int lancer(final CommandSourceStack source, final int a, final int d)
    {
        final ServerLevel level = source.getServer().overworld();
        final IColony attaquante = IColonyManager.getInstance().getColonyByWorld(a, level);
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(d, level);
        final String refus = mesure != null ? "Une mesure tourne déjà."
          : attaquante == null || ville == null || a == d ? "Deux villes différentes, par leur numéro (/mc colony list)."
          : WarAssaults.hasAssault(ville) ? "Cette ville subit un assaut."
          : Garrison.troopLevel(ville, Garrison.LEGIONNAIRE) == 0 || Garrison.troopLevel(ville, Garrison.ARCHERE) == 0
              ? "Il faut une Académie de combat et une Archerie dans la ville défenseure (/garnison poser)." : null;
        if (refus != null)
        {
            source.sendFailure(Component.literal(refus));
            return 0;
        }
        final Mesure m = new Mesure(level, attaquante, ville);
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            final String type = b.getBuildingType().getRegistryName().getPath();
            if (type.equals(Garrison.hut(Garrison.LEGIONNAIRE)) || type.equals(Garrison.hut(Garrison.ARCHERE)))
            {
                m.ecoles.put(b, b.getBuildingLevel());
            }
        }
        mesure = m;
        source.getServer().tickRateManager().setTickRate(TICKS_PAR_SECONDE);
        source.sendSystemMessage(Component.literal("Mesure des troupes lancée : [mesure] dans le journal, table dans releves/mesure-troupes.txt."));
        return 1;
    }

    /** Une boîte de barrières fermée, au sol de pierre : ni fuite, ni flèche, ni regard d'une boîte à l'autre. */
    private static void boite(final Mesure m, final BlockPos sol, final int longueur)
    {
        final int demi = longueur / 2 + 1;
        for (final BlockPos p : BlockPos.betweenClosed(sol.offset(-demi, 0, -LARGE - 1), sol.offset(demi, 5, LARGE + 1)))
        {
            final int dy = p.getY() - sol.getY();
            final boolean bord = Math.abs(p.getX() - sol.getX()) == demi || Math.abs(p.getZ() - sol.getZ()) == LARGE + 1 || dy == 5;
            m.avant.putIfAbsent(p.immutable(), m.level.getBlockState(p));
            m.level.setBlock(p, dy == 0 ? Blocks.SMOOTH_STONE.defaultBlockState() : bord ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState(),
              Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(final ServerTickEvent.Post event)
    {
        final Mesure m = mesure;
        if (m == null)
        {
            return;
        }
        try
        {
            pas(event.getServer(), m);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("[mesure] échec", e);
            m.notes.add("ÉCHEC : " + e);
            finir(event.getServer(), m);
        }
    }

    private static void pas(final MinecraftServer server, final Mesure m)
    {
        if (m.attente > 0)
        {
            m.attente--;
            return;
        }
        if (m.tick < 0)
        {
            if (++m.manche >= (NIVEAUX + 1) * 2)
            {
                finir(server, m);
                return;
            }
            commencer(server, m);
            m.tick = 0;
            return;
        }
        m.tick++;
        suivre(m, m.duel, m.duel.attaque());
        suivre(m, m.duel, m.duel.defense());
        if (m.tick >= ECHAUFFEMENT + DUREE)
        {
            ranger(server, m);
        }
    }

    private static void commencer(final MinecraftServer server, final Mesure m)
    {
        final int niveau = m.niveau();
        final int arme = m.arme();
        m.ecoles.keySet().forEach(ecole -> ecole.setBuildingLevel(m.contingent() ? 1 : niveau));
        boite(m, m.sol, LONG[arme]);
        final ICitizenData garde = m.contingent() ? contingent(server, m, arme, niveau) : Garrison.enlistGuest(server, m.ville, arme, niveau);
        if (garde == null)
        {
            throw new IllegalStateException("aucun garde " + nom(arme) + " : la ville n'a ni tour ni caserne");
        }
        m.engages.add(garde);
        if (garde.getWorkBuilding() instanceof final AbstractBuildingGuards tour)
        {
            // Un garde ne poursuit que près de son poste
            m.postes.putIfAbsent(tour, new Poste(tour.getGuardPos(), tour.getSetting(AbstractBuildingGuards.GUARD_TASK).getValue()));
            tour.setGuardPos(m.sol.above());
            tour.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.GUARD);
        }
        GarrisonStats.pretAuCombat(server, m.ville, garde);
        // La ville contre elle-même (comme /war assault) : ni verrou, ni étendard, ni guerre perdue
        final List<Integer> un = List.of(niveau);
        final String refus = WarAssaults.launch(m.level, m.ville, m.ville, null, arme == Garrison.LEGIONNAIRE ? un : List.of(), arme == Garrison.ARCHERE ? un : List.of(), m.sol.above(), false);
        if (refus != null)
        {
            throw new IllegalStateException("assaut refusé : " + refus);
        }
        // Le poste que la ville lui donnerait est hors de la boîte : il n'y frapperait personne
        DefenseVille.fermer(m.ville.getID());
        final List<AssaultTroop> troupes = WarAssaults.troopsOf(m.ville);
        if (troupes.size() != 1)
        {
            throw new IllegalStateException(troupes.size() + " troupes au lieu d'une");
        }
        m.duel = new Duel(arme, m.sol, new Camp(troupes.getFirst()), new Camp(garde.getEntity().orElseThrow(() -> new IllegalStateException("garde " + nom(arme) + " absent du monde"))));
        placer(m.duel, m.duel.attaque());
        placer(m.duel, m.duel.defense());
    }

    /** Le vrai chemin d'un contingent ({@link AllyAid}), à un seul soldat ; il reste tant qu'une guerre vise la ville. */
    @Nullable
    private static ICitizenData contingent(final MinecraftServer server, final Mesure m, final int arme, final int niveau)
    {
        Wars.get(server).declare(m.attaquante.getID(), m.ville.getID(), m.level.getGameTime());
        m.guerreOuverte = true;
        final ICitizenData[] garde = new ICitizenData[1];
        final AllyAid aide = AllyAid.get(server);
        aide.refill(m.attaquante.getID(), m.ville.getID(), true, prix -> true);
        aide.engage(m.ville.getID(), aidant -> aidant == m.attaquante.getID(), (aidant, sorte) -> {
            if (sorte != arme || garde[0] != null)
            {
                return null;
            }
            garde[0] = Garrison.enlistGuest(server, m.ville, arme, niveau);
            return garde[0] == null ? null : new AllyAid.Guest(aidant, garde[0].getId(), garde[0].getUUID(), arme);
        });
        return garde[0];
    }

    private static void placer(final Duel duel, final Camp camp)
    {
        final double x = duel.sol().getX() + 0.5 + (camp == duel.attaque() ? -1 : 1) * (LONG[duel.arme()] / 2 - 1);
        camp.qui.teleportTo(x, duel.sol().getY() + 1, duel.sol().getZ() + 0.5);
    }

    /** La vie perdue pendant ce tick, puis un soin complet. */
    private static void suivre(final Mesure m, final Duel duel, final Camp camp)
    {
        if (camp.qui.isRemoved())
        {
            throw new IllegalStateException("un combattant a disparu : " + camp.qui.getName().getString() + " (" + nom(duel.arme()) + ", niveau " + m.niveau() + ")");
        }
        final double perdu = camp.qui.getMaxHealth() - camp.qui.getHealth();
        if (m.tick > ECHAUFFEMENT && perdu > 0.001)
        {
            if (camp.frappe)
            {
                camp.perdu += perdu;
                camp.touches++;
                camp.instants.add(m.tick);
            }
            else
            {
                camp.autres += perdu;
            }
        }
        camp.frappe = false;
        camp.qui.setHealth(camp.qui.getMaxHealth());
        camp.pv = camp.qui.getMaxHealth();
        camp.armure = camp.qui.getAttributeValue(Attributes.ARMOR);
        final int demi = LONG[duel.arme()] / 2 + 1;
        if (!new AABB(duel.sol()).inflate(demi, 5, LARGE + 1).contains(camp.qui.position()))
        {
            camp.sorties++;
            placer(duel, camp);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCoup(final LivingIncomingDamageEvent event)
    {
        final Mesure m = mesure;
        if (m == null || event.getEntity().level().isClientSide)
        {
            return;
        }
        final Camp victime = m.camp(event.getEntity());
        if (victime != null && event.getSource().getEntity() == m.autre(victime).qui)
        {
            victime.frappe = true;
            if (m.tick > ECHAUFFEMENT)
            {
                victime.arrives++;
                victime.porte += event.getAmount();
            }
        }
    }

    /** Un coup qui tuerait se compte comme les autres, et le duel continue. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMort(final LivingDeathEvent event)
    {
        final Camp camp = mesure == null || event.getEntity().level().isClientSide ? null : mesure.camp(event.getEntity());
        if (camp != null)
        {
            event.setCanceled(true);
            camp.mortels++;
        }
    }

    @SubscribeEvent
    public static void onFleche(final EntityJoinLevelEvent event)
    {
        final Mesure m = mesure;
        if (m == null || m.tick <= ECHAUFFEMENT || event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow fleche))
        {
            return;
        }
        final Camp camp = m.camp(fleche.getOwner());
        if (camp == null)
        {
            return;
        }
        final LivingEntity cible = m.autre(camp).qui;
        camp.tirs.add(m.tick);
        camp.vitesse += fleche.getDeltaMovement().length();
        // À plat : la hausse que chaque tireur donne à sa flèche n'est pas une erreur de visée
        final double vers = Math.atan2(cible.getZ() - fleche.getZ(), cible.getX() - fleche.getX());
        final double part = Math.atan2(fleche.getDeltaMovement().z, fleche.getDeltaMovement().x);
        camp.ecarts.add(Math.toRadians(Mth.wrapDegrees(Math.toDegrees(part - vers))));
    }

    private static void ranger(final MinecraftServer server, final Mesure m)
    {
        final Duel duel = m.duel;
        final int niveau = m.niveau();
        final Ligne attaque = new Ligne(niveau, duel.arme(), "attaque", duel.attaque(), duel.defense());
        final Ligne defense = new Ligne(niveau, duel.arme(), m.contingent() ? "contingent" : "défense", duel.defense(), duel.attaque());
        for (final Ligne l : List.of(attaque, defense))
        {
            m.lignes.add(l);
            final String qui = l.camp + " " + nom(l.arme) + " niveau " + niveau;
            if (l.lui.touches == 0)
            {
                m.notes.add("ÉCHEC : aucun coup encaissé par " + qui);
            }
            if (l.lui.mortels > 0)
            {
                m.notes.add(qui + " : mort d'un seul coup " + l.lui.mortels + " fois, sa perte par coup s'arrête à sa vie");
            }
            if (l.lui.sorties > 0 || l.lui.autres > 0)
            {
                m.notes.add(String.format(Locale.ROOT, "%s : sorti %d fois de sa boîte, %.1f PV perdus autrement que sous un coup", qui, l.lui.sorties, l.lui.autres));
            }
        }
        InterregneMod.LOGGER.info("[mesure] {} niveau {}{} mesuré", nom(duel.arme()), niveau, m.contingent() ? " (contingent allié)" : "");
        nettoyer(server, m);
        m.tick = -1;
        m.attente = Math.max(m.attente, 20);
    }

    private static void nettoyer(final MinecraftServer server, final Mesure m)
    {
        if (WarAssaults.hasAssault(m.ville))
        {
            WarAssaults.recall(m.ville, m.ville.getID());
        }
        m.duel = null;
        if (m.guerreOuverte)
        {
            // Le contingent repart de lui-même, sa réserve de mesure est oubliée
            m.guerreOuverte = false;
            Wars.get(server).end(m.attaquante.getID(), m.ville.getID());
            m.attente = 60;
        }
        else
        {
            m.engages.forEach(garde -> Garrison.dismiss(server, m.ville, garde));
        }
        m.engages.clear();
    }

    private static void finir(final MinecraftServer server, final Mesure m)
    {
        mesure = null;
        nettoyer(server, m);
        AllyAid.get(server).forget(m.attaquante.getID(), m.ville.getID());
        m.ecoles.forEach(IBuilding::setBuildingLevel);
        m.postes.forEach((tour, poste) -> {
            tour.setGuardPos(poste.pos());
            tour.getSetting(AbstractBuildingGuards.GUARD_TASK).set(poste.tache());
        });
        m.avant.forEach((pos, etat) -> m.level.setBlock(pos, etat, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        server.tickRateManager().setTickRate(m.vitesse);
        final Path dossier = server.getServerDirectory().resolve("releves");
        try
        {
            Files.createDirectories(dossier);
            Files.write(dossier.resolve("mesure-troupes.csv"), csv(m), StandardCharsets.UTF_8);
            Files.write(dossier.resolve("mesure-troupes.txt"), texte(m), StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[mesure] table non écrite", e);
        }
        final boolean rate = m.lignes.size() != (NIVEAUX + 1) * 4 || m.notes.stream().anyMatch(n -> n.startsWith("ÉCHEC"));
        InterregneMod.LOGGER.info("[mesure] {} : {} lignes dans {}", rate ? "ÉCHEC" : "finie", m.lignes.size(), dossier.resolve("mesure-troupes.txt"));
    }

    private static List<String> csv(final Mesure m)
    {
        final List<String> out = new ArrayList<>();
        out.add("niveau;arme;camp;pv;armure;coup_avant_armure;perdu_par_coup;cadence_ticks;perdu_par_seconde;coups;tirs;precision;ecart_degres;ecart_vanilla;vitesse_fleche");
        for (final Ligne l : m.lignes)
        {
            out.add(String.format(Locale.ROOT, "%d;%s;%s;%.1f;%.1f;%.2f;%.2f;%.1f;%.2f;%d;%d;%.2f;%.2f;%.2f;%.2f", l.niveau, nom(l.arme), l.camp, l.lui.pv, l.lui.armure,
              l.autre.arrives == 0 ? 0 : l.autre.porte / l.autre.arrives, l.parCoup(), l.cadence(), l.parSeconde(), l.autre.touches, l.lui.tirs.size(), l.precision(), l.visee(), l.inaccuracy(),
              l.lui.tirs.isEmpty() ? 0 : l.lui.vitesse / l.lui.tirs.size()));
        }
        return out;
    }

    private static List<String> texte(final Mesure m)
    {
        final List<String> out = new ArrayList<>();
        out.add("Même niveau, même arme : ce que chaque camp inflige à l'autre, mesuré sur " + DUREE / 20 + " s de duel par niveau.");
        out.add("« Perdu » : vie réellement perdue par l'adversaire (armure, plafonds et invulnérabilité compris). « Coup » : le même coup avant l'armure.");
        out.add("");
        out.add(String.format("%-3s %-11s %-10s %4s %6s %6s %11s %8s %8s %6s %6s %9s", "niv", "arme", "camp", "PV", "armure", "coup", "perdu/coup", "cadence", "perdu/s", "tirs", "au but", "écart"));
        for (final Ligne l : m.lignes)
        {
            out.add(String.format(Locale.ROOT, "%-3d %-11s %-10s %4.1f %6.1f %6.2f %11.2f %8.1f %8.2f %6s %6s %9s", l.niveau, nom(l.arme), l.camp, l.lui.pv, l.lui.armure,
              l.autre.arrives == 0 ? 0 : l.autre.porte / l.autre.arrives, l.parCoup(), l.cadence(), l.parSeconde(), l.lui.tirs.isEmpty() ? "-" : l.lui.tirs.size(),
              l.lui.tirs.isEmpty() ? "-" : Math.round(l.precision() * 100) + " %", l.lui.tirs.isEmpty() ? "-" : String.format(Locale.ROOT, "%.1f", l.inaccuracy())));
        }
        out.add("");
        out.add("Attaque comparée à la défense (0 % = égalité) :");
        for (int i = 0; i + 1 < m.lignes.size(); i += 2)
        {
            final Ligne a = m.lignes.get(i);
            final Ligne d = m.lignes.get(i + 1);
            out.add(String.format("  niveau %d %-11s contre %-10s : PV %s, armure %s, perdu/coup %s, cadence %s, perdu/s %s", a.niveau, nom(a.arme), d.camp, ecart(a.lui.pv, d.lui.pv),
              ecart(a.lui.armure, d.lui.armure), ecart(a.parCoup(), d.parCoup()), ecart(a.cadence(), d.cadence()), ecart(a.parSeconde(), d.parSeconde())));
        }
        out.add("");
        out.add(m.notes.isEmpty() ? "Rien à signaler." : String.join(System.lineSeparator(), m.notes));
        return out;
    }

    private static String ecart(final double attaque, final double defense)
    {
        return attaque == defense ? "0 %" : defense == 0 ? "-" : String.format("%+d %%", Math.round((attaque / defense - 1) * 100));
    }

    private static String nom(final int arme)
    {
        return arme == Garrison.ARCHERE ? "archère" : "légionnaire";
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        mesure = null;
    }
}
