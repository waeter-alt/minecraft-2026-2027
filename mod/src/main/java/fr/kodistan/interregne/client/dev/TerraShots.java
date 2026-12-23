package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.build.ClientTerra;
import fr.kodistan.interregne.client.build.TerraTool;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.terrain.Brosse;
import fr.kodistan.interregne.terrain.Faconnage;
import fr.kodistan.interregne.terrain.TerraEtatPayload;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * UiShot {@code terra} targets (chantier terraformation, T9): the ground prepared under a building, the terraforming tool, the
 * catalogue's unique buildings and the aerial view by night and rain. Every target makes what it needs: the slopes are built by
 * {@code fill} on free squares of the town's own territory, found by reading the ground (the superflat SandboxV2 has none), the
 * time and the weather are set by command, the game mode by the server.
 * <ul>
 * <li>{@code pose-plat}, {@code pose-pente} (1 block up every 3), {@code pose-mur} (2 every 3), {@code pose-raide} (2 every
 * block, up to 40), {@code pose-eau} (deep water under most of the house: refused, its columns in red): a house set down by
 * the player's own click, in survival with a rich treasury, on squares of 61 × 61 (a slope of 24 around the house fits);
 * {@code pose-survol-pente}, {@code -raide}: the mouse over it, nothing clicked; {@code pose-face-proche} and {@code -loin}
 * (camera at 15 and 100 blocks: the front), {@code pose-sans-porte} (the front of a plan without a door found, forced);</li>
 * <li>{@code catalogue-unique} (town hall level 2 and one Mine à couronnes: the mine at its quota), {@code catalogue-unique-bas}
 * (the list scrolled to its end), {@code catalogue-unique-fiche} (then the warehouse's card clicked), {@code terra-carte} and {@code terra-carte-survol} (the Aménagements page);</li>
 * <li>the brush (survival, it costs nothing), the mouse held over the middle of a square through the screen's own mouse
 * handlers: {@code terra-contour-plat}, {@code terra-pente}, {@code terra-foret} (oaks planted around), {@code terra-nuit}
 * (the slope at midnight): the outline before any click; {@code terra-aplanir} (a gesture done, the outline over its
 * result), {@code terra-aplanir-cible} (a gesture still held: the ring at the height aimed at), {@code terra-lisser} (on the
 * slope's eastern cliff), {@code terra-elever}, {@code terra-creuser} (left and right button held three seconds on the flat),
 * {@code terra-bloque} (half of the brush over deep water: red columns, and the red outline of a pass the server refused), {@code terra-shaders} (the slope by day under Solas, turned off after the capture);</li>
 * <li>{@code aerienne-jour}, {@code aerienne-nuit}, {@code aerienne-nuit-pluie}: the same framing over the town, at noon, at
 * midnight, at midnight under a thunderstorm; {@code temoin-nuit-pluie}: the same scene seen from the same place outside the
 * aerial view (spectator). These last ones go last: they leave rain behind, which takes five seconds to stop, and the witness
 * puts noon, clear weather, the day cycle and the player back.</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class TerraShots
{
    /**
     * Half the side of the squares the targets build on: a house and a slope of {@code Sol.MARGE_MAX} (24) columns around it fit
     * in 61 × 61. Narrower ({@link #COTES}) only when the town has no room for that many: the log says which.
     */
    private static int R = 30;
    private static final int[] COTES = {30, 24, 18};
    /** When the screen opens, once the server's blocks have reached the client. */
    private static final int OUVRIR = 15;
    private static final int POSER = 22;
    private static final int SOURIS = 30;

    private enum Profil
    {
        PLAT, PENTE, MUR, RAIDE, EAU
    }

    private record Etape(int tick, Runnable action)
    {
    }

    private static final List<Etape> ETAPES = new ArrayList<>();
    private static int ticks;
    /** Squares chosen for this session: plat, pente, mur, raide, eau. */
    private static final List<BlockPos> CARRES = new ArrayList<>();
    /** The town whose shaping journal the squares are cleared from. */
    private static int ville;
    @Nullable
    private static CatalogueIndex.Entry residence;
    @Nullable
    private static Boolean cycleAvant;
    @Nullable
    private static Vec3 placeAvant;

    private TerraShots()
    {
    }

    public static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        if (colony == null || colony.getTownHall() == null)
        {
            throw new IllegalStateException("terra : il faut une ville avec son hôtel de ville près du joueur (SandboxV2)");
        }
        ville = colony.getID();
        choisir(colony);
        // The pack's index is read in the background: asked now, it is there when the first house is placed
        chargerResidence();
        final Predicate<Screen> pose = s -> s instanceof BuildModeScreen;
        final Predicate<Screen> catalogue = s -> s instanceof CatalogueScreen;

        targets.add(new UiScenarios.Target("pose-pente", 110, () -> pose(Profil.PENTE, false), pose));
        targets.add(new UiScenarios.Target("pose-mur", 110, () -> pose(Profil.MUR, false), pose));
        targets.add(new UiScenarios.Target("pose-plat", 110, () -> pose(Profil.PLAT, false), pose));
        // 2 up every block: refused in v1, now set down with a long slope
        targets.add(new UiScenarios.Target("pose-raide", 110, () -> pose(Profil.RAIDE, false), pose));
        // The mouse over the spot, nothing clicked: what the dock says before the click
        targets.add(new UiScenarios.Target("pose-survol-pente", 110, () -> pose(Profil.PENTE, false, true), pose));
        targets.add(new UiScenarios.Target("pose-survol-raide", 110, () -> pose(Profil.RAIDE, false, true), pose));
        // The front (band, chevrons, « Entrée ») close up and from afar on the slope; the same for a plan without a door found
        targets.add(new UiScenarios.Target("pose-face-proche", 110, () -> pose(Profil.PENTE, false, false, 15, null), pose));
        targets.add(new UiScenarios.Target("pose-face-loin", 110, () -> pose(Profil.PENTE, false, false, 100, null), pose));
        targets.add(new UiScenarios.Target("pose-sans-porte", 110, () -> pose(Profil.PENTE, false, false, 34, "sansporte"), pose));
        if (CARRES.size() > Profil.EAU.ordinal())
        {
            // Deep water under most of the house: the refusal that stays, its columns in red
            targets.add(new UiScenarios.Target("pose-eau", 110, () -> pose(Profil.EAU, false), pose));
        }

        targets.add(new UiScenarios.Target("catalogue-unique", 60, () -> uniques(false, false), catalogue));
        targets.add(new UiScenarios.Target("catalogue-unique-bas", 60, () -> uniques(true, false), catalogue));
        targets.add(new UiScenarios.Target("catalogue-unique-fiche", 60, () -> uniques(true, true), catalogue));
        targets.add(new UiScenarios.Target("terra-carte", 60, () -> amenagements(false), catalogue));
        targets.add(new UiScenarios.Target("terra-carte-survol", 60, () -> amenagements(true), catalogue));

        // The brush: nothing clicked (outline only), a gesture done, a gesture still held
        targets.add(new UiScenarios.Target("terra-contour-plat", 60, () -> outil(scene(Profil.PLAT, Brosse.Mode.APLANIR, 9)), pose));
        targets.add(new UiScenarios.Target("terra-pente", 60, () -> outil(scene(Profil.PENTE, Brosse.Mode.APLANIR, 13)), pose));
        targets.add(new UiScenarios.Target("terra-foret", 60, () -> outil(scene(Profil.PLAT, Brosse.Mode.ELEVER, 13).avecForet()), pose));
        targets.add(new UiScenarios.Target("terra-aplanir", 110, () -> outil(scene(Profil.PENTE, Brosse.Mode.APLANIR, 11).geste(0, 50, 6)), pose));
        targets.add(new UiScenarios.Target("terra-aplanir-cible", 90, () -> outil(scene(Profil.PENTE, Brosse.Mode.APLANIR, 11).geste(0, -1, 6)), pose));
        targets.add(new UiScenarios.Target("terra-lisser", 110, () -> outil(scene(Profil.PENTE, Brosse.Mode.LISSER, 11).geste(0, 50, 0).surFalaise()), pose));
        targets.add(new UiScenarios.Target("terra-elever", 110, () -> outil(scene(Profil.PLAT, Brosse.Mode.ELEVER, 9).geste(0, 60, 0)), pose));
        targets.add(new UiScenarios.Target("terra-creuser", 110, () -> outil(scene(Profil.PLAT, Brosse.Mode.ELEVER, 9).geste(1, 60, 0)), pose));
        targets.add(new UiScenarios.Target("terra-bloque", 60, () -> outil(scene(Profil.EAU, Brosse.Mode.APLANIR, 13).auBord()), pose));
        // In the town hall's yard (its extent at the highest level, kept by the server): hatched red columns, red outline, held
        targets.add(new UiScenarios.Target("terra-cour", 60, () -> cour(Brosse.Mode.ELEVER), pose));
        targets.add(new UiScenarios.Target("terra-cour-aplanir", 60, () -> cour(Brosse.Mode.APLANIR), pose));
        targets.add(new UiScenarios.Target("terra-nuit", 60, () -> outil(scene(Profil.PENTE, Brosse.Mode.APLANIR, 13).deNuit()), pose));
        // The slope's outline under Solas: the shader compiles for a few seconds, and is turned off after each capture
        targets.add(new UiScenarios.Target("terra-shaders", 200, () -> sousShaders(scene(Profil.PENTE, Brosse.Mode.APLANIR, 13)), pose));

        // Rain takes 100 ticks to fade in or out on the client: the night ones go last, with time to settle
        targets.add(new UiScenarios.Target("aerienne-jour", 130, () -> aerienne(false, false), pose));
        targets.add(new UiScenarios.Target("aerienne-nuit", 130, () -> aerienne(true, false), pose));
        targets.add(new UiScenarios.Target("aerienne-nuit-pluie", 130, () -> aerienne(true, true), pose));
        targets.add(new UiScenarios.Target("temoin-nuit-pluie", 130, TerraShots::temoin, Objects::isNull));
    }

    // --- Squares ---

    /**
     * Free squares of the town's territory, nearest the town hall first: ground loaded, natural, dry, off the roads, far from
     * every building. The same ones run after run (a slope left by a previous run is natural ground too).
     */
    private static void choisir(final IColonyView colony)
    {
        for (final int cote : COTES)
        {
            R = cote;
            chercher(colony);
            if (CARRES.size() == Profil.values().length)
            {
                break;
            }
        }
        InterregneMod.LOGGER.info("[TerraShots] carrés de {} blocs de côté (plat, pente, mur, raide, eau) : {}", 2 * R + 1, CARRES);
        if (CARRES.size() < Profil.RAIDE.ordinal() + 1)
        {
            throw new IllegalStateException("terra : seulement " + CARRES.size() + " carrés libres de " + (2 * R + 1) + " blocs dans la ville");
        }
    }

    private static void chercher(final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        CARRES.clear();
        final BlockPos hall = colony.getTownHall().getPosition();
        final List<BlockPos> batiments = colony.getBuildings().stream().map(IBuildingView::getPosition).toList();
        final List<int[]> offsets = new ArrayList<>();
        for (int dx = -96; dx <= 96; dx += 6)
        {
            for (int dz = -96; dz <= 96; dz += 6)
            {
                offsets.add(new int[] {dx, dz});
            }
        }
        offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        for (final int[] o : offsets)
        {
            final int cx = hall.getX() + o[0];
            final int cz = hall.getZ() + o[1];
            if (batiments.stream().anyMatch(b -> Math.abs(b.getX() - cx) < R + 14 && Math.abs(b.getZ() - cz) < R + 14))
            {
                continue;
            }
            if (CARRES.stream().anyMatch(c -> Math.abs(c.getX() - cx) < 2 * R + 4 && Math.abs(c.getZ() - cz) < 2 * R + 4))
            {
                continue;
            }
            if (!libre(mc, colony, cx, cz))
            {
                continue;
            }
            CARRES.add(new BlockPos(cx, 0, cz));
            if (CARRES.size() == Profil.values().length)
            {
                break;
            }
        }
    }

    private static boolean libre(final Minecraft mc, final IColonyView colony, final int cx, final int cz)
    {
        for (final int[] c : new int[][] {{-R, -R}, {R, -R}, {-R, R}, {R, R}})
        {
            if (!colony.isCoordInColony(mc.level, new BlockPos(cx + c[0], 64, cz + c[1])))
            {
                return false;
            }
        }
        for (int x = -R; x <= R; x += 2)
        {
            for (int z = -R; z <= R; z += 2)
            {
                final Terrain.Probe probe = Terrain.probe(mc.level, cx + x, cz + z);
                if (!probe.loaded() || probe.blocked() || probe.water() || probe.road())
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static BlockPos carre(final Profil profil)
    {
        return CARRES.get(Math.min(profil.ordinal(), CARRES.size() - 1));
    }

    /** Height of the slope over the flat ground at this column ({@code i} from -R to R, rising eastwards). */
    private static int hauteur(final Profil profil, final int i)
    {
        final int k = i + R;
        return switch (profil)
        {
            case PENTE -> k / 3;
            case MUR -> 2 * k / 3;
            case RAIDE -> Math.min(2 * k, 40);
            case PLAT, EAU -> 0;
        };
    }

    /**
     * On the server: the square cleared to its flat ground, then the slope of this profile built over it, grass on top. The
     * flat ground is the lowest top of the square (the foot of a slope left by a previous run), read before the brush of
     * earlier runs (the shaping journal's ground); the journal is then cleared there. Without that, each run's dig sank the flat
     * square a little more while the journal kept the first ground, until the brush's limit stopped {@code terra-creuser}.
     */
    private static void preparer(final Profil profil)
    {
        final Minecraft mc = Minecraft.getInstance();
        final MinecraftServer server = mc.getSingleplayerServer();
        final BlockPos c = carre(profil);
        server.execute(() -> {
            final ServerLevel level = server.overworld();
            final Faconnage journal = Faconnage.get(level);
            int sol = Integer.MAX_VALUE;
            for (int x = -R; x <= R; x++)
            {
                for (int z = -R; z <= R; z++)
                {
                    final int haut = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX() + x, c.getZ() + z) - 1;
                    sol = Math.min(sol, journal.origine(ville, c.getX() + x, c.getZ() + z, haut));
                    journal.effacer(ville, c.getX() + x, c.getZ() + z);
                }
            }
            final int z0 = c.getZ() - R;
            final int z1 = c.getZ() + R;
            // Whoever stands there (a town's visitor, a slime) steps out south first: a fill would bury him
            commande(server, "execute as @e[type=!minecraft:player,x=" + (c.getX() - R) + ",y=" + (sol - 2) + ",z=" + z0 + ",dx=" + (2 * R) + ",dy=60,dz="
              + (2 * R) + "] run tp @s ~ " + (sol + 1) + " " + (z1 + 4));
            for (int i = -R; i <= R; i++)
            {
                final int x = c.getX() + i;
                final int h = hauteur(profil, i);
                commande(server, "fill " + x + " " + (sol + 1) + " " + z0 + " " + x + " " + (sol + 48) + " " + z1 + " minecraft:air");
                // Holes dug below the journal's ground by earlier runs filled back
                commande(server, "fill " + x + " " + (sol - Brosse.LIMITE) + " " + z0 + " " + x + " " + (sol - 1) + " " + z1 + " minecraft:dirt");
                commande(server, "fill " + x + " " + sol + " " + z0 + " " + x + " " + sol + " " + z1 + " minecraft:grass_block");
                if (h >= 2)
                {
                    commande(server, "fill " + x + " " + (sol + 1) + " " + z0 + " " + x + " " + (sol + h - 1) + " " + z1 + " minecraft:dirt");
                }
                if (h >= 1)
                {
                    commande(server, "fill " + x + " " + (sol + h) + " " + z0 + " " + x + " " + (sol + h) + " " + z1 + " minecraft:grass_block");
                }
            }
            if (profil == Profil.EAU)
            {
                // A pond four blocks deep west of a line a quarter of the square east of the middle: deep water under most of any
                // house set down in the middle, which shallow water no longer is (it is filled)
                commande(server, "fill " + (c.getX() - R) + " " + (sol - 3) + " " + z0 + " " + (c.getX() + R / 4) + " " + sol + " " + z1 + " minecraft:water");
            }
        });
    }

    private static void commande(final MinecraftServer server, final String commande)
    {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), commande);
    }

    /** Noon and clear weather, or midnight (with a thunderstorm), the day cycle stopped. */
    private static void ciel(final boolean nuit, final boolean pluie)
    {
        final MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            if (cycleAvant == null)
            {
                cycleAvant = server.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
            }
            commande(server, "gamerule doDaylightCycle false");
            commande(server, "time set " + (nuit ? 18000 : 6000));
            commande(server, pluie ? "weather thunder 6000" : "weather clear 6000");
        });
    }

    /** Survival or creative, the player unhurt either way. */
    private static void mode(final boolean survie)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (survie)
        {
            UiScenarios.survival(mc);
            return;
        }
        final MinecraftServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                UiScenarios.remember(player);
                player.setGameMode(GameType.CREATIVE);
                player.getAbilities().invulnerable = true;
                player.onUpdateAbilities();
            }
        });
        mc.gameMode.setLocalMode(GameType.CREATIVE);
    }

    // --- Steps ---

    private static void programmer(final List<Etape> etapes)
    {
        ETAPES.clear();
        ETAPES.addAll(etapes);
        ticks = 0;
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
        });
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (ETAPES.isEmpty())
        {
            return;
        }
        ticks++;
        for (final Etape etape : List.copyOf(ETAPES))
        {
            if (etape.tick() == ticks)
            {
                try
                {
                    etape.action().run();
                }
                catch (final Exception e)
                {
                    InterregneMod.LOGGER.error("[TerraShots] étape {} : {}", ticks, e.toString(), e);
                }
            }
        }
    }

    /** The house of the catalogue, read once; null until the pack's index is there. */
    private static void chargerResidence()
    {
        if (residence != null)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        StructurePacks.ensureSelectedPack();
        StylePacks.ensureOfferedSelection();
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).thenAcceptAsync(entries -> entries.stream()
          .filter(e -> "residence".equals(e.buildingId())).findFirst().ifPresent(e -> residence = e), mc);
    }

    /**
     * The top block of the client's ground at this column. MOTION_BLOCKING: the client only keeps the heightmaps the server sends
     * (the others start empty and read the bottom of the world where no block changed).
     */
    private static BlockPos solClient(final BlockPos c)
    {
        final Minecraft mc = Minecraft.getInstance();
        return new BlockPos(c.getX(), mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ()) - 1, c.getZ());
    }

    private static BlockHitResult viser(final BlockPos sol)
    {
        return new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
    }

    /** The camera over this block, from this side, at this distance and pitch. */
    private static void cadrer(final BlockPos focus, final float yaw, final double distance, final float pitch)
    {
        AerialCamera.start(focus, yaw, 200);
        AerialCamera.zoom(distance / AerialCamera.distance());
        AerialCamera.rotate(0, pitch - AerialCamera.pitch());
    }

    /** The mouse over this world point (GUI pixels), or off the screen when it is not in view. */
    private static void sourisSur(final BlockPos sol)
    {
        final Minecraft mc = Minecraft.getInstance();
        final double[] f = AerialCamera.ecran(Vec3.atCenterOf(sol).add(0, 0.5, 0));
        DevOverrides.hover = f == null ? new int[] {-1000, -1000}
          : new int[] {(int) (f[0] * mc.getWindow().getGuiScaledWidth()), (int) (f[1] * mc.getWindow().getGuiScaledHeight())};
    }

    private static void poserFantome(final BlockPos sol)
    {
        try
        {
            final Method setDown = BuildMode.class.getDeclaredMethod("setDown", BlockHitResult.class);
            setDown.setAccessible(true);
            setDown.invoke(null, viser(sol));
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("BuildMode.setDown introuvable", e);
        }
    }

    /** SolApercu's plan, package-private there: only read for the log. */
    @Nullable
    private static Object planLu()
    {
        try
        {
            final Method plan = fr.kodistan.interregne.client.build.SolApercu.class.getDeclaredMethod("plan");
            plan.setAccessible(true);
            return plan.invoke(null);
        }
        catch (final ReflectiveOperationException e)
        {
            return e.toString();
        }
    }

    // --- Targets ---

    /** A house set down by a click on the middle of the square, seen from the south-west, slope rising to the right. */
    private static void pose(final Profil profil, final boolean nuitDeja)
    {
        pose(profil, nuitDeja, false);
    }

    /** {@code survol}: the ghost follows the mouse held over the square's middle, never set down. */
    private static void pose(final Profil profil, final boolean nuitDeja, final boolean survol)
    {
        pose(profil, nuitDeja, survol, 46, null);
    }

    /**
     * @param distance the camera's distance
     * @param apercu   the preview's dev switch for this target ({@code interregne.apercu}, see SolApercu.dev), or null
     */
    private static void pose(final Profil profil, final boolean nuitDeja, final boolean survol, final double distance, @Nullable final String apercu)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (apercu != null)
        {
            System.setProperty("interregne.apercu", apercu);
        }
        chargerResidence();
        preparer(profil);
        if (!nuitDeja)
        {
            ciel(false, false);
        }
        mode(true);
        DevOverrides.treasury = 1_000_000L;
        final BlockPos c = carre(profil);
        final Runnable ouvrir = () -> {
            if (mc.screen instanceof BuildModeScreen)
            {
                return;
            }
            DevOverrides.treasury = 1_000_000L;
            if (residence == null || !BuildMode.begin(residence, 0))
            {
                InterregneMod.LOGGER.warn("[TerraShots] résidence pas encore lue dans le catalogue");
                return;
            }
            mc.setScreen(new BuildModeScreen("residence"));
            cadrer(solClient(c), 180, distance, 38);
        };
        // The catalogue's index may still be loading the first time: asked again until the screen is up, then the house set down
        final List<Etape> etapes = new ArrayList<>();
        for (int t = OUVRIR; t <= 75; t += 5)
        {
            etapes.add(new Etape(t, () -> {
                if (!(mc.screen instanceof BuildModeScreen))
                {
                    ouvrir.run();
                }
                else if (survol)
                {
                    sourisSur(solClient(c));
                }
                else if (!BuildMode.placed())
                {
                    poserFantome(solClient(c));
                }
            }));
        }
        etapes.add(new Etape(100, () -> InterregneMod.LOGGER.info("[TerraShots] {} : sol {}, fantôme posé {}, plan {}", profil, solClient(c),
          BuildMode.placed(), planLu())));
        programmer(etapes);
        if (apercu != null)
        {
            UiScenarios.apresCapture(() -> {
                ETAPES.clear();
                ticks = 0;
                System.clearProperty("interregne.apercu");
            });
        }
    }

    /**
     * What a brush target shows: the square, the mode, the size, and optionally a gesture (button, ticks held, -1 = still held
     * at the capture; {@code glisse}: columns the mouse slides eastwards while held).
     */
    private record Scene(Profil profil, Brosse.Mode mode, int diametre, int bouton, int tenir, int glisse, boolean foret, boolean nuit, boolean falaise,
                         boolean bord)
    {
        Scene geste(final int b, final int t, final int g)
        {
            return new Scene(profil, mode, diametre, b, t, g, foret, nuit, falaise, bord);
        }

        Scene avecForet()
        {
            return new Scene(profil, mode, diametre, bouton, tenir, glisse, true, nuit, falaise, bord);
        }

        Scene deNuit()
        {
            return new Scene(profil, mode, diametre, bouton, tenir, glisse, foret, true, falaise, bord);
        }

        Scene surFalaise()
        {
            return new Scene(profil, mode, diametre, bouton, tenir, glisse, foret, nuit, true, bord);
        }

        Scene auBord()
        {
            return new Scene(profil, mode, diametre, bouton, tenir, glisse, foret, nuit, falaise, true);
        }
    }

    private static Scene scene(final Profil profil, final Brosse.Mode mode, final int diametre)
    {
        return new Scene(profil, mode, diametre, -1, 0, 0, false, false, false, false);
    }

    /** When the mouse goes down on the ground in a brush target. */
    private static final int APPUI = 36;
    /**
     * {@code terra-bloque}: its capture comes 8 + 60 + 3 ticks after the target opens (UiShot), the red outline lasts 10 ticks
     * ({@code ClientTerra.BLOQUE_MS}): set 5 ticks before.
     */
    private static final int BLOQUE_A = 66;

    /**
     * The brush on a square, in survival: the tool opened from above, the mode and size set, the mouse over the middle (the
     * slope's eastern cliff for {@code falaise}, the pond's shore for {@code bord}), then the gesture played through the
     * screen's own mouse handlers, as a player's hand would.
     */
    private static void outil(final Scene scene)
    {
        final Minecraft mc = Minecraft.getInstance();
        preparer(scene.profil());
        if (scene.foret())
        {
            arbres(carre(scene.profil()));
        }
        ciel(scene.nuit(), false);
        mode(true);
        DevOverrides.treasury = 1_000_000L;
        final BlockPos c = carre(scene.profil());
        // The pond reaches a quarter of the square east of the middle: its shore there, deep water west of the brush's centre
        final BlockPos centre = scene.falaise() ? c.offset(R, 0, 0) : scene.bord() ? c.offset(R / 4, 0, 0) : c;
        final List<Etape> etapes = new ArrayList<>();
        etapes.add(new Etape(OUVRIR, () -> {
            BuildMode.openTerra();
            // The cliff is seen from the east, facing it; the rest from the south
            cadrer(solClient(centre), scene.falaise() ? 90 : 180, 30, 50);
        }));
        etapes.add(new Etape(POSER, () -> {
            TerraTool.setMode(scene.mode());
            TerraTool.setDiametre(scene.diametre());
        }));
        etapes.add(new Etape(SOURIS, () -> sourisSur(solClient(centre))));
        if (scene.bouton() >= 0)
        {
            etapes.add(new Etape(APPUI, () -> {
                final int[] at = DevOverrides.hover;
                if (mc.screen instanceof BuildModeScreen screen && at != null)
                {
                    screen.mouseClicked(at[0], at[1], scene.bouton());
                }
            }));
            for (int g = 1; g <= scene.glisse(); g++)
            {
                final int pas = g;
                etapes.add(new Etape(APPUI + 4 * g, () -> sourisSur(solClient(centre).offset(pas, 0, 0))));
            }
            if (scene.tenir() > 0)
            {
                etapes.add(new Etape(APPUI + scene.tenir(), () -> {
                    final int[] at = DevOverrides.hover;
                    if (mc.screen instanceof BuildModeScreen screen && at != null)
                    {
                        screen.mouseReleased(at[0], at[1], scene.bouton());
                    }
                }));
                // The outline back over the new ground, where the gesture began
                etapes.add(new Etape(APPUI + scene.tenir() + 2, () -> sourisSur(solClient(centre))));
            }
        }
        if (scene.bord())
        {
            // The red outline of a pass the server could not use lasts half a second: shown just before the capture
            etapes.add(new Etape(BLOQUE_A, () -> ClientTerra.put(new TerraEtatPayload(ClientTerra.annulables(), ClientTerra.retablissables(), true,
              false, 0))));
        }
        etapes.add(new Etape(APPUI + Math.max(0, scene.tenir()) + 10, () -> InterregneMod.LOGGER.info("[TerraShots] brosse {} {} {} : {}", scene.profil(),
          scene.mode(), scene.diametre(), TerraTool.resume())));
        programmer(etapes);
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
            TerraTool.relacher();
        });
    }

    /**
     * The brush held in the town hall's yard: the column of its max-level box (grown by one, as the rule) farthest from both
     * its present extent and the box's edge, the brush as wide as fits there. Said in the log: the boxes, the column, the
     * preview and whether the server called the pass blocked.
     */
    private static void cour(final Brosse.Mode mode)
    {
        final Minecraft mc = Minecraft.getInstance();
        final IColonyView colony = com.minecolonies.api.colony.IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
        final BlockPos hall = colony.getTownHall().getPosition();
        final List<net.minecraft.world.level.levelgen.structure.BoundingBox> boites = TerraTool.emprises(mc.level, colony, hall);
        int meilleur = Integer.MIN_VALUE;
        BlockPos centre = hall;
        net.minecraft.world.level.levelgen.structure.BoundingBox max = null;
        net.minecraft.world.level.levelgen.structure.BoundingBox actuelle = null;
        // The town hall first, then any building whose highest level reaches further than it stands now
        final List<IBuildingView> batiments = new ArrayList<>(colony.getBuildings());
        batiments.sort(Comparator.comparing(b -> !b.getPosition().equals(hall)));
        for (final IBuildingView batiment : batiments)
        {
            final BlockPos pos = batiment.getPosition();
            if (!(mc.level.getBlockEntity(pos) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut) || hut.getSchematicCorners() == null)
            {
                continue;
            }
            final var a = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(pos.offset(hut.getSchematicCorners().getA()),
              pos.offset(hut.getSchematicCorners().getB()));
            for (final var m : boites)
            {
                if (!(m.minX() <= pos.getX() && pos.getX() <= m.maxX() && m.minZ() <= pos.getZ() && pos.getZ() <= m.maxZ()))
                {
                    continue;
                }
                for (int x = m.minX() - 1; x <= m.maxX() + 1; x++)
                {
                    for (int z = m.minZ() - 1; z <= m.maxZ() + 1; z++)
                    {
                        final int bord = Math.min(Math.min(x - (m.minX() - 1), m.maxX() + 1 - x), Math.min(z - (m.minZ() - 1), m.maxZ() + 1 - z));
                        final int dehors = Math.max(Math.max(a.minX() - x, x - a.maxX()), Math.max(a.minZ() - z, z - a.maxZ()));
                        final int score = Math.min(bord, dehors - 1);
                        if (score > meilleur)
                        {
                            meilleur = score;
                            centre = new BlockPos(x, pos.getY(), z);
                            max = m;
                            actuelle = a;
                        }
                    }
                }
            }
            if (meilleur >= 1 && pos.equals(hall))
            {
                break;
            }
        }
        final int diametre = Math.max(3, Math.min(9, 2 * meilleur + 1));
        InterregneMod.LOGGER.info("[TerraShots] cour : emprise au niveau max {}, actuelle {}, colonne {} (marge {}), pinceau {}", max, actuelle, centre, meilleur,
          diametre);
        ciel(false, false);
        mode(true);
        DevOverrides.treasury = 1_000_000L;
        final BlockPos c = centre;
        final List<Etape> etapes = new ArrayList<>();
        etapes.add(new Etape(OUVRIR, () -> {
            BuildMode.openTerra();
            cadrer(solClient(c), 180, 30, 50);
        }));
        etapes.add(new Etape(POSER, () -> {
            TerraTool.setMode(mode);
            TerraTool.setDiametre(diametre);
        }));
        etapes.add(new Etape(SOURIS, () -> sourisSur(solClient(c))));
        etapes.add(new Etape(APPUI, () -> {
            final int[] at = DevOverrides.hover;
            if (mc.screen instanceof BuildModeScreen screen && at != null)
            {
                screen.mouseClicked(at[0], at[1], 0);
            }
        }));
        etapes.add(new Etape(BLOQUE_A, () -> InterregneMod.LOGGER.info("[TerraShots] cour {} : {} ; passe bloquée dite par le serveur : {}, gestes annulables : {}",
          mode, TerraTool.resume(), ClientTerra.bloque(), ClientTerra.annulables())));
        programmer(etapes);
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
            TerraTool.relacher();
        });
    }

    private static void sousShaders(final Scene scene)
    {
        BuildMode.shaders(true);
        outil(scene);
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
            TerraTool.relacher();
            BuildMode.shaders(false);
        });
    }

    /** Oaks around the middle of the square, by {@code /place feature}, on the server. */
    private static void arbres(final BlockPos c)
    {
        final MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        final int[][] places = {{-6, -4}, {5, -6}, {-3, 6}, {7, 4}, {0, -9}, {-9, 1}, {2, 2}};
        server.execute(() -> {
            final ServerLevel level = server.overworld();
            for (final int[] p : places)
            {
                final int x = c.getX() + p[0];
                final int z = c.getZ() + p[1];
                final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                commande(server, "place feature minecraft:oak " + x + " " + y + " " + z);
            }
        });
    }

    /**
     * The Fondamentaux page as a town hall level 2 with one Mine à couronnes sees it: the mine at its quota. {@code bas}: the
     * list scrolled to its end (where the buildings no longer placeable go); {@code fiche}: then the warehouse's card clicked.
     */
    private static void uniques(final boolean bas, final boolean fiche)
    {
        final Minecraft mc = Minecraft.getInstance();
        DevOverrides.townHallLevel = 2;
        DevOverrides.hutCount = 1;
        CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        if (mc.screen instanceof CatalogueScreen catalogue)
        {
            catalogue.categoryForUiShot(CatalogueIndex.Need.FUNDAMENTALS);
        }
        if (!bas)
        {
            UiScenarios.apresCapture(null);
            return;
        }
        programmer(List.of(new Etape(15, () -> {
            final Anchors.Rect r = Anchors.get(Anchors.CATALOGUE_LIST);
            if (r != null && mc.screen != null)
            {
                // One row a notch: enough notches for any list
                for (int i = 0; i < 20; i++)
                {
                    mc.screen.mouseScrolled(r.x() + r.width() / 2.0, r.y() + r.height() / 2.0, 0, -1);
                }
            }
        }), new Etape(25, () -> {
            if (!fiche)
            {
                return;
            }
            final Anchors.Rect r = Anchors.get(Anchors.card("warehouse"));
            if (r == null || r.hidden() != 0 || mc.screen == null)
            {
                InterregneMod.LOGGER.error("[TerraShots] carte de l'entrepôt absente ou cachée : {}", r);
                return;
            }
            SimulatedMouse.click(mc.screen, r.x() + r.width() / 2.0, r.y() + r.height() / 2.0);
            DevOverrides.hover = new int[] {-1000, -1000};
        })));
    }

    /** The Aménagements page, the town hall high enough to open it; the mouse over the Terraformation card if asked. */
    private static void amenagements(final boolean survol)
    {
        final Minecraft mc = Minecraft.getInstance();
        DevOverrides.townHallLevel = 5;
        CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.GROUNDS);
        if (mc.screen instanceof CatalogueScreen catalogue)
        {
            catalogue.categoryForUiShot(CatalogueIndex.Need.GROUNDS);
        }
        if (!survol)
        {
            UiScenarios.apresCapture(null);
            return;
        }
        programmer(List.of(new Etape(20, () -> {
            final Anchors.Rect r = Anchors.get(Anchors.CATALOGUE_TERRA);
            if (r == null)
            {
                InterregneMod.LOGGER.error("[TerraShots] ancre de la carte Terraformation absente");
                return;
            }
            DevOverrides.hover = new int[] {r.x() + r.width() / 2, r.y() + r.height() / 2};
        })));
    }

    /** Where the aerial targets look from: over the flat square, towards the town hall, far enough to see the town. */
    private static float yawVersVille()
    {
        final Minecraft mc = Minecraft.getInstance();
        final IColonyView colony = com.minecolonies.api.colony.IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
        final BlockPos c = carre(Profil.PLAT);
        if (colony == null || colony.getTownHall() == null)
        {
            return 180;
        }
        final BlockPos hall = colony.getTownHall().getPosition();
        final double dx = hall.getX() - c.getX();
        final double dz = hall.getZ() - c.getZ();
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static final double AERIEN_DISTANCE = 70;
    private static final float AERIEN_PITCH = 45;

    private static void aerienne(final boolean nuit, final boolean pluie)
    {
        final Minecraft mc = Minecraft.getInstance();
        chargerResidence();
        preparer(Profil.PLAT);
        ciel(nuit, pluie);
        mode(true);
        DevOverrides.treasury = 1_000_000L;
        final BlockPos c = carre(Profil.PLAT);
        programmer(List.of(
          new Etape(OUVRIR, () -> {
              DevOverrides.treasury = 1_000_000L;
              if (residence == null || !BuildMode.begin(residence, 0))
              {
                  return;
              }
              mc.setScreen(new BuildModeScreen("residence"));
              cadrer(solClient(c), yawVersVille(), AERIEN_DISTANCE, AERIEN_PITCH);
          }),
          new Etape(POSER, () -> poserFantome(solClient(c)))));
    }

    /**
     * Midnight under the storm, outside the aerial view: the player as a spectator where the aerial camera stood, looking the
     * same way. Afterwards: noon, clear weather, the day cycle as it was, the player back where he stood.
     */
    private static void temoin()
    {
        final Minecraft mc = Minecraft.getInstance();
        final MinecraftServer server = mc.getSingleplayerServer();
        ciel(true, true);
        if (placeAvant == null)
        {
            placeAvant = mc.player.position();
        }
        final BlockPos c = carre(Profil.PLAT);
        final float yaw = yawVersVille();
        programmer(List.of(new Etape(5, () -> {
            final BlockPos sol = solClient(c);
            final double p = Math.toRadians(AERIEN_PITCH);
            final double y = Math.toRadians(yaw);
            final double h = Math.cos(p) * AERIEN_DISTANCE;
            final Vec3 oeil = new Vec3(sol.getX() + 0.5 + Math.sin(y) * h, sol.getY() + Math.sin(p) * AERIEN_DISTANCE, sol.getZ() + 0.5 - Math.cos(y) * h);
            final UUID id = mc.player.getUUID();
            server.execute(() -> {
                final ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null)
                {
                    return;
                }
                UiScenarios.remember(player);
                player.setGameMode(GameType.SPECTATOR);
                // The eye is 1.62 over the feet
                player.teleportTo(server.overworld(), oeil.x, oeil.y - player.getEyeHeight(), oeil.z, yaw, AERIEN_PITCH);
            });
            mc.gameMode.setLocalMode(GameType.SPECTATOR);
        })));
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
            final Vec3 avant = placeAvant;
            final Boolean cycle = cycleAvant;
            final UUID id = mc.player.getUUID();
            server.execute(() -> {
                commande(server, "time set 6000");
                commande(server, "weather clear");
                if (cycle != null)
                {
                    commande(server, "gamerule doDaylightCycle " + cycle);
                }
                final ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null && avant != null)
                {
                    player.setGameMode(GameType.CREATIVE);
                    player.teleportTo(server.overworld(), avant.x, avant.y, avant.z, player.getYRot(), 0);
                }
            });
        });
    }
}
