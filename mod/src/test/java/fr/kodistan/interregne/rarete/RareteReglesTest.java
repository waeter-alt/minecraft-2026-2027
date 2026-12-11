package fr.kodistan.interregne.rarete;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RareteReglesTest {
    private static final Map<String, Rarete> AUCUNE = Map.of();

    private static Rarete equipement(String id) {
        return RareteRegles.classer(id, true, null, AUCUNE).rarete();
    }

    private static Rarete prix(double prix) {
        return RareteRegles.classer("minecraft:bread", false, prix, AUCUNE).rarete();
    }

    @Test
    void motsClesDeMateriau() {
        assertEquals(Rarete.LEGENDAIRE, equipement("simplyswords:aether_sword"));
        assertEquals(Rarete.LEGENDAIRE, equipement("betterend:aeternium_helmet"));
        assertEquals(Rarete.EPIQUE, equipement("minecraft:netherite_sword"));
        assertEquals(Rarete.RARE, equipement("minecraft:diamond_chestplate"));
        assertEquals(Rarete.PEU_COMMUN, equipement("minecraft:iron_pickaxe"));
        assertEquals(Rarete.PEU_COMMUN, equipement("minecraft:golden_helmet"));
        assertEquals(Rarete.RARE, equipement("elemental_wizards_rpg:ruby_staff"));
    }

    @Test
    void tenuesDeRangUnEtDeux() {
        assertEquals(Rarete.PEU_COMMUN, equipement("rpg_series:warrior_armor_chest"));
        assertEquals(Rarete.PEU_COMMUN, equipement("rpg_series:wizard_robe_head"));
        assertEquals(Rarete.RARE, equipement("rpg_series:berserker_armor_chest"));
        assertEquals(Rarete.RARE, equipement("rpg_series:fire_robe_legs"));
    }

    @Test
    void vanillaDoitCommencerParLeMotCle() {
        // « iron » au milieu d'un chemin vanilla ne compte pas ; dans un mod, si
        assertEquals(Rarete.COMMUN, RareteRegles.classer("minecraft:raw_iron", false, null, AUCUNE).rarete());
        assertEquals(Rarete.PEU_COMMUN, RareteRegles.classer("mod:raw_iron", false, null, AUCUNE).rarete());
    }

    @Test
    void motCleHorsEquipementEstDouteux() {
        final RareteRegles.Resultat barreaux = RareteRegles.classer("minecraft:iron_bars", false, null, AUCUNE);
        assertEquals(Rarete.PEU_COMMUN, barreaux.rarete());
        assertTrue(barreaux.douteux());
        assertTrue(RareteRegles.classer("minecraft:golden_carrot", false, null, AUCUNE).douteux());
        assertTrue(RareteRegles.classer("minecraft:diamond_horse_armor", false, null, AUCUNE).douteux());

        // le matériau lui-même et l'équipement ne sont pas douteux
        for (final String id : new String[]{"minecraft:diamond", "minecraft:iron_ingot", "minecraft:netherite_ingot",
                "minecraft:gold_block", "minecraft:iron_nugget", "minecraft:netherite_scrap"}) {
            final RareteRegles.Resultat r = RareteRegles.classer(id, false, null, AUCUNE);
            assertFalse(r.douteux(), id);
        }
        assertFalse(RareteRegles.classer("minecraft:iron_sword", true, null, AUCUNE).douteux());
        assertEquals(Rarete.EPIQUE, RareteRegles.classer("minecraft:netherite_ingot", false, null, AUCUNE).rarete());
    }

    @Test
    void armureParModificateursParDefautEstUnEquipement() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // ni durabilité ni composant de modificateurs : l'armure vient des modificateurs par défaut de la classe
        assertTrue(Raretes.estEquipement(Items.DIAMOND_HORSE_ARMOR));
        assertTrue(Raretes.estEquipement(Items.IRON_HORSE_ARMOR));
        assertTrue(Raretes.estEquipement(Items.DIAMOND_CHESTPLATE));
        assertTrue(Raretes.estEquipement(Items.IRON_SWORD));
        assertFalse(Raretes.estEquipement(Items.IRON_BARS));
        assertFalse(Raretes.estEquipement(Items.GOLDEN_APPLE));
        assertFalse(Raretes.estEquipement(Items.DIAMOND));
        assertFalse(RareteRegles.classer("minecraft:diamond_horse_armor", Raretes.estEquipement(Items.DIAMOND_HORSE_ARMOR), null, AUCUNE).douteux());
    }

    @Test
    void seuilsDePrix() {
        assertEquals(Rarete.COMMUN, prix(399));
        assertEquals(Rarete.PEU_COMMUN, prix(400));
        assertEquals(Rarete.PEU_COMMUN, prix(1499));
        assertEquals(Rarete.RARE, prix(1500));
        assertEquals(Rarete.COMMUN, RareteRegles.classer("minecraft:bread", false, null, AUCUNE).rarete());
        // prix unitaire : 64 objets à 25 600 = 400 l'unité
        assertEquals(400.0, RareteRegles.prixUnitaire(25600, 64));
        assertEquals(Rarete.PEU_COMMUN, prix(RareteRegles.prixUnitaire(25600, 64)));
    }

    @Test
    void livres() {
        assertEquals(Rarete.EPIQUE, RareteRegles.livre("minecraft:mending", 1, 1));
        assertEquals(Rarete.EPIQUE, RareteRegles.livre("minecraft:sharpness", 5, 5));
        assertEquals(Rarete.RARE, RareteRegles.livre("minecraft:sharpness", 4, 5));
        assertEquals(Rarete.PEU_COMMUN, RareteRegles.livre("minecraft:sharpness", 3, 5));
        assertEquals(Rarete.RARE, RareteRegles.livre("minecraft:aqua_affinity", 1, 1));
        assertEquals(Rarete.RARE, RareteRegles.livre("minecraft:smite", 2, 2));
        assertEquals(Rarete.EPIQUE, RareteRegles.livre("silk_touch", 1, 1));
    }

    @Test
    void livreAPlusieursEnchantementsGardeLeMaximum() {
        final HolderLookup.RegistryLookup<Enchantment> registre = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        final Holder<Enchantment> tranchant = registre.getOrThrow(Enchantments.SHARPNESS);
        final Holder<Enchantment> solidite = registre.getOrThrow(Enchantments.UNBREAKING);
        final ItemEnchantments.Mutable m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(tranchant, 3); // peu commun
        m.set(solidite, 3);  // épique (niveau max 3)
        assertEquals(Rarete.EPIQUE, Raretes.livre(m.toImmutable()));
        final ItemEnchantments.Mutable seul = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        seul.set(tranchant, 4);
        assertEquals(Rarete.RARE, Raretes.livre(seul.toImmutable()));
    }

    @Test
    void correctionsEtObjetsDuProjet() throws IOException {
        final Map<String, Rarete> corrections;
        try (Reader r = Files.newBufferedReader(corrections(), StandardCharsets.UTF_8)) {
            corrections = RareteRegles.lireCorrections(r);
        }
        for (final String id : new String[]{"donjon:grappin", "donjon:paravoile", "donjon:cape_lestee"}) {
            final RareteRegles.Resultat res = RareteRegles.classer(id, true, null, corrections);
            assertEquals(Rarete.LEGENDAIRE, res.rarete(), id);
            assertFalse(res.aClasser(), id);
        }
        // la correction gagne sur les règles
        assertEquals(Rarete.COMMUN, RareteRegles.classer("minecraft:netherite_sword", true, null,
                Map.of("minecraft:netherite_sword", Rarete.COMMUN)).rarete());
        // les autres objets du projet suivent la règle mais restent « à classer »
        assertTrue(RareteRegles.classer("donjon:cle_bronze", false, null, corrections).aClasser());
        assertTrue(RareteRegles.classer("interregne:couronne", false, 1.0, corrections).aClasser());
        assertFalse(RareteRegles.classer("minecraft:iron_sword", true, null, corrections).aClasser());
    }

    /** Le répertoire de travail des tests unitaires n'est pas mod/ (dossier de run) : on remonte jusqu'à mod/tools. */
    private static Path corrections() {
        Path classes = null;
        try {
            classes = Path.of(RareteReglesTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Exception ignored) {
            // on se contente du répertoire de travail
        }
        for (final Path depart : new Path[]{Path.of("").toAbsolutePath(), classes}) {
            for (Path dir = depart; dir != null; dir = dir.getParent()) {
                final Path p = dir.resolve(Path.of("tools", "raretes", "corrections.json"));
                if (Files.isRegularFile(p)) return p;
            }
        }
        throw new IllegalStateException("tools/raretes/corrections.json introuvable depuis " + Path.of("").toAbsolutePath());
    }

    @Test
    void codecEtOrdre() {
        assertEquals(Rarete.EPIQUE, Rarete.parId("epique"));
        assertEquals("peu_commun", Rarete.PEU_COMMUN.getSerializedName());
        assertEquals(Rarete.LEGENDAIRE, Rarete.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                new com.google.gson.JsonPrimitive("legendaire")).getOrThrow());
        assertEquals(Rarete.RARE, Rarete.max(Rarete.PEU_COMMUN, Rarete.RARE));
        assertFalse(Rarete.COMMUN.aCadre());
        assertTrue(Rarete.LEGENDAIRE.scintille());
    }
}
