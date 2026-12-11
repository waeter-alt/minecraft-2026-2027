package fr.kodistan.interregne.cite.place;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.decor.Mats;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The market around the fountain (fiche B2a, points 9 and 10): at most 8 stalls, all on the four arcs between the ways, the
 * four ways open; on each stall its vendor, with a catalogue that sells something, and exactly the three crates of its
 * trade (table {@link Etals#METIERS}), no barrel on a counter; none of the crescent's decor inside the fountain's square.
 */
class MarcheEtalsTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final MemoryCanvas MARKET = market();
    /** Half the width of a way between two arcs: no block of the market there between the fountain's rim and the square's edge. */
    private static final double WAY = 4;

    private static MemoryCanvas market()
    {
        final Job job = CiteRegistry.get().jobs(PLAN, CiteRegistry.DECOR).stream().filter(j -> j.structure().id().equals(Marche.ID)).findFirst().orElseThrow();
        return job.build(PLAN, TERRAIN);
    }

    private static List<CiteCirculation.Lot> lots()
    {
        return PLAN.circulation.lotsOf(Marche.STALLS);
    }

    /** The cells a stall covers: its lot's 5 × 5 square turned toward its door, as Marche.stall and the controller's C3 draw it. */
    private static Set<Long> cells(final CiteCirculation.Lot lot)
    {
        final double[] s = lot.shape().v();
        double ux = lot.door().x() - s[0];
        double uz = lot.door().z() - s[1];
        final double n = Math.hypot(ux, uz);
        ux /= n;
        uz /= n;
        final Set<Long> out = new HashSet<>();
        for (int x = (int) Math.floor(s[0]) - 5; x <= (int) Math.floor(s[0]) + 5; x++)
        {
            for (int z = (int) Math.floor(s[1]) - 5; z <= (int) Math.floor(s[1]) + 5; z++)
            {
                final double dx = x + 0.5 - s[0];
                final double dz = z + 0.5 - s[1];
                if (Math.max(Math.abs(dx * ux + dz * uz), Math.abs(dz * ux - dx * uz)) <= s[2] + 1e-9)
                {
                    out.add(key(x, z));
                }
            }
        }
        return out;
    }

    private static long key(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private static Set<Block> crates()
    {
        final Set<Block> out = new HashSet<>();
        for (final var m : new fr.kodistan.interregne.cite.build.Mat[] {Mats.CAISSE_POMMES, Mats.CAISSE_POISSONS, Mats.CAISSE_TISSUS, Mats.CAISSE_LEGUMES,
          Mats.CAISSE_VIANDE, Mats.CAISSE_FROMAGES, Mats.CAISSE_PAINS, Mats.CAISSE_GRAIN, Mats.CAISSE_OEUFS, Mats.CAISSE_EPICES, Mats.CAISSE_BAIES})
        {
            out.add(m.get().getBlock());
        }
        return out;
    }

    @Test
    void atMostEightStallsOnTheFourArcs()
    {
        assertTrue(PLAN.circulation.lotsOf("etals_du_marche").isEmpty(), "the crescent still carries stalls");
        final List<CiteCirculation.Lot> lots = lots();
        assertTrue(!lots.isEmpty() && lots.size() <= 8, "stalls around the fountain: " + lots.size());
        final List<String> problems = new ArrayList<>();
        for (final CiteCirculation.Lot lot : lots)
        {
            assertNotNull(Etals.METIERS.get(lot.id()), lot.id() + " has no trade in Etals.METIERS");
            assertNotNull(lot.door(), lot.id() + " has no door");
            for (final long k : cells(lot))
            {
                final int x = (int) (k >> 32);
                final int z = (int) k;
                if (Math.min(Math.abs(x + 0.5), Math.abs(z + 0.5)) < WAY)
                {
                    problems.add(lot.id() + " on a way at " + x + " " + z);
                }
            }
        }
        // The four ways, from the fountain's rim to the square's edge: no block of the market on them
        MARKET.forEach((x, y, z, s) -> {
            final double r = Math.hypot(x + 0.5, z + 0.5);
            if (!s.isAir() && r >= 15 && r <= 30 && Math.min(Math.abs(x + 0.5), Math.abs(z + 0.5)) < WAY)
            {
                problems.add(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + " on a way at " + x + " " + y + " " + z);
            }
        });
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void everyStallHasItsVendorItsCatalogueAndTheCratesOfItsTrade() throws IOException
    {
        final Set<Block> crates = crates();
        final List<String> problems = new ArrayList<>();
        for (final CiteCirculation.Lot lot : lots())
        {
            final Etals.Metier metier = Etals.METIERS.get(lot.id());
            final Set<Long> cells = cells(lot);
            final List<String> vendors = new ArrayList<>();
            for (final Marker m : MARKET.markers())
            {
                if (m.kind() == Marker.Kind.PNJ && cells.contains(key(m.x(), m.z())))
                {
                    vendors.add(m.id());
                }
            }
            if (!vendors.equals(List.of(metier.vendeur())))
            {
                problems.add(lot.id() + ": vendors " + vendors + ", wanted [" + metier.vendeur() + "]");
            }
            final ShopCatalog catalog = catalogue(metier.vendeur());
            if (catalog.offers().isEmpty())
            {
                problems.add(lot.id() + ": " + metier.vendeur() + " sells nothing");
            }
            final List<Block> found = new ArrayList<>();
            MARKET.forEach((x, y, z, s) -> {
                if (cells.contains(key(x, z)) && crates.contains(s.getBlock()))
                {
                    found.add(s.getBlock());
                }
            });
            final List<Block> wanted = new ArrayList<>(List.of(metier.caisseA().get().getBlock(), metier.caisseB().get().getBlock(),
              metier.caisseC().get().getBlock()));
            final java.util.function.Function<List<Block>, Map<Block, Long>> tally = l -> l.stream().collect(Collectors.groupingBy(b -> b, Collectors.counting()));
            if (!tally.apply(found).equals(tally.apply(wanted)))
            {
                problems.add(lot.id() + ": crates " + found.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).toList()
                  + ", wanted " + wanted.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).toList());
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /**
     * Reliquat B2 (R9): the middle of the counter held an empty vanilla barrel the player could open. No vanilla barrel on a
     * stall at all, and no barrel of the kit in a column of the counter (a slab of counter or a crate of goods).
     */
    @Test
    void noBarrelOnAnyCounter()
    {
        final List<String> problems = new ArrayList<>();
        final Set<Long> counter = new HashSet<>();
        MARKET.forEach((x, y, z, s) -> {
            final String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (s.getBlock() == net.minecraft.world.level.block.Blocks.SPRUCE_SLAB || id.startsWith("caisse_marchandises"))
            {
                counter.add(key(x, z));
            }
        });
        for (final CiteCirculation.Lot lot : lots())
        {
            final Set<Long> cells = cells(lot);
            MARKET.forEach((x, y, z, s) -> {
                if (!cells.contains(key(x, z)))
                {
                    return;
                }
                final String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                if (s.getBlock() == net.minecraft.world.level.block.Blocks.BARREL || id.startsWith("tonneau") && counter.contains(key(x, z)))
                {
                    problems.add(lot.id() + ": " + id + " at " + x + " " + y + " " + z);
                }
            });
        }
        assertTrue(!counter.isEmpty(), "no counter found on the stalls");
        assertTrue(problems.isEmpty(), problems.size() + " barrels on the stalls' counters:\n" + String.join("\n", problems));
    }

    @Test
    void theCrescentsDecorStaysOutOfTheFountainsSquare()
    {
        final Set<Long> stalls = new HashSet<>();
        lots().forEach(l -> stalls.addAll(cells(l)));
        final List<String> problems = new ArrayList<>();
        MARKET.forEach((x, y, z, s) -> {
            if (!s.isAir() && Math.hypot(x + 0.5, z + 0.5) < Marche.FOUNTAIN_CLEAR && !stalls.contains(key(x, z)))
            {
                problems.add(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + " at " + x + " " + y + " " + z);
            }
        });
        for (final Marker m : MARKET.markers())
        {
            if (m.kind() == Marker.Kind.ANIMAL && Math.hypot(m.x() + 0.5, m.z() + 0.5) < Marche.FOUNTAIN_CLEAR)
            {
                problems.add(m.id() + " (" + m.key() + ") at " + m.x() + " " + m.z());
            }
        }
        assertTrue(problems.isEmpty(), problems.size() + " pieces of the crescent in the fountain's square:\n" + String.join("\n", problems));
        assertTrue(MARKET.markers().stream().anyMatch(m -> m.kind() == Marker.Kind.PNJ && m.id().equals("colporteur")
          && Math.hypot(m.x() + 0.5, m.z() + 0.5) >= Marche.FOUNTAIN_CLEAR), "the peddler stays on the crescent");
    }

    @Test
    void theCrierAndTheCrowdStandAtTheEdgeOfTheWays()
    {
        int guards = 0;
        int shoppers = 0;
        boolean crier = false;
        for (final Marker m : MARKET.markers())
        {
            if (m.kind() != Marker.Kind.PNJ || Math.hypot(m.x() + 0.5, m.z() + 0.5) > 30)
            {
                continue;
            }
            switch (m.id())
            {
                case "crieur_marche" -> {
                    crier = true;
                    assertEquals(net.minecraft.core.Direction.SOUTH, m.facing(), "the crier looks south");
                    assertTrue(Math.abs(m.x() + 0.5) >= 2, "the crier stands on the south way's axis");
                }
                case "garde_imperial" -> guards++;
                case "passant", "passante", "bourgeois", "ouvrier" -> shoppers++;
                default -> { }
            }
        }
        assertTrue(crier, "no town crier around the fountain");
        assertEquals(2, guards, "guards around the fountain");
        assertTrue(shoppers >= 1 && shoppers <= 6, "shoppers around the fountain: " + shoppers);
    }

    private static ShopCatalog catalogue(final String vendor) throws IOException
    {
        File build = new File(java.net.URLDecoder.decode(MarcheEtalsTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        final File file = new File(build.getParentFile(), "src/main/resources/data/interregne/cite_shops/" + vendor + ".json");
        assertTrue(file.isFile(), "no catalogue " + file);
        final JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
        // The mods are not loaded in the tests: a modded line counts as a stick (its id is checked by ShopCatalogTest)
        for (final JsonElement e : json.getAsJsonArray("offres"))
        {
            final JsonObject line = e.getAsJsonObject();
            if (!line.get("objet").getAsString().startsWith("minecraft:"))
            {
                line.addProperty("objet", "minecraft:stick");
            }
        }
        final List<String> warnings = new ArrayList<>();
        final ShopCatalog catalog = ShopCatalog.parse(vendor, json, VanillaRegistries.createLookup(), warnings::add);
        assertTrue(warnings.isEmpty(), vendor + ": " + warnings);
        return catalog;
    }
}
