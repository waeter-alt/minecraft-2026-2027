package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import javax.annotation.Nullable;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Scenario {@code rivale-sites}: founds the tutorial's rival town (tutorial.Rivale) on one real spot of each kind of ground
 * of a normal world, however bad, builds it as in play, then checks it ({@link RivaleControle}) and writes the camera poses for
 * RouteShot. In the world it leaves, {@code /rivale_tombe} brings down the town the player stands in.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RivaleSites implements ScenarioRunner.WithoutColony
{
    private static final int ETENDUE = 60;
    private static final int ECART = 260;
    private static final int[][] COTES = {{260, 150}, {-150, 260}, {-260, -150}, {150, -260}};
    /** Far enough for the towns' own ids never to meet these. */
    private static final int VILLE = 9000;

    private record Site(String nom, int x, int z, String terrain)
    {
    }

    private final List<String> lines = new ArrayList<>();
    private final List<String> poses = new ArrayList<>();
    private final List<Site> sites = new ArrayList<>();
    private int next = -1;
    @Nullable
    private RivaleData.Entree e;
    @Nullable
    private IColony ville;
    private long debut;
    private long pire;
    private long dernier;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        Rivale.auto = false;
        TerritoireLisse.forcer(true);
        final var server = level.getServer();
        for (final String command : List.of("gamerule doDaylightCycle false", "time set 6000", "gamerule doWeatherCycle false", "weather clear", "gamerule doMobSpawning false"))
        {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        }
        choisir(level);
        suivant(level);
        return List.of();
    }

    /** One spot of each kind, read from the generator alone: no chunk is made for the spots left out. */
    private void choisir(final ServerLevel level)
    {
        final var generateur = level.getChunkSource().getGenerator();
        final RandomState hasard = level.getChunkSource().randomState();
        final BlockPos o = level.getSharedSpawnPos();
        final Map<String, Site> pris = new LinkedHashMap<>();
        // sites=nom,x,z;... in the request: these spots rather than a search of a few minutes
        for (final String donne : ScenarioRunner.request().getProperty("sites", "").split(";"))
        {
            final String[] t = donne.split(",");
            if (t.length == 3)
            {
                pris.put(t[0], new Site(t[0], Integer.parseInt(t[1].trim()), Integer.parseInt(t[2].trim()), "choisi"));
            }
        }
        final boolean chercher = pris.isEmpty();
        Site plat = null;
        int moins = 999;
        for (int rayon = 1; chercher && rayon <= 18 && pris.size() < 6; rayon++)
        {
            for (int i = -rayon; i <= rayon; i++)
            {
                for (int j = -rayon; j <= rayon; j++)
                {
                    final int x = o.getX() + i * 130;
                    final int z = o.getZ() + j * 130;
                    if (Math.max(Math.abs(i), Math.abs(j)) != rayon || pris.values().stream().anyMatch(s -> Math.hypot(s.x - x, s.z - z) < ECART))
                    {
                        continue;
                    }
                    int min = 999;
                    int max = -999;
                    int eau = 0;
                    int bois = 0;
                    int n = 0;
                    int coeur = 0;
                    int bord = 0;
                    for (int dx = -ETENDUE; dx <= ETENDUE; dx += 20)
                    {
                        for (int dz = -ETENDUE; dz <= ETENDUE; dz += 20)
                        {
                            final int h = generateur.getBaseHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, hasard);
                            n++;
                            // The sea's surface is the ground read there: one slow read a column is enough
                            eau += h <= level.getSeaLevel() ? 1 : 0;
                            bois += level.getUncachedNoiseBiome(x + dx >> 2, h >> 2, z + dz >> 2).is(BiomeTags.IS_FOREST) ? 1 : 0;
                            min = Math.min(min, h);
                            max = Math.max(max, h);
                            coeur += Math.abs(dx) <= 20 && Math.abs(dz) <= 20 ? h : 0;
                            bord += Math.max(Math.abs(dx), Math.abs(dz)) == ETENDUE ? h : 0;
                        }
                    }
                    final int relief = max - min;
                    final double bosse = coeur / 9.0 - bord / 24.0;
                    final String nom = eau * 100 / n >= 15 && eau * 100 / n <= 45 ? "rive"
                      : eau > 0 ? null
                      : bois * 10 >= n * 6 && !pris.containsKey("foret") ? "foret"
                      : relief >= 35 ? "raide"
                      : bosse >= 7 ? "colline"
                      : relief >= 14 ? "pente"
                      : relief <= 13 ? "plat" : null;
                    if (eau == 0 && relief < moins)
                    {
                        moins = relief;
                        plat = new Site("plat", x, z, "dénivelé " + relief + ", eau 0 %, bois " + bois * 100 / n + " %");
                    }
                    if (nom != null && !pris.containsKey(nom))
                    {
                        pris.put(nom, new Site(nom, x, z, "dénivelé " + relief + ", eau " + eau * 100 / n + " %, bois " + bois * 100 / n + " %"));
                    }
                }
            }
        }
        final Site p = plat;
        if (p != null && pris.values().stream().allMatch(s -> Math.hypot(s.x - p.x, s.z - p.z) >= ECART))
        {
            pris.putIfAbsent("plat", p);
        }
        sites.addAll(pris.values());
        lines.add((sites.size() == 6 ? "PASS " : "ABSENT ") + sites.size() + " terrains trouvés sur 6 : " + pris.keySet());
    }

    private void suivant(final ServerLevel level)
    {
        e = null;
        while (++next < sites.size())
        {
            final Site s = sites.get(next);
            final BlockPos ou = Rivale.site(level, s.x, s.z);
            if (ou == null)
            {
                lines.add("FAIL " + s.nom + " : quelque chose est bâti en " + s.x + " " + s.z);
                continue;
            }
            final int id = VILLE + next;
            // Only its place and its name serve: the player's town stands 300 blocks away, on another side each time, as the
            // rival's town is laid out facing it
            final BlockPos joueur = ou.offset(COTES[next % 4][0], 0, COTES[next % 4][1]);
            ville = (IColony) Proxy.newProxyInstance(IColony.class.getClassLoader(), new Class<?>[] {IColony.class}, (p, m, a) -> switch (m.getName())
            {
                case "getID" -> id;
                case "getCenter" -> joueur;
                case "getName", "toString" -> "Essai " + s.nom;
                case "hashCode" -> id;
                case "equals" -> p == a[0];
                default -> throw new UnsupportedOperationException(m.getName());
            });
            e = RivaleData.get(level.getServer()).entree(id);
            if (Rivale.fonder(level, ville, e, ou))
            {
                debut = level.getGameTime();
                pire = 0;
                dernier = 0;
                forcer(level, true);
                return;
            }
            lines.add("FAIL " + s.nom + " : ville refusée en " + ou.toShortString());
        }
        done = true;
    }

    private void forcer(final ServerLevel level, final boolean oui)
    {
        for (int dx = -7; dx <= 7; dx++)
        {
            for (int dz = -7; dz <= 7; dz++)
            {
                level.setChunkForced((e.centre.getX() >> 4) + dx, (e.centre.getZ() >> 4) + dz, oui);
            }
        }
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        final long maintenant = System.nanoTime();
        pire = Math.max(pire, dernier == 0 ? 0 : maintenant - dernier);
        dernier = maintenant;
        if (done || e == null || tick % 20 != 0)
        {
            return;
        }
        final Site s = sites.get(next);
        final IColony rival = IColonyManager.getInstance().getColonyByWorld(e.rivale, level);
        final boolean fini = Rivale.batir(level, ville, rival, e);
        if (!fini && level.getGameTime() - debut < 6000)
        {
            return;
        }
        final List<String> defauts = RivaleControle.defauts(level, rival);
        if (!fini)
        {
            defauts.add("ville pas finie");
        }
        lines.add((defauts.isEmpty() ? "PASS " : "FAIL ") + s.nom + " (" + s.terrain + ") : " + rival.getName() + " en " + rival.getCenter().toShortString() + ", bâtie en "
                    + (level.getGameTime() - debut) / 20 + " s de jeu, plus long tick " + pire / 1_000_000 + " ms" + (defauts.isEmpty() ? "" : " ; " + String.join(" ; ", defauts)));
        for (final ControleBati.Mesure m : ControleBati.ville(level, rival))
        {
            lines.add("  mesure " + (m.sain() ? "SAIN " : "DÉFAUT ") + m.ligne());
        }
        cadrer(level, s.nom, rival);
        // An ordinary town in the world left behind: the driver would delete a rival whose player's town is gone
        RivaleData.get(level.getServer()).oublier(ville.getID());
        forcer(level, false);
        suivant(level);
    }

    /** Front (the gate's side), back, from the sky, then each building from its two sides. */
    private void cadrer(final ServerLevel level, final String nom, final IColony rival)
    {
        final BlockPos c = rival.getCenter();
        final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(rival);
        final int[] f = mur == null || mur.gates().isEmpty() ? new int[] {1, 0} : RivaleControle.cote(c, mur.gates().getFirst());
        pose(nom + "-1-devant", c.offset(f[0] * 92, 30, f[1] * 92), c);
        pose(nom + "-2-derriere", c.offset(-f[0] * 92, 30, -f[1] * 92), c);
        poses.add(String.format(Locale.ROOT, "gris-%s-3-ciel %.1f %.1f %.1f 0 89.9 6000", nom, c.getX() + 0.5, c.getY() + 95.0, c.getZ() + 0.5));
        pose(nom + "-4-cote", c.offset(f[1] * 90, 30, f[0] * 90), c);
        if (mur != null && !mur.gates().isEmpty())
        {
            final WallTrace.Point g = mur.gates().getFirst();
            pose(nom + "-5-porte", new BlockPos(g.x() + f[0] * 26, c.getY() + 5, g.z() + f[1] * 26), new BlockPos(g.x(), c.getY() + 3, g.z()));
        }
        int i = 6;
        for (final IBuilding b : rival.getBuildingManager().getBuildings().values())
        {
            final BlockPos m = milieu(b);
            pose(nom + "-" + i + "-" + b.getSchematicName() + "-a", m.offset(20, 9, 20), m);
            pose(nom + "-" + i++ + "-" + b.getSchematicName() + "-b", m.offset(-20, 9, -20), m);
        }
    }

    private static BlockPos milieu(final IBuilding b)
    {
        final BlockPos p = b.getCorners().getA();
        final BlockPos q = b.getCorners().getB();
        return new BlockPos((p.getX() + q.getX()) / 2, b.getPosition().getY() + 2, (p.getZ() + q.getZ()) / 2);
    }

    private void pose(final String nom, final BlockPos oeil, final BlockPos vise)
    {
        final double dx = vise.getX() - oeil.getX();
        final double dy = vise.getY() - oeil.getY();
        final double dz = vise.getZ() - oeil.getZ();
        poses.add(String.format(Locale.ROOT, "gris-%s %.1f %.1f %.1f %.1f %.1f 6000", nom, oeil.getX() + 0.5, oeil.getY() + 0.5, oeil.getZ() + 0.5,
          Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz)))));
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "terrain " + (next + 1) + "/" + sites.size();
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        try
        {
            Files.write(Path.of("scenario", "rivale-sites-shots.txt"), poses);
        }
        catch (final IOException ex)
        {
            lines.add("FAIL poses non écrites : " + ex);
        }
        lines.add((done ? "PASS " : "FAIL ") + next + "/" + sites.size() + " terrains passés");
        TerritoireLisse.forcer(false);
        Rivale.auto = true;
        level.getServer().saveEverything(true, true, true);
        return lines;
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("rivale_tombe").requires(source -> source.hasPermission(2)).executes(context -> {
            final ServerLevel level = context.getSource().getServer().overworld();
            final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(level, BlockPos.containing(context.getSource().getPosition()));
            if (ville == null)
            {
                return 0;
            }
            Rivale.raser(level, ville);
            return 1;
        }));
    }
}
