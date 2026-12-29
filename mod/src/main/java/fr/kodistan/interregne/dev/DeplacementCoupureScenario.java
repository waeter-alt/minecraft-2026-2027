package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.deplacement.ArretNet;
import fr.kodistan.interregne.deplacement.CaptureBatiment;
import fr.kodistan.interregne.deplacement.Deplacement;
import fr.kodistan.interregne.deplacement.DeplacementNetwork;
import fr.kodistan.interregne.deplacement.DeplacementDemandePayload;
import fr.kodistan.interregne.deplacement.DeplacementRegles;
import fr.kodistan.interregne.deplacement.RetraitJournal;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.dev.gametest.DeplacementDerouleTests;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.tutorial.Tutorial;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Un bâtiment déplacé et un serveur tué en plein milieu ({@code scenario=deplacement-coupure}, relancé par
 * {@code tools/deplacement_coupure.sh} jusqu'à {@code done.txt}). Un entrepôt plein, sur un terrain à lui ; un joueur dans l'arène,
 * un autre à l'étage de l'entrepôt. Chaque passage vérifie ce que le précédent a laissé, puis rejoue le déplacement et tue la JVM
 * ({@link Runtime#halt}) à l'étape suivante de {@link #ETAPES} :
 * <ul>
 *   <li>{@code 1} à {@code 14} : à la fin de cette étape ({@link Deplacement#ETAPES}) : 1 à 5 la préparation, 6 le journal annonce,
 *       7 le bâtiment a changé de place en mémoire, 8 à 11 montré puis photographié, 12 le journal a tout, 13 les chunks sont à leur
 *       place, 14 le journal n'attend plus que la ville ;</li>
 *   <li>{@code -chunks}, {@code -donnees}, {@code -tout} : en plus, l'enregistrement automatique du jeu passe à ce moment-là, sur les
 *       chunks seuls, sur les données et les joueurs seuls, ou sur tout ;</li>
 *   <li>{@code fini} : tout est enregistré et le journal effacé.</li>
 * </ul>
 */
public class DeplacementCoupureScenario implements ScenarioRunner.WithoutColony
{
    private static final String ETAPES = "1,3,5,6,7,7-chunks,7-donnees,7-tout,8,9,10,11,11-tout,12,12-chunks,12-donnees,13,14,14-chunks,14-donnees,14-tout,fini";
    private static final String ETAT = "deplacement-coupure.state";
    private static final String RELEVE = "deplacement-coupure.releve";
    private static final String PACK = "Medieval Spruce";
    private static final String ENTREPOT = "craftsmanship/storage/warehouse1.blueprint";
    private static final Rotation TOUR = Rotation.CLOCKWISE_90;
    private static final BlockPos O = new BlockPos(8, 60, 8);
    private static final int R = 56;
    private static final int FOND = 8;
    private static final int HAUT = 40;
    private static final int PEPITES = 37;

    private final List<String> verdicts = new ArrayList<>();
    private final Properties etat = new Properties();
    private boolean fini;

    @Override
    public List<String> setup(final IColony aucune, final ServerLevel level)
    {
        StructurePacks.waitUntilFinishedLoading();
        final MinecraftServer server = level.getServer();
        server.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
        server.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        for (int x = O.getX() - R - 32 >> 4; x <= O.getX() + R + 32 >> 4; x++)
        {
            for (int z = O.getZ() - R - 32 >> 4; z <= O.getZ() + R + 32 >> 4; z++)
            {
                level.setChunkForced(x, z, true);
            }
        }
        final Path fichier = dossier(server).resolve(ETAT);
        if (Files.exists(fichier))
        {
            try (var lecture = Files.newBufferedReader(fichier, StandardCharsets.UTF_8))
            {
                etat.load(lecture);
            }
            catch (final IOException e)
            {
                throw new IllegalStateException(e);
            }
        }
        for (int i = 0; etat.containsKey("verdict." + i); i++)
        {
            verdicts.add(etat.getProperty("verdict." + i));
        }
        return List.of("passage " + etat.getProperty("suivante", "0"));
    }

    private static Path dossier(final MinecraftServer server)
    {
        return server.getServerDirectory().resolve("scenario");
    }

    @Override
    public void tick(final IColony aucune, final ServerLevel level, final long tick)
    {
        if (fini || tick < 20 || !charge(level))
        {
            return;
        }
        try
        {
            passage(level);
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static boolean charge(final ServerLevel level)
    {
        for (int x = O.getX() - R - 32 >> 4; x <= O.getX() + R + 32 >> 4; x++)
        {
            for (int z = O.getZ() - R - 32 >> 4; z <= O.getZ() + R + 32 >> 4; z++)
            {
                if (level.getChunkSource().getChunkNow(x, z) == null || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x, z)))
                {
                    return false;
                }
            }
        }
        return true;
    }

    private void passage(final ServerLevel level) throws IOException
    {
        final MinecraftServer server = level.getServer();
        final Path dossier = dossier(server);
        final String[] etapes = etat.getProperty("etapes", ScenarioRunner.request().getProperty("etapes", ETAPES)).split(",");
        final int suivante = Integer.parseInt(etat.getProperty("suivante", "0"));
        if (suivante == 0)
        {
            batir(level);
        }
        else
        {
            final String verdict = verifier(level, etapes[suivante - 1].trim());
            etat.setProperty("verdict." + verdicts.size(), verdict);
            verdicts.add(verdict);
            InterregneMod.LOGGER.info("[deplacement-coupure] {}", verdict);
            if (arrive(level))
            {
                retourner(level);
            }
        }
        if (suivante >= etapes.length)
        {
            fini = true;
            Files.deleteIfExists(dossier.resolve(ETAT));
            return;
        }
        final String etape = etapes[suivante].trim();
        etat.setProperty("etapes", String.join(",", etapes));
        etat.setProperty("suivante", Integer.toString(suivante + 1));
        Files.createDirectories(dossier);
        try (var ecriture = Files.newBufferedWriter(dossier.resolve(ETAT), StandardCharsets.UTF_8))
        {
            etat.store(ecriture, null);
        }
        Files.writeString(dossier.resolve("request.properties"), "scenario=deplacement-coupure\nticks=4000\nevery=4000\nstop=true\n", StandardCharsets.UTF_8);
        couper(level, etape);
        throw new IllegalStateException("le serveur aurait dû être tué à l'étape " + etape);
    }

    // --- Le décor ---

    private void batir(final ServerLevel level) throws IOException
    {
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -R; x <= R; x++)
        {
            for (int z = -R; z <= R; z++)
            {
                for (int y = -FOND; y <= 0; y++)
                {
                    level.setBlock(p.set(O.getX() + x, O.getY() + y, O.getZ() + z), (y == 0 ? Blocks.GRASS_BLOCK : y > -4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(),
                      Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        final ServerPlayer maire = joueur(server(level), "coupure_hote");
        final BlockPos hall = O.offset(0, 1, -R + 6);
        DeplacementDerouleTests.poserHutte(level, hall, ModBlocks.blockHutTownHall, PACK, "fundamentals/townhall1.blueprint");
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, maire, "Coupure", PACK);
        ville.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(hall), level);
        Tutorial.exempt(ville);
        DeplacementDerouleTests.terres(level, ville, 6);
        final Blueprint plan = StructurePacks.getBlueprint(PACK, ENTREPOT, true, level.registryAccess());
        final IBuilding b = DeplacementDerouleTests.construire(level, ville, O.offset(-25, AncreSol.decalage(plan), 12), ModBlocks.blockHutWareHouse, PACK, ENTREPOT, 1,
          new AABB(O).inflate(R + 8));
        final BoundingBox e = emprise(level, b);
        int n = 0;
        for (final BlockPos q : BlockPos.betweenClosed(e.minX(), e.minY(), e.minZ(), e.maxX(), e.maxY(), e.maxZ()))
        {
            final IItemHandler cases = cases(level, q);
            if (cases != null && cases.getSlots() >= 27)
            {
                final ItemStack marque = new ItemStack(Items.PAPER, 1 + n % 60);
                marque.set(DataComponents.CUSTOM_NAME, Component.literal("marque " + n));
                cases.insertItem(n % 20, marque, false);
                cases.insertItem(20 + n % 7, new ItemStack(Items.DIAMOND, 1 + n % 30), false);
                n++;
            }
        }
        if (n == 0)
        {
            throw new IllegalStateException("aucun casier dans l'entrepôt");
        }
        final BlockPos etage = etage(level, e);
        final ArmorStand mannequin = EntityType.ARMOR_STAND.create(level);
        mannequin.moveTo(etage.getX() + 0.5, etage.getY(), etage.getZ() + 0.5, 0, 0);
        mannequin.setCustomName(Component.literal("temoin"));
        level.addFreshEntity(mannequin);
        aller(maire, level, Vec3.atBottomCenterOf(etage));
        kit(maire);
        final ServerPlayer lutteur = joueur(server(level), "coupure_arene");
        aller(lutteur, level, Vec3.atBottomCenterOf(O.offset(0, 1, 0)));
        kit(lutteur);

        etat.setProperty("ancre", Long.toString(b.getPosition().asLong()));
        etat.setProperty("etage", Long.toString(etage.asLong()));
        etat.setProperty("objets", objets(level));
        final BlockPos vers = arrivee(b, e);
        etat.setProperty("vers", Long.toString(vers.asLong()));
        etat.setProperty("tour", TOUR.name());
        noter(e);
        relever(level);
        verdicts.add("entrepôt de " + n + " coffres et casiers");
        etat.setProperty("verdict.0", verdicts.getFirst());
    }

    private void noter(final BoundingBox e)
    {
        etat.setProperty("emprise", e.minX() + "," + e.minY() + "," + e.minZ() + "," + e.maxX() + "," + e.maxY() + "," + e.maxZ());
    }

    private void relever(final ServerLevel level) throws IOException
    {
        Files.createDirectories(dossier(server(level)));
        Files.write(dossier(server(level)).resolve(RELEVE), releve(level, transformation(), false));
        // Le sol de l'arrivée aussi doit rester : relevé à part
        Files.write(dossier(server(level)).resolve(RELEVE + "-arrivee"), sol(level));
    }

    private boolean arrive(final ServerLevel level)
    {
        return ville(level).getBuildingManager().getBuilding(pos("vers")) != null;
    }

    /** Il est arrivé : la coupure suivante le ramènera. */
    private void retourner(final ServerLevel level) throws IOException
    {
        final Transformation t = transformation();
        etat.setProperty("ancre", Long.toString(t.nouvelleAncre().asLong()));
        etat.setProperty("vers", Long.toString(t.ancienneAncre().asLong()));
        etat.setProperty("etage", Long.toString(t.deplacer(pos("etage")).asLong()));
        etat.setProperty("tour", t.inverse().rotation().name());
        noter(t.empriseArrivee());
        relever(level);
    }

    private static MinecraftServer server(final ServerLevel level)
    {
        return level.getServer();
    }

    private static BoundingBox emprise(final ServerLevel level, final IBuilding b)
    {
        try
        {
            return CaptureBatiment.emprise(level, List.of(b));
        }
        catch (final CaptureBatiment.PlanIntrouvable e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static BlockPos arrivee(final IBuilding b, final BoundingBox e)
    {
        final BoundingBox la = new Transformation(b.getPosition(), b.getPosition(), TOUR, e).empriseArrivee();
        return b.getPosition().offset(O.getX() + 25 - (la.minX() + la.maxX()) / 2, 0, O.getZ() + 12 - (la.minZ() + la.maxZ()) / 2);
    }

    private Transformation transformation()
    {
        final String[] e = etat.getProperty("emprise").split(",");
        return new Transformation(pos("ancre"), pos("vers"), Rotation.valueOf(etat.getProperty("tour")), new BoundingBox(Integer.parseInt(e[0]), Integer.parseInt(e[1]), Integer.parseInt(e[2]),
          Integer.parseInt(e[3]), Integer.parseInt(e[4]), Integer.parseInt(e[5])));
    }

    private BlockPos pos(final String cle)
    {
        return BlockPos.of(Long.parseLong(etat.getProperty(cle)));
    }

    /** La case la plus haute, dans le bâtiment et sous un toit, où tenir debout. */
    private static BlockPos etage(final ServerLevel level, final BoundingBox e)
    {
        for (int y = e.maxY() - 2; y > e.minY(); y--)
        {
            for (int x = e.minX() + 2; x <= e.maxX() - 2; x++)
            {
                for (int z = e.minZ() + 2; z <= e.maxZ() - 2; z++)
                {
                    final BlockPos p = new BlockPos(x, y, z);
                    if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)
                          && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > y + 2)
                    {
                        return p;
                    }
                }
            }
        }
        throw new IllegalStateException("aucun étage où se tenir");
    }

    // --- Les joueurs ---

    static ServerPlayer joueur(final MinecraftServer server, final String nom)
    {
        final GameProfile profil = new GameProfile(UUID.nameUUIDFromBytes(nom.getBytes(StandardCharsets.UTF_8)), nom);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profil, false);
        final ServerPlayer joueur = new ServerPlayer(server, server.overworld(), profil, cookie.clientInformation());
        final Connection connexion = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connexion);
        NetworkRegistry.configureMockConnection(connexion);
        server.getPlayerList().placeNewPlayer(connexion, joueur, cookie);
        joueur.setGameMode(GameType.SURVIVAL);
        return joueur;
    }

    private static void aller(final ServerPlayer joueur, final ServerLevel level, final Vec3 vers)
    {
        joueur.teleportTo(level, vers.x, vers.y, vers.z, 0, 0);
    }

    private static void kit(final ServerPlayer joueur)
    {
        joueur.getInventory().clearContent();
        joueur.getInventory().setItem(3, new ItemStack(Items.GOLD_NUGGET, PEPITES));
        joueur.getInventory().setItem(20, new ItemStack(Items.OAK_LOG, 64));
    }

    private static String sac(final ServerPlayer joueur)
    {
        final Map<String, Integer> n = new TreeMap<>();
        for (int i = 0; i < joueur.getInventory().getContainerSize(); i++)
        {
            final ItemStack pile = joueur.getInventory().getItem(i);
            if (!pile.isEmpty())
            {
                n.merge(BuiltInRegistries.ITEM.getKey(pile.getItem()).getPath(), pile.getCount(), Integer::sum);
            }
        }
        return n.toString();
    }

    private static final String SAC = "{gold_nugget=" + PEPITES + ", oak_log=64}";

    private static void entrerDansLArene(final ServerPlayer joueur)
    {
        final MinecraftServer server = joueur.server;
        ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
        ArenaRuntime.apply(server);
        final ArenaDefinition arene = Arenas.get("portes");
        final ServerLevel la = arene == null ? null : ArenaImporter.level(server, arene);
        if (la == null || !"portes".equals(ArenaRuntime.open()))
        {
            throw new IllegalStateException("l'arène des Portes ne s'ouvre pas");
        }
        for (final ArenaDefinition.Placement depart : arene.spawns())
        {
            if (la.getBlockState(depart.pos().below()).isAir())
            {
                la.setBlock(depart.pos().below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        final String refus = ArenaSessions.enter(joueur);
        if (refus != null || !ArenaDimensions.isArena(joueur.level()))
        {
            throw new IllegalStateException("entrée dans l'arène refusée : " + refus);
        }
    }

    // --- La coupure ---

    private void couper(final ServerLevel level, final String etape) throws IOException
    {
        final MinecraftServer server = level.getServer();
        final ServerPlayer hote = present(server, "coupure_hote");
        aller(hote, level, Vec3.atBottomCenterOf(pos("etage")));
        final ServerPlayer lutteur = present(server, "coupure_arene");
        entrerDansLArene(lutteur);

        // Le point de départ est sur le disque ; ensuite, seul le journal protège
        enregistrer(server, "tout");
        final String[] ou = etape.split("-");
        Deplacement.outils(true, ArretNet.PROCESSUS, fin -> {
            if (ou[0].equals(Integer.toString(fin)))
            {
                enregistrer(server, ou.length > 1 ? ou[1] : "");
                tuer(etape);
            }
        });
        final IColony ville = ville(level);
        final IBuilding b = ville.getBuildingManager().getBuilding(pos("ancre"));
        final Deplacement.Resultat r = Deplacement.executer(level, null, ville, b, pos("vers"), transformation().rotation(), true);
        if (r.issue() != DeplacementRegles.Issue.ACCORD || !etape.equals("fini"))
        {
            throw new IllegalStateException("déplacement pas joué : " + r.issue() + " « " + r.raison().getString() + " »");
        }
        enregistrer(server, "tout");
        RetraitJournal.conclureMaintenant(server);
        if (RetraitJournal.enAttente() > 0)
        {
            throw new IllegalStateException("tout est enregistré et le journal attend encore");
        }
        tuer(etape);
    }

    /** L'enregistrement automatique du jeu, en entier ou coupé en route. */
    private static void enregistrer(final MinecraftServer server, final String quoi)
    {
        switch (quoi)
        {
            case "chunks" -> server.getAllLevels().forEach(l -> l.getChunkSource().save(true));
            case "donnees" ->
            {
                server.getAllLevels().forEach(l -> l.getDataStorage().save());
                server.getPlayerList().saveAll();
            }
            case "tout" -> server.saveEverything(true, true, true);
            default ->
            {
            }
        }
    }

    private static void tuer(final String etape)
    {
        InterregneMod.LOGGER.info("[deplacement-coupure] étape {} : serveur tué", etape);
        LogManager.shutdown();
        Runtime.getRuntime().halt(3);
    }

    private static ServerPlayer present(final MinecraftServer server, final String nom)
    {
        final ServerPlayer joueur = server.getPlayerList().getPlayerByName(nom);
        return joueur != null ? joueur : joueur(server, nom);
    }

    private static IColony ville(final ServerLevel level)
    {
        final List<IColony> villes = IColonyManager.getInstance().getColonies(level);
        if (villes.size() != 1)
        {
            throw new IllegalStateException(villes.size() + " villes au lieu d'une");
        }
        return villes.getFirst();
    }

    // --- Après le redémarrage ---

    private String verifier(final ServerLevel level, final String etape) throws IOException
    {
        final MinecraftServer server = level.getServer();
        final Transformation t = transformation();
        final boolean parti = arrive(level);
        final List<String> faux = new ArrayList<>();
        // Pendant la 11, le journal s'écrit déjà : les deux issues sont bonnes, une seule à la fois
        final int numero = etape.equals("fini") ? 15 : Integer.parseInt(etape.split("-")[0]);
        if (numero != 11 && parti != numero > 11)
        {
            faux.add(parti ? "il a bougé sans journal complet" : "le journal était complet et il n'a pas bougé");
        }

        final BlockPos attendu = parti ? t.nouvelleAncre() : t.ancienneAncre();
        final BlockPos vide = parti ? t.ancienneAncre() : t.nouvelleAncre();
        final List<BlockPos> entrepots = ville(level).getBuildingManager().getBuildings().values().stream()
                                           .filter(b -> b.getBuildingType().getBuildingBlock() == ModBlocks.blockHutWareHouse).map(IBuilding::getPosition).toList();
        if (!entrepots.equals(List.of(attendu)))
        {
            faux.add("la ville a ses entrepôts en " + entrepots + ", attendu " + attendu.toShortString());
        }
        if (!level.getBlockState(attendu).is(ModBlocks.blockHutWareHouse) || level.getBlockState(vide).is(ModBlocks.blockHutWareHouse))
        {
            faux.add("hutte : " + level.getBlockState(attendu) + " à sa place, " + level.getBlockState(vide) + " à l'autre");
        }
        comparer(Files.readAllLines(dossier(server).resolve(RELEVE)), releve(level, t, parti), "bâtiment", faux);
        if (!parti)
        {
            comparer(Files.readAllLines(dossier(server).resolve(RELEVE + "-arrivee")), sol(level), "sol de l'arrivée", faux);
        }
        final String objets = objets(level);
        if (!objets.equals(etat.getProperty("objets")))
        {
            faux.add("objets dans le monde : " + objets + ", attendu " + etat.getProperty("objets"));
        }
        final List<ArmorStand> mannequins = level.getEntitiesOfClass(ArmorStand.class, new AABB(O).inflate(R + 8));
        final BlockPos etage = parti ? t.deplacer(pos("etage")) : pos("etage");
        if (mannequins.size() != 1 || !mannequins.getFirst().blockPosition().equals(etage))
        {
            faux.add("mannequins : " + mannequins.stream().map(Entity::blockPosition).toList() + ", attendu " + etage.toShortString());
        }
        if (etape.equals("fini") && RetraitJournal.enAttente() > 0)
        {
            faux.add("un journal effacé est revenu");
        }
        final ServerPlayer hote = joueur(server, "coupure_hote");
        if (hote.level() != level || !hote.blockPosition().equals(etage) || !sac(hote).equals(SAC))
        {
            faux.add("le joueur à l'étage est en " + hote.blockPosition().toShortString() + " avec " + sac(hote) + ", attendu " + etage.toShortString());
        }
        final ServerPlayer lutteur = joueur(server, "coupure_arene");
        if (!sac(lutteur).equals(SAC) || ArenaDimensions.isArena(lutteur.level()))
        {
            faux.add("le joueur de l'arène revient en " + lutteur.level().dimension().location() + " avec " + sac(lutteur));
        }
        return (faux.isEmpty() ? "PASS " : "FAIL ") + "étape " + etape + " : " + (faux.isEmpty()
          ? "entrepôt une seule fois, " + (parti ? "à la nouvelle place" : "à l'ancienne place") + ", contenu et joueurs intacts" : String.join(" ; ", faux));
    }

    private static void comparer(final List<String> attendu, final List<String> vu, final String quoi, final List<String> faux)
    {
        final List<String> ecarts = new ArrayList<>();
        for (int i = 0; i < Math.max(attendu.size(), vu.size()); i++)
        {
            final String a = i < attendu.size() ? attendu.get(i) : "rien";
            final String b = i < vu.size() ? vu.get(i) : "rien";
            if (!a.equals(b))
            {
                ecarts.add(a + " devenu " + b);
            }
        }
        if (!ecarts.isEmpty())
        {
            faux.add(quoi + ", " + ecarts.size() + " différences : " + ecarts.subList(0, Math.min(3, ecarts.size())));
        }
    }

    /** Case par case, dans l'ordre d'origine : bloc et contenu. À l'arrivée, seuls les blocs du bâtiment sont à lui, l'air non. */
    private static List<String> releve(final ServerLevel level, final Transformation t, final boolean parti)
    {
        final List<String> lignes = new ArrayList<>();
        final BoundingBox e = t.emprise();
        for (final BlockPos q : BlockPos.betweenClosed(e.minX(), t.ancienneAncre().getY(), e.minZ(), e.maxX(), e.maxY(), e.maxZ()))
        {
            final BlockPos p = parti ? t.deplacer(q) : q;
            final StringBuilder ligne = new StringBuilder(q.toShortString()).append(' ').append(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()));
            final IItemHandler cases = cases(level, p);
            for (int i = 0; cases != null && i < cases.getSlots(); i++)
            {
                if (!cases.getStackInSlot(i).isEmpty())
                {
                    ligne.append(' ').append(i).append('=').append(cases.getStackInSlot(i).getHoverName().getString()).append('x').append(cases.getStackInSlot(i).getCount());
                }
            }
            lignes.add(ligne.toString());
        }
        return lignes;
    }

    private List<String> sol(final ServerLevel level)
    {
        final List<String> lignes = new ArrayList<>();
        final BoundingBox e = transformation().empriseArrivee();
        for (final BlockPos p : BlockPos.betweenClosed(e.minX() - 2, e.minY() - 2, e.minZ() - 2, e.maxX() + 2, e.maxY(), e.maxZ() + 2))
        {
            lignes.add(p.toShortString() + " " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()));
        }
        return lignes;
    }

    /** Tout ce que contient le terrain, coffres et sol : ni perdu, ni en double. */
    private static String objets(final ServerLevel level)
    {
        final Map<String, Integer> n = new TreeMap<>();
        for (final BlockPos p : BlockPos.betweenClosed(O.offset(-R, -FOND, -R), O.offset(R, HAUT, R)))
        {
            final IItemHandler cases = cases(level, p);
            for (int i = 0; cases != null && i < cases.getSlots(); i++)
            {
                compter(n, cases.getStackInSlot(i));
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(R + 8)).forEach(objet -> compter(n, objet.getItem()));
        return n.toString();
    }

    private static void compter(final Map<String, Integer> n, final ItemStack pile)
    {
        if (!pile.isEmpty())
        {
            n.merge(BuiltInRegistries.ITEM.getKey(pile.getItem()).getPath(), pile.getCount(), Integer::sum);
        }
    }

    private static IItemHandler cases(final ServerLevel level, final BlockPos p)
    {
        if (!level.getBlockState(p).hasBlockEntity())
        {
            return null;
        }
        final BlockEntity be = level.getBlockEntity(p);
        // Un casier double montrerait aussi les cases de son voisin
        return be instanceof AbstractTileEntityRack casier ? casier.getInventory()
                 : be instanceof Container c ? new net.neoforged.neoforge.items.wrapper.InvWrapper(c) : null;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return fini;
    }

    @Override
    public String snapshot(final IColony aucune, final ServerLevel level)
    {
        return verdicts.size() + " vérifications";
    }

    @Override
    public List<String> verdict(final IColony aucune, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(verdicts);
        if (!fini)
        {
            out.add("FAIL le scénario n'a pas fini : chunks jamais prêts");
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Ce qu'un déplacement coûte à chaque tick ({@code scenario=deplacement-mesure}), sur la copie d'un vrai monde : ses plus grands
     * bâtiments, chacun à la première place voisine que les règles acceptent, demandé par un joueur comme en jeu, vrai enregistrement
     * compris. {@code nombre=} bâtiments (4 par défaut). Puis les deux plus lourds du jeu, l'entrepôt niveau 5 et la carrière moyenne,
     * dans une ville fondée exprès au milieu d'un chunk vierge de ville.
     */
    public static final class Mesure implements ScenarioRunner.WithoutColony
    {
        private static final int ENTRE = 100;
        /** Un tick entier : au-delà, tout le monde le sent. */
        private static final int LIMITE_MS = 50;
        private static final int PATIENCE = 2400;

        private static final String STYLE_CARRIERE = "Minecolonies Original";
        private static final String CARRIERE = "infrastructure/mineshafts/mediumquarry1.blueprint";

        private final List<IBuilding> choisis = new ArrayList<>();
        private BlockPos vers;
        private long demande = -1;
        private String sans = "";
        private final Map<String, String> bilan = new LinkedHashMap<>();
        private IColony ville;
        private ServerPlayer passant;
        private int rang;
        private long depuis;
        private double pire;
        private int faits;

        @Override
        public List<String> setup(final IColony aucune, final ServerLevel level)
        {
            StructurePacks.waitUntilFinishedLoading();
            ville = IColonyManager.getInstance().getAllColonies().stream().filter(c -> c.getWorld() instanceof ServerLevel)
                      .max(Comparator.comparingInt(c -> c.getBuildingManager().getBuildings().size())).orElse(null);
            passant = joueur(level.getServer(), "mesure_passant");
            passant.setGameMode(GameType.SPECTATOR);
            if (ville != null)
            {
                deLaVille();
            }
            final String existante = ville == null ? "aucune ville" : ville.getName() + ", " + ville.getBuildingManager().getBuildings().size() + " bâtiments, " + choisis.size() + " déplaçables";
            final int vieux = Math.min(choisis.size(), voulus());
            choisis.subList(vieux, choisis.size()).clear();
            choisis.addAll(grands(level));
            placer();
            ReleveTicks.commencer();
            return List.of(existante);
        }

        private void deLaVille()
        {
            ville.getBuildingManager().getBuildings().values().stream()
              .filter(b -> b.getBuildingLevel() > 0 && b != ville.getBuildingManager().getTownHall() && CaptureBatiment.ensemble(b).getFirst() == b && !CaptureBatiment.seulBloc(b))
              .sorted(Comparator.comparingLong((IBuilding b) -> surface(b)).reversed()).forEach(choisis::add);
        }

        /** L'entrepôt niveau 5 et la carrière moyenne, sur un terrain aplani loin des autres villes. */
        private List<IBuilding> grands(final ServerLevel level)
        {
            BlockPos centre = level.getSharedSpawnPos();
            while (!libre(level, centre))
            {
                centre = centre.offset(256, 0, 0);
            }
            final BlockPos o = new BlockPos(centre.getX(), Math.max(70, level.getHeight(Heightmap.Types.WORLD_SURFACE, centre.getX(), centre.getZ())), centre.getZ());
            final int r = 72;
            final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int x = -r; x <= r; x++)
            {
                for (int z = -r; z <= r; z++)
                {
                    for (int y = -8; y <= 40; y++)
                    {
                        level.setBlock(p.set(o.getX() + x, o.getY() + y, o.getZ() + z),
                          (y > 0 ? Blocks.AIR : y == 0 ? Blocks.GRASS_BLOCK : y > -4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
            final BlockPos hall = o.offset(0, 1, -r + 8);
            DeplacementDerouleTests.poserHutte(level, hall, ModBlocks.blockHutTownHall, PACK, "fundamentals/townhall1.blueprint");
            final IColony neuve = IColonyManager.getInstance().createColony(level, hall, passant, "Mesure", PACK);
            neuve.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(hall), level);
            Tutorial.exempt(neuve);
            DeplacementDerouleTests.terres(level, neuve, 8);
            // Une grande ville : ce que la bascule parcourt grandit avec elle
            for (int i = 0; i < 30; i++)
            {
                final BlockPos p2 = o.offset(-64 + 4 * i, 1, r - 6);
                DeplacementDerouleTests.poserHutte(level, p2, ModBlocks.blockHutFarmer, PACK, "agriculture/horticulture/farmer1.blueprint");
                // Posée, la hutte s'est inscrite seule
                final IBuilding ferme = neuve.getBuildingManager().getBuilding(p2);
                ferme.setBuildingLevel(1);
                final com.minecolonies.api.colony.ICitizenData habitant = neuve.getCitizenManager().createAndRegisterCivilianData();
                neuve.getCitizenManager().spawnOrCreateCivilian(habitant, level, o.offset(-30 + 2 * i, 1, -20), true);
                ferme.getFirstModuleOccurance(com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule.class).assignCitizen(habitant);
            }
            final AABB zone = new AABB(o).inflate(r + 16);
            final String entrepot = "craftsmanship/storage/warehouse5.blueprint";
            return List.of(
              DeplacementDerouleTests.construire(level, neuve, sol(level, o.offset(-40, 0, 20), PACK, entrepot), ModBlocks.blockHutWareHouse, PACK, entrepot, 5, zone),
              DeplacementDerouleTests.construire(level, neuve, sol(level, o.offset(30, 0, 20), STYLE_CARRIERE, CARRIERE), ModBlocks.blockMediumQuarry, STYLE_CARRIERE, CARRIERE, 1, zone));
        }

        private static boolean libre(final ServerLevel level, final BlockPos centre)
        {
            final RouteRegistry routes = RouteRegistry.get(level.getServer());
            for (int i = 0; i < routes.roadCount(); i++)
            {
                final int[][] cases = routes.standing(i) ? routes.cells(i) : new int[2][0];
                for (int c = 0; c < cases[0].length; c++)
                {
                    if (Math.abs(cases[0][c] - centre.getX()) <= 200 && Math.abs(cases[1][c] - centre.getZ()) <= 200)
                    {
                        return false;
                    }
                }
            }
            for (int dx = -160; dx <= 160; dx += 16)
            {
                for (int dz = -160; dz <= 160; dz += 16)
                {
                    if (IColonyManager.getInstance().getColonyByPosFromWorld(level, centre.offset(dx, 0, dz)) != null)
                    {
                        return false;
                    }
                }
            }
            return true;
        }

        private static BlockPos sol(final ServerLevel level, final BlockPos p, final String pack, final String chemin)
        {
            return p.above(AncreSol.decalage(StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess())));
        }

        private static long surface(final IBuilding b)
        {
            return (long) (b.getCorners().getB().getX() - b.getCorners().getA().getX() + 1) * (b.getCorners().getB().getZ() - b.getCorners().getA().getZ() + 1);
        }

        private void placer()
        {
            if (rang < choisis.size())
            {
                final BlockPos p = choisis.get(rang).getPosition();
                passant.teleportTo((ServerLevel) choisis.get(rang).getColony().getWorld(), p.getX() + 0.5, p.getY() + 20, p.getZ() + 0.5, 0, 0);
            }
        }

        private int voulus()
        {
            return Integer.parseInt(ScenarioRunner.request().getProperty("nombre", "4").trim());
        }

        @Override
        public void tick(final IColony aucune, final ServerLevel level, final long tick)
        {
            // Personne ne répond à sa place : sans cela il serait déconnecté au bout de trente secondes
            ObfuscationReflectionHelper.setPrivateValue(net.minecraft.server.network.ServerCommonPacketListenerImpl.class, passant.connection, false, "keepAlivePending");
            // En accéléré, le serveur ne prend plus le temps de décharger les chunks : tout retomberait sur le déplacement
            if (level.getServer().tickRateManager().isSprinting())
            {
                level.getServer().tickRateManager().stopSprinting();
            }
            // Un tick après la recherche d'une place, qui est longue et n'existe que dans ce banc
            if (vers != null && demande < 0)
            {
                final IBuilding b = choisis.get(rang);
                sans = resume(ReleveTicks.finir());
                ReleveTicks.commencer();
                demande = tick;
                DeplacementNetwork.recevoir(passant, new DeplacementDemandePayload(b.getColony().getID(), b.getPosition(), vers, Rotation.NONE, true, false));
                return;
            }
            if (demande >= 0)
            {
                if (!Deplacement.enAttente() || tick - demande > PATIENCE)
                {
                    conclure(tick);
                }
                return;
            }
            if (rang >= choisis.size() || tick - depuis < ENTRE)
            {
                return;
            }
            final IBuilding b = choisis.get(rang);
            final ServerLevel la = (ServerLevel) b.getColony().getWorld();
            final Map<String, Integer> refus = new TreeMap<>();
            vers = place(la, b, refus);
            if (vers == null)
            {
                InterregneMod.LOGGER.info("[deplacement durees] {} : aucune place, {}", b.getBuildingDisplayName(), refus);
                bilan.put(nom(b), "aucune place acceptée, " + refus);
                suivant(tick);
            }
            else
            {
                b.getColony().getPermissions().addPlayer(passant.getGameProfile(), b.getColony().getPermissions().getRankOfficer());
            }
        }

        private static String nom(final IBuilding b)
        {
            return b.getBuildingDisplayName() + " niveau " + b.getBuildingLevel() + " en " + b.getPosition().toShortString();
        }

        private static String resume(final List<ReleveTicks.Tick> ticks)
        {
            // La recherche d'une place tombe dans le dernier
            final List<ReleveTicks.Tick> utiles = ticks.subList(0, Math.max(0, ticks.size() - 1));
            return String.format(java.util.Locale.ROOT, "%d ticks, %.1f ms en moyenne, %.1f au plus", utiles.size(),
              utiles.stream().mapToDouble(ReleveTicks.Tick::total).average().orElse(0), utiles.stream().mapToDouble(ReleveTicks.Tick::total).max().orElse(0));
        }

        private void conclure(final long tick)
        {
            final IBuilding b = choisis.get(rang);
            final List<ReleveTicks.Tick> ticks = ReleveTicks.finir();
            final double part = ticks.stream().mapToDouble(ReleveTicks.Tick::deplacement).max().orElse(0);
            if (b.getPosition().equals(vers))
            {
                faits++;
                pire = Math.max(pire, part);
            }
            bilan.put(nom(b), (b.getPosition().equals(vers) ? "" : "PAS DÉPLACÉ, ") + String.format(java.util.Locale.ROOT, "%.1f ms ajoutées au plus, %d ticks au-dessus de 10 ms (",
              part, ticks.stream().filter(t -> t.deplacement() > 10).count()) + ReleveTicks.parEtape(ticks) + ") ; avec : " + resume(ticks) + " ; sans : " + sans);
            demande = -1;
            vers = null;
            suivant(tick);
        }

        private void suivant(final long tick)
        {
            rang++;
            depuis = tick;
            ReleveTicks.commencer();
            placer();
        }

        /** Autour de lui, de plus en plus loin, posé sur le sol. */
        private BlockPos place(final ServerLevel level, final IBuilding b, final Map<String, Integer> refus)
        {
            final Blueprint plan = StructurePacks.getBlueprint(b.getStructurePack(), b.getBlueprintPath(), true, level.registryAccess());
            final int decalage = plan == null ? 1 : AncreSol.decalage(plan);
            for (int loin = 8; loin <= 96; loin += 8)
            {
                for (int dx = -loin; dx <= loin; dx += 8)
                {
                    for (int dz = -loin; dz <= loin; dz += Math.abs(dx) == loin ? 8 : 2 * loin)
                    {
                        final int x = b.getPosition().getX() + dx;
                        final int z = b.getPosition().getZ() + dz;
                        final BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1 + decalage, z);
                        final Deplacement.Resultat r = Deplacement.controler(level, null, b.getColony(), b, p, Rotation.NONE, true);
                        if (r.issue() == DeplacementRegles.Issue.ACCORD)
                        {
                            return p;
                        }
                        refus.merge(r.raison().getString(), 1, Integer::sum);
                    }
                }
            }
            return null;
        }

        @Override
        public boolean finished(final ServerLevel level, final long tick)
        {
            return rang >= choisis.size();
        }

        @Override
        public String snapshot(final IColony aucune, final ServerLevel level)
        {
            return bilan.size() + " déplacements";
        }

        @Override
        public List<String> verdict(final IColony aucune, final ServerLevel level)
        {
            final List<String> out = new ArrayList<>();
            bilan.forEach((quoi, durees) -> out.add(quoi + " : " + durees));
            out.add((faits == choisis.size() && pire <= LIMITE_MS ? "PASS " : "FAIL ") + faits + " déplacements sur " + choisis.size() + ", le plus long " + Math.round(pire) + " ms, limite " + LIMITE_MS);
            return out;
        }
    }
}
