package fr.kodistan.interregne.production;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules between the kitchen's dishes and the restaurant's menu, one test per line of the design's table (2.7).
 */
class MenuCuisineTest
{
    private static final List<String> VIANDES = List.of("boeuf", "porc", "poulet", "mouton", "morue");
    private static final Predicate<String> TOUT = plat -> true;

    /** A menu that refuses in silence above its places, as MineColonies' does. */
    private static final class Carte implements MenuCuisine.Menu
    {
        private final List<String> plats = new ArrayList<>();
        private int places;

        private Carte(final int places, final String... plats)
        {
            this.places = places;
            this.plats.addAll(List.of(plats));
        }

        @Override
        public Collection<String> plats()
        {
            return List.copyOf(plats);
        }

        @Override
        public int places()
        {
            return places;
        }

        @Override
        public void ajouter(final String plat)
        {
            if (plats.size() < places && !plats.contains(plat))
            {
                plats.add(plat);
            }
        }

        @Override
        public void retirer(final String plat)
        {
            plats.remove(plat);
        }
    }

    private final MenuCuisine.Etat etat = new MenuCuisine.Etat();

    private void passe(final Carte carte, final List<String> choisis, final List<String> chef, final List<String> crus)
    {
        MenuCuisine.reconcilier(carte, etat, choisis, chef, TOUT);
        MenuCuisine.remplir(carte, etat, choisis, crus);
    }

    private void retirerMain(final Carte carte, final String plat)
    {
        carte.retirer(plat);
        MenuCuisine.retireMain(etat, plat);
    }

    private static void memes(final Collection<String> attendu, final Carte carte)
    {
        assertEquals(attendu.stream().sorted().toList(), carte.plats().stream().sorted().toList());
    }

    // --- The two risks first: a frozen menu, and the surplus ---

    @Test
    void unPlatDeCuisineSeulNeGelePasLeRemplissage()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of("ramen"), List.of(), List.of());
        memes(List.of("ramen"), carte);
        passe(carte, List.of("ramen"), List.of(), List.of("boeuf", "porc"));
        memes(List.of("ramen", "boeuf", "porc"), carte);
    }

    @Test
    void lesPlatsDeCuisineLaissentToujoursUnePlace()
    {
        final Carte carte = new Carte(5);
        final List<String> choisis = List.of("a", "b", "c", "d", "e", "f");
        passe(carte, choisis, List.of(), List.of());
        assertEquals(4, carte.plats().size(), "a menu of nothing but uncooked dishes would starve the town");
        passe(carte, choisis, List.of(), VIANDES);
        assertTrue(carte.plats().contains("boeuf"));
    }

    @Test
    void leSurplusIgnoreUnPlatJamaisFabrique()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of("ramen"), List.of(), List.of("boeuf"));
        assertEquals(List.of("boeuf"), MenuCuisine.aTenirEnStock(carte.plats(), etat));
        assertEquals(List.of("ramen"), MenuCuisine.aTenirEnStock(List.of("ramen"), new MenuCuisine.Etat()), "a dish put by hand still counts");
        assertEquals(List.of("ramen"), MenuCuisine.aTenirEnStock(List.of("ramen"), null));
    }

    // --- The table, line by line ---

    @Test
    void platAllumePlaceLibre()
    {
        final Carte carte = new Carte(5, "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        memes(List.of("pain", "ramen"), carte);
        assertTrue(etat.ajoutes.contains("ramen"));
    }

    @Test
    void dejaAuMenuResteAuJoueur()
    {
        final Carte carte = new Carte(5, "ramen", "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        assertFalse(etat.ajoutes.contains("ramen"));
        passe(carte, List.of(), List.of(), List.of());
        memes(List.of("ramen", "pain"), carte);
    }

    @Test
    void restaurantPuisCuisineOuLInverse()
    {
        for (int choix = 1; choix <= 5; choix++)
        {
            for (int crus = 0; crus <= 5; crus++)
            {
                final List<String> choisis = List.of("a", "b", "c", "d", "e").subList(0, choix);
                final List<String> chef = List.of("x", "y", "z");
                final List<String> viandes = VIANDES.subList(0, crus);

                final Carte cuisineAvant = new Carte(5);
                final MenuCuisine.Etat premier = new MenuCuisine.Etat();
                final Carte restaurantAvant = new Carte(5);
                final MenuCuisine.Etat second = new MenuCuisine.Etat();
                MenuCuisine.remplir(restaurantAvant, second, List.of(), viandes);
                for (int i = 0; i < 3; i++)
                {
                    MenuCuisine.reconcilier(cuisineAvant, premier, choisis, chef, TOUT);
                    MenuCuisine.remplir(cuisineAvant, premier, choisis, viandes);
                    MenuCuisine.reconcilier(restaurantAvant, second, choisis, chef, TOUT);
                    MenuCuisine.remplir(restaurantAvant, second, choisis, viandes);
                }
                memes(cuisineAvant.plats(), restaurantAvant);
            }
        }
    }

    @Test
    void menuPleinLePlatChoisiRemplaceUnPlatDuJeu()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of(), List.of(), VIANDES);
        passe(carte, List.of("ramen"), List.of(), VIANDES);
        memes(List.of("boeuf", "porc", "poulet", "mouton", "ramen"), carte);
        passe(carte, List.of("ramen", "b", "c", "d", "e"), List.of(), VIANDES);
        memes(List.of("boeuf", "ramen", "b", "c", "d"), carte);
        // The last one waits, and enters once a place is free
        retirerMain(carte, "b");
        passe(carte, List.of("ramen", "b", "c", "d", "e"), List.of(), VIANDES);
        memes(List.of("boeuf", "ramen", "c", "d", "e"), carte);
    }

    @Test
    void menuPleinDePlatsDuJoueurLePlatAttend()
    {
        final Carte carte = new Carte(5, "1", "2", "3", "4", "5");
        passe(carte, List.of("ramen"), List.of(), VIANDES);
        memes(List.of("1", "2", "3", "4", "5"), carte);
        retirerMain(carte, "3");
        passe(carte, List.of("ramen"), List.of(), VIANDES);
        memes(List.of("1", "2", "4", "5", "ramen"), carte);
    }

    @Test
    void unPlatDuJeuAussiChoisiNEstPasRemplace()
    {
        final Carte carte = new Carte(2);
        passe(carte, List.of(), List.of(), List.of("boeuf", "porc"));
        passe(carte, List.of("porc", "ramen"), List.of(), List.of());
        memes(List.of("porc", "ramen"), carte);
    }

    @Test
    void platEteintRetireSeulementSiLaCuisineLAvaitMis()
    {
        final Carte carte = new Carte(5, "pain", "tarte");
        passe(carte, List.of("ramen", "tarte"), List.of(), List.of());
        passe(carte, List.of(), List.of(), List.of());
        memes(List.of("pain", "tarte"), carte);
        assertTrue(etat.ajoutes.isEmpty());
    }

    @Test
    void platEteintDansUneCuisineAllumeDansLAutre()
    {
        final Carte carte = new Carte(5, "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        // Cut by the player who chose it, still lit in another kitchen as a chef's dish
        passe(carte, List.of(), List.of("ramen"), List.of());
        memes(List.of("pain", "ramen"), carte);
    }

    @Test
    void platEteintRendSaPlaceAuPlatDuJeuQuIlRemplacait()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of(), List.of(), VIANDES);
        passe(carte, List.of("ramen"), List.of(), VIANDES);
        passe(carte, List.of(), List.of(), VIANDES);
        memes(VIANDES, carte);
        assertTrue(etat.auto.contains("morue"));
    }

    @Test
    void platDuChefEnAttenteNeRemplaceRien()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of(), List.of(), VIANDES);
        passe(carte, List.of(), List.of("sushi"), VIANDES);
        memes(VIANDES, carte);
        // Second rank: a chosen dish takes its place
        final Carte autre = new Carte(5, "1", "2", "3", "4");
        final MenuCuisine.Etat e = new MenuCuisine.Etat();
        MenuCuisine.reconcilier(autre, e, List.of(), List.of("sushi"), TOUT);
        memes(List.of("1", "2", "3", "4", "sushi"), autre);
        MenuCuisine.reconcilier(autre, e, List.of("ramen"), List.of("sushi"), TOUT);
        memes(List.of("1", "2", "3", "4", "ramen"), autre);
    }

    @Test
    void viandesRetireesNeReviennentPas()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of("ramen"), List.of(), List.of("boeuf", "porc"));
        retirerMain(carte, "boeuf");
        retirerMain(carte, "porc");
        for (int i = 0; i < 3; i++)
        {
            passe(carte, List.of("ramen"), List.of(), List.of("boeuf", "porc"));
            memes(List.of("ramen"), carte);
        }
    }

    @Test
    void menuEntierementVideSeRemplit()
    {
        final Carte carte = new Carte(5);
        passe(carte, List.of("ramen"), List.of(), List.of("boeuf", "porc"));
        for (final String plat : carte.plats())
        {
            retirerMain(carte, plat);
        }
        passe(carte, List.of("ramen"), List.of(), List.of("boeuf", "porc"));
        memes(List.of("boeuf", "porc"), carte);
    }

    @Test
    void platRetireAuRestaurantRevientSeulementRallume()
    {
        final Carte carte = new Carte(5, "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        retirerMain(carte, "ramen");
        passe(carte, List.of("ramen"), List.of(), List.of());
        memes(List.of("pain"), carte);
        // Cut
        passe(carte, List.of(), List.of(), List.of());
        memes(List.of("pain"), carte);
        // Lit again
        MenuCuisine.rallume(etat, "ramen");
        passe(carte, List.of("ramen"), List.of(), List.of());
        memes(List.of("pain", "ramen"), carte);
    }

    @Test
    void platRemisALaMainEstAuJoueur()
    {
        final Carte carte = new Carte(5, "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        retirerMain(carte, "ramen");
        carte.ajouter("ramen");
        MenuCuisine.ajouteMain(etat, "ramen");
        passe(carte, List.of(), List.of(), List.of());
        memes(List.of("pain", "ramen"), carte);
    }

    @Test
    void platAbsentSansGesteEstRemis()
    {
        final Carte carte = new Carte(5, "pain");
        passe(carte, List.of("ramen"), List.of(), List.of());
        carte.retirer("ramen");
        passe(carte, List.of("ramen"), List.of(), List.of());
        memes(List.of("pain", "ramen"), carte);
    }

    @Test
    void platRefuseParLeMenuNEntrePas()
    {
        final Carte carte = new Carte(5, "pain");
        MenuCuisine.reconcilier(carte, etat, List.of("pate"), List.of("beurre"), plat -> false);
        memes(List.of("pain"), carte);
    }

    @Test
    void batimentDisparuOublieEtVilleRefondeeNHeriteDeRien()
    {
        final MenuCuisine.Ville ville = new MenuCuisine.Ville();
        ville.allumer(1L, "crafting|ramen");
        ville.restaurant(2L).refuses.add("boeuf");
        ville.restaurant(3L).refuses.add("porc");
        ville.garder(java.util.Set.of(1L), java.util.Set.of(3L));
        assertNull(ville.restaurants.get(2L), "a restaurant rebuilt on the same spot starts afresh");
        assertTrue(ville.restaurants.get(3L).refuses.contains("porc"), "each restaurant keeps its own");
        ville.garder(java.util.Set.of(), java.util.Set.of());
        assertTrue(ville.vide());

        final MenuCuisine data = new MenuCuisine();
        data.ville(7).allumer(1L, "crafting|ramen");
        assertTrue(data.connait(7));
        data.oublier(7);
        assertFalse(data.connait(7));
    }

    @Test
    void lEtatSurvitALaSauvegarde()
    {
        final MenuCuisine data = new MenuCuisine();
        final MenuCuisine.Ville ville = data.ville(7);
        ville.allumer(1L, "crafting|b");
        ville.allumer(1L, "crafting|a");
        final MenuCuisine.Etat e = ville.restaurant(-2L);
        e.ajoutes.add("b");
        e.auto.add("boeuf");
        e.refuses.add("porc");
        e.remplaces.add("morue");
        final MenuCuisine relu = MenuCuisine.load(data.save(new CompoundTag(), null), null);
        assertEquals(List.of("crafting|b", "crafting|a"), List.copyOf(relu.ville(7).allumes.get(1L)), "the order they were lit in");
        final MenuCuisine.Etat r = relu.ville(7).restaurants.get(-2L);
        assertEquals(List.of("b"), List.copyOf(r.ajoutes));
        assertEquals(List.of("boeuf"), List.copyOf(r.auto));
        assertEquals(List.of("porc"), List.copyOf(r.refuses));
        assertEquals(List.of("morue"), List.copyOf(r.remplaces));
    }
}
