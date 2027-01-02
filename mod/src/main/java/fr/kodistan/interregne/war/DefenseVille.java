package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.ai.combat.threat.IThreatTableEntity;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.entity.pathfinding.navigation.EntityNavigationUtils;
import com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import com.minecolonies.core.entity.pathfinding.pathresults.PathResult;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.politics.AllyAid;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A town attacked defends itself (S15): its guards gather behind the gate or the wall aimed at, the archères behind, plug
 * the breach once it is open, and fall back on the town hall when the line gives way.
 * <p>
 * One object per attacked town, from the gathering to the end of the assault. It gives each guard a post; the two mixins of
 * {@code mixin.defense} make MineColonies' guard AI respect it, through {@link #ordre} alone. Nothing is saved, and nothing
 * is written on the guards nor on their buildings: without a post, they are MineColonies' again. See {@code mod/docs/defense-automatique.md}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DefenseVille
{
    public enum Phase
    {
        RASSEMBLEMENT, TENIR, BRECHE, REPLI
    }

    /** How long before the troops' arrival the guards gather. */
    static final int AVANT_ARRIVEE = 60 * 20;
    /** What troops that appear unannounced leave the guards to gather, drawn up before their banner. */
    static final int EN_RANGS = 15 * 20;
    /** Walks asked for per tick, every town counted. */
    public static final int MARCHES_PAR_TICK = 4;

    /** Cells of ground read per tick while the posts are being looked for. */
    private static final int CASES_PAR_TICK = 400;
    private static final int CASES_MAX = 8000;
    /** A patch of ground smaller than this is a roof or a well, not the town's ground. */
    private static final int CASES_MIN = 60;
    private static final double COULOIR = 16;

    private static final int PAR_RANG = 12;
    private static final int LEGION_DEVANT = 4;
    private static final int ARCHERES_DEVANT = 10;
    private static final int LEGION_HOTEL = 5;
    private static final int ARCHERES_HOTEL = 2;

    private static final double LAISSE_TENIR = 8;
    private static final double LAISSE_BRECHE = 12;
    private static final double LAISSE_REPLI = 16;
    private static final double LAISSE_ARCHERE = 2;
    private static final double AU_CONTACT = 3;
    /** After a new order, only a foe right there is fought. */
    private static final int CONSIGNE = 5 * 20;

    private static final double ENTRES = 12;
    private static final int APRES_BRECHE = 20 * 20;
    private static final int CONFIRMER = 5 * 20;
    /** A troop put back on its way did not fight its way in: it counts only later. */
    private static final int REMISE = 10 * 20;

    private static final int BLOQUE = 10 * 20;
    private static final int BLOQUE_ENCORE = 4 * 20;
    /** Stuck this long, a guard is put back at his post even before a player's eyes: a player who defends stands right there. */
    private static final int BLOQUE_VU = 20 * 20;
    private static final int BOUDER = 10 * 20;
    private static final double VITESSE = 1.2;
    /** Falling back, they run. */
    private static final double VITESSE_REPLI = 1.6;
    /** This near to the town hall, a guard who falls back may fight again; before that he only runs. */
    private static final double ABRI = 10;
    /** How long after the call a player who comes back to this world is still told of it. */
    private static final int RATTRAPAGE = 15 * 20;
    private static final double VUE = 48;

    private static final Map<Integer, DefenseVille> PAR_VILLE = new HashMap<>();
    private static final Deque<Poste> A_ENVOYER = new ArrayDeque<>();
    private static int marches;
    private static long nanos;

    private final ServerLevel level;
    private final IColony ville;
    private final int attaquante;
    private final long ouverte;
    private final BlockPos etendard;

    /** The middle of the front: the breach aimed at, or the line held without a wall. */
    private double cx;
    private double cz;
    /** Towards the attacker, length 1. */
    private double ox;
    private double oz;
    private boolean mur;
    /** The wall's trace when it closes on itself. */
    @Nullable private List<WallTrace.Point> enclos;

    private Phase phase = Phase.RASSEMBLEMENT;
    /** Game time from which troops may have come in: the breach open, or the assault begun when there is no wall. */
    private long passage = -1;
    private long alerte = -1;
    /** The guards there when the assault began, whatever they are: half of them down, the others fall back. */
    private final Set<Integer> presents = new HashSet<>();
    /** Players already told that the guards draw up, and that they fall back ({@link SignalDefense}). */
    private final Set<UUID> formation = new HashSet<>();
    private final Set<UUID> repli = new HashSet<>();
    /** How many guards stood a second ago. */
    private int ranges;
    /** Game time of the last change of phase. */
    private long depuisPhase;
    private final Map<Integer, Poste> postes = new HashMap<>();
    private List<AbstractEntityCitizen> gardes = List.of();
    private List<AssaultTroop> troupes = List.of();
    private List<BlockPos> cases = List.of();
    @Nullable private Champ champ;
    private boolean fermee;

    private DefenseVille(final ServerLevel level, final IColony ville, final int attaquante, final BlockPos etendard)
    {
        this.level = level;
        this.ville = ville;
        this.attaquante = attaquante;
        this.etendard = etendard;
        this.ouverte = level.getGameTime();
    }

    /** One guard's place, for one phase. What the mixins see of the defence. */
    public final class Poste
    {
        private final int citoyen;
        private final boolean archere;
        private BlockPos place;
        private long depuis;
        private boolean arrive;
        /** Made it to the town hall since the retreat was called: he may then go further out than {@link #ABRI} after a foe. */
        private boolean rentre;
        private boolean enFile;
        /** He has tried another place since he last stood at his post. */
        private boolean change;
        private int entite = -1;
        private Vec3 ancre = Vec3.ZERO;
        /** Since when he has neither moved nor fought. */
        private long ancreDepuis;
        private long essai;
        /** Foes found out of reach, until when they are left alone. */
        private final Map<Integer, Long> boudees = new HashMap<>();

        private Poste(final int citoyen, final boolean archere, final BlockPos place)
        {
            this.citoyen = citoyen;
            this.archere = archere;
            this.place = place;
            this.depuis = level.getGameTime();
            this.ancreDepuis = depuis;
        }

        private DefenseVille defense()
        {
            return DefenseVille.this;
        }

        public BlockPos place()
        {
            return place;
        }

        public boolean archere()
        {
            return archere;
        }

        public boolean arrive()
        {
            return arrive;
        }

        /** Whether this guard may fight something standing there. {@code portee}: how far he strikes. */
        public boolean accepte(final AbstractEntityCitizen garde, final BlockPos cible, final double portee)
        {
            if (phase == Phase.REPLI && !rentre)
            {
                rentre = abrite(garde);
                if (!rentre)
                {
                    return false;
                }
            }
            final boolean enMarche = level.getGameTime() - depuis < CONSIGNE || archere && !arrive;
            if (enMarche && garde.blockPosition().distSqr(cible) > AU_CONTACT * AU_CONTACT)
            {
                return false;
            }
            if (archere)
            {
                return plat(place, cible) <= portee + LAISSE_ARCHERE;
            }
            if (phase == Phase.REPLI)
            {
                return hotel().ecart(cible.getX(), cible.getZ()) <= LAISSE_REPLI || tireSur(cible);
            }
            // A guard goes through his own gate: they would leave one by one
            if (mur && phase != Phase.BRECHE && !dedans(cible))
            {
                return false;
            }
            return plat(place, cible) <= (phase == Phase.BRECHE ? LAISSE_BRECHE : LAISSE_TENIR) || !melee() && tireSur(cible);
        }

        /** An archère stands there whose arrows reach this post, or the ring around the town hall: waiting for her to come closer is dying on the spot. */
        private boolean tireSur(final BlockPos cible)
        {
            for (final AssaultTroop troupe : troupes)
            {
                if (troupe instanceof EntArcher && troupe.isAlive() && troupe.blockPosition().equals(cible))
                {
                    final double loin = phase == Phase.REPLI ? Math.min(plat(place, cible), hotel().ecart(cible.getX(), cible.getZ()) - LEGION_HOTEL) : plat(place, cible);
                    return loin <= Force.portee(troupe.getTroopLevel(), troupe, null) + LAISSE_ARCHERE;
                }
            }
            return false;
        }
    }

    // --- What the others call ---

    /** The post of this guard, or null: he is then entirely MineColonies'. The only way in for the mixins. */
    @Nullable
    public static Poste ordre(@Nullable final AbstractEntityCitizen garde)
    {
        if (PAR_VILLE.isEmpty() || garde == null)
        {
            return null;
        }
        final DefenseVille defense = PAR_VILLE.get(garde.getCitizenColonyHandler().getColonyId());
        return defense == null ? null : defense.postes.get(garde.getCivilianID());
    }

    /** Whether this guard has made it to the town hall: within {@link #ABRI} blocks of its walls. */
    public static boolean abrite(final AbstractEntityCitizen garde)
    {
        final Poste poste = ordre(garde);
        return poste != null && poste.defense().hotel().ecart(garde.getX(), garde.getZ()) <= ABRI;
    }

    static boolean active(final int ville)
    {
        return PAR_VILLE.containsKey(ville);
    }

    /** The guards of this town gather against troops that will start from there, and its allies' contingents join them. */
    static DefenseVille ouvrir(final ServerLevel level, final int attaquante, final IColony ville, final BlockPos etendard)
    {
        fermer(ville.getID());
        final DefenseVille defense = new DefenseVille(level, ville, attaquante, etendard);
        PAR_VILLE.put(ville.getID(), defense);
        if (attaquante != ville.getID())
        {
            AllyAid.onAssault(level.getServer(), ville);
        }
        defense.viser();
        defense.chercher(Phase.RASSEMBLEMENT);
        return defense;
    }

    /**
     * The assault begins: the defence gathered for it goes on, another one starts.
     *
     * @return until when the troops stay drawn up, for the guards to have gathered
     */
    static long assaut(final ServerLevel level, final int attaquante, final IColony ville, final BlockPos etendard)
    {
        DefenseVille defense = PAR_VILLE.get(ville.getID());
        if (defense == null || defense.attaquante != attaquante || !defense.etendard.equals(etendard))
        {
            final DefenseVille avant = defense;
            defense = ouvrir(level, attaquante, ville, etendard);
            if (avant != null && avant.attaquante == attaquante)
            {
                // The same attack, its banner somewhere else: its players were told already
                defense.formation.addAll(avant.formation);
            }
        }
        return WarAssaults.guardsOf(ville).isEmpty() ? 0 : defense.ouverte + EN_RANGS;
    }

    /** Whatever ended it: the guards go back to their own business. */
    public static void fermer(final int ville)
    {
        final DefenseVille defense = PAR_VILLE.remove(ville);
        if (defense != null)
        {
            defense.rendre();
        }
    }

    /** The troops of this march turned back before their assault. */
    static void marcheFinie(final int attaquante, final int ville)
    {
        final DefenseVille defense = PAR_VILLE.get(ville);
        if (defense != null && defense.attaquante == attaquante && !WarAssaults.assaulting(attaquante, ville))
        {
            fermer(ville);
        }
    }

    /** Where the defence of this town stands, null without one. */
    @Nullable
    public static Phase phase(final int ville)
    {
        final DefenseVille defense = PAR_VILLE.get(ville);
        return defense == null ? null : defense.phase;
    }

    /** Posts given in this town, for the readings and the tests. */
    public static Collection<Poste> postes(final int ville)
    {
        final DefenseVille defense = PAR_VILLE.get(ville);
        return defense == null ? List.of() : List.copyOf(defense.postes.values());
    }

    /** Walks asked for during the last tick, and the time the last tick took here: for the measures. */
    public static int marchesDuTick()
    {
        return marches;
    }

    public static long nanosDuTick()
    {
        return nanos;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        marches = 0;
        if (PAR_VILLE.isEmpty())
        {
            nanos = 0;
            A_ENVOYER.clear();
            return;
        }
        final long debut = System.nanoTime();
        for (final DefenseVille defense : List.copyOf(PAR_VILLE.values()))
        {
            defense.tick();
        }
        while (marches < MARCHES_PAR_TICK && !A_ENVOYER.isEmpty())
        {
            envoyer(A_ENVOYER.poll());
        }
        nanos = System.nanoTime() - debut;
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        PAR_VILLE.clear();
        A_ENVOYER.clear();
    }

    // --- The battle ---

    private void tick()
    {
        final long now = level.getGameTime();
        final int tour = (int) (now % 20);
        if (tour == 0)
        {
            if (!WarAssaults.assaulting(attaquante, ville.getID()) && !WarMarches.marching(attaquante, ville.getID()))
            {
                fermer(ville.getID());
                return;
            }
            gardes = WarAssaults.guardsOf(ville);
            troupes = WarAssaults.troopsOf(ville);
            postes.keySet().removeIf(id -> ville.getCitizenManager().getCivilian(id) == null);
            evaluer(now);
            signaler(now);
        }
        else if (tour % 5 == 0)
        {
            compter();
        }
        if (champ != null && champ.avancer(CASES_PAR_TICK))
        {
            final Champ fini = champ;
            champ = null;
            distribuer(fini);
        }
        if (cases.isEmpty())
        {
            return;
        }
        for (int i = tour; i < gardes.size(); i += 20)
        {
            final AbstractEntityCitizen garde = gardes.get(i);
            if (garde.isAlive() && !garde.isRemoved())
            {
                soigner(garde, now);
            }
        }
    }

    private void evaluer(final long now)
    {
        final WarAssaults.Etat etat = WarAssaults.etat(ville.getID());
        if (etat == null || phase == Phase.REPLI || champ != null)
        {
            return;
        }
        if (phase == Phase.RASSEMBLEMENT)
        {
            if (etat.enRangs())
            {
                return;
            }
            phase = Phase.TENIR;
            depuisPhase = now;
            passage = mur ? -1 : now;
            presents.addAll(postes.keySet());
            dire("tient, " + gardes.size() + " gardes présents, " + postes.size() + " postes");
        }
        // The guards of a town just loaded come in over a few seconds, sometimes after the first blow: they count as well
        gardes.forEach(g -> presents.add(g.getCivilianID()));
        if (compter())
        {
            return;
        }
        if (phase == Phase.TENIR && mur && etat.brecheOuverte())
        {
            passage = now;
            chercher(Phase.BRECHE);
            return;
        }
        final long entres = troupes.stream().filter(t -> t.isAlive() && now - t.remiseEnPlace() >= REMISE && entree(t)).count();
        if (passage < 0 || now - passage < APRES_BRECHE || entres < Math.max(3, (etat.envoyes() + 3) / 4) || personne())
        {
            alerte = -1;
            return;
        }
        if (alerte < 0)
        {
            alerte = now;
        }
        if (now - alerte >= CONFIRMER)
        {
            dire("se replie, débordée : " + entres + " assaillants entrés sur " + etat.envoyes());
            chercher(Phase.REPLI);
        }
    }

    /** Half of the guards who were there are down: the others fall back at once. A second later, in a small garrison, nobody is left. */
    public static boolean cede(final int presents, final int debout)
    {
        return presents > 0 && 2 * (presents - debout) >= presents;
    }

    /** @return whether the line has just given way under its losses */
    private boolean compter()
    {
        if (presents.isEmpty() || phase == Phase.REPLI || champ != null)
        {
            return false;
        }
        final int debout = (int) presents.stream().filter(id -> {
            final ICitizenData citoyen = ville.getCitizenManager().getCivilian(id);
            return citoyen != null && citoyen.getEntity().map(LivingEntity::isAlive).orElse(true);
        }).count();
        if (!cede(presents.size(), debout) || personne())
        {
            return false;
        }
        dire("se replie : " + debout + " gardes debout sur " + presents.size());
        chercher(Phase.REPLI);
        return true;
    }

    /** Whether a légionnaire is still coming: the line is then kept for him, whatever the arrows. */
    private boolean melee()
    {
        return troupes.stream().anyMatch(t -> t.isAlive() && !(t instanceof EntArcher));
    }

    private boolean personne()
    {
        return gardes.stream().noneMatch(LivingEntity::isAlive);
    }

    /** Tells the players, each once, of what the guards are doing now. */
    private void signaler(final long now)
    {
        final List<AbstractEntityCitizen> debout = gardes.stream().filter(LivingEntity::isAlive).toList();
        if (postes.isEmpty() || debout.isEmpty() || phase == Phase.BRECHE || phase != Phase.RASSEMBLEMENT && now - depuisPhase > RATTRAPAGE)
        {
            return;
        }
        if (phase == Phase.REPLI)
        {
            appelerRepli();
            return;
        }
        final BlockPos front = BlockPos.containing(cx, ville.getCenter().getY(), cz);
        // The guards of a town just loaded come in over a few seconds: the call waits for the last one
        if (debout.size() != ranges)
        {
            ranges = debout.size();
            return;
        }
        final double x = postes.values().stream().mapToInt(p -> p.place.getX()).average().orElse(cx);
        final double z = postes.values().stream().mapToInt(p -> p.place.getZ()).average().orElse(cz);
        final BlockPos milieu = postes.values().stream().map(p -> p.place).min(Comparator.comparingDouble(p -> Math.hypot(p.getX() - x, p.getZ() - z))).orElse(front);
        final boolean enPlace = phase == Phase.TENIR || 2 * postes.values().stream().filter(p -> p.arrive).count() >= postes.size();
        SignalDefense.appeler(level, attaquante, ville, SignalDefensePayload.Genre.FORMATION, formation, enPlace, milieu, front, debout);
    }

    private void appelerRepli()
    {
        SignalDefense.appeler(level, attaquante, ville, SignalDefensePayload.Genre.REPLI, repli, true, ville.getCenter(),
          BlockPos.containing(cx, ville.getCenter().getY(), cz), gardes.stream().filter(LivingEntity::isAlive).toList());
    }

    private boolean entree(final AssaultTroop troupe)
    {
        final BlockPos pos = troupe.blockPosition();
        return mur ? dedans(pos) && Math.hypot(pos.getX() - cx, pos.getZ() - cz) > ENTRES : profondeur(pos.getX(), pos.getZ()) > ENTRES;
    }

    private void dire(final String quoi)
    {
        InterregneMod.LOGGER.info("[défense] {} {}", ville.getName(), quoi);
    }

    /** One guard, once a second. */
    private void soigner(final AbstractEntityCitizen garde, final long now)
    {
        Poste p = postes.get(garde.getCivilianID());
        if (p == null)
        {
            p = accueillir(garde);
            if (p == null)
            {
                return;
            }
        }
        if (p.entite != garde.getId())
        {
            p.entite = garde.getId();
            p.ancre = garde.position();
            p.ancreDepuis = now;
            lever(garde);
        }
        p.arrive = plat(p.place, garde.blockPosition()) <= LAISSE_ARCHERE && Math.abs(garde.getY() - p.place.getY()) <= 2;
        final var table = ((IThreatTableEntity) garde).getThreatTable();
        LivingEntity cible = table.getTargetMob();
        if (cible != null && !p.accepte(garde, cible.blockPosition(), portee(p, garde, cible)))
        {
            cible = null;
            table.resetTable();
        }
        if (cible == null)
        {
            cible = viser(p, garde, now);
            if (cible != null)
            {
                table.resetTable();
                table.addThreat(cible, 0);
            }
        }
        if (p.archere && p.arrive)
        {
            riposter(p, garde, cible);
        }
        final boolean tenu = p.arrive && cible == null;
        if (tenu || garde.position().distanceToSqr(p.ancre) > 1.5 * 1.5 || now - WarAssaults.dernierCoup(ville.getID(), garde.getId()) < 5 * 20)
        {
            p.ancre = garde.position();
            p.ancreDepuis = now;
            if (p.arrive)
            {
                p.change = false;
            }
        }
        if (tenu)
        {
            regarder(garde);
            return;
        }
        if (now - p.ancreDepuis >= BLOQUE && now - p.essai >= BLOQUE_ENCORE)
        {
            p.essai = now;
            debloquer(p, garde, cible, now);
        }
        if (!p.arrive && (cible == null || p.archere))
        {
            marcher(p, garde);
        }
    }

    /**
     * Neither moved nor fought for a while: his foe is out of reach, or his post is. Two foes given up, one other place, then he
     * is put there: a guard in a hole is in nobody's reach, whatever the place.
     */
    private void debloquer(final Poste p, final AbstractEntityCitizen garde, @Nullable final LivingEntity cible, final long now)
    {
        final long immobile = now - p.ancreDepuis;
        if (cible != null && (p.arrive || immobile < BLOQUE + 2 * BLOQUE_ENCORE))
        {
            p.boudees.put(cible.getId(), now + BOUDER);
            ((IThreatTableEntity) garde).getThreatTable().resetTable();
            garde.getNavigation().stop();
            if (p.arrive)
            {
                p.ancreDepuis = now;
            }
            return;
        }
        if (!p.change)
        {
            autrePlace(p);
            return;
        }
        if (immobile < BLOQUE_VU && (vu(garde.getEyePosition()) || vu(p.place.getBottomCenter().add(0, 1, 0))))
        {
            return;
        }
        InterregneMod.LOGGER.info("[défense] garde {} bloqué en {}, mis à son poste en {}", p.citoyen, garde.blockPosition().toShortString(), p.place.toShortString());
        garde.stopRiding();
        ((IThreatTableEntity) garde).getThreatTable().resetTable();
        garde.getNavigation().stop();
        garde.teleportTo(p.place.getX() + 0.5, p.place.getY(), p.place.getZ() + 0.5);
        p.ancreDepuis = now;
    }

    /**
     * Shot from beyond her own bow's reach, an archère takes the nearest post she can answer from. The one who shoots is often her
     * target already: a foe a block too far, on higher ground, is kept and never shot at.
     */
    private void riposter(final Poste p, final AbstractEntityCitizen garde, @Nullable final LivingEntity cible)
    {
        if (!((cible == null ? garde.getLastHurtByMob() : cible) instanceof EntArcher tireuse) || !tireuse.isAlive())
        {
            return;
        }
        final double portee = portee(p, garde, tireuse);
        if (garde.distanceTo(tireuse) <= portee - 1)
        {
            return;
        }
        final BlockPos vers = tireuse.blockPosition();
        final BlockPos place = libre(p.place, p, c -> plat(c, vers) <= portee - LAISSE_ARCHERE);
        if (place != null)
        {
            p.place = place;
            p.arrive = false;
        }
    }

    /** Whether a player has this point before his eyes. */
    private boolean vu(final Vec3 point)
    {
        for (final ServerPlayer player : level.players())
        {
            final Vec3 oeil = player.getEyePosition();
            final Vec3 vers = point.subtract(oeil);
            if (vers.lengthSqr() < VUE * VUE && (vers.lengthSqr() < 9 || vers.normalize().dot(player.getLookAngle()) > 0.3)
                  && level.clip(new ClipContext(oeil, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS)
            {
                return true;
            }
        }
        return false;
    }

    /** The nearest troop this guard may fight; an archère must see it and reach it from where she stands. */
    @Nullable
    private LivingEntity viser(final Poste p, final AbstractEntityCitizen garde, final long now)
    {
        if (troupes.isEmpty())
        {
            return null;
        }
        p.boudees.values().removeIf(fin -> fin <= now);
        final List<AssaultTroop> bonnes = new ArrayList<>();
        for (final AssaultTroop troupe : troupes)
        {
            final double portee = portee(p, garde, troupe);
            if (troupe.isAlive() && !p.boudees.containsKey(troupe.getId()) && p.accepte(garde, troupe.blockPosition(), portee)
                  && (!p.archere || garde.distanceTo(troupe) <= portee))
            {
                bonnes.add(troupe);
            }
        }
        bonnes.sort(Comparator.comparingDouble(garde::distanceToSqr));
        if (!p.archere)
        {
            return bonnes.isEmpty() ? null : bonnes.getFirst();
        }
        for (int i = 0; i < Math.min(4, bonnes.size()); i++)
        {
            if (garde.getSensing().hasLineOfSight(bonnes.get(i)))
            {
                return bonnes.get(i);
            }
        }
        return null;
    }

    private static double portee(final Poste p, final AbstractEntityCitizen garde, final LivingEntity cible)
    {
        return p.archere ? Force.portee(Force.niveau(garde.getCitizenData()), garde, cible) : 2;
    }

    /** Nobody obeys from a bed or a chair. */
    private static void lever(final AbstractEntityCitizen garde)
    {
        garde.stopRiding();
        if (garde.getCitizenSleepHandler().isAsleep())
        {
            garde.getCitizenSleepHandler().onWakeUp();
        }
    }

    /** Towards the front: a rank looks at what it waits for. */
    private void regarder(final AbstractEntityCitizen garde)
    {
        final double dx = phase == Phase.REPLI ? cx - garde.getX() : ox;
        final double dz = phase == Phase.REPLI ? cz - garde.getZ() : oz;
        final float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        garde.setYRot(yaw);
        garde.setYBodyRot(yaw);
        garde.setYHeadRot(yaw);
        garde.getLookControl().setLookAt(garde.getX() + dx * 10, garde.getEyeY(), garde.getZ() + dz * 10);
    }

    private void marcher(final Poste p, final AbstractEntityCitizen garde)
    {
        final MinecoloniesAdvancedPathNavigate nav = (MinecoloniesAdvancedPathNavigate) garde.getNavigation();
        final PathResult<?> chemin = nav.getPathResult();
        if (chemin != null && PathJobMoveToLocation.isJobFor(chemin.getJob(), p.place))
        {
            if (!nav.isDone())
            {
                return;
            }
            if (chemin.failedToReachDestination() && !p.change)
            {
                autrePlace(p);
            }
        }
        demander(p);
    }

    private static void demander(final Poste p)
    {
        if (!p.enFile)
        {
            p.enFile = true;
            A_ENVOYER.add(p);
        }
    }

    private static void envoyer(final Poste p)
    {
        p.enFile = false;
        final DefenseVille defense = p.defense();
        if (defense.fermee || defense.postes.get(p.citoyen) != p)
        {
            return;
        }
        final ICitizenData citoyen = defense.ville.getCitizenManager().getCivilian(p.citoyen);
        final AbstractEntityCitizen garde = citoyen == null ? null : citoyen.getEntity().orElse(null);
        if (garde != null && garde.isAlive())
        {
            marches++;
            EntityNavigationUtils.walkToPos(garde, p.place, 1, true, defense.phase == Phase.REPLI ? VITESSE_REPLI : VITESSE);
        }
    }

    private void rendre()
    {
        fermee = true;
        for (final Poste p : postes.values())
        {
            final ICitizenData citoyen = ville.getCitizenManager().getCivilian(p.citoyen);
            if (citoyen != null)
            {
                citoyen.getEntity().ifPresent(DefenseVille::liberer);
            }
        }
        postes.clear();
        dire("rend ses gardes, phase " + phase);
    }

    /** No foe, no way under his feet: his AI starts again from nothing, whoever drives it. */
    private static void liberer(final AbstractEntityCitizen garde)
    {
        ((IThreatTableEntity) garde).getThreatTable().resetTable();
        garde.setLastHurtByMob(null);
        garde.stopUsingItem();
        garde.getNavigation().stop();
    }

    // --- The posts ---

    /** Where the blow will fall: the breach the troops will aim at, or half-way between their banner and the town hall. */
    private void viser()
    {
        final WallRegistry.Wall trace = WallRegistry.get(level.getServer()).of(ville);
        final WarAssaults.WallBreach breche = WarAssaults.viserMur(level, ville, etendard);
        mur = breche != null;
        enclos = mur && trace.closed() ? List.copyOf(trace.points()) : null;
        final BlockPos hotel = ville.getCenter();
        if (mur)
        {
            final double n = Math.hypot(breche.outX(), breche.outZ());
            cx = breche.center().getX();
            cz = breche.center().getZ();
            ox = breche.outX() / n;
            oz = breche.outZ() / n;
            return;
        }
        final double dx = etendard.getX() - hotel.getX();
        final double dz = etendard.getZ() - hotel.getZ();
        final double loin = Math.max(1, Math.hypot(dx, dz));
        ox = loin == 1 ? 0 : dx / loin;
        oz = loin == 1 ? -1 : dz / loin;
        double d = loin / 2;
        while (d > ENTRES && !ville.isCoordInColony(level, BlockPos.containing(hotel.getX() + ox * d, hotel.getY(), hotel.getZ() + oz * d)))
        {
            d -= 4;
        }
        cx = hotel.getX() + ox * d;
        cz = hotel.getZ() + oz * d;
    }

    /** How far behind the front, towards the town. */
    private double profondeur(final double x, final double z)
    {
        return (cx - x) * ox + (cz - z) * oz;
    }

    private boolean dedans(final BlockPos pos)
    {
        return enclos == null ? profondeur(pos.getX(), pos.getZ()) > 0 : dedans(enclos, pos.getX() + 0.5, pos.getZ() + 0.5);
    }

    public static boolean dedans(final List<WallTrace.Point> mur, final double x, final double z)
    {
        boolean dedans = false;
        for (int i = 0, j = mur.size() - 1; i < mur.size(); j = i++)
        {
            final WallTrace.Point a = mur.get(i);
            final WallTrace.Point b = mur.get(j);
            if (a.z() > z != b.z() > z && x < (double) (b.x() - a.x()) * (z - a.z()) / (b.z() - a.z()) + a.x())
            {
                dedans = !dedans;
            }
        }
        return dedans;
    }

    /** Whether one straight line between these two points goes through this trace, its ends left open. */
    public static boolean coupe(final List<WallTrace.Point> mur, final double x1, final double z1, final double x2, final double z2)
    {
        for (int i = 1; i < mur.size(); i++)
        {
            final WallTrace.Point a = mur.get(i - 1);
            final WallTrace.Point b = mur.get(i);
            if (cote(a.x(), a.z(), b.x(), b.z(), x1, z1) * cote(a.x(), a.z(), b.x(), b.z(), x2, z2) < 0
                  && cote(x1, z1, x2, z2, a.x(), a.z()) * cote(x1, z1, x2, z2, b.x(), b.z()) <= 0)
            {
                return true;
            }
        }
        return false;
    }

    /** On which side of the line from a to b this point is: the sign of a cross product. */
    private static double cote(final double ax, final double az, final double bx, final double bz, final double x, final double z)
    {
        return Math.signum((bx - ax) * (z - az) - (bz - az) * (x - ax));
    }

    private static double plat(final BlockPos a, final BlockPos b)
    {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    private record Boite(int x0, int z0, int x1, int z1)
    {
        double ecart(final double x, final double z)
        {
            return Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1)));
        }
    }

    private Boite hotel()
    {
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            final BlockPos c = ville.getCenter();
            return new Boite(c.getX() - 4, c.getZ() - 4, c.getX() + 4, c.getZ() + 4);
        }
        return boite(hotel);
    }

    private static Boite boite(final IBuilding batiment)
    {
        final BlockPos a = batiment.getCorners().getA();
        final BlockPos b = batiment.getCorners().getB();
        return new Boite(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()));
    }

    private void chercher(final Phase pour)
    {
        if (pour == Phase.REPLI)
        {
            // Said at once: the last guards of a small garrison may fall while the ground is read, and nobody was told
            appelerRepli();
        }
        champ = new Champ(pour);
    }

    /**
     * The ground one walks on from the town hall to the front, read a little every tick: a post is given only where a guard can
     * stand and come on foot, and never on the other side of a wall, whoever built it.
     */
    private final class Champ
    {
        private final Phase pour;
        private final Boite hotel = hotel();
        private final double hx = (hotel.x0 + hotel.x1) / 2.0;
        private final double hz = (hotel.z0 + hotel.z1) / 2.0;
        private final Deque<BlockPos> germes = new ArrayDeque<>();
        private final Deque<BlockPos> file = new ArrayDeque<>();
        private final LongSet vues = new LongOpenHashSet();
        private List<BlockPos> lues = new ArrayList<>();
        private List<BlockPos> mieux = List.of();

        Champ(final Phase pour)
        {
            this.pour = pour;
            final List<Boite> batiments = ville.getBuildingManager().getBuildings().values().stream().map(DefenseVille::boite).toList();
            final List<BlockPos> tour = new ArrayList<>();
            for (int marge = 1; marge <= 9; marge += 4)
            {
                for (final BlockPos pos : anneau(hotel, marge, 3))
                {
                    if (batiments.stream().noneMatch(b -> b.ecart(pos.getX(), pos.getZ()) == 0))
                    {
                        tour.add(pos);
                    }
                }
            }
            tour.sort(Comparator.comparingDouble(pos -> Math.hypot(pos.getX() - cx, pos.getZ() - cz)));
            germes.addAll(tour);
        }

        private boolean permis(final int x, final int z)
        {
            if (pour == Phase.REPLI)
            {
                return hotel.ecart(x, z) <= COULOIR;
            }
            if (profondeur(x, z) < (pour == Phase.BRECHE ? -1 : mur ? 3 : 0))
            {
                return false;
            }
            if (hotel.ecart(x, z) <= 10)
            {
                return true;
            }
            final double dx = cx - hx;
            final double dz = cz - hz;
            final double t = Math.clamp(((x - hx) * dx + (z - hz) * dz) / Math.max(1, dx * dx + dz * dz), 0, 1);
            return Math.hypot(x - hx - t * dx, z - hz - t * dz) <= COULOIR;
        }

        /** @return whether it is over */
        boolean avancer(final int budget)
        {
            for (int i = 0; i < budget; i++)
            {
                if (file.isEmpty())
                {
                    if (lues.size() > mieux.size())
                    {
                        mieux = lues;
                    }
                    if (mieux.size() >= CASES_MIN || germes.isEmpty())
                    {
                        return true;
                    }
                    lues = new ArrayList<>();
                    final BlockPos germe = germes.poll();
                    if (level.hasChunk(germe.getX() >> 4, germe.getZ() >> 4))
                    {
                        entrer(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, germe));
                    }
                    continue;
                }
                final BlockPos pos = file.poll();
                lues.add(pos);
                if (lues.size() >= CASES_MAX)
                {
                    mieux = lues;
                    return true;
                }
                for (final Direction cote : Direction.Plane.HORIZONTAL)
                {
                    final BlockPos voisin = pos.relative(cote);
                    if (permis(voisin.getX(), voisin.getZ()) && level.hasChunk(voisin.getX() >> 4, voisin.getZ() >> 4)
                          && !entrer(voisin) && !entrer(voisin.above()))
                    {
                        entrer(voisin.below());
                    }
                }
            }
            return false;
        }

        /** @return whether one stands there, already seen or not */
        private boolean entrer(final BlockPos pos)
        {
            if (vues.contains(pos.asLong()))
            {
                return true;
            }
            if (!marchable(pos))
            {
                return false;
            }
            vues.add(pos.asLong());
            file.add(pos);
            return true;
        }
    }

    private boolean marchable(final BlockPos pieds)
    {
        final BlockState sol = level.getBlockState(pieds.below());
        final VoxelShape forme = sol.getCollisionShape(level, pieds.below());
        final double haut = forme.isEmpty() ? 0 : forme.max(Direction.Axis.Y);
        return haut >= 0.5 && haut <= 1 && !sol.is(BlockTags.LEAVES) && !(sol.getBlock() instanceof TrapDoorBlock) && libre(pieds) && libre(pieds.above());
    }

    private boolean libre(final BlockPos pos)
    {
        final BlockState etat = level.getBlockState(pos);
        return etat.isAir() || etat.getFluidState().isEmpty() && etat.getCollisionShape(level, pos).isEmpty();
    }

    /** Firm ground, as for the troops ({@link WarAssaults#debout}). */
    private boolean ferme(final BlockPos pieds)
    {
        final BlockState sol = level.getBlockState(pieds.below());
        return sol.isFaceSturdy(level, pieds.below(), Direction.UP) || sol.is(Blocks.DIRT_PATH) || sol.is(Blocks.FARMLAND);
    }

    private static List<BlockPos> anneau(final Boite b, final int marge, final int pas)
    {
        final List<BlockPos> tour = new ArrayList<>();
        final int x0 = b.x0 - marge;
        final int x1 = b.x1 + marge;
        final int z0 = b.z0 - marge;
        final int z1 = b.z1 + marge;
        for (int x = x0; x <= x1; x += pas)
        {
            tour.add(new BlockPos(x, 0, z0));
            tour.add(new BlockPos(x, 0, z1));
        }
        for (int z = z0 + pas; z <= z1 - pas; z += pas)
        {
            tour.add(new BlockPos(x0, 0, z));
            tour.add(new BlockPos(x1, 0, z));
        }
        return tour;
    }

    private BlockPos point(final double derriere, final double cote)
    {
        return BlockPos.containing(cx + 0.5 - ox * derriere - oz * cote, 0, cz + 0.5 - oz * derriere + ox * cote);
    }

    /** Ranks two blocks apart, {@code devant} blocks behind the front for the first, centred on it. */
    private List<BlockPos> rangs(final int combien, final int devant, final int parRang)
    {
        final List<BlockPos> places = new ArrayList<>();
        final int rangs = Math.max(Math.min(2, combien), (combien + parRang - 1) / parRang);
        for (int r = 0; r < rangs; r++)
        {
            final int n = combien / rangs + (r < combien % rangs ? 1 : 0);
            for (int i = 0; i < n; i++)
            {
                places.add(point(devant + 2 * r, 2 * i - (n - 1)));
            }
        }
        return places;
    }

    /** Where this kind of guard would stand in this phase if the ground were flat and bare, the front first. */
    private List<BlockPos> voulues(final Phase pour, final boolean archeres, final int combien, final int legion)
    {
        if (pour == Phase.REPLI)
        {
            final List<BlockPos> places = new ArrayList<>();
            for (int marge = archeres ? ARCHERES_HOTEL : LEGION_HOTEL; places.size() < combien && marge < COULOIR; marge += archeres ? 8 : 2)
            {
                final List<BlockPos> tour = anneau(hotel(), marge, 2);
                tour.sort(Comparator.comparingDouble(pos -> Math.hypot(pos.getX() - cx, pos.getZ() - cz)));
                places.addAll(tour.subList(0, Math.min(tour.size(), combien - places.size())));
            }
            return places;
        }
        if (archeres)
        {
            return rangs(combien, Math.max(ARCHERES_DEVANT, LEGION_DEVANT + 2 * ((legion + PAR_RANG - 1) / PAR_RANG) + 2), PAR_RANG);
        }
        if (pour != Phase.BRECHE)
        {
            return rangs(combien, LEGION_DEVANT, PAR_RANG);
        }
        // Two ranks of four fill the gap, the others stand right behind
        final List<BlockPos> places = new ArrayList<>();
        for (int i = 0; i < Math.min(8, combien); i++)
        {
            places.add(point(i < 4 ? 0 : 2, 2 * (i % 4) - 3));
        }
        if (combien > 8)
        {
            places.addAll(rangs(combien - 8, LEGION_DEVANT + 1, PAR_RANG));
        }
        return places;
    }

    private void distribuer(final Champ fini)
    {
        if (fini.mieux.isEmpty())
        {
            InterregneMod.LOGGER.warn("[défense] {} : aucun sol où poser les gardes ({})", ville.getName(), fini.pour);
            if (fini.pour == Phase.RASSEMBLEMENT)
            {
                return;
            }
        }
        else
        {
            cases = fini.mieux;
        }
        phase = fini.pour;
        depuisPhase = level.getGameTime();
        alerte = -1;
        gardes = WarAssaults.guardsOf(ville);
        final List<AbstractEntityCitizen> legion = gardes.stream().filter(g -> !archere(g)).toList();
        final List<AbstractEntityCitizen> archeres = gardes.stream().filter(DefenseVille::archere).toList();
        // The archères already stand behind the breach
        postes.values().removeIf(p -> phase != Phase.BRECHE || !p.archere);
        ranger(legion, false, legion.size());
        if (phase != Phase.BRECHE)
        {
            ranger(archeres, true, legion.size());
        }
        dire(phase + " : " + legion.size() + " légionnaires et " + archeres.size() + " archères, " + postes.size() + " postes sur " + cases.size() + " cases, front en "
               + (int) cx + " " + (int) cz + (mur ? "" : " sans mur"));
        if (phase == Phase.REPLI)
        {
            signaler(depuisPhase);
        }
    }

    private static boolean archere(final AbstractEntityCitizen garde)
    {
        return Garrison.kindOf(garde.getCitizenData()) == Garrison.ARCHERE;
    }

    /** Each place to the nearest guard still without one, the front first. */
    private void ranger(final List<AbstractEntityCitizen> qui, final boolean archeres, final int legion)
    {
        final List<AbstractEntityCitizen> restent = new ArrayList<>(qui);
        for (final BlockPos voulue : voulues(phase, archeres, qui.size(), legion))
        {
            final BlockPos place = restent.isEmpty() ? null : libre(voulue, null);
            if (place == null)
            {
                return;
            }
            final AbstractEntityCitizen garde = restent.stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(place.getX() + 0.5, place.getY(), place.getZ() + 0.5))).get();
            restent.remove(garde);
            poster(garde, archeres, place);
        }
    }

    private Poste poster(final AbstractEntityCitizen garde, final boolean archere, final BlockPos place)
    {
        final Poste p = new Poste(garde.getCivilianID(), archere, place);
        p.entite = garde.getId();
        p.ancre = garde.position();
        postes.put(p.citoyen, p);
        lever(garde);
        liberer(garde);
        demander(p);
        return p;
    }

    /** A guard come since the posts were given: back from his chunk, recruited, or an ally. */
    @Nullable
    private Poste accueillir(final AbstractEntityCitizen garde)
    {
        final boolean archere = archere(garde);
        final int legion = (int) gardes.stream().filter(g -> !archere(g)).count();
        final BlockPos place = libre(voulues(phase, archere, Math.max(1, archere ? gardes.size() - legion : legion), legion).getLast(), null);
        return place == null ? null : poster(garde, archere, place);
    }

    /** Once, until he has stood at a post again: the ground is all reached on foot, so a second failure is his, not the place's. */
    private void autrePlace(final Poste p)
    {
        p.change = true;
        final BlockPos place = libre(p.place, p);
        if (place != null)
        {
            p.place = place;
            p.arrive = false;
        }
    }

    /**
     * The free place nearest to this one: firm ground, two blocks from any other post. {@code sauf}: who moves, away from where he
     * is; anyone else gets a place even on ground already full, for without a post he would go back on his rounds.
     */
    @Nullable
    private BlockPos libre(final BlockPos voulue, @Nullable final Poste sauf)
    {
        return libre(voulue, sauf, c -> true);
    }

    @Nullable
    private BlockPos libre(final BlockPos voulue, @Nullable final Poste sauf, final Predicate<BlockPos> bonne)
    {
        BlockPos mieux = null;
        double ecart = Double.MAX_VALUE;
        for (final BlockPos c : cases)
        {
            final double d = plat(c, voulue);
            if (d >= ecart || sauf != null && Math.abs(c.getX() - sauf.place.getX()) <= 1 && Math.abs(c.getZ() - sauf.place.getZ()) <= 1)
            {
                continue;
            }
            boolean pris = false;
            for (final Poste autre : postes.values())
            {
                if (autre != sauf && plat(autre.place, c) < 1.9)
                {
                    pris = true;
                    break;
                }
            }
            if (!pris && bonne.test(c) && ferme(c))
            {
                mieux = c;
                ecart = d;
            }
        }
        return mieux != null || sauf != null ? mieux
                 : cases.stream().min(Comparator.comparing((BlockPos c) -> !ferme(c)).thenComparingDouble(c -> plat(c, voulue))).orElse(null);
    }
}
