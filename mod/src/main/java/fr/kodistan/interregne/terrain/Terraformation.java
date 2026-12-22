package fr.kodistan.interregne.terrain;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'outil de terraformation côté serveur (conception C4, arbitrage 2, 25, 26) : un membre de la ville envoie un geste, le
 * serveur le revalide en entier, le recalcule sur son monde avec le sol d'origine du journal, le fait payer (trésor puis
 * bourse, gratuit en créatif) et l'applique par {@link Terrassier} : d'un coup jusqu'à {@link Terrassier#PAR_TICK} blocs,
 * puis autant par tick. Un seul terrassement à la fois par ville ; le dernier geste fini peut être annulé tant qu'aucune
 * position écrite n'a changé. Les arbres abattus par un geste ne reviennent pas à l'annulation.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Terraformation
{
    /** Distance horizontale au joueur au-delà de laquelle un centre de zone est refusé. */
    public static final int PORTEE = 200;

    public static final String HORS_VILLE = "Hors de ta ville";
    public static final String RIEN = "Rien à modifier ici";
    public static final String EN_COURS = "Un terrassement est déjà en cours.";
    public static final String CHANGE = "Le terrain a changé depuis : annulation impossible.";
    public static final String INVALIDE = "Geste de terraformation invalide.";
    public static final String SANS_DROIT = "Tu n'as pas le droit de modifier le terrain de cette ville.";
    public static final String RIEN_A_ANNULER = "Aucun geste à annuler.";

    /** Une position écrite par un geste : l'état d'avant et celui posé. */
    private record Ecrit(BlockPos pos, BlockState avant, BlockState apres)
    {
    }

    private static final class Geste
    {
        private final ServerLevel level;
        private final int ville;
        private final List<Sol.Cible> cibles;
        private final List<Ecrit> ecrits;
        /** Entrée du journal de chaque colonne avant le geste (null : jamais façonnée). */
        private final Map<Long, int[]> journalAvant;
        private final TreasuryPayment paiement;
        private final UUID payeur;
        private int curseur;

        private Geste(final ServerLevel level, final int ville, final List<Sol.Cible> cibles, final List<Ecrit> ecrits,
          final Map<Long, int[]> journalAvant, final TreasuryPayment paiement, final UUID payeur)
        {
            this.level = level;
            this.ville = ville;
            this.cibles = cibles;
            this.ecrits = ecrits;
            this.journalAvant = journalAvant;
            this.paiement = paiement;
            this.payeur = payeur;
        }

        /** Pose au plus {@code max} blocs ; vrai une fois tout posé. */
        private boolean avancer(final int max)
        {
            int n = 0;
            while (curseur < ecrits.size() && n < max)
            {
                final Ecrit e = ecrits.get(curseur++);
                level.setBlock(e.pos(), e.apres(), Terrassier.DRAPEAUX);
                n++;
            }
            return curseur >= ecrits.size();
        }
    }

    /** Terrassements en cours, par ville. */
    private static final Map<Integer, Geste> EN_COURS_PAR_VILLE = new HashMap<>();
    /** Le dernier geste fini de chaque ville, tant qu'il est annulable (perdu au redémarrage). */
    private static final Map<Integer, Geste> DERNIER = new HashMap<>();

    private Terraformation()
    {
    }

    public static void onGeste(final TerraPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            final String refus = geste(player, payload);
            if (refus != null)
            {
                rouge(player, refus);
            }
        }
    }

    public static void onAnnuler(final TerraAnnulerPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            final String refus = annuler(player, payload.ville());
            if (refus != null)
            {
                rouge(player, refus);
            }
        }
    }

    public static boolean enCours(final int ville)
    {
        return EN_COURS_PAR_VILLE.containsKey(ville);
    }

    public static boolean annulable(final int ville)
    {
        return DERNIER.containsKey(ville);
    }

    /**
     * Validation complète du paquet, avant tout calcul (arbitrage 25) : droit de poser dans la ville, un seul terrassement à
     * la fois, mode, pinceau parmi les trois, nombre de centres, chaque centre dans la ville et à {@link #PORTEE} blocs au
     * plus du joueur, pas d'Élever dans {@code ±TERRA_LIMITE} et non nul, hauteur d'Aplanir à {@code TERRA_LIMITE} au plus
     * du sol (actuel ou d'origine) de la colonne du premier centre.
     *
     * @return le refus à montrer, ou null
     */
    @Nullable
    public static String refus(final ServerPlayer player, @Nullable final IColony colony, final TerraPayload p)
    {
        final ServerLevel level = player.serverLevel();
        if (colony == null || colony.getWorld() != level || !colony.getPermissions().hasPermission(player, Action.PLACE_BLOCKS))
        {
            return SANS_DROIT;
        }
        if (EN_COURS_PAR_VILLE.containsKey(colony.getID()))
        {
            return EN_COURS;
        }
        final List<Integer> c = p.centres();
        final int limite = Config.TERRA_LIMITE.get();
        if (p.mode() < 0 || p.mode() >= Pinceau.Mode.values().length || !pinceau(p.cote())
              || c.size() < 2 || c.size() % 2 != 0 || c.size() > 2 * Pinceau.MAX_ZONES)
        {
            return INVALIDE;
        }
        final Pinceau.Mode mode = Pinceau.Mode.values()[p.mode()];
        if (mode == Pinceau.Mode.ELEVER && (p.valeur() == 0 || Math.abs(p.valeur()) > limite))
        {
            return INVALIDE;
        }
        for (int i = 0; i < c.size(); i += 2)
        {
            final double dx = c.get(i) + 0.5 - player.getX();
            final double dz = c.get(i + 1) + 0.5 - player.getZ();
            if (dx * dx + dz * dz > (double) PORTEE * PORTEE)
            {
                return INVALIDE;
            }
        }
        for (int i = 0; i < c.size(); i += 2)
        {
            if (!colony.isCoordInColony(level, new BlockPos(c.get(i), 0, c.get(i + 1))))
            {
                return HORS_VILLE;
            }
        }
        if (mode == Pinceau.Mode.APLANIR)
        {
            final int x = c.get(0);
            final int z = c.get(1);
            level.getChunk(x >> 4, z >> 4);
            final int sol = Terrain.probe(level, x, z).ground();
            final int origine = Faconnage.get(level).origine(colony.getID(), x, z, sol);
            if (p.valeur() < Math.min(sol, origine) - limite || p.valeur() > Math.max(sol, origine) + limite
                  || p.valeur() <= level.getMinBuildHeight() || p.valeur() >= level.getMaxBuildHeight() - 1)
            {
                return INVALIDE;
            }
        }
        return null;
    }

    /**
     * Un geste : revalidé, recalculé, payé puis lancé.
     *
     * @return le refus à montrer au joueur, ou null si le terrassement est lancé
     */
    @Nullable
    public static String geste(final ServerPlayer player, final TerraPayload p)
    {
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(p.ville(), level);
        final String refus = refus(player, colony, p);
        if (refus != null)
        {
            return refus;
        }
        final int ville = colony.getID();
        final List<int[]> centres = new ArrayList<>();
        for (int i = 0; i < p.centres().size(); i += 2)
        {
            centres.add(new int[] {p.centres().get(i), p.centres().get(i + 1)});
        }
        final int avant = p.cote() / 2;
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (final int[] c : centres)
        {
            minX = Math.min(minX, c[0] - avant - 1);
            minZ = Math.min(minZ, c[1] - avant - 1);
            maxX = Math.max(maxX, c[0] - avant + p.cote());
            maxZ = Math.max(maxZ, c[1] - avant + p.cote());
        }
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
        {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
            {
                level.getChunk(cx, cz);
            }
        }
        final BoundingBox pres = new BoundingBox(minX, level.getMinBuildHeight(), minZ, maxX, level.getMaxBuildHeight(), maxZ);
        final List<BoundingBox> boites = new ArrayList<>();
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            boites.add(PlacementOverlap.existingBox(level, b, pres));
        }
        final SondeSol.Intouchable intouchable = RegleSol.intouchable(pos -> colony.isCoordInColony(level, pos), boites);
        final Sol.Carte carte = SondeSol.lire(level, minX, minZ, maxX, maxZ, intouchable, null);
        final Faconnage journal = Faconnage.get(level);
        final List<Sol.Cible> cibles = Pinceau.geste(carte, centres, p.cote(), Pinceau.Mode.values()[p.mode()], p.valeur(),
          Config.TERRA_LIMITE.get(), (x, z, sol) -> journal.origine(ville, x, z, sol));
        if (cibles.isEmpty())
        {
            // Sol déjà plat : le geste demandé par le tutoriel est fait quand même, l'étape ne retient jamais le joueur
            Tutorial.onTerrassement(colony, player);
            return RIEN;
        }
        final int blocs = Pinceau.blocs(cibles);
        // Le premier geste de la ville est offert tant que le tutoriel le demande (décision 9.6)
        final boolean offert = Tutorial.terrassementOffert(colony);
        final long cout = player.isCreative() || offert ? 0 : BuildCosts.forTerra(blocs);
        final TreasuryPayment paiement = TreasuryPayment.pay(player, colony, cout);
        if (paiement == null)
        {
            return "Il te faut " + Wallet.couronnes(cout, null) + " pour ce terrassement (trésor régional compris).";
        }

        // Arbres d'abord (ils ne reviennent pas), puis les blocs de chaque colonne, lus après l'abattage
        Terrassier.abattre(level, cibles);
        final List<Ecrit> ecrits = new ArrayList<>();
        final Map<Long, int[]> journalAvant = new HashMap<>();
        for (final Sol.Cible c : cibles)
        {
            for (final RouteStep s : Terrassier.blocs(level, c))
            {
                final BlockState etat = level.getBlockState(s.pos());
                if (etat != s.state())
                {
                    ecrits.add(new Ecrit(s.pos(), etat, s.state()));
                }
            }
            final int[] e = journal.entree(ville, c.x(), c.z());
            journalAvant.put(cle(c.x(), c.z()), e);
            noter(journal, ville, c, e);
        }
        final Geste g = new Geste(level, ville, cibles, ecrits, journalAvant, paiement, player.getUUID());
        DERNIER.remove(ville);
        EN_COURS_PAR_VILLE.put(ville, g);
        if (g.avancer(Terrassier.PAR_TICK))
        {
            finir(g);
        }
        else
        {
            etat(level.getServer(), colony, false);
        }
        player.sendSystemMessage(Component.literal("Terrassement : " + blocs + " blocs" + (cout > 0 ? ", payé " + paiement.describe() : offert ? ", offert" : "") + ".")
                                   .withStyle(ChatFormatting.GREEN));
        Tutorial.onTerrassement(colony, player);
        return null;
    }

    /**
     * Annule le dernier geste fini de la ville : blocs d'avant remis, journal rendu, paiement remboursé là d'où il venait
     * (la part de bourse au joueur qui a payé s'il est en ligne, sinon à celui qui annule).
     *
     * @return le refus à montrer, ou null si c'est fait
     */
    @Nullable
    public static String annuler(final ServerPlayer player, final int ville)
    {
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(ville, level);
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.PLACE_BLOCKS))
        {
            return SANS_DROIT;
        }
        if (EN_COURS_PAR_VILLE.containsKey(ville))
        {
            return EN_COURS;
        }
        final Geste g = DERNIER.get(ville);
        if (g == null || g.level != level)
        {
            return RIEN_A_ANNULER;
        }
        for (final Ecrit e : g.ecrits)
        {
            if (level.getBlockState(e.pos()) != e.apres())
            {
                DERNIER.remove(ville);
                etat(level.getServer(), colony, false);
                return CHANGE;
            }
        }
        for (int i = g.ecrits.size() - 1; i >= 0; i--)
        {
            final Ecrit e = g.ecrits.get(i);
            level.setBlock(e.pos(), e.avant(), Terrassier.DRAPEAUX);
        }
        final Faconnage journal = Faconnage.get(level);
        for (final Sol.Cible c : g.cibles)
        {
            final int[] e = g.journalAvant.get(cle(c.x(), c.z()));
            if (e != null)
            {
                journal.noter(ville, c.x(), c.z(), e[0], e[1], e[2]);
            }
            else
            {
                // Faconnage n'a pas d'effacement : une entrée neutre (aucun bloc posé, origine = sol d'avant) revient au même
                journal.noter(ville, c.x(), c.z(), c.sol(), c.sol() + 1, c.sol());
            }
            Terrassier.relever(level, new Sol.Cible(c.x(), c.z(), c.cible(), c.sol(), c.nature(), false));
        }
        final ServerPlayer payeur = level.getServer().getPlayerList().getPlayer(g.payeur);
        g.paiement.refund(payeur != null ? payeur : player, colony);
        DERNIER.remove(ville);
        etat(level.getServer(), colony, false);
        final boolean paye = g.paiement.fromTreasury() + g.paiement.fromPurse() > 0;
        player.sendSystemMessage(Component.literal("Dernier geste annulé" + (paye ? ", remboursé : " + g.paiement.describe() : "") + ".")
                                   .withStyle(ChatFormatting.GREEN));
        return null;
    }

    private static void finir(final Geste g)
    {
        for (final Sol.Cible c : g.cibles)
        {
            Terrassier.relever(g.level, c);
        }
        EN_COURS_PAR_VILLE.remove(g.ville);
        DERNIER.put(g.ville, g);
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(g.ville, g.level);
        if (colony != null)
        {
            etat(g.level.getServer(), colony, true);
        }
    }

    /**
     * La colonne dans le journal : sol d'origine gardé, étendue des blocs posés élargie au remblai, ramenée sous un déblai.
     */
    private static void noter(final Faconnage journal, final int ville, final Sol.Cible c, @Nullable final int[] e)
    {
        final int origine = e == null ? c.sol() : e[0];
        final boolean pose = e != null && e[1] <= e[2];
        if (c.cible() > c.sol())
        {
            journal.noter(ville, c.x(), c.z(), origine, pose ? Math.min(e[1], c.sol() + 1) : c.sol() + 1, pose ? Math.max(e[2], c.cible()) : c.cible());
        }
        else if (pose)
        {
            journal.noter(ville, c.x(), c.z(), origine, e[1], Math.min(e[2], c.cible()));
        }
        else
        {
            journal.noter(ville, c.x(), c.z(), origine, c.cible() + 1, c.cible());
        }
    }

    private static boolean pinceau(final int cote)
    {
        return cote == Config.TERRA_PINCEAU_PETIT.get() || cote == Config.TERRA_PINCEAU_MOYEN.get() || cote == Config.TERRA_PINCEAU_GRAND.get();
    }

    /** Dit aux membres en ligne de la ville si son dernier geste peut être annulé. */
    private static void etat(final MinecraftServer server, final IColony colony, final boolean annulable)
    {
        final TerraEtatPayload etat = new TerraEtatPayload(colony.getID(), annulable);
        for (final ServerPlayer p : server.getPlayerList().getPlayers())
        {
            if (Membership.isMember(colony, p))
            {
                PacketDistributor.sendToPlayer(p, etat);
            }
        }
    }

    private static void rouge(final ServerPlayer player, final String message)
    {
        player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.RED));
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (EN_COURS_PAR_VILLE.isEmpty())
        {
            return;
        }
        for (final Geste g : List.copyOf(EN_COURS_PAR_VILLE.values()))
        {
            if (g.avancer(Terrassier.PAR_TICK))
            {
                finir(g);
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        for (final Geste g : DERNIER.values())
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(g.ville, g.level);
            if (colony != null && Membership.isMember(colony, player))
            {
                PacketDistributor.sendToPlayer(player, new TerraEtatPayload(g.ville, true));
            }
        }
    }

    /** À l'arrêt : un terrassement commencé est fini d'un coup, puis tout est oublié (l'annulation ne survit pas). */
    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final Geste g : List.copyOf(EN_COURS_PAR_VILLE.values()))
        {
            g.avancer(Integer.MAX_VALUE);
        }
        EN_COURS_PAR_VILLE.clear();
        DERNIER.clear();
    }
}
