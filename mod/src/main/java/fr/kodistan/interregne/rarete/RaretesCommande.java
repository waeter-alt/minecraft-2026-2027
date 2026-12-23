package fr.kodistan.interregne.rarete;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * /interregne raretes generer (développement seulement) : classe chaque objet du registre par {@link RareteRegles} et
 * écrit, dans les sources du mod, la data map (non communs seulement, une entrée absente vaut commun), la table de
 * relecture (une ligne par objet) et son résumé. À lancer dans le client de dev, où le registre voit tout le pack.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RaretesCommande {
    private RaretesCommande() {
    }

    static final Path DATA_MAP = Path.of("src", "main", "resources", "data", "interregne", "data_maps", "item", "rarete.json");
    static final Path TABLE = Path.of("docs", "raretes", "table.tsv");
    static final Path RESUME = Path.of("docs", "raretes", "resume.txt");
    static final Path CORRECTIONS = Path.of("tools", "raretes", "corrections.json");

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        if (FMLEnvironment.production) return;
        event.getDispatcher().register(Commands.literal("interregne")
                .then(Commands.literal("raretes").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("generer").executes(RaretesCommande::generer))));
    }

    private record Ligne(String id, String mod, RareteRegles.Resultat resultat, @Nullable Double prix) {
    }

    private static int generer(CommandContext<CommandSourceStack> context) {
        final CommandSourceStack source = context.getSource();
        try {
            final Path mod = dossierDuMod();
            final Map<String, Rarete> corrections;
            try (Reader r = Files.newBufferedReader(mod.resolve(CORRECTIONS), StandardCharsets.UTF_8)) {
                corrections = RareteRegles.lireCorrections(r);
            }
            final Map<Item, Double> prix = prixUnitairesMin();
            final List<Ligne> lignes = new ArrayList<>();
            for (final Item item : BuiltInRegistries.ITEM) {
                if (item == Items.AIR) continue;
                final ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                final Double p = prix.get(item);
                lignes.add(new Ligne(id.toString(), id.getNamespace(),
                        RareteRegles.classer(id.toString(), Raretes.estEquipement(item), p, rareteDuJeu(item), corrections), p));
            }
            lignes.sort((a, b) -> a.id.compareTo(b.id));

            final int nonCommuns = ecrireDataMap(mod.resolve(DATA_MAP), lignes);
            final List<String> absents = modsDuPackNonCharges(mod.getParent());
            ecrireTable(mod.resolve(TABLE), lignes, absents);
            ecrireResume(mod.resolve(RESUME), lignes, absents);
            final String msg = lignes.size() + " objets classés (dont " + nonCommuns + " non communs écrits) : "
                    + mod.relativize(mod.resolve(DATA_MAP)) + ", " + mod.relativize(mod.resolve(TABLE))
                    + ". Rebuild du mod pour que la data map serve en jeu.";
            InterregneMod.LOGGER.info("Raretés : {}", msg);
            source.sendSuccess(() -> Component.literal(msg), false);
            return lignes.size();
        } catch (IOException | RuntimeException e) {
            InterregneMod.LOGGER.error("Raretés : génération échouée", e);
            source.sendFailure(Component.literal("Génération des raretés échouée : " + e.getMessage()));
            return 0;
        }
    }

    /** Rareté que le jeu ou son mod donne à l'objet (composant RARITY par défaut), traduite ; null si commune. */
    private static @Nullable Rarete rareteDuJeu(Item item) {
        final Rarity r = item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON);
        if (r == Rarity.COMMON) return null;
        if (r == Rarity.UNCOMMON) return Rarete.PEU_COMMUN;
        if (r == Rarity.RARE) return Rarete.RARE;
        return Rarete.EPIQUE; // EPIC, et toute valeur ajoutée par un mod : au-dessus de rare
    }

    /** Dossier mod/ du dépôt : le premier parent du dossier de jeu (mod/run/client) qui contient les corrections. */
    private static Path dossierDuMod() {
        for (Path dir = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve(CORRECTIONS))) return dir;
        }
        throw new IllegalStateException(CORRECTIONS + " introuvable au-dessus de " + FMLPaths.GAMEDIR.get());
    }

    /** Prix unitaire le plus bas de chaque objet parmi les offres des cite_shops (le rachat ne compte pas). */
    private static Map<Item, Double> prixUnitairesMin() {
        final Map<Item, Double> prix = new HashMap<>();
        for (final String vendeur : Vendors.IDS) {
            final ShopCatalog catalogue = ShopCatalogs.get(vendeur);
            if (catalogue == null) continue;
            for (final ShopCatalog.Offer offre : catalogue.offers()) {
                final double p = RareteRegles.prixUnitaire((int) Math.min(Integer.MAX_VALUE, offre.price()), offre.item().getCount());
                prix.merge(offre.item().getItem(), p, Math::min);
            }
        }
        return prix;
    }

    private static int ecrireDataMap(Path fichier, List<Ligne> lignes) throws IOException {
        final JsonObject values = new JsonObject();
        int n = 0;
        for (final Ligne l : lignes) {
            final Rarete r = l.resultat.rarete();
            if (r == Rarete.COMMUN) continue;
            n++;
            if (l.mod.equals("minecraft") || l.mod.equals(InterregneMod.MODID)) {
                values.addProperty(l.id, r.id());
                continue;
            }
            // Le serveur dédié et celui des GameTests n'ont pas tous les mods : sans condition, une erreur par objet absent.
            final JsonObject condition = new JsonObject();
            condition.addProperty("type", "neoforge:item_exists");
            condition.addProperty("item", l.id);
            final JsonArray conditions = new JsonArray();
            conditions.add(condition);
            final JsonObject entree = new JsonObject();
            entree.add("neoforge:conditions", conditions);
            entree.addProperty("value", r.id());
            values.add(l.id, entree);
        }
        final JsonObject racine = new JsonObject();
        racine.add("values", values);
        final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Files.createDirectories(fichier.getParent());
        Files.writeString(fichier, gson.toJson(racine) + "\n", StandardCharsets.UTF_8);
        return n;
    }

    private static String marque(RareteRegles.Resultat r) {
        if (r.douteux() && r.aClasser()) return "douteux, à classer";
        if (r.douteux()) return "douteux";
        if (r.aClasser()) return "à classer";
        return "";
    }

    private static String prix(@Nullable Double p) {
        if (p == null) return "";
        return p == Math.rint(p) ? Long.toString(p.longValue()) : String.format(Locale.ROOT, "%.2f", p);
    }

    private static void ecrireTable(Path fichier, List<Ligne> lignes, List<String> absents) throws IOException {
        final StringBuilder sb = new StringBuilder();
        sb.append("# Table de rareté générée par /interregne raretes generer : une ligne par objet du registre du client de dev.\n");
        sb.append("# Mods du pack non chargés dans le client de dev (correspondance par nom, à vérifier) : ")
                .append(absents.isEmpty() ? "aucun" : String.join(", ", absents)).append('\n');
        sb.append("id\tmod\trarete\tregle\tprix\tdouteux\n");
        for (final Ligne l : lignes) {
            sb.append(l.id).append('\t').append(l.mod).append('\t').append(l.resultat.rarete().id()).append('\t')
                    .append(l.resultat.regle()).append('\t').append(prix(l.prix)).append('\t').append(marque(l.resultat))
                    .append('\n');
        }
        Files.createDirectories(fichier.getParent());
        Files.writeString(fichier, sb.toString(), StandardCharsets.UTF_8);
    }

    private static void ecrireResume(Path fichier, List<Ligne> lignes, List<String> absents) throws IOException {
        final Map<String, EnumMap<Rarete, Integer>> parMod = new TreeMap<>();
        final EnumMap<Rarete, Integer> total = new EnumMap<>(Rarete.class);
        for (final Ligne l : lignes) {
            parMod.computeIfAbsent(l.mod, k -> new EnumMap<>(Rarete.class)).merge(l.resultat.rarete(), 1, Integer::sum);
            total.merge(l.resultat.rarete(), 1, Integer::sum);
        }
        final StringBuilder sb = new StringBuilder();
        sb.append("Raretés : ").append(lignes.size()).append(" objets classés.\n\n");
        sb.append(String.format(Locale.ROOT, "%-28s", "mod"));
        for (final Rarete r : Rarete.values()) sb.append(String.format(Locale.ROOT, "%12s", r.id()));
        sb.append('\n');
        parMod.put("TOTAL", total);
        parMod.forEach((m, comptes) -> {
            sb.append(String.format(Locale.ROOT, "%-28s", m));
            for (final Rarete r : Rarete.values()) sb.append(String.format(Locale.ROOT, "%12d", comptes.getOrDefault(r, 0)));
            sb.append('\n');
        });
        sb.append("\nMods du pack non chargés dans le client de dev (correspondance par nom, à vérifier) : ")
                .append(absents.isEmpty() ? "aucun" : String.join(", ", absents)).append('\n');
        final List<Ligne> douteux = lignes.stream().filter(l -> l.resultat.douteux()).toList();
        sb.append("\nDouteux, à trancher avec Duncan (mot-clé appliqué à un objet qui n'est ni un équipement ni le matériau, "
                + "ou objet classé sous la rareté que lui donne le jeu) : ").append(douteux.size()).append('\n');
        for (final Ligne l : douteux) sb.append("  ").append(l.id).append('\t').append(l.resultat.rarete().id()).append('\t').append(l.resultat.regle()).append('\n');
        final List<Ligne> aClasser = lignes.stream().filter(l -> l.resultat.aClasser()).toList();
        sb.append("\nÀ classer avec Duncan (objets propres au projet, sans correction) : ").append(aClasser.size()).append('\n');
        for (final Ligne l : aClasser) sb.append("  ").append(l.id).append('\t').append(l.resultat.rarete().id()).append('\t').append(l.resultat.regle()).append('\n');
        Files.createDirectories(fichier.getParent());
        Files.writeString(fichier, sb.toString(), StandardCharsets.UTF_8);
    }

    /** Entrées de launcher/pack/mods dont aucun mod chargé ne porte le nom (au tiret et au soulignement près). */
    private static List<String> modsDuPackNonCharges(@Nullable Path racine) {
        final List<String> absents = new ArrayList<>();
        if (racine == null) return absents;
        final Path pack = racine.resolve(Path.of("launcher", "pack", "mods"));
        if (!Files.isDirectory(pack)) return List.of("(launcher/pack/mods introuvable)");
        final List<String> charges = ModList.get().getMods().stream()
                .flatMap(m -> Stream.of(m.getModId(), m.getDisplayName()))
                .map(RaretesCommande::normaliser).toList();
        try (Stream<Path> fichiers = Files.list(pack)) {
            fichiers.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".pw.toml")).sorted().forEach(n -> {
                final String slug = n.substring(0, n.length() - ".pw.toml".length());
                final String s = normaliser(slug);
                final boolean charge = charges.stream().anyMatch(c -> c.equals(s)
                        || (c.length() >= 4 && s.length() >= 4 && (s.contains(c) || c.contains(s))));
                if (!charge) absents.add(slug);
            });
        } catch (IOException e) {
            absents.add("(lecture de launcher/pack/mods impossible : " + e.getMessage() + ")");
        }
        return absents;
    }

    private static String normaliser(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
