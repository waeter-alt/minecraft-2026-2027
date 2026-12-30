package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.settings.ISetting;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildings.modules.SettingsModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingFarmer;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.deplacement.CaptureBatiment;
import fr.kodistan.interregne.deplacement.Deplacement;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.dev.gametest.DeplacementDerouleTests.Banc;
import fr.kodistan.interregne.dev.gametest.DeplacementDerouleTests.Etat;
import fr.kodistan.interregne.mines.MinesData;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.Workshops;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.DepotDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Chaque type de bâtiment du registre, un par un : bâti, habité, réglé, rempli d'objets marqués, puis déplacé par le vrai
 * déroulé. Rien ne doit manquer, rien ne doit rester à l'ancienne place. Un type ajouté demain est testé d'office ; un type dont on
 * ne trouve pas le plan fait échouer le test.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeplacementTypesTests
{
    /** Par ordre de préférence ; un type absent des trois se cherche dans tous les autres styles. */
    private static final List<String> STYLES = List.of("Medieval Spruce", "Couronne Vacante", "Minecolonies Original");
    private static final int MAX_TICKS = 6000;

    record Plan(String pack, String chemin)
    {
    }

    private DeplacementTypesTests()
    {
    }

    /** Le plan de premier niveau de chaque type, trouvé par son nom de fichier, ou par la hutte qu'il contient pour les nôtres. */
    static Map<String, Plan> plans(final Banc banc)
    {
        final Map<String, Plan> plans = new HashMap<>();
        final List<String> packs = new ArrayList<>(STYLES);
        StructurePacks.getPackMetas().stream().map(p -> p.getName()).filter(p -> !packs.contains(p)).sorted().forEach(packs::add);
        for (final String pack : packs)
        {
            final Path racine = StructurePacks.getStructurePack(pack).getPath();
            try (Stream<Path> fichiers = Files.walk(racine))
            {
                for (final Path f : fichiers.filter(f -> f.toString().endsWith("1.blueprint")).sorted(Comparator.comparing(Path::toString)).toList())
                {
                    final String chemin = racine.relativize(f).toString().replace('\\', '/');
                    final String nom = f.getFileName().toString().replace("1.blueprint", "");
                    if (pack.equals("Couronne Vacante"))
                    {
                        final Block hutte = banc.plan(pack, chemin).getBlockState(banc.plan(pack, chemin).getPrimaryBlockOffset()).getBlock();
                        if (hutte instanceof com.minecolonies.api.blocks.AbstractBlockHut<?> h)
                        {
                            plans.putIfAbsent(h.getBuildingEntry().getRegistryName().getPath(), new Plan(pack, chemin));
                        }
                    }
                    else
                    {
                        plans.putIfAbsent(nom, new Plan(pack, chemin));
                    }
                }
            }
            catch (final IOException e)
            {
                throw new IllegalStateException(e);
            }
        }
        return plans;
    }

    @GameTest(template = "empty", batch = "depl_types", timeoutTicks = MAX_TICKS)
    public static void chaqueTypeDuRegistreSuitEnEntier(final GameTestHelper helper)
    {
        final List<BuildingEntry> types = IMinecoloniesAPI.getInstance().getBuildingRegistry().stream()
                                            .sorted(Comparator.comparing(e -> e.getRegistryName().toString())).toList();
        final List<String> bilan = new ArrayList<>();
        final List<String> rates = new ArrayList<>();
        final Map<String, Plan> plans = new HashMap<>();
        final long[] debut = new long[1];
        final Banc banc = new Banc(helper);
        banc.apres(0, () -> {
            debut[0] = System.currentTimeMillis();
            banc.ouvrir();
            plans.putAll(plans(banc));
        });
        for (int i = 0; i < types.size(); i++)
        {
            final BuildingEntry type = types.get(i);
            final int rang = i;
            banc.apres(1 + i, () -> {
                final String nom = type.getRegistryName().getPath();
                final long t0 = System.nanoTime();
                try
                {
                    final String fait = essayer(banc, type, nom, plans.get(nom), rang);
                    bilan.add(nom + " (" + fait + ", " + (System.nanoTime() - t0) / 1_000_000 + " ms)");
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("[deplacement types] {}", nom, e);
                    rates.add(nom + " : " + cause(e));
                }
                banc.nettoyer();
            });
        }
        banc.apres(1 + types.size(), () -> {
            InterregneMod.LOGGER.info("[deplacement types] {} types du registre, {} réussis, {} ratés, {} s : {}", types.size(), bilan.size(), rates.size(),
              (System.currentTimeMillis() - debut[0]) / 1000, String.join(" ; ", bilan));
            rates.forEach(r -> InterregneMod.LOGGER.error("[deplacement types] RATÉ {}", r));
            DeplacementDerouleTests.check(rates.isEmpty(), rates.size() + " types ratés : " + rates);
            DeplacementDerouleTests.check(bilan.size() == types.size() && types.size() > 50, "types essayés : " + bilan.size() + " sur " + types.size());
            banc.fermer();
            helper.succeed();
        });
    }

    private static String cause(final Throwable e)
    {
        return e.getCause() == null ? String.valueOf(e.getMessage()) : cause(e.getCause());
    }

    private static String essayer(final Banc banc, final BuildingEntry type, final String nom, final Plan plan, final int rang)
    {
        if (nom.equals("townhall"))
        {
            // Seule exception écrite : la fiche l'interdit
            final Deplacement.Resultat r = banc.demander(banc.ville.getBuildingManager().getTownHall(), banc.ville.getCenter().east(30), Rotation.NONE, true);
            DeplacementDerouleTests.check(r.raison().getString().equals("L'hôtel de ville ne se déplace pas."), "réponse : " + r.raison().getString());
            return "refusé, comme voulu";
        }
        final Block bloc = type.getBuildingBlock();
        final IBuilding b;
        if (nom.equals("barrackstower"))
        {
            // Nos casernes n'ont plus de tour : une annexe posée dedans, prise par elle, et la caserne doit suivre
            final IBuilding caserne = banc.batir(ModBlocks.blockHutBarracks, plan("barracks", banc).pack(), plan("barracks", banc).chemin(), 1);
            b = banc.annexe(caserne, bloc);
        }
        else if (plan != null)
        {
            b = banc.batir(bloc, plan.pack(), plan.chemin(), 1);
        }
        else
        {
            b = banc.hutteSeule(bloc);
            DeplacementDerouleTests.check(CaptureBatiment.seulBloc(b), "ni plan, ni hutte d'un seul bloc");
        }
        final List<IBuilding> famille = CaptureBatiment.ensemble(b);
        for (final IBuilding x : famille)
        {
            if (x instanceof BuildingDepotRegional depot)
            {
                DepotDecor.refresh(banc.level, depot);
            }
        }
        final int gens = banc.habiter(famille);
        final int reglages = regler(famille);
        final int objets = banc.marquer(famille, nom);
        b.setCustomBuildingName("Essai " + nom);
        if (b instanceof BuildingFarmer)
        {
            final FarmField champ = FarmField.create(b.getPosition().south(2));
            champ.setBuilding(b.getPosition());
            banc.ville.getBuildingManager().addBuildingExtension(champ);
        }
        remplirTables(banc, famille);

        final Rotation tour = Rotation.values()[rang % 4];
        deplacerEtComparer(banc, b, banc.placeEst(b, tour), tour);
        DeplacementDerouleTests.check(b.getCustomName().contains("Essai " + nom), "nom perdu : " + b.getCustomName());
        return tour.getSerializedName() + ", " + gens + " habitants, " + reglages + " réglages, " + objets + " coffres";
    }

    private static Plan plan(final String nom, final Banc banc)
    {
        return plans(banc).get(nom);
    }

    /** Contrôles A, B et C, et « aucun bloc du joueur » dans un bâtiment auquel personne n'a touché. */
    static Deplacement.Resultat deplacerEtComparer(final Banc banc, final IBuilding b, final BlockPos vers, final Rotation tour)
    {
        final Colony colony = (Colony) banc.ville;
        final List<IBuilding> famille = CaptureBatiment.ensemble(b);
        final BoundingBox emprise = CaptureBatiment.emprise(banc.level, famille);
        final BlockPos racine = famille.getFirst().getPosition();
        final Transformation t = new Transformation(racine, new Transformation(b.getPosition(), vers, tour, emprise).deplacer(racine), tour, emprise);
        final Etat avant = Etat.lire(banc, famille, t);
        final RemappeurTemoin temoin = new RemappeurTemoin(t.ancienneAncre(), t.nouvelleAncre(), tour.ordinal(),
          new BlockPos(emprise.minX(), emprise.minY(), emprise.minZ()), new BlockPos(emprise.maxX(), emprise.maxY(), emprise.maxZ()));
        calculer(colony);
        final CompoundTag attendue = temoin.remapper(colony.getColonyTag().copy());
        final Map<String, String> cartesAttendues = new TreeMap<>(temoin.cartesAttendues(banc.level));

        final Deplacement.Resultat r = banc.demander(b, vers, tour, false);
        DeplacementDerouleTests.check(r.interieur().isEmpty(), "blocs du joueur annoncés à tort : " + r.interieur().size() + ", "
          + r.interieur().stream().limit(6).map(p -> String.valueOf(banc.level.getBlockState(p))).toList());
        banc.accorde(r);
        DeplacementDerouleTests.check(b.getPosition().equals(vers), "le bâtiment est en " + b.getPosition().toShortString() + ", attendu " + vers.toShortString());

        // A : case par case
        avant.comparer(banc, t);
        // B : la ville enregistrée, contre un second calcul
        final CompoundTag obtenue = colony.getColonyTag();
        final List<String> ecarts = RemappeurTemoin.comparer(attendue, obtenue);
        // Une hutte d'un seul bloc n'a ni sens ni coins : MineColonies les donne toujours nuls
        ecarts.removeIf(e -> CaptureBatiment.seulBloc(b) && e.matches("/buildingManager/buildings\\[\\d+]/(rotMir|corner[12]/[xyz]) .*"));
        DeplacementDerouleTests.check(ecarts.isEmpty(), ecarts.size() + " écart(s) avec le témoin : " + ecarts.stream().limit(6).toList());
        final Map<String, String> cartes = RemappeurTemoin.cartes(banc.level);
        cartesAttendues.forEach((nom, attendu) -> DeplacementDerouleTests.check(attendu.equals(cartes.get(nom)), nom + " : attendu " + attendu + ", obtenu " + cartes.get(nom)));
        // C : plus rien ne cite l'ancienne place, sauf ce qui y est de nouveau (décalage d'un bloc, rotation sur place)
        if (!emprise.intersects(t.empriseArrivee()))
        {
            final List<String> restes = new ArrayList<>();
            restes(obtenue, "", emprise, restes);
            DeplacementDerouleTests.check(restes.isEmpty(), restes.size() + " position(s) de l'ancienne place : " + restes.stream().limit(6).toList());
        }
        return r;
    }

    /** Les coins, l'échelle et le pilier se calculent à la première lecture, déplacement ou non : fait ici, avant de comparer. */
    static void calculer(final Colony colony)
    {
        colony.getBuildingManager().getBuildings().values().forEach(b -> {
            b.getCorners();
            if (b instanceof BuildingMiner mine)
            {
                mine.getLadderLocation();
            }
            b.markDirty();
        });
        colony.markDirty();
    }

    private static void restes(final Tag tag, final String chemin, final BoundingBox ancienne, final List<String> restes)
    {
        if (tag instanceof CompoundTag c)
        {
            if (c.size() == 3 && c.contains("x", Tag.TAG_INT) && c.contains("y", Tag.TAG_INT) && c.contains("z", Tag.TAG_INT)
                  && ancienne.isInside(c.getInt("x"), c.getInt("y"), c.getInt("z")))
            {
                restes.add(chemin + " " + c);
            }
            // Le journal est de l'histoire
            c.getAllKeys().stream().filter(cle -> !(chemin.isEmpty() && cle.equals("event_desc_manager"))).forEach(cle -> restes(c.get(cle), chemin + "/" + cle, ancienne, restes));
        }
        else if (tag instanceof ListTag l)
        {
            l.forEach(x -> restes(x, chemin, ancienne, restes));
        }
        else if (tag instanceof IntArrayTag a && a.size() == 3 && ancienne.isInside(a.getAsIntArray()[0], a.getAsIntArray()[1], a.getAsIntArray()[2]))
        {
            restes.add(chemin + " " + a);
        }
    }

    /** Chaque réglage passe à une autre valeur que celle d'origine, quand il en a une. */
    private static int regler(final List<IBuilding> famille)
    {
        final Set<Object> changes = new HashSet<>();
        for (final IBuilding b : famille)
        {
            for (final SettingsModule module : b.getModulesByType(SettingsModule.class))
            {
                for (final Object reglage : ((Map<?, ?>) RemappeurTemoin.lire(SettingsModule.class, "settings", module)).values())
                {
                    final Object avant = ((ISetting<?>) reglage).getValue();
                    ((ISetting<?>) reglage).trigger();
                    if (!java.util.Objects.equals(avant, ((ISetting<?>) reglage).getValue()))
                    {
                        changes.add(reglage);
                    }
                }
            }
            b.markDirty();
        }
        return changes.size();
    }

    /** Une valeur par hutte dans les tables que rien n'enregistre : leur perte ne se verrait pas dans la ville enregistrée. */
    private static void remplirTables(final Banc banc, final Collection<IBuilding> famille)
    {
        int n = 1;
        for (final IBuilding b : famille)
        {
            final String cle = banc.ville.getID() + ":" + b.getPosition().asLong();
            RemappeurTemoin.table(ServiceHuts.class, "COMPOST", null).put(cle, n);
            RemappeurTemoin.table(ServiceHuts.class, "CARE", null).put(cle, 20 + n);
            RemappeurTemoin.table(Workshops.class, "HEAT", null).put(cle, 30 + n);
            RemappeurTemoin.table(Workshops.class, "MESH_LIFE", null).put(banc.level.dimension().location() + "|" + b.getPosition().asLong() + "#0", 100 * n);
            final MinesData.HutSettings reglages = new MinesData.HutSettings();
            reglages.returnAt = 60 + n;
            RemappeurTemoin.table(MinesData.class, "huts", MinesData.of(banc.level.getServer())).put(cle, reglages);
            n++;
        }
    }
}
