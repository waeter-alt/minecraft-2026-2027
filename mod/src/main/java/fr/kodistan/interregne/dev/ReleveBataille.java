package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonRoster;
import fr.kodistan.interregne.garrison.GarrisonStats;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.DefenseVille;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Le relevé d'une bataille, et le banc où elle se joue ({@code tools/guerre_simple.sh}).
 * <p>
 * Relevé : avec {@code INTERREGNE_BATAILLE=<dossier>} ou {@code /war releve true} (dossier {@code releves/}), la place de chaque
 * troupe et de chaque garde, une ligne par seconde, puis un résumé : immobiles de plus de {@value #IMMOBILE_MAX} s sans raison,
 * éparpillés à plus de {@value #FRONT_MAX} blocs du front. Le journal du serveur reçoit les moments ({@code [bataille] …}).
 * <p>
 * Banc : {@code /war banc fonder | charger | terrain | garnison | attaque | cadre}. Dev seulement.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ReleveBataille
{
    static final int IMMOBILE_MAX = 15;
    static final int FRONT_MAX = 48;
    /** En deçà, un combattant n'a pas bougé. */
    private static final double SUR_PLACE = 2;
    /** Un coup donné, reçu ou tiré, une cible qui s'effrite : il agit encore tant de ticks. */
    private static final int ACTIF = 100;
    private static final int PRES_DE_LA_CIBLE = 24;
    private static final int PRES_DU_POSTE = 3;

    private static final String STYLE = "Nordic Spruce";

    @Nullable
    private static Path dossier = System.getenv("INTERREGNE_BATAILLE") == null ? null : Path.of(System.getenv("INTERREGNE_BATAILLE"));

    /** Un combattant, tout au long de la bataille. */
    private static final class Suivi
    {
        final String camp;
        final String type;
        final int niveau;
        Vec3 ancre;
        long depuis;
        int immobile;
        int immobileMax;
        BlockPos ouImmobile = BlockPos.ZERO;
        double loinMax;
        int secondesLoin;
        BlockPos ouLoin = BlockPos.ZERO;

        Suivi(final String camp, final String type, final int niveau, final Vec3 ancre, final long depuis)
        {
            this.camp = camp;
            this.type = type;
            this.niveau = niveau;
            this.ancre = ancre;
            this.depuis = depuis;
        }
    }

    private static final class Bataille
    {
        final IColony attaquante;
        final IColony defenseure;
        final long debut;
        final Path csv;
        final PrintWriter sortie;
        final Map<Integer, Suivi> suivis = new LinkedHashMap<>();
        final Map<BlockPos, Integer> structures = new HashMap<>();
        final Map<BlockPos, Long> entames = new HashMap<>();
        final List<String> moments = new ArrayList<>();
        final Set<String> dits = new HashSet<>();
        @Nullable
        BlockPos breche;
        long contact = -1;
        float prise;
        int partis;
        int restants;
        int gardes;
        /** Les gardes appelés au repli, et la seconde où chacun est arrivé à l'hôtel de ville (-1 : pas encore). */
        final Map<Integer, Integer> replis = new LinkedHashMap<>();
        String dernier = "";

        Bataille(final IColony attaquante, final IColony defenseure, final long debut, final Path csv) throws IOException
        {
            this.attaquante = attaquante;
            this.defenseure = defenseure;
            this.debut = debut;
            this.csv = csv;
            this.sortie = new PrintWriter(Files.newBufferedWriter(csv, StandardCharsets.UTF_8));
            sortie.println("heure;seconde;camp;type;id;niveau;x;y;z;pv;etat;immobile_s;front");
        }
    }

    private static final Map<Integer, Bataille> BATAILLES = new HashMap<>();
    /** Dernier coup donné, reçu ou tiré, par entité. */
    private static final Map<Integer, Long> COUPS = new HashMap<>();
    /** Pour cadrer une caméra : le dernier trou visé dans le mur, gardé après la bataille. */
    private static final Map<Integer, BlockPos> BRECHES = new HashMap<>();
    /** La ville de la dernière bataille finie, et d'où venaient ses assaillants : le champ de bataille se montre aussi après. */
    @Nullable
    private static IColony derniere;
    @Nullable
    private static BlockPos dernierRalliement;

    private ReleveBataille()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        final LiteralArgumentBuilder<CommandSourceStack> banc = Commands.literal("banc")
          .then(Commands.literal("fonder").executes(ctx -> fonder(ctx.getSource())))
          .then(Commands.literal("charger").then(Commands.argument("oui", BoolArgumentType.bool())
            .executes(ctx -> charger(ctx.getSource(), BoolArgumentType.getBool(ctx, "oui")))))
          .then(Commands.literal("terrain").then(Commands.argument("ville", IntegerArgumentType.integer(1))
            .executes(ctx -> terrain(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "ville")))))
          .then(Commands.literal("attaque").then(Commands.argument("attaquante", IntegerArgumentType.integer(1)).then(Commands.argument("defenseure", IntegerArgumentType.integer(1))
            .then(Commands.argument("legionnaires", IntegerArgumentType.integer(0, 12)).then(Commands.argument("archeres", IntegerArgumentType.integer(0, 12))
              .executes(ctx -> attaque(ctx, 0))
              .then(Commands.argument("secondes", IntegerArgumentType.integer(0, 600)).executes(ctx -> attaque(ctx, IntegerArgumentType.getInteger(ctx, "secondes")))
                .then(Commands.argument("niveau", IntegerArgumentType.integer(1, 5)).executes(ctx -> attaque(ctx, IntegerArgumentType.getInteger(ctx, "secondes"),
                  IntegerArgumentType.getInteger(ctx, "niveau"))))))))))
          .then(Commands.literal("garnison").then(Commands.argument("ville", IntegerArgumentType.integer(1))
            .then(Commands.argument("legionnaires", IntegerArgumentType.integer(0, 40)).then(Commands.argument("archeres", IntegerArgumentType.integer(0, 40))
              .then(Commands.argument("niveau", IntegerArgumentType.integer(1, 5)).executes(ctx -> garnison(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "ville"),
                IntegerArgumentType.getInteger(ctx, "legionnaires"), IntegerArgumentType.getInteger(ctx, "archeres"), IntegerArgumentType.getInteger(ctx, "niveau"))))))))
          .then(Commands.literal("gardes").then(Commands.argument("ville", IntegerArgumentType.integer(1))
            .executes(ctx -> gardes(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "ville")))))
          .then(Commands.literal("cadre").then(Commands.argument("joueur", EntityArgument.player()).then(Commands.argument("moment", StringArgumentType.word())
            .executes(ctx -> cadre(ctx.getSource(), EntityArgument.getPlayer(ctx, "joueur"), StringArgumentType.getString(ctx, "moment"))))));
        event.getDispatcher().register(Commands.literal("war").requires(source -> source.hasPermission(2))
          .then(Commands.literal("releve").then(Commands.argument("oui", BoolArgumentType.bool()).executes(ctx -> {
              final boolean oui = BoolArgumentType.getBool(ctx, "oui");
              dossier = oui ? ctx.getSource().getServer().getServerDirectory().resolve("releves") : null;
              ctx.getSource().sendSystemMessage(Component.literal(oui ? "Relevé des batailles dans " + dossier : "Relevé des batailles arrêté."));
              return 1;
          })))
          .then(banc));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Relevé

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        batir(server);
        if (server.getTickCount() % 20 != 0 || dossier == null && BATAILLES.isEmpty())
        {
            return;
        }
        final Set<Integer> enCours = new HashSet<>();
        if (!MesureTroupes.enCours() && dossier != null)
        {
            for (final IColony[] paire : WarAssaults.running())
            {
                if (paire[1].getWorld() instanceof final ServerLevel level)
                {
                    enCours.add(paire[1].getID());
                    seconde(level, paire[0], paire[1]);
                }
            }
        }
        for (final Bataille b : List.copyOf(BATAILLES.values()))
        {
            if (!enCours.contains(b.defenseure.getID()))
            {
                finir(server, b);
            }
        }
        if (BATAILLES.isEmpty())
        {
            COUPS.clear();
        }
    }

    private static void seconde(final ServerLevel level, final IColony attaquante, final IColony defenseure)
    {
        final long now = level.getGameTime();
        Bataille b = BATAILLES.get(defenseure.getID());
        if (b == null)
        {
            try
            {
                Files.createDirectories(dossier);
                b = new Bataille(attaquante, defenseure, now, dossier.resolve("bataille-" + attaquante.getID() + "-" + defenseure.getID() + "-" + now + ".csv"));
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.error("[bataille] relevé impossible", e);
                dossier = null;
                return;
            }
            BATAILLES.put(defenseure.getID(), b);
        }
        final List<AssaultTroop> troupes = WarAssaults.troopsOf(defenseure).stream().filter(LivingEntity::isAlive).toList();
        final List<AbstractEntityCitizen> gardes = WarAssaults.guardsOf(defenseure);
        final List<BlockPos> cibles = WarAssaults.targetOrder(defenseure);
        final Vec3 milieu = mediane(troupes);
        moments(level, b, troupes, gardes, cibles, milieu);
        for (final BlockPos cible : cibles)
        {
            final int reste = WarAssaults.structureLeft(defenseure, cible);
            final Integer avant = b.structures.put(cible, reste);
            if (avant != null && reste < avant)
            {
                b.entames.put(cible, now);
            }
        }
        final float prise = WarAssaults.captureProgress(defenseure);
        if (prise > b.prise && !cibles.isEmpty())
        {
            // L'hôtel de ville, toujours dernier, se prend debout à côté
            b.entames.put(cibles.getLast(), now);
        }
        b.prise = prise;
        for (final AssaultTroop t : troupes)
        {
            final BlockPos cible = WarAssaults.assignedTarget(t);
            // Une cible tombée quitte la liste : son dernier éclat compte encore quelques secondes
            // Une archère tire sur un coin de mur jusqu'à 30 blocs de la hutte : ses propres coups comptent, où qu'elle soit
            final boolean siege = now - t.dernierCoupAuBatiment() <= ACTIF || cible != null && now - b.entames.getOrDefault(cible, -ACTIF - 1L) <= ACTIF
                                    && t.blockPosition().distSqr(cible) <= PRES_DE_LA_CIBLE * PRES_DE_LA_CIBLE;
            noter(b, now, t, "attaque", t.getType().toShortString(), t.getTroopLevel(), siege ? "siège" : null, milieu, cibles);
        }
        for (final AbstractEntityCitizen g : gardes)
        {
            final GarrisonRoster.Guard fiche = GarrisonRoster.get(level.getServer()).of(defenseure, g.getCitizenData());
            final String type = Garrison.kindOf(g.getCitizenData()) == Garrison.ARCHERE ? "garde_archere" : "garde_legionnaire";
            final DefenseVille.Poste ordre = DefenseVille.ordre(g);
            final boolean poste = ordre != null && g.blockPosition().distSqr(ordre.place()) <= PRES_DU_POSTE * PRES_DU_POSTE;
            noter(b, now, g, "défense", type, fiche == null ? 0 : fiche.level(), poste ? "poste" : null, milieu, cibles);
        }
        b.restants = troupes.size();
        b.gardes = gardes.size();
        b.dernier = WarAssaults.snapshotOf(defenseure);
        b.sortie.flush();
    }

    private static void noter(final Bataille b, final long now, final LivingEntity e, final String camp, final String type, final int niveau, @Nullable final String occupe,
      final Vec3 milieu, final List<BlockPos> cibles)
    {
        final Suivi s = b.suivis.computeIfAbsent(e.getId(), id -> new Suivi(camp, type, niveau, e.position(), now));
        final boolean combat = now - COUPS.getOrDefault(e.getId(), -ACTIF - 1L) <= ACTIF;
        if (combat || occupe != null || e.position().distanceTo(s.ancre) > SUR_PLACE)
        {
            s.ancre = e.position();
            s.depuis = now;
        }
        s.immobile = (int) ((now - s.depuis) / 20);
        if (s.immobile > s.immobileMax)
        {
            s.immobileMax = s.immobile;
            s.ouImmobile = e.blockPosition();
        }
        double front = plat(e.position(), milieu);
        if (!cibles.isEmpty())
        {
            front = Math.min(front, plat(e.position(), Vec3.atCenterOf(cibles.getFirst())));
        }
        // Avant le premier coup, les gardes n'ont pas de front à tenir
        if (front > FRONT_MAX && (b.contact >= 0 || camp.equals("attaque")))
        {
            s.secondesLoin++;
            if (front > s.loinMax)
            {
                s.loinMax = front;
                s.ouLoin = e.blockPosition();
            }
        }
        b.sortie.printf(Locale.ROOT, "%d;%d;%s;%s;%d;%d;%.1f;%.1f;%.1f;%.1f;%s;%d;%.0f%n", System.currentTimeMillis(), (now - b.debut) / 20, camp, type, e.getId(), niveau,
          e.getX(), e.getY(), e.getZ(), e.getHealth(), combat ? "combat" : occupe != null ? occupe : s.immobile > 1 ? "immobile" : "marche", s.immobile, front);
    }

    private static void moments(final ServerLevel level, final Bataille b, final List<AssaultTroop> troupes, final List<AbstractEntityCitizen> gardes, final List<BlockPos> cibles,
      final Vec3 milieu)
    {
        if (b.partis == 0)
        {
            b.partis = troupes.size();
            dire(level, b, "début", troupes.size() + " troupes de " + b.attaquante.getName() + " contre " + gardes.size() + " gardes de " + b.defenseure.getName() + ", ralliées en "
                                      + WarAssaults.rallyPoint(b.defenseure));
            // Le premier point visé qui n'est pas une hutte est le trou à ouvrir dans le mur
            b.breche = cibles.stream().filter(c -> b.defenseure.getBuildingManager().getBuilding(c) == null).findFirst().orElse(null);
            if (b.breche != null)
            {
                BRECHES.put(b.defenseure.getID(), b.breche);
            }
            return;
        }
        dire(level, b, "rassemblement", "au point de ralliement");
        if (b.contact < 0 && troupes.stream().anyMatch(t -> COUPS.containsKey(t.getId())))
        {
            b.contact = level.getGameTime();
            dire(level, b, "contact", "premier coup échangé");
        }
        if (DefenseVille.phase(b.defenseure.getID()) == DefenseVille.Phase.REPLI)
        {
            if (b.replis.isEmpty())
            {
                gardes.forEach(g -> b.replis.put(g.getId(), -1));
            }
            dire(level, b, "repli", gardes.size() + " gardes debout se replient sur l'hôtel de ville");
            gardes.stream().filter(DefenseVille::abrite).forEach(g -> b.replis.replace(g.getId(), -1, (int) ((level.getGameTime() - b.debut) / 20)));
        }
        final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(b.defenseure);
        if (mur == null)
        {
            return;
        }
        if (b.breche != null ? !cibles.contains(b.breche) : troupes.stream().anyMatch(t -> entre(mur, b.defenseure, t.getX(), t.getZ())))
        {
            dire(level, b, "brèche", b.breche == null ? "mur franchi" : "mur ouvert en " + b.breche.toShortString());
        }
        if (!troupes.isEmpty() && b.dits.contains("brèche") && entre(mur, b.defenseure, milieu.x, milieu.z))
        {
            dire(level, b, "entrée", "le gros des troupes est dans la ville, " + gardes.size() + " gardes debout");
        }
    }

    /** Past the wall: inside it, or on the town hall's side of one that does not close. */
    private static boolean entre(final WallRegistry.Wall mur, final IColony ville, final double x, final double z)
    {
        return mur.closed() ? DefenseVille.dedans(mur.points(), x, z) : !DefenseVille.coupe(mur.points(), x, z, ville.getCenter().getX(), ville.getCenter().getZ());
    }

    private static void dire(final ServerLevel level, final Bataille b, final String moment, final String quoi)
    {
        if (b.dits.add(moment))
        {
            b.moments.add(String.format(Locale.ROOT, "%4d s  %-14s %s", (level.getGameTime() - b.debut) / 20, moment, quoi));
            InterregneMod.LOGGER.info("[bataille] {} : {} (heure={})", moment, quoi, System.currentTimeMillis());
        }
    }

    private static void finir(final MinecraftServer server, final Bataille b)
    {
        BATAILLES.remove(b.defenseure.getID());
        derniere = b.defenseure;
        b.sortie.close();
        final ServerLevel level = server.overworld();
        dire(level, b, "fin", b.dernier);
        final List<String> out = new ArrayList<>();
        out.add("Bataille de " + b.attaquante.getName() + " contre " + b.defenseure.getName() + " : " + (level.getGameTime() - b.debut) / 20 + " s, " + b.partis + " troupes au départ, "
                  + b.restants + " à la dernière seconde, " + b.gardes + " gardes debout.");
        out.add("");
        out.addAll(b.moments);
        if (!b.replis.isEmpty())
        {
            final List<Integer> arrives = b.replis.values().stream().filter(s -> s >= 0).sorted().toList();
            out.add("");
            out.add("Repli : " + b.replis.size() + " gardes partis, " + arrives.size() + " arrivés à l'hôtel de ville (secondes " + arrives + ")");
        }
        final List<Suivi> figes = b.suivis.values().stream().filter(s -> s.immobileMax > IMMOBILE_MAX).sorted((x, y) -> y.immobileMax - x.immobileMax).toList();
        final List<Suivi> epars = b.suivis.values().stream().filter(s -> s.secondesLoin > 0).sorted((x, y) -> Double.compare(y.loinMax, x.loinMax)).toList();
        out.add("");
        out.add("Immobiles plus de " + IMMOBILE_MAX + " s sans combat, siège ni poste : " + parCamp(figes));
        figes.forEach(s -> out.add(String.format(Locale.ROOT, "  %s %s niv. %d : %d s en %s", s.camp, s.type, s.niveau, s.immobileMax, s.ouImmobile.toShortString())));
        out.add("");
        out.add("À plus de " + FRONT_MAX + " blocs du front (les gardes : à partir du premier coup) : " + parCamp(epars));
        epars.forEach(s -> out.add(String.format(Locale.ROOT, "  %s %s niv. %d : jusqu'à %.0f blocs, %d s, au plus loin en %s", s.camp, s.type, s.niveau, s.loinMax, s.secondesLoin,
          s.ouLoin.toShortString())));
        final Path resume = b.csv.resolveSibling(b.csv.getFileName().toString().replace(".csv", "-resume.txt"));
        try
        {
            Files.write(resume, out, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("[bataille] résumé non écrit", e);
        }
        InterregneMod.LOGGER.info("[bataille] résumé : immobiles {} ; éparpillés {} ; repli {} ; {}", parCamp(figes), parCamp(epars), b.replis, resume);
    }

    private static String parCamp(final List<Suivi> suivis)
    {
        final long attaque = suivis.stream().filter(s -> s.camp.equals("attaque")).count();
        return attaque + " en attaque, " + (suivis.size() - attaque) + " en défense";
    }

    private static Vec3 mediane(final List<? extends Entity> qui)
    {
        if (qui.isEmpty())
        {
            return Vec3.ZERO;
        }
        final double[] x = qui.stream().mapToDouble(Entity::getX).sorted().toArray();
        final double[] y = qui.stream().mapToDouble(Entity::getY).sorted().toArray();
        final double[] z = qui.stream().mapToDouble(Entity::getZ).sorted().toArray();
        return new Vec3(x[x.length / 2], y[y.length / 2], z[z.length / 2]);
    }

    private static double plat(final Vec3 a, final Vec3 b)
    {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    @SubscribeEvent
    public static void onCoup(final LivingDamageEvent.Post event)
    {
        if (BATAILLES.isEmpty() || event.getSource().getEntity() == null || !combattant(event.getEntity()) || !combattant(event.getSource().getEntity()))
        {
            return;
        }
        final long now = event.getEntity().level().getGameTime();
        COUPS.put(event.getEntity().getId(), now);
        COUPS.put(event.getSource().getEntity().getId(), now);
    }

    @SubscribeEvent
    public static void onFleche(final EntityJoinLevelEvent event)
    {
        if (!BATAILLES.isEmpty() && event.getEntity() instanceof final AbstractArrow fleche && fleche.getOwner() instanceof AbstractEntityCitizen garde)
        {
            COUPS.put(garde.getId(), event.getLevel().getGameTime());
        }
    }

    private static boolean combattant(final Entity e)
    {
        return e instanceof AssaultTroop || e instanceof AbstractEntityCitizen || e instanceof ServerPlayer;
    }

    @SubscribeEvent
    public static void onStopping(final ServerStoppingEvent event)
    {
        List.copyOf(BATAILLES.values()).forEach(b -> finir(event.getServer(), b));
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        COUPS.clear();
        BRECHES.clear();
        FORCES.clear();
        chantier = null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Banc : deux villes sur un terrain naturel, celle visée murée et armée

    /** Les bâtiments de la défenseure que la rivale du tuto n'a pas, posés avant son mur pour qu'il les entoure. */
    private static final String[][] ECOLES = {{"military/combatacademy1.blueprint", "academie"}, {"military/archery1.blueprint", "tir"}};
    /** Ce que la rivale bâtit d'elle-même avant son mur : hôtel de ville, caserne, deux maisons. */
    private static final int BATIMENTS_RIVALE = 4;
    private static final int DELAI_CHANTIER = 12000;

    private static final class Chantier
    {
        final IColony attaquante;
        final RivaleData.Entree entree;
        final long debut;
        int ecole;

        Chantier(final IColony attaquante, final RivaleData.Entree entree, final long debut)
        {
            this.attaquante = attaquante;
            this.entree = entree;
            this.debut = debut;
        }
    }

    @Nullable
    private static Chantier chantier;
    private static final Set<Long> FORCES = new HashSet<>();

    private static int fonder(final CommandSourceStack source)
    {
        final ServerLevel level = source.getServer().overworld();
        if (chantier != null || !IColonyManager.getInstance().getColonies(level).isEmpty())
        {
            source.sendFailure(Component.literal("Le banc se fonde sur un monde neuf, sans aucune ville."));
            return 0;
        }
        final BlockPos site = terrain(level);
        if (site == null)
        {
            source.sendFailure(Component.literal("Aucun terrain sec près de l'apparition : change de graine."));
            return 0;
        }
        Rivale.auto = false;
        TerritoireLisse.forcer(true);
        final IColony attaquante = ville(level, site);
        final RivaleData.Entree e = RivaleData.get(source.getServer()).entree(attaquante.getID());
        if (!Rivale.fonder(level, attaquante, e))
        {
            rater(source.getServer(), "aucun emplacement pour la ville défenseure");
            return 0;
        }
        chantier = new Chantier(attaquante, e, level.getGameTime());
        charger(level, true);
        source.sendSystemMessage(Component.literal("Villes " + attaquante.getID() + " et " + e.rivale + " fondées : chantier en cours, « [banc] villes prêtes » au journal."));
        return 1;
    }

    /** Le premier terrain sec et pas trop raide autour de l'apparition. */
    @Nullable
    private static BlockPos terrain(final ServerLevel level)
    {
        final BlockPos o = level.getSharedSpawnPos();
        for (int rayon = 0; rayon <= 6; rayon++)
        {
            for (int i = -rayon; i <= rayon; i++)
            {
                for (int j = -rayon; j <= rayon; j++)
                {
                    if (Math.max(Math.abs(i), Math.abs(j)) != rayon)
                    {
                        continue;
                    }
                    final BlockPos site = Rivale.site(level, o.getX() + i * 100, o.getZ() + j * 100);
                    if (site == null)
                    {
                        continue;
                    }
                    boolean bon = true;
                    for (int dx = -40; dx <= 40 && bon; dx += 20)
                    {
                        for (int dz = -40; dz <= 40 && bon; dz += 20)
                        {
                            final int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, site.getX() + dx, site.getZ() + dz);
                            bon = Math.abs(h - site.getY()) <= 12 && level.getFluidState(new BlockPos(site.getX() + dx, h - 1, site.getZ() + dz)).isEmpty();
                        }
                    }
                    if (bon)
                    {
                        return site;
                    }
                }
            }
        }
        return null;
    }

    private static IColony ville(final ServerLevel level, final BlockPos site)
    {
        final String chemin = "fundamentals/townhall1.blueprint";
        final Blueprint plan = plan(level, chemin);
        final BlockPos hall = ancre(site, plan);
        level.setBlock(hall, ModBlocks.blockHutTownHall.defaultBlockState(), Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, level.getBlockState(hall), null, ItemStack.EMPTY);
        final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(hall);
        hut.setStructurePack(StructurePacks.getStructurePack(STYLE));
        hut.setBlueprintPath(chemin);
        hut.setRotationMirror(RotationMirror.NONE);
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "banc_attaque")), "Attaquante", STYLE);
        final IBuilding hotel = ville.getBuildingManager().addNewBuilding(hut, level);
        hotel.setRotationMirror(RotationMirror.NONE);
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(ville));
        Tutorial.exempt(ville);
        InstantBuilder.proceed(ville, WorkOrderBuilding.create(WorkOrderType.BUILD, hotel), null);
        return ville;
    }

    private static Blueprint plan(final ServerLevel level, final String chemin)
    {
        final Blueprint plan = StructurePacks.getBlueprint(STYLE, chemin, true, level.registryAccess());
        if (plan == null)
        {
            throw new IllegalStateException("plan introuvable : " + STYLE + " " + chemin);
        }
        return plan;
    }

    private static BlockPos ancre(final BlockPos site, final Blueprint plan)
    {
        final BlockPos offset = plan.getPrimaryBlockOffset();
        return new BlockPos(site.getX() - plan.getSizeX() / 2 + offset.getX(), site.getY() + AncreSol.decalage(plan), site.getZ() - plan.getSizeZ() / 2 + offset.getZ());
    }

    /** Une étape du chantier par seconde, comme la rivale du tuto. */
    private static void batir(final MinecraftServer server)
    {
        final Chantier c = chantier;
        if (c == null || server.getTickCount() % 20 != 7)
        {
            return;
        }
        final ServerLevel level = server.overworld();
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(c.entree.rivale, level);
        try
        {
            if (ville == null || level.getGameTime() - c.debut > DELAI_CHANTIER)
            {
                rater(server, ville == null ? "ville défenseure disparue" : "chantier pas fini en " + DELAI_CHANTIER / 20 + " s");
                return;
            }
            for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(c.attaquante))
            {
                ConstructionManager.finishNow(c.attaquante, site.anchor());
            }
            final List<ConstructionManager.SiteView> sites = ConstructionManager.sitesOf(ville);
            final long batis = ville.getBuildingManager().getBuildings().values().stream().filter(b -> b.getBuildingLevel() > 0).count();
            if (batis >= BATIMENTS_RIVALE && c.ecole <= ECOLES.length)
            {
                sites.forEach(site -> ConstructionManager.finishNow(ville, site.anchor()));
                if (batis >= BATIMENTS_RIVALE + c.ecole)
                {
                    if (c.ecole < ECOLES.length)
                    {
                        ecole(level, ville, ECOLES[c.ecole]);
                    }
                    c.ecole++;
                }
                return;
            }
            if (!Rivale.batir(level, c.attaquante, ville, c.entree) || c.attaquante.getBuildingManager().getTownHall().getBuildingLevel() < 1)
            {
                return;
            }
            if (WallRegistry.get(server).of(ville) == null || c.ecole <= ECOLES.length)
            {
                rater(server, "ville défenseure sans mur ou sans écoles (" + batis + " bâtiments)");
                return;
            }
            chantier = null;
            // Une ville ordinaire désormais : la rivale du tuto a ses propres règles de combat
            RivaleData.get(server).oublier(c.attaquante.getID());
            rendre();
            InterregneMod.LOGGER.info("[banc] villes prêtes : attaquante={} en {}, defenseure={} en {}, {} bâtiments", c.attaquante.getID(), c.attaquante.getCenter().toShortString(), ville.getID(),
              ville.getCenter().toShortString(), batis);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("[banc] chantier interrompu", e);
            rater(server, e.toString());
        }
    }

    private static void rater(final MinecraftServer server, final String raison)
    {
        chantier = null;
        rendre();
        InterregneMod.LOGGER.error("[banc] ÉCHEC : {}", raison);
    }

    private static void rendre()
    {
        Rivale.auto = true;
        TerritoireLisse.forcer(false);
    }

    /** Une école, à la place libre la plus proche de l'hôtel de ville. */
    private static void ecole(final ServerLevel level, final IColony ville, final String[] quoi)
    {
        final Blueprint plan = plan(level, quoi[0]);
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        final Blueprint dessin = plan(level, hotel.getBlueprintPath());
        final int sol = hotel.getPosition().getY() - AncreSol.decalage(dessin);
        final int l = plan.getSizeX() / 2 + 3;
        final int p = plan.getSizeZ() / 2 + 3;
        final BlockPos c = ville.getCenter();
        for (int r = 12; r <= 56; r += 2)
        {
            for (int k = 0; k < 32; k++)
            {
                final double angle = Math.PI * k / 16;
                final int x = c.getX() + (int) Math.round(Math.cos(angle) * r);
                final int z = c.getZ() + (int) Math.round(Math.sin(angle) * r);
                final boolean libre = ville.getBuildingManager().getBuildings().values().stream().allMatch(b -> {
                    final BlockPos m = b.getCorners().getA();
                    final BlockPos n = b.getCorners().getB();
                    return x + l < Math.min(m.getX(), n.getX()) || x - l > Math.max(m.getX(), n.getX()) || z + p < Math.min(m.getZ(), n.getZ()) || z - p > Math.max(m.getZ(), n.getZ());
                });
                if (!libre)
                {
                    continue;
                }
                final BlockPos pos = ancre(new BlockPos(x, sol, z), plan);
                final AbstractBlockHut<?> bloc = quoi[1].equals("tir") ? ModBlocks.blockHutArchery : ModBlocks.blockHutCombatAcademy;
                final BlockState etat = bloc.defaultBlockState();
                level.setBlock(pos, etat, Block.UPDATE_ALL);
                final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(pos);
                hut.setStructurePack(StructurePacks.getStructurePack(STYLE));
                hut.setBlueprintPath(quoi[0]);
                hut.setRotationMirror(RotationMirror.NONE);
                bloc.setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
                IBuilding b = ville.getBuildingManager().getBuilding(pos);
                if (b == null)
                {
                    b = ville.getBuildingManager().addNewBuilding(hut, level);
                }
                b.setStructurePack(STYLE);
                b.setBlueprintPath(quoi[0]);
                b.setRotationMirror(RotationMirror.NONE);
                InstantBuilder.proceed(ville, WorkOrderBuilding.create(WorkOrderType.BUILD, b), null);
                return;
            }
        }
        throw new IllegalStateException("aucune place pour " + quoi[0]);
    }

    /**
     * Garde les deux villes et la campagne entre elles chargées : sans joueur, une bataille y tourne quand même. À laisser de côté
     * pour éprouver ce que le mod charge de lui-même.
     */
    private static int charger(final CommandSourceStack source, final boolean oui)
    {
        final int n = charger(source.getServer().overworld(), oui);
        source.sendSystemMessage(Component.literal(oui ? n + " chunks gardés chargés." : n + " chunks relâchés."));
        return 1;
    }

    private static int charger(final ServerLevel level, final boolean oui)
    {
        if (!oui)
        {
            // Lus au monde : le banc a pu être chargé avant un redémarrage
            final long[] tous = level.getForcedChunks().toLongArray();
            for (final long c : tous)
            {
                level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), false);
            }
            FORCES.clear();
            return tous.length;
        }
        final List<IColony> villes = IColonyManager.getInstance().getColonies(level);
        for (final IColony v : villes)
        {
            forcer(level, v.getCenter(), 9);
        }
        for (int i = 1; i < villes.size(); i++)
        {
            final Vec3 a = Vec3.atCenterOf(villes.get(i - 1).getCenter());
            final Vec3 b = Vec3.atCenterOf(villes.get(i).getCenter());
            for (int t = 0; t <= 32; t++)
            {
                forcer(level, BlockPos.containing(a.lerp(b, t / 32D)), 3);
            }
        }
        return FORCES.size();
    }

    private static void forcer(final ServerLevel level, final BlockPos ou, final int rayon)
    {
        for (int x = (ou.getX() >> 4) - rayon; x <= (ou.getX() >> 4) + rayon; x++)
        {
            for (int z = (ou.getZ() >> 4) - rayon; z <= (ou.getZ() >> 4) + rayon; z++)
            {
                if (FORCES.add(net.minecraft.world.level.ChunkPos.asLong(x, z)))
                {
                    level.setChunkForced(x, z, true);
                }
            }
        }
    }

    /** Dit si le terrain de cette ville vit encore : « gardé », ou « froid » quand plus rien ne le tient. */
    private static int terrain(final CommandSourceStack source, final int id)
    {
        final ServerLevel level = source.getServer().overworld();
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(id, level);
        if (ville == null)
        {
            source.sendFailure(Component.literal("Ville inconnue."));
            return 0;
        }
        final net.minecraft.world.level.ChunkPos c = new net.minecraft.world.level.ChunkPos(ville.getCenter());
        final long charges = net.minecraft.world.level.ChunkPos.rangeClosed(c, 6).filter(p -> level.getChunkSource().getChunkNow(p.x, p.z) != null).count();
        source.sendSystemMessage(Component.literal("Terrain " + (charges == 0 ? "froid" : level.isPositionEntityTicking(ville.getCenter()) ? "gardé" : "en partie chargé") + " : " + charges
                                                     + " chunks sur 169 chargés autour de " + ville.getName() + ", " + level.getChunkSource().getLoadedChunksCount() + " en tout."));
        return 1;
    }

    /**
     * L'attaque par le chemin du jeu : une marche qui arrive, son terrain chargé peu à peu, son départ cherché par tranches.
     * {@code /war assaut-de} passe par le même chemin, mais ouvre la guerre elle-même et sans troupes de garnison. Ici, la guerre doit être ouverte.
     */
    /** Les troupes sont devant la ville dans {@code secondes} ; zéro : dès que le terrain est prêt. */
    private static int attaque(final CommandContext<CommandSourceStack> ctx, final int secondes)
    {
        return attaque(ctx, secondes, 1);
    }

    private static int attaque(final CommandContext<CommandSourceStack> ctx, final int secondes, final int niveau)
    {
        final CommandSourceStack source = ctx.getSource();
        final int a = IntegerArgumentType.getInteger(ctx, "attaquante");
        final int d = IntegerArgumentType.getInteger(ctx, "defenseure");
        final int legionnaires = IntegerArgumentType.getInteger(ctx, "legionnaires");
        final int archeres = IntegerArgumentType.getInteger(ctx, "archeres");
        final ServerLevel level = source.getServer().overworld();
        final IColony attaquante = IColonyManager.getInstance().getColonyByWorld(a, level);
        final IColony defenseure = IColonyManager.getInstance().getColonyByWorld(d, level);
        if (attaquante == null || defenseure == null || a == d)
        {
            source.sendFailure(Component.literal("Deux villes différentes, par leur numéro."));
            return 0;
        }
        WarMarches.lancerEssai(attaquante, defenseure, java.util.Collections.nCopies(legionnaires, niveau), java.util.Collections.nCopies(archeres, niveau), 20L * secondes);
        source.sendSystemMessage(Component.literal("Troupes en marche : " + legionnaires + " légionnaires et " + archeres + " archères."));
        return 1;
    }

    private static int garnison(final CommandSourceStack source, final int id, final int legionnaires, final int archeres, final int niveau)
    {
        final MinecraftServer server = source.getServer();
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
        if (ville == null)
        {
            source.sendFailure(Component.literal("Ville inconnue."));
            return 0;
        }
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            final String type = b.getBuildingType().getRegistryName().getPath();
            if (type.equals(Garrison.hut(Garrison.LEGIONNAIRE)) || type.equals(Garrison.hut(Garrison.ARCHERE)))
            {
                b.setBuildingLevel(niveau);
            }
            else if (b.getBuildingLevel() > 0 && (type.equals("barracks") || type.equals("townhall")))
            {
                // Ses places seulement, pas ses murs
                b.setBuildingLevel(5);
            }
        }
        final int[] veut = {legionnaires, archeres};
        final int[] mis = new int[2];
        for (int arme = 0; arme < 2; arme++)
        {
            while (mis[arme] < veut[arme] && Garrison.welcomeBack(server, ville, arme, niveau))
            {
                mis[arme]++;
            }
        }
        ville.getCitizenManager().getCitizens().stream().filter(g -> Garrison.kindOf(g) >= 0).forEach(g -> GarrisonStats.pretAuCombat(server, ville, g));
        final String dit = "Garnison de " + ville.getName() + " : " + mis[0] + " légionnaires et " + mis[1] + " archères de niveau " + niveau + " (" + Garrison.cap(ville) + " places).";
        if (mis[0] < legionnaires || mis[1] < archeres)
        {
            source.sendFailure(Component.literal("Incomplète. " + dit));
            return 0;
        }
        source.sendSystemMessage(Component.literal(dit));
        return 1;
    }

    /** Où la ville avait ses gardes au dernier {@code /war banc gardes}. */
    private static final Map<Integer, Vec3> VUS = new HashMap<>();

    /** Ce que font les gardes de cette ville : leurs postes, et combien ont marché depuis la dernière fois qu'on l'a demandé. */
    private static int gardes(final CommandSourceStack source, final int id)
    {
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(id, source.getServer().overworld());
        if (ville == null)
        {
            source.sendFailure(Component.literal("Ville inconnue."));
            return 0;
        }
        final List<AbstractEntityCitizen> gardes = WarAssaults.guardsOf(ville);
        int marche = 0;
        for (final AbstractEntityCitizen g : gardes)
        {
            final Vec3 avant = VUS.put(g.getCivilianID(), g.position());
            marche += avant != null && avant.distanceTo(g.position()) > 3 ? 1 : 0;
        }
        final DefenseVille.Phase phase = DefenseVille.phase(id);
        source.sendSystemMessage(Component.literal("Gardes : " + gardes.size() + ", " + gardes.stream().filter(g -> DefenseVille.ordre(g) != null).count() + " à un poste, "
          + marche + " ont marché, défense " + (phase == null ? "aucune" : phase) + ", assaut " + (WarAssaults.hasAssault(ville) ? "en cours" : "aucun")));
        return 1;
    }

    /** Met ce joueur en spectateur là où le moment se voit. */
    private static int cadre(final CommandSourceStack source, final ServerPlayer joueur, final String moment)
    {
        final ServerLevel level = source.getServer().overworld();
        final IColony ville = WarAssaults.running().stream().map(paire -> paire[1]).findFirst().orElseGet(() -> IColonyManager.getInstance().getAllColonies().stream()
          .filter(c -> DefenseVille.phase(c.getID()) != null).findFirst().orElse(derniere));
        if (ville == null)
        {
            source.sendFailure(Component.literal("Aucune bataille en cours."));
            return 0;
        }
        final Vec3 centre = Vec3.atCenterOf(ville.getCenter());
        final List<AssaultTroop> troupes = WarAssaults.troopsOf(ville);
        final List<AbstractEntityCitizen> gardes = WarAssaults.guardsOf(ville);
        final BlockPos trou = BRECHES.get(ville.getID());
        final BlockPos ralliement = WarAssaults.rallyPoint(ville) == null ? dernierRalliement : WarAssaults.rallyPoint(ville);
        dernierRalliement = ralliement;
        final Vec3 vise = switch (moment)
        {
            case "breche", "dedans" -> trou == null ? mediane(troupes) : Vec3.atCenterOf(trou);
            case "repli", "defense" -> gardes.isEmpty() ? centre : mediane(gardes);
            default -> troupes.isEmpty() ? Vec3.atCenterOf(ralliement) : mediane(troupes);
        };
        // Du côté des assaillants, la ville au fond ; les gardes derrière leur mur et la brèche bouchée se voient de la ville
        final Vec3 dehors = (ralliement == null ? vise : Vec3.atCenterOf(ralliement)).subtract(centre).multiply(1, 0, 1).normalize();
        final double recul = moment.equals("defense") || moment.equals("dedans") ? -16 : moment.equals("breche") ? 26 : 20;
        final Vec3 oeil = vise.add(dehors.scale(recul)).add(0, moment.equals("repli") ? 20 : 12, 0);
        final int sol = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(oeil.x), (int) Math.floor(oeil.z));
        final double y = Math.max(oeil.y, sol + 4);
        joueur.setGameMode(GameType.SPECTATOR);
        joueur.teleportTo(level, oeil.x, y, oeil.z, (float) Math.toDegrees(Math.atan2(oeil.x - vise.x, vise.z - oeil.z)),
          (float) Math.toDegrees(Math.atan2(y + joueur.getEyeHeight() - vise.y, Math.hypot(vise.x - oeil.x, vise.z - oeil.z))));
        source.sendSystemMessage(Component.literal("Cadré sur " + moment + " en " + BlockPos.containing(vise).toShortString()));
        return 1;
    }
}
