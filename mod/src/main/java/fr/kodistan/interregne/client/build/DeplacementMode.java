package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.colony.DoorSide;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.colony.BuildingNames;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.walls.ClientWalls;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.deplacement.DeplacementDemandePayload;
import fr.kodistan.interregne.deplacement.DeplacementReponsePayload;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/**
 * L'outil « Déplacer » de la vue aérienne, à côté de {@link PathTool} et {@link TerraTool} : on survole un bâtiment, on le prend,
 * on le pose ailleurs, tourné au besoin. {@link Gestes} dit ce que chaque geste fait ; le reste est ce qu'on voit et ce qui part au
 * serveur, seul juge du déplacement.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DeplacementMode
{
    /** Pas la clé de la pose : MineColonies montrerait tous les voisins à leur niveau maximum, l'ancien bâtiment compris. */
    private static final String CLE = "interregne_deplacement";
    private static final long MESSAGE_MS = 7000;
    private static final long BANDEAU_MS = 4000;
    private static final long CONTROLE_MS = 600;

    private static final float[] JAUNE = {1.00f, 0.84f, 0.20f};
    private static final float[] AMBRE = {1.00f, 0.62f, 0.10f};
    private static final float[] ANCIEN = {1.00f, 0.96f, 0.84f};
    private static final float LISERE = 0.22f;

    // --- Les gestes ---

    /**
     * Ce que le joueur tient et ce qu'il attend, sans rien du jeu : le tableau du § 6.2 de la conception, essayé tel quel par
     * DeplacementModeTest.
     */
    static final class Gestes
    {
        enum Phase
        {
            MAINS_VIDES, EN_MAIN, ATTENTE
        }

        /** Ce que la vue doit faire après un geste ou une réponse. */
        enum Suite
        {
            RIEN, QUITTER, FICHE, LACHE, DEPLACE, REFUSE, AVERTI
        }

        /** Passé ce délai sans réponse, les boutons reviennent : une réponse perdue enfermerait le joueur dans la vue. */
        static final long ATTENTE_MS = 90_000;
        /** Un refus de contrôle peut tomber de lui-même (fin d'un assaut) : redemandé de temps en temps. */
        static final long RECONTROLE_MS = 5000;

        Phase phase = Phase.MAINS_VIDES;
        int ville;
        @Nullable
        BlockPos batiment;
        boolean depuisFiche;
        @Nullable
        BlockPos ancre;
        Rotation rotation = Rotation.NONE;
        /** Le fantôme ne suit plus la souris. */
        boolean pose;
        List<BlockPos> blocs = List.of();
        boolean averti;
        @Nullable
        DeplacementDemandePayload envoyee;
        private long envoyeeA;
        @Nullable
        private DeplacementDemandePayload controle;
        private long controleA;
        @Nullable
        String refusIci;
        /** Les blocs qui causent ce refus, s'il en vient. */
        List<BlockPos> genants = List.of();
        @Nullable
        String message;

        void prendre(final int ville, final BlockPos batiment, final boolean depuisFiche)
        {
            lacher();
            phase = Phase.EN_MAIN;
            this.ville = ville;
            this.batiment = batiment.immutable();
            this.depuisFiche = depuisFiche;
            ancre = this.batiment;
        }

        void lacher()
        {
            phase = Phase.MAINS_VIDES;
            batiment = null;
            depuisFiche = false;
            ancre = null;
            rotation = Rotation.NONE;
            pose = false;
            blocs = List.of();
            averti = false;
            envoyee = null;
            controle = null;
            refusIci = null;
            genants = List.of();
            message = null;
        }

        /** Le fantôme est là, tourné ainsi : ce que le serveur avait dit d'un autre endroit ne vaut plus. */
        void viser(final BlockPos ici, final Rotation sens)
        {
            if (phase != Phase.EN_MAIN || ici.equals(ancre) && sens == rotation)
            {
                return;
            }
            ancre = ici.immutable();
            rotation = sens;
            controle = null;
            refusIci = null;
            genants = List.of();
            message = null;
        }

        boolean surPlace()
        {
            return batiment != null && batiment.equals(ancre) && rotation == Rotation.NONE;
        }

        /** Échap, « Annuler », clic droit. */
        Suite annuler()
        {
            return switch (phase)
            {
                // L'ordre est parti : rien à annuler, mais personne n'est obligé de regarder
                case MAINS_VIDES, ATTENTE -> Suite.QUITTER;
                case EN_MAIN ->
                {
                    final Suite suite = depuisFiche ? Suite.FICHE : Suite.LACHE;
                    lacher();
                    yield suite;
                }
            };
        }

        /** Entrée, « Déplacer ici » : la demande à envoyer, ou null s'il n'y a rien à demander. */
        @Nullable
        DeplacementDemandePayload valider(final long maintenant)
        {
            if (phase != Phase.EN_MAIN || surPlace())
            {
                return null;
            }
            phase = Phase.ATTENTE;
            pose = true;
            message = null;
            envoyeeA = maintenant;
            envoyee = new DeplacementDemandePayload(ville, batiment, ancre, rotation, averti, false);
            return envoyee;
        }

        /** Le fantôme est posé : demander au serveur ce que le client ne sait pas (routes, sous-sol, blocs du joueur). */
        @Nullable
        DeplacementDemandePayload controler(final long maintenant)
        {
            if (phase != Phase.EN_MAIN || !pose || surPlace() || controle != null && maintenant - controleA < RECONTROLE_MS)
            {
                return null;
            }
            controleA = maintenant;
            controle = new DeplacementDemandePayload(ville, batiment, ancre, rotation, averti, true);
            return controle;
        }

        void expirer(final long maintenant)
        {
            if (phase == Phase.ATTENTE && maintenant - envoyeeA > ATTENTE_MS)
            {
                phase = Phase.EN_MAIN;
            }
        }

        Suite repondre(final DeplacementReponsePayload reponse)
        {
            if (reponse.demande().controle())
            {
                if (reponse.demande().equals(controle))
                {
                    refusIci = reponse.accord() || reponse.avertir() ? null : reponse.message().getString();
                    genants = refusIci == null ? List.of() : reponse.positions();
                }
                return Suite.RIEN;
            }
            if (!reponse.demande().equals(envoyee))
            {
                return Suite.RIEN;
            }
            envoyee = null;
            if (reponse.accord())
            {
                lacher();
                return Suite.DEPLACE;
            }
            phase = Phase.EN_MAIN;
            if (reponse.avertir())
            {
                averti = true;
                blocs = reponse.positions();
                return Suite.AVERTI;
            }
            message = reponse.message().getString();
            genants = reponse.positions();
            return Suite.REFUSE;
        }
    }

    /** Ce que la fiche montre du bouton « Déplacer ». */
    public enum Bouton
    {
        ABSENT, TROP_LOIN, ACTIF
    }

    /**
     * @param maximum 0 pour une hutte d'un bloc (boîte aux lettres, cachette), qui n'a pas de niveau : la confondre avec un bâtiment
     *                jamais construit la rendrait indéplaçable
     */
    static boolean deplacable(final String type, final int niveau, final int maximum)
    {
        return fixe(type, niveau, maximum) == null;
    }

    /** Pourquoi ce bâtiment ne se prend pas, dans les mots du serveur, ou null. */
    @Nullable
    static String fixe(final String type, final int niveau, final int maximum)
    {
        return type.equals("townhall") ? "L'hôtel de ville ne se déplace pas."
                 : niveau == 0 && maximum > 0 ? "Ce bâtiment n'est pas encore construit." : null;
    }

    @Nullable
    private static String fixe(final IBuildingView batiment)
    {
        final String raison = fixe(type(batiment), batiment.getBuildingLevel(), batiment.getBuildingMaxLevel());
        return raison != null && type(batiment).equals("townhall") || !enChantier(batiment) ? raison : "Ce bâtiment est en chantier.";
    }

    static Bouton bouton(final String type, final int niveau, final int maximum, final boolean charge)
    {
        return !deplacable(type, niveau, maximum) ? Bouton.ABSENT : charge ? Bouton.ACTIF : Bouton.TROP_LOIN;
    }

    public static Bouton bouton(final IBuildingView batiment)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        return bouton(batiment, ou -> level != null && level.getBlockEntity(ou) instanceof AbstractTileEntityColonyBuilding);
    }

    static Bouton bouton(final IBuildingView batiment, final Predicate<BlockPos> charge)
    {
        final IBuildingView racine = racine(batiment);
        // La fiche d'un bâtiment en chantier n'a pas ce bouton ; celle de son annexe ne sait rien du chantier
        return racine != batiment && enChantier(racine) ? Bouton.ABSENT
                 : bouton(type(racine), racine.getBuildingLevel(), racine.getBuildingMaxLevel(), charge.test(racine.getPosition()));
    }

    /** Ce qu'on déplace en prenant ce bâtiment : lui-même, ou celui dont il est l'annexe et qui part d'un bloc avec elle. */
    static IBuildingView racine(final IBuildingView batiment)
    {
        final IBuildingView parent = parent(batiment.getColony(), batiment);
        return parent == null ? batiment : parent;
    }

    private static boolean enChantier(final IBuildingView batiment)
    {
        return batiment.isBuilding() || batiment.isRepairing() || batiment.isDeconstructing();
    }

    /**
     * L'ancre qui met le milieu du bâtiment sur la colonne ({@code x}, {@code z}). Le milieu est la donnée gardée d'un quart de tour
     * à l'autre : repartir de l'ancre ferait dériver d'un bloc un bâtiment de largeur paire.
     */
    static BlockPos ancrePour(final BlockPos ancienne, final BoundingBox emprise, final Rotation rotation, final int x, final int y, final int z)
    {
        final BoundingBox tournee = new Transformation(ancienne, ancienne, rotation, emprise).empriseArrivee();
        return new BlockPos(ancienne.getX() + x - milieu(tournee.minX(), tournee.maxX()), y, ancienne.getZ() + z - milieu(tournee.minZ(), tournee.maxZ()));
    }

    static int milieu(final int min, final int max)
    {
        return Math.floorDiv(min + max, 2);
    }

    // --- L'outil ---

    private static final Gestes GESTES = new Gestes();
    private static boolean actif;
    @Nullable
    private static Screen origine;
    @Nullable
    private static IBuildingView tenu;
    private static String type = "";
    private static String nom = "";
    @Nullable
    private static BoundingBox emprise;
    @Nullable
    private static CompletableFuture<Blueprint> lecture;
    @Nullable
    private static Blueprint plan;
    @Nullable
    private static String chemin;
    @Nullable
    private static BuildMode.Door porte;
    private static RotationMirror sensActuel = RotationMirror.NONE;
    private static int hauteurAncre = 1;
    /** Le bloc de sol sous le milieu du bâtiment ; son Y est celui que la souris visait. */
    private static BlockPos vise = BlockPos.ZERO;
    /** Où était la souris à la prise : le bâtiment reste à sa place tant qu'elle n'a pas bougé. */
    @Nullable
    private static double[] sourisPrise;
    /** L'aperçu du sol est celui de cet endroit. */
    private static boolean solMontre;
    @Nullable
    private static IBuildingView survole;
    /** Ce qui empêche de prendre le bâtiment cliqué mains vides. */
    @Nullable
    private static String refusClic;

    private static List<PlacementCheck.Row> lignes = List.of();
    @Nullable
    private static Object lignesDe;
    private static long lignesA;
    @Nullable
    private static BoundingBox gene;

    private static long messageA;
    @Nullable
    private static String bandeau;
    private static long bandeauA;

    /** La demande partie, gardée si la vue se ferme avant la réponse : le bandeau s'affiche alors dans le jeu. */
    private record EnVol(DeplacementDemandePayload demande, String bandeau)
    {
    }

    @Nullable
    private static EnVol enVol;
    private static final Consumer<DeplacementDemandePayload> SERVEUR = demande -> PacketDistributor.sendToServer(demande);
    private static Consumer<DeplacementDemandePayload> envoi = SERVEUR;

    private DeplacementMode()
    {
    }

    @SubscribeEvent
    public static void onSetup(final FMLClientSetupEvent event)
    {
        Net.onClient(DeplacementReponsePayload.TYPE, DeplacementMode::recevoir);
    }

    /** UiShot : ces réponses à la place de celles du serveur ; null pour revenir au serveur. */
    public static void simuler(@Nullable final Consumer<DeplacementDemandePayload> serveur)
    {
        envoi = serveur == null ? SERVEUR : serveur;
    }

    /** UiShot : la porte du fantôme, là où partent les chevrons, ou null. */
    @Nullable
    public static Vec3 entreePourUiShot()
    {
        return FaceAvant.pied();
    }

    /** Du catalogue : la vue s'ouvre mains vides, le survol montre ce qui se déplace. */
    public static void ouvrir()
    {
        activer();
        Minecraft.getInstance().setScreen(new BuildModeScreen());
    }

    private static void activer()
    {
        BuildMode.beginDeplacer();
        actif = true;
    }

    /**
     * Prend ce bâtiment, ou celui dont il est l'annexe. La vue s'ouvre au besoin, sur lui.
     *
     * @param ecranDOrigine la fiche d'où l'on vient, rendue si le joueur annule ; null depuis la vue
     */
    public static void prendre(final IBuildingView choisi, @Nullable final Screen ecranDOrigine)
    {
        final IBuildingView batiment = racine(choisi);
        final Minecraft minecraft = Minecraft.getInstance();
        final BoundingBox place = minecraft.level == null ? null : empriseDe(minecraft.level, batiment);
        if (place == null)
        {
            return;
        }
        activer();
        refusClic = null;
        origine = ecranDOrigine;
        tenu = batiment;
        type = type(batiment);
        nom = nomAffiche(batiment);
        emprise = place;
        sensActuel = batiment.getRotationMirror();
        vise = new BlockPos(milieu(place.minX(), place.maxX()), batiment.getPosition().getY() - 1, milieu(place.minZ(), place.maxZ()));
        GESTES.prendre(batiment.getColony().getID(), batiment.getPosition(), ecranDOrigine != null);
        charger(minecraft.level, batiment);
        sourisPrise = null;
        if (ecranDOrigine != null)
        {
            BuildMode.rejoindre(batiment.getPosition());
        }
        if (!(minecraft.screen instanceof BuildModeScreen))
        {
            minecraft.setScreen(new BuildModeScreen());
        }
    }

    private static void charger(final ClientLevel level, final IBuildingView batiment)
    {
        if (batiment.getBuildingMaxLevel() == 0 || batiment.getStructurePack() == null || batiment.getStructurePath() == null || batiment.getStructurePath().isEmpty())
        {
            // Une hutte d'un bloc n'a pas de plan : le fantôme est le bloc lui-même, déjà tourné comme dans le monde
            final Blueprint bloc = new Blueprint((short) 1, (short) 1, (short) 1, level.registryAccess());
            bloc.addBlockState(BlockPos.ZERO, level.getBlockState(batiment.getPosition()));
            bloc.setCachePrimaryOffset(BlockPos.ZERO);
            sensActuel = RotationMirror.NONE;
            montrer(bloc);
            return;
        }
        final String niveau = PlacementOverlap.cheminNiveau(batiment.getStructurePath(), batiment.getBuildingLevel());
        chemin = niveau == null ? batiment.getStructurePath() : niveau;
        lecture = StructurePacks.getBlueprintFuture(batiment.getStructurePack(), chemin, true, level.registryAccess()).exceptionally(e -> null);
    }

    private static void montrer(final Blueprint blueprint)
    {
        plan = blueprint;
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(CLE);
        data.setBlueprint(blueprint);
        data.setRotationMirror(sensActuel);
        data.setRenderBlocksNice(true);
        data.setSolidSubstitutionOverride(Blocks.GRASS_BLOCK.defaultBlockState());
    }

    /** La vue change d'outil ou se ferme. */
    static void reset()
    {
        actif = false;
        poser();
        survole = null;
        bandeau = null;
        refusClic = null;
    }

    /** Les mains vides : plus rien de ce qu'on tenait. */
    private static void poser()
    {
        GESTES.lacher();
        origine = null;
        tenu = null;
        emprise = null;
        lecture = null;
        plan = null;
        chemin = null;
        porte = null;
        hauteurAncre = 1;
        lignes = List.of();
        lignesDe = null;
        gene = null;
        RenderingCache.removeBlueprint(CLE);
        SolApercu.partant(null, null, 0);
        if (solMontre)
        {
            SolApercu.vider();
            solMontre = false;
        }
    }

    static boolean actif()
    {
        return actif;
    }

    static boolean enMain()
    {
        return GESTES.phase != Gestes.Phase.MAINS_VIDES;
    }

    static boolean attend()
    {
        return GESTES.phase == Gestes.Phase.ATTENTE;
    }

    static boolean pose()
    {
        return GESTES.pose;
    }

    static boolean surPlace()
    {
        return GESTES.surPlace();
    }

    /** Le bouton de validation, ou ce qui lui manque pour servir. */
    static String libelleValider()
    {
        if (GESTES.phase == Gestes.Phase.ATTENTE)
        {
            return "Déplacement…";
        }
        return GESTES.phase != Gestes.Phase.EN_MAIN || validable() ? "Déplacer ici" : !GESTES.pose ? "Clique où le poser" : GESTES.surPlace() ? "Déjà ici" : "Déplacer ici";
    }

    /** « Déplacer ici » peut partir : posé ailleurs, sans refus connu, et rien en route. */
    static boolean validable()
    {
        return GESTES.phase == Gestes.Phase.EN_MAIN && GESTES.pose && !GESTES.surPlace() && lecture == null && PlacementCheck.refus(lignes) == null;
    }

    static boolean averti()
    {
        return enMain() && GESTES.averti;
    }

    static String nom()
    {
        return nom;
    }

    /** « Niveau 2 », ou null pour une hutte sans niveau. */
    @Nullable
    static String niveau()
    {
        return tenu == null || tenu.getBuildingMaxLevel() == 0 ? null : "Niveau " + tenu.getBuildingLevel();
    }

    /** Le bâtiment que la vue doit montrer en s'ouvrant, ou null. */
    @Nullable
    static BlockPos depart()
    {
        return actif ? GESTES.batiment : null;
    }

    @Nullable
    static String message()
    {
        final String texte = refusClic != null ? refusClic : GESTES.message;
        return texte != null && Util.getMillis() - messageA < MESSAGE_MS ? texte : null;
    }

    @Nullable
    static String bandeau()
    {
        return bandeau != null && Util.getMillis() - bandeauA < BANDEAU_MS ? bandeau : null;
    }

    // --- Survol et prise ---

    private static boolean mainsLibres()
    {
        return actif ? !enMain() : BuildMode.mainsVides();
    }

    /**
     * Une fois par image, la souris en fractions de l'écran : le bâtiment sous elle mains vides, sinon l'endroit visé.
     *
     * @param ailleurs la souris est sur un panneau, ou tourne la vue
     */
    static void souris(final double fx, final double fy, final boolean ailleurs)
    {
        if (!mainsLibres())
        {
            survole = null;
            if (!actif || ailleurs || GESTES.phase != Gestes.Phase.EN_MAIN || GESTES.pose)
            {
                return;
            }
            if (sourisPrise == null)
            {
                sourisPrise = new double[] {fx, fy};
            }
            if (Math.abs(fx - sourisPrise[0]) + Math.abs(fy - sourisPrise[1]) < 0.01)
            {
                return;
            }
            sourisPrise = new double[] {-9, -9};
            final BlockHitResult hit = AerialCamera.pick(fx, fy);
            if (hit != null)
            {
                vise = hit.getBlockPos();
            }
            return;
        }
        final BlockHitResult hit = ailleurs ? null : AerialCamera.pick(fx, fy);
        final IBuildingView dessous = hit == null ? null : sous(hit.getBlockPos());
        survole = dessous == null || fixe(dessous) != null ? null : dessous;
    }

    @Nullable
    static IBuildingView survole()
    {
        return mainsLibres() ? survole : null;
    }

    /** Le bâtiment dont le terrain contient ce bloc ; une annexe mène à celui qui l'a posée et l'emmène. */
    @Nullable
    private static IBuildingView sous(final BlockPos bloc)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        final IColonyView ville = level == null ? null : IColonyManager.getInstance().getClosestColonyView(level, bloc);
        if (ville == null)
        {
            return null;
        }
        for (final IBuildingView batiment : ville.getBuildings())
        {
            final BoundingBox place = batiment.getBuildingType() == null || parent(ville, batiment) != null ? null : empriseDe(level, batiment);
            if (place != null && place.intersects(bloc.getX(), bloc.getZ(), bloc.getX(), bloc.getZ()))
            {
                return batiment;
            }
        }
        return null;
    }

    @Nullable
    private static IBuildingView parent(final IColonyView ville, final IBuildingView batiment)
    {
        final BlockPos ou = batiment.getParent();
        final IBuildingView parent = ou == null || ou.equals(BlockPos.ZERO) ? null : ville.getBuilding(ou);
        return parent == null || parent.getBuildingType() == null ? null : parent;
    }

    /** L'emprise du bâtiment dans le monde, ou null si le client n'a pas son bloc. */
    @Nullable
    private static BoundingBox empriseDe(final ClientLevel level, final IBuildingView batiment)
    {
        final BlockPos ici = batiment.getPosition();
        if (!(level.getBlockEntity(ici) instanceof AbstractTileEntityColonyBuilding hutte))
        {
            return null;
        }
        final var coins = hutte.getSchematicCorners();
        return batiment.getBuildingMaxLevel() == 0 || coins == null || coins.getA() == null || coins.getB() == null ? new BoundingBox(ici)
                 : PlacementCheck.footprint(ici, coins.getA(), coins.getB());
    }

    private static String type(final IBuildingView batiment)
    {
        return batiment.getBuildingType().getRegistryName().getPath();
    }

    private static String nomDuType(final IBuildingView batiment)
    {
        return CatalogueIndex.buildingName(type(batiment), Component.translatable(batiment.getBuildingDisplayName()).getString());
    }

    static String nomAffiche(final IBuildingView batiment)
    {
        final String donne = batiment.getCustomName();
        return donne == null || donne.isEmpty() ? nomDuType(batiment) : donne;
    }

    // --- Gestes du joueur ---

    /** @return si le clic était pour l'outil */
    static boolean clic(final double fx, final double fy)
    {
        if (mainsLibres())
        {
            souris(fx, fy, false);
            if (survole != null)
            {
                prendre(survole, null);
                return true;
            }
            final BlockHitResult hit = actif ? AerialCamera.pick(fx, fy) : null;
            final IBuildingView dessous = hit == null ? null : sous(hit.getBlockPos());
            refusClic = dessous == null ? null : fixe(dessous);
            if (refusClic != null)
            {
                messageA = Util.getMillis();
                bandeau = null;
            }
            return actif;
        }
        if (!actif)
        {
            return false;
        }
        if (GESTES.phase != Gestes.Phase.EN_MAIN)
        {
            return true;
        }
        final Vec3[] rayon = AerialCamera.ray(fx, fy);
        final BoundingBox ici = arrivee();
        if (GESTES.pose && ici != null && rayon != null && AABB.of(ici).clip(rayon[0], rayon[1]).isPresent())
        {
            // Comme à la pose d'un bâtiment neuf : un clic dessus le remet sous la souris
            GESTES.pose = false;
            return true;
        }
        // Ailleurs, il y va : un clic sans effet passait pour un blocage (contre-visite, 302-307)
        final BlockHitResult hit = AerialCamera.pick(fx, fy);
        if (hit != null)
        {
            vise = hit.getBlockPos();
            GESTES.pose = true;
            placer();
        }
        return true;
    }

    static void tourner()
    {
        if (GESTES.phase == Gestes.Phase.EN_MAIN)
        {
            viser(GESTES.rotation.getRotated(Rotation.CLOCKWISE_90));
        }
    }

    static void decaler(final int dx, final int dz)
    {
        if (GESTES.phase == Gestes.Phase.EN_MAIN && GESTES.pose)
        {
            vise = vise.offset(dx, 0, dz);
            placer();
        }
    }

    static void valider()
    {
        if (GESTES.phase != Gestes.Phase.EN_MAIN || lecture != null)
        {
            return;
        }
        placer();
        lignesDe = null;
        if (PlacementCheck.refus(checks()) != null)
        {
            return;
        }
        final DeplacementDemandePayload demande = GESTES.valider(Util.getMillis());
        if (demande != null && tenu != null)
        {
            enVol = new EnVol(demande, GenreBatiment.bandeau(type, nomDuType(tenu)));
            envoi.accept(demande);
        }
    }

    /**
     * Échap, « Annuler », clic droit.
     *
     * @return false si la vue doit se fermer
     */
    static boolean annuler()
    {
        final Screen fiche = origine;
        switch (GESTES.annuler())
        {
            case QUITTER ->
            {
                return false;
            }
            case FICHE ->
            {
                BuildMode.end();
                Minecraft.getInstance().setScreen(fiche);
            }
            case LACHE -> poser();
            default ->
            {
            }
        }
        return true;
    }

    public static void recevoir(final DeplacementReponsePayload reponse)
    {
        final EnVol parti = enVol != null && enVol.demande().equals(reponse.demande()) ? enVol : null;
        if (parti != null)
        {
            enVol = null;
        }
        switch (GESTES.repondre(reponse))
        {
            case DEPLACE ->
            {
                poser();
                bandeau = parti == null ? null : parti.bandeau();
                bandeauA = Util.getMillis();
            }
            case REFUSE ->
            {
                refusClic = null;
                messageA = Util.getMillis();
            }
            case AVERTI ->
            {
            }
            default ->
            {
                if (parti != null)
                {
                    // La vue s'est fermée avant la réponse
                    BandeauPayload.deliver(reponse.accord() ? new BandeauPayload(parti.bandeau(), "", false)
                                             : new BandeauPayload("Pas déplacé", reponse.avertir() ? "Il y a des blocs à toi à l'intérieur." : reponse.message().getString(), false));
                }
            }
        }
        lignesDe = null;
    }

    // --- L'endroit ---

    @Nullable
    private static BoundingBox arrivee()
    {
        return emprise == null || GESTES.batiment == null || GESTES.ancre == null ? null
                 : new Transformation(GESTES.batiment, GESTES.ancre, GESTES.rotation, emprise).empriseArrivee();
    }

    private static void placer()
    {
        viser(GESTES.rotation);
    }

    /** L'ancre du bâtiment dont le milieu est visé, à la hauteur que le sol demande. */
    private static void viser(final Rotation rotation)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || emprise == null || GESTES.batiment == null)
        {
            return;
        }
        final BlockPos avant = GESTES.batiment;
        final BlockPos ici = ancrePour(avant, emprise, rotation, vise.getX(), avant.getY(), vise.getZ());
        if (ici.equals(avant) && rotation == Rotation.NONE)
        {
            GESTES.viser(avant, rotation);
            return;
        }
        final BoundingBox boite = new Transformation(avant, ici, rotation, emprise).empriseArrivee();
        SolApercu.partant(avant, emprise, avant.getY() - hauteurAncre);
        // Au-dessus de l'ancien bâtiment la souris vise son toit : son sol à lui
        final int visee = PlacementOverlap.memesColonnes(boite, emprise) ? avant.getY() - hauteurAncre : vise.getY();
        int sol = visee;
        if (plan != null && chemin != null && tenu != null && Config.TERRA_SOL_AUTO.get())
        {
            final BlockPos ancre = ici.atY(visee + hauteurAncre);
            final int conseillee = SolApercu.hauteurConseillee(minecraft.level, new Transformation(avant, ancre, rotation, emprise).empriseArrivee(),
              new PlacementCheck.Plan(tenu.getStructurePack(), chemin, sensActuel.rotate(rotation)), ancre, type, 0, false);
            sol = conseillee == Sol.SANS_HAUTEUR ? visee : conseillee;
        }
        GESTES.viser(ici.atY(sol + hauteurAncre), rotation);
    }

    /** Une fois par image : le plan arrivé, l'endroit, le sol et ce qui part au serveur. */
    static void suivre()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final long maintenant = Util.getMillis();
        GESTES.expirer(maintenant);
        if (minecraft.level == null || !enMain() || tenu == null)
        {
            return;
        }
        if (!attend() && tenu.getColony().getBuilding(tenu.getPosition()) == null)
        {
            // Démoli ou déplacé par un autre pendant qu'on le tenait
            poser();
            return;
        }
        if (lecture != null && lecture.isDone())
        {
            final Blueprint lu = lecture.join();
            lecture = null;
            if (lu != null)
            {
                // Avant de le tourner : la porte et l'ancre se lisent sur le plan du fichier
                porte = BuildMode.doorOf(lu);
                hauteurAncre = AncreSol.decalage(lu);
                montrer(lu);
            }
        }
        if (!attend())
        {
            placer();
        }
        final BoundingBox boite = arrivee();
        if (plan != null && boite != null && GESTES.ancre != null)
        {
            final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(CLE);
            final RotationMirror sens = sensActuel.rotate(GESTES.rotation);
            if (data.getRotationMirror() != sens)
            {
                data.setRotationMirror(sens);
            }
            // Un bloc au-dessus de sa place : il est tenu, pas encore posé
            final BlockPos leve = GESTES.ancre.above();
            if (!leve.equals(data.getPos()))
            {
                data.setPos(leve);
            }
        }
        final boolean montre = plan != null && chemin != null && boite != null && Config.TERRA_SOL_AUTO.get() && !GESTES.surPlace();
        if (montre)
        {
            SolApercu.actualiser(minecraft.level, boite, new PlacementCheck.Plan(tenu.getStructurePack(), chemin, sensActuel.rotate(GESTES.rotation)), GESTES.ancre,
              hauteurAncre, type);
        }
        else if (solMontre)
        {
            SolApercu.vider();
        }
        solMontre = montre;
        if (PlacementCheck.refus(lignes) == null || GESTES.refusIci != null)
        {
            final DeplacementDemandePayload controle = GESTES.controler(maintenant);
            if (controle != null)
            {
                envoi.accept(controle);
            }
        }
    }

    /** Ce que le client peut dire de l'endroit, puis ce que le serveur en a dit. */
    static List<PlacementCheck.Row> checks()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final BoundingBox boite = arrivee();
        if (boite == null || minecraft.level == null || tenu == null || GESTES.surPlace())
        {
            lignes = List.of();
            lignesDe = null;
            gene = null;
            return lignes;
        }
        final Object de = List.of(boite, GESTES.rotation, String.valueOf(GESTES.refusIci), SolApercu.version());
        final long maintenant = Util.getMillis();
        if (!de.equals(lignesDe) || maintenant - lignesA > CONTROLE_MS)
        {
            lignesDe = de;
            lignesA = maintenant;
            if (!PlacementCheck.complet(false, () -> lignes = regles(minecraft.level, boite)))
            {
                lignesDe = null;
            }
        }
        return lignes;
    }

    private static List<PlacementCheck.Row> regles(final ClientLevel level, final BoundingBox boite)
    {
        final List<PlacementCheck.Row> rows = new ArrayList<>();
        final IColonyView ville = tenu.getColony();
        gene = null;
        if (!ville.isCoordInColony(level, GESTES.ancre) && level.hasChunk(GESTES.ancre.getX() >> 4, GESTES.ancre.getZ() >> 4))
        {
            rows.add(new PlacementCheck.Row(Ui.State.BAD, "Hors de ta ville"));
        }
        else if (!dedans(level, ville, boite))
        {
            rows.add(new PlacementCheck.Row(Ui.State.BAD, type.equals("barracks") ? PlacementCheck.CASERNE_DEBORDE : "Déborde de ta ville"));
        }
        final String touche = touche(level, ville, boite);
        if (touche != null)
        {
            rows.add(new PlacementCheck.Row(Ui.State.BAD, "Touche : " + touche));
        }
        final Sol.Plan sol = solMontre ? SolApercu.plan() : null;
        // Près de l'ancien bâtiment, un refus du sol peut ne venir que de lui, qui ne sera plus là
        if (sol != null && sol.refus() && !PlacementOverlap.voisin(emprise, boite))
        {
            rows.add(new PlacementCheck.Row(Ui.State.BAD, sol.raison()));
        }
        if (GESTES.refusIci != null)
        {
            rows.add(new PlacementCheck.Row(Ui.State.BAD, GESTES.refusIci));
        }
        return rows;
    }

    private static boolean dedans(final ClientLevel level, final IColonyView ville, final BoundingBox boite)
    {
        final List<int[]> points = new ArrayList<>(PlacementCheck.pointsServeur(boite.minX(), boite.maxX(), boite.minZ(), boite.maxZ()));
        if (type.equals("barracks"))
        {
            points.addAll(List.of(new int[] {boite.minX(), boite.minZ()}, new int[] {boite.maxX(), boite.minZ()}, new int[] {boite.minX(), boite.maxZ()},
              new int[] {boite.maxX(), boite.maxZ()}));
        }
        return points.stream().allMatch(p -> !level.hasChunk(p[0] >> 4, p[1] >> 4) || ville.isCoordInColony(level, new BlockPos(p[0], GESTES.ancre.getY(), p[1])));
    }

    /** Ce que le bâtiment toucherait, lui-même et ses annexes mis à part : ils partent avec lui. */
    @Nullable
    private static String touche(final ClientLevel level, final IColonyView ville, final BoundingBox boite)
    {
        final BoundingBox place = chemin == null ? boite
          : PlacementCheck.maxBox(level, boite, GESTES.ancre, new PlacementCheck.Plan(tenu.getStructurePack(), chemin, sensActuel.rotate(GESTES.rotation)));
        for (final PlacementCheck.Voisin voisin : PlacementCheck.voisins(level, ville, place, GESTES.batiment))
        {
            final IBuildingView batiment = voisin.building();
            if (GESTES.batiment.equals(batiment.getParent()) || !PlacementOverlap.memesColonnes(place, voisin.existing()))
            {
                continue;
            }
            final IBuildingView parent = parent(ville, batiment);
            gene = voisin.existing();
            return PlacementCheck.touche(nomDuType(parent == null ? batiment : parent),
              PlacementOverlap.memesColonnes(boite, voisin.current()), PlacementOverlap.memesColonnes(boite, voisin.existing()));
        }
        final var mur = ClientWalls.of(ville);
        return mur != null && WallTrace.touche(WallTrace.unflat(mur.points()), mur.closed(), place.minX(), place.minZ(), place.maxX(), place.maxZ()) ? "ta muraille" : null;
    }

    // --- Dans le monde ---

    /** Avant le fantôme : la fosse et ce qui le cacherait, comme pour un bâtiment neuf. */
    static void renderAvant(final RenderLevelStageEvent event)
    {
        final BoundingBox boite = arrivee();
        if (boite == null || !solMontre)
        {
            return;
        }
        if (nouveauSol())
        {
            SolApercu.dessinerFosse(event, GESTES.pose);
        }
        SolApercu.percer(event, boite, GESTES.ancre.getY() - hauteurAncre);
    }

    private static boolean nouveauSol()
    {
        final Sol.Plan sol = solMontre ? SolApercu.plan() : null;
        return sol != null && (sol.verdict() == Sol.Verdict.OK || sol.verdict() == Sol.Verdict.APLANIR);
    }

    static void render(final RenderLevelStageEvent event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final IBuildingView dessous = survole();
        final BoundingBox boite = arrivee();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f m = pose.last().pose();
        if (dessous != null)
        {
            surligner(level, pose, buffers, dessous);
        }
        else if (boite != null && emprise != null)
        {
            final int solAncien = GESTES.batiment.getY() - hauteurAncre;
            final int solNeuf = GESTES.ancre.getY() - hauteurAncre;
            // À travers les murs : l'ancien bâtiment est encore debout sur sa place
            final VertexConsumer travers = buffers.getBuffer(Travers.type());
            bord(travers, m, emprise, (x, z) -> solAncien + 1, ANCIEN, 0.95f, true);
            for (final BlockPos bloc : GESTES.blocs)
            {
                cube(travers, m, new AABB(bloc).inflate(0.02), AMBRE, 0.55f);
            }
            for (final BlockPos bloc : GESTES.genants)
            {
                cube(travers, m, new AABB(bloc).inflate(0.02), BuildMode.couleur(), 0.55f);
            }
            buffers.endBatch(Travers.type());
            final boolean plat = nouveauSol();
            final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
            // Soulevé avec le fantôme : la couche d'herbe d'un plan cachait un contour posé à ras du sol
            final int bas = solNeuf + 2;
            bord(out, m, boite, (x, z) -> plat || emprise.intersects(x, z, x, z) || !level.hasChunk(x >> 4, z >> 4) ? bas
              : Math.max(bas, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)), BuildMode.couleur(), GESTES.pose ? 0.9f : 0.6f, false);
            if (gene != null)
            {
                bord(out, m, gene, (x, z) -> level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), BuildMode.couleur(), 0.85f, false);
            }
            buffers.endBatch(RenderType.debugQuads());
        }
        pose.popPose();
        if (boite == null)
        {
            return;
        }
        if (nouveauSol())
        {
            SolApercu.dessiner(event, GESTES.pose);
        }
        facade(event, level, boite);
    }

    /** Le bâtiment sous la souris : tout son terrain, jusqu'à son toit. */
    private static void surligner(final ClientLevel level, final PoseStack pose, final MultiBufferSource.BufferSource buffers, final IBuildingView batiment)
    {
        final BoundingBox place = empriseDe(level, batiment);
        if (place == null)
        {
            return;
        }
        final int sol = batiment.getPosition().getY();
        final double toit = Math.max(sol + 1, Math.min(place.maxY() + 1, BuildingNames.roof(level, batiment.getPosition()).y));
        final AABB volume = new AABB(place.minX(), sol, place.minZ(), place.maxX() + 1, toit, place.maxZ() + 1).inflate(0.05);
        final Matrix4f m = pose.last().pose();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        cube(out, m, volume, JAUNE, 0.16f);
        bord(out, m, place, (x, z) -> sol, JAUNE, 0.95f, false);
        buffers.endBatch(RenderType.debugQuads());
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), volume, JAUNE[0], JAUNE[1], JAUNE[2], 1);
        buffers.endBatch(RenderType.lines());
    }

    private static void facade(final RenderLevelStageEvent event, final ClientLevel level, final BoundingBox boite)
    {
        if (porte == null || porte.side() == null || GESTES.ancre == null)
        {
            return;
        }
        final RotationMirror sens = sensActuel.rotate(GESTES.rotation);
        final Direction cote = DoorSide.rotate(porte.side(), sens);
        Integer colonne = null;
        if (!porte.milieu())
        {
            final BlockPos cellule = GESTES.ancre.offset(sens.applyToPos(porte.result().cell().subtract(porte.hut())));
            colonne = cote.getAxis() == Direction.Axis.Z ? cellule.getX() : cellule.getZ();
        }
        final int sol = GESTES.ancre.getY() - hauteurAncre;
        FaceAvant.dessiner(event, boite, cote, colonne, (x, z) -> emprise.intersects(x, z, x, z) ? sol : SolApercu.solFutur(level, x, z), GESTES.pose);
    }

    /** Le tour d'une emprise, posé sur la hauteur {@code y} de chaque colonne ; en tirets de deux blocs sur demande. */
    private static void bord(final VertexConsumer out, final Matrix4f m, final BoundingBox b, final IntBinaryOperator y, final float[] rgb, final float alpha,
      final boolean tirets)
    {
        for (int x = b.minX(); x <= b.maxX(); x++)
        {
            for (int z = b.minZ(); z <= b.maxZ(); z += x == b.minX() || x == b.maxX() ? 1 : Math.max(1, b.maxZ() - b.minZ()))
            {
                if (tirets && Math.floorMod(x + z, 4) >= 2)
                {
                    continue;
                }
                final float h = y.applyAsInt(x, z) + 0.08f;
                if (x == b.minX())
                {
                    BuildMode.flat(out, m, x, z, x + LISERE, z + 1, h, rgb, alpha);
                }
                if (x == b.maxX())
                {
                    BuildMode.flat(out, m, x + 1 - LISERE, z, x + 1, z + 1, h, rgb, alpha);
                }
                if (z == b.minZ())
                {
                    BuildMode.flat(out, m, x, z, x + 1, z + LISERE, h, rgb, alpha);
                }
                if (z == b.maxZ())
                {
                    BuildMode.flat(out, m, x, z + 1 - LISERE, x + 1, z + 1, h, rgb, alpha);
                }
            }
        }
    }

    private static void cube(final VertexConsumer out, final Matrix4f m, final AABB b, final float[] rgb, final float a)
    {
        final float x0 = (float) b.minX;
        final float y0 = (float) b.minY;
        final float z0 = (float) b.minZ;
        final float x1 = (float) b.maxX;
        final float y1 = (float) b.maxY;
        final float z1 = (float) b.maxZ;
        final float[][] coins = {
          {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
          {x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0},
          {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
          {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
          {x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0}};
        for (final float[] face : coins)
        {
            for (int i = 0; i < 12; i += 3)
            {
                out.addVertex(m, face[i], face[i + 1], face[i + 2]).setColor(rgb[0], rgb[1], rgb[2], a);
            }
        }
    }

    /** Des faces vues à travers les murs : les blocs du joueur sont sous un toit, l'ancienne place sous son bâtiment. */
    private static final class Travers extends RenderType
    {
        @Nullable
        private static RenderType type;

        private Travers()
        {
            super("", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 0, false, false,
              () -> {}, () -> {});
        }

        static RenderType type()
        {
            if (type == null)
            {
                type = create("interregne_deplacement_travers", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                  com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 1024, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
            }
            return type;
        }
    }
}
