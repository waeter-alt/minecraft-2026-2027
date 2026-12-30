package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * A dish lit in the kitchen joins the restaurant's menu by itself, and leaves it once cut. Who put each dish there is
 * kept (the kitchen, the game's own filling, or the player when neither did), so nothing the player put is ever taken
 * off, and nothing he took off comes back. Rules first (on dish names, tested without the game), then the town around them.
 * <p>
 * The dishes a player lit come first. The chef's, lit from the start, only take the room that is left. The kitchen always
 * leaves one place to a dish it did not add, as long as the player took nothing off: its dishes may lack ingredients for
 * ever, and a menu of nothing else would starve the town.
 */
public final class MenuCuisine extends SavedData
{
    private static final String NAME = "interregne_menu_cuisine";

    /** A restaurant's menu, by dish name. */
    interface Menu
    {
        Collection<String> plats();

        int places();

        void ajouter(String plat);

        void retirer(String plat);
    }

    /** What is known of a restaurant's dishes. */
    static final class Etat
    {
        /** Put there by the kitchen. */
        final LinkedHashSet<String> ajoutes = new LinkedHashSet<>();
        /** Put there by the game ({@link Kitchen}: the cooked form of the raw food in stock). */
        final LinkedHashSet<String> auto = new LinkedHashSet<>();
        /** Taken off by a player. */
        final LinkedHashSet<String> refuses = new LinkedHashSet<>();
        /** The game's dishes a lit dish took the place of, the last one last. */
        final LinkedHashSet<String> remplaces = new LinkedHashSet<>();

        /** A dish that left the menu without a player's click (hut rebuilt, crash between two saves) is nobody's any more. */
        private void suivre(final Menu menu)
        {
            ajoutes.retainAll(menu.plats());
            auto.retainAll(menu.plats());
        }

        CompoundTag save()
        {
            final CompoundTag tag = new CompoundTag();
            tag.put("ajoutes", noms(ajoutes));
            tag.put("auto", noms(auto));
            tag.put("refuses", noms(refuses));
            tag.put("remplaces", noms(remplaces));
            return tag;
        }

        static Etat load(final CompoundTag tag)
        {
            final Etat etat = new Etat();
            lire(tag, "ajoutes", etat.ajoutes);
            lire(tag, "auto", etat.auto);
            lire(tag, "refuses", etat.refuses);
            lire(tag, "remplaces", etat.remplaces);
            return etat;
        }
    }

    /** A town: the recipes players lit in each kitchen, and its restaurants, by position. */
    static final class Ville
    {
        final Map<Long, LinkedHashSet<String>> allumes = new LinkedHashMap<>();
        final Map<Long, Etat> restaurants = new LinkedHashMap<>();

        void allumer(final long cuisine, final String recette)
        {
            allumes.computeIfAbsent(cuisine, k -> new LinkedHashSet<>()).add(recette);
        }

        void eteindre(final long cuisine, final String recette)
        {
            final Set<String> recettes = allumes.get(cuisine);
            if (recettes != null)
            {
                recettes.remove(recette);
            }
        }

        Etat restaurant(final long pos)
        {
            return restaurants.computeIfAbsent(pos, k -> new Etat());
        }

        /** Forgets every hut but these. */
        void garder(final Set<Long> cuisines, final Set<Long> restos)
        {
            allumes.keySet().retainAll(cuisines);
            restaurants.keySet().retainAll(restos);
        }

        boolean vide()
        {
            return allumes.isEmpty() && restaurants.isEmpty();
        }
    }

    // --- The rules ---

    /**
     * Brings the menu in line with the dishes lit in the town's kitchens.
     *
     * @param choisis lit by a player, in the order he lit them
     * @param chef    lit from the start
     * @param accepte whether the restaurant lets this dish on its menu at all
     */
    static void reconcilier(final Menu menu, final Etat etat, final List<String> choisis, final List<String> chef, final Predicate<String> accepte)
    {
        etat.suivre(menu);
        int liberees = 0;
        for (final String plat : List.copyOf(etat.ajoutes))
        {
            if (!choisis.contains(plat) && !chef.contains(plat))
            {
                menu.retirer(plat);
                etat.ajoutes.remove(plat);
                liberees++;
            }
        }
        for (final String plat : choisis)
        {
            if (voulu(menu, etat, plat, accepte))
            {
                placer(menu, etat, plat, choisis);
            }
        }
        for (final String plat : List.copyOf(etat.remplaces).reversed())
        {
            if (liberees > 0 && menu.plats().size() < menu.places())
            {
                etat.remplaces.remove(plat);
                if (!menu.plats().contains(plat) && !etat.refuses.contains(plat))
                {
                    menu.ajouter(plat);
                    etat.auto.add(plat);
                    liberees--;
                }
            }
        }
        for (final String plat : chef)
        {
            if (voulu(menu, etat, plat, accepte) && placeLibre(menu, etat))
            {
                ajouter(menu, etat, plat);
            }
        }
    }

    private static boolean voulu(final Menu menu, final Etat etat, final String plat, final Predicate<String> accepte)
    {
        return !menu.plats().contains(plat) && !etat.refuses.contains(plat) && accepte.test(plat);
    }

    /** A place the kitchen may take: the last one stays for a dish it did not add, unless the player took dishes off himself. */
    private static boolean placeLibre(final Menu menu, final Etat etat)
    {
        final int servis = menu.plats().size();
        return servis < menu.places() - 1 || servis < menu.places() && (!etat.refuses.isEmpty() || !queCuisine(menu, etat));
    }

    private static boolean queCuisine(final Menu menu, final Etat etat)
    {
        return etat.ajoutes.containsAll(menu.plats());
    }

    private static void ajouter(final Menu menu, final Etat etat, final String plat)
    {
        menu.ajouter(plat);
        etat.ajoutes.add(plat);
    }

    /**
     * Puts a dish the player lit on the menu. When it is full, the dish takes the place of a chef's dish, else of a dish the
     * game put there itself (never one of the player's), of which one always stays; otherwise it waits.
     */
    private static void placer(final Menu menu, final Etat etat, final String plat, final List<String> choisis)
    {
        if (placeLibre(menu, etat))
        {
            ajouter(menu, etat, plat);
            return;
        }
        final String chef = dernier(etat.ajoutes, choisis);
        if (chef != null)
        {
            menu.retirer(chef);
            etat.ajoutes.remove(chef);
            ajouter(menu, etat, plat);
            return;
        }
        // Q2: these lines alone make a lit dish replace one of the game's
        final String duJeu = etat.auto.size() > 1 ? dernier(etat.auto, choisis) : null;
        if (duJeu != null)
        {
            menu.retirer(duJeu);
            etat.auto.remove(duJeu);
            etat.remplaces.remove(duJeu);
            etat.remplaces.add(duJeu);
            ajouter(menu, etat, plat);
        }
    }

    /** The last of these dishes that no player chose. */
    @Nullable
    private static String dernier(final Collection<String> plats, final List<String> choisis)
    {
        String dernier = null;
        for (final String plat : plats)
        {
            dernier = choisis.contains(plat) ? dernier : plat;
        }
        return dernier;
    }

    /** Whether the game still fills this menu: empty, or holding nothing but the kitchen's dishes. */
    static boolean aRemplir(final Menu menu, @Nullable final Etat etat)
    {
        return menu.plats().isEmpty() || etat != null && queCuisine(menu, etat);
    }

    /**
     * The game's own filling, with the cooked form of the raw food in stock. What the player took off is skipped, except
     * on an empty menu: that one feeds nobody.
     */
    static void remplir(final Menu menu, final Etat etat, final List<String> choisis, final List<String> cuits)
    {
        etat.suivre(menu);
        if (!aRemplir(menu, etat))
        {
            return;
        }
        final boolean vide = menu.plats().isEmpty();
        if (vide)
        {
            etat.remplaces.clear();
        }
        for (final String plat : cuits)
        {
            if (menu.plats().contains(plat) || !vide && etat.refuses.contains(plat))
            {
                continue;
            }
            if (menu.plats().size() >= menu.places())
            {
                // The chef's dishes only have the room left: they give way, so the menu is the same whichever hut came first
                final String chef = etat.refuses.isEmpty() ? dernier(etat.ajoutes, choisis) : null;
                if (chef == null)
                {
                    return;
                }
                menu.retirer(chef);
                etat.ajoutes.remove(chef);
            }
            menu.ajouter(plat);
            etat.auto.add(plat);
        }
    }

    /** A player put this dish on the menu: it is his. */
    static void ajouteMain(final Etat etat, final String plat)
    {
        oublier(etat, plat);
        etat.refuses.remove(plat);
    }

    /** A player took this dish off the menu: it does not come back by itself. */
    static void retireMain(final Etat etat, final String plat)
    {
        oublier(etat, plat);
        etat.refuses.add(plat);
    }

    private static void oublier(final Etat etat, final String plat)
    {
        etat.ajoutes.remove(plat);
        etat.auto.remove(plat);
        etat.remplaces.remove(plat);
    }

    /** A player lit this dish: he wants it again. */
    static void rallume(final Etat etat, final String plat)
    {
        etat.refuses.remove(plat);
    }

    /**
     * The dishes whose stock the restaurant waits for before it cooks for the players: not the kitchen's, which may never
     * be made.
     */
    static List<String> aTenirEnStock(final Collection<String> plats, @Nullable final Etat etat)
    {
        return plats.stream().filter(plat -> etat == null || !etat.ajoutes.contains(plat)).toList();
    }

    // --- The town ---

    private final Map<Integer, Ville> villes = new HashMap<>();

    static MenuCuisine get(final ServerLevel level)
    {
        return level.getDataStorage().computeIfAbsent(new Factory<>(MenuCuisine::new, MenuCuisine::load, null), NAME);
    }

    Ville ville(final int colony)
    {
        return villes.computeIfAbsent(colony, k -> new Ville());
    }

    boolean connait(final int colony)
    {
        return villes.containsKey(colony);
    }

    void oublier(final int colony)
    {
        if (villes.remove(colony) != null)
        {
            setDirty();
        }
    }

    /** A deleted town: the next one of this id starts afresh. */
    public static void forget(final MinecraftServer server, final int colony)
    {
        get(server.overworld()).oublier(colony);
    }

    /** Whether anything is kept under this id. */
    public static boolean knows(final MinecraftServer server, final int colony)
    {
        return get(server.overworld()).connait(colony);
    }

    /** Forgets one restaurant's dishes (test scenarios). */
    public static void forget(final IBuilding restaurant)
    {
        if (restaurant.getColony().getWorld() instanceof ServerLevel level)
        {
            final Ville ville = get(level).villes.get(restaurant.getColony().getID());
            if (ville != null)
            {
                ville.restaurants.remove(restaurant.getPosition().asLong());
            }
        }
    }

    /** How many dishes of this menu the game put there itself. */
    public static int duJeu(final IBuilding restaurant)
    {
        final Etat etat = etat(restaurant);
        return etat == null ? 0 : etat.auto.size();
    }

    @Nullable
    static Etat etat(final IBuilding restaurant)
    {
        final IColony colony = restaurant.getColony();
        final Ville ville = colony.getWorld() instanceof ServerLevel level ? get(level).villes.get(colony.getID()) : null;
        return ville == null ? null : ville.restaurants.get(restaurant.getPosition().asLong());
    }

    /** MineColonies' menu, seen by dish name. */
    private record Carte(IBuilding restaurant, RestaurantMenuModule module) implements Menu
    {
        @Override
        public Collection<String> plats()
        {
            final Set<String> plats = new LinkedHashSet<>();
            for (final ItemStorage plat : module.getMenu())
            {
                plats.add(nom(plat.getItemStack()));
            }
            return plats;
        }

        @Override
        public int places()
        {
            return restaurant.getBuildingLevel() * RestaurantMenuModule.STOCK_PER_LEVEL;
        }

        @Override
        public void ajouter(final String plat)
        {
            module.addMenuItem(pile(plat));
        }

        @Override
        public void retirer(final String plat)
        {
            for (final ItemStorage servi : List.copyOf(module.getMenu()))
            {
                if (nom(servi.getItemStack()).equals(plat))
                {
                    enlever(restaurant, module, servi.getItemStack());
                }
            }
        }
    }

    /**
     * Takes a dish off a menu, with what the restaurant had ordered for it. MineColonies means to cancel that order but looks
     * for it among the {@code Stack} ones, while the menu orders {@code MinimumStack}: it would be cooked and delivered all the
     * same. The raw form it may have ordered instead goes too; an order another dish or a minimum stock still wants is made
     * again by the next colony tick.
     */
    private static void enlever(final IBuilding building, final RestaurantMenuModule module, final ItemStack plat)
    {
        module.removeMenuItem(plat);
        final var four = com.minecolonies.api.MinecoloniesAPIProxy.getInstance().getFurnaceRecipes().getFirstSmeltingRecipeByResult(new ItemStorage(plat));
        final ItemStack cru = four == null || four.getInput().isEmpty() ? ItemStack.EMPTY : four.getInput().get(0).getItemStack();
        final var requetes = building.getColony().getRequestManager();
        for (final var jeton : List.copyOf(building.getOpenRequestsByRequestableType().getOrDefault(
          com.google.common.reflect.TypeToken.of(com.minecolonies.api.colony.requestsystem.requestable.MinimumStack.class), List.of())))
        {
            final var requete = requetes.getRequestForToken(jeton);
            if (requete != null && requete.getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.MinimumStack voulu
                  && (ItemStack.isSameItem(voulu.getStack(), plat) || !cru.isEmpty() && ItemStack.isSameItem(voulu.getStack(), cru)))
            {
                requetes.updateRequestState(jeton, com.minecolonies.api.colony.requestsystem.request.RequestState.CANCELLED);
            }
        }
    }

    /**
     * The first dish on in this kitchen that a restaurant ordered and whose ingredients nobody can bring; empty for none. The
     * order itself reads as taken in charge by the kitchen: it is what the kitchen asks for in turn that waits.
     */
    static String bloque(final ServerLevel level, final IBuilding cuisine, final AbstractCraftingBuildingModule module)
    {
        final Set<String> bloques = new HashSet<>();
        final var requetes = cuisine.getColony().getRequestManager();
        for (final Carte carte : restaurants(cuisine.getColony()))
        {
            for (final var jeton : List.copyOf(carte.restaurant().getOpenRequestsByRequestableType().getOrDefault(
              com.google.common.reflect.TypeToken.of(com.minecolonies.api.colony.requestsystem.requestable.MinimumStack.class), List.of())))
            {
                final var requete = requetes.getRequestForToken(jeton);
                if (requete != null && requete.getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.MinimumStack voulu
                      && coincee(requetes, requete, 0))
                {
                    bloques.add(nom(voulu.getStack()));
                }
            }
        }
        if (bloques.isEmpty())
        {
            return "";
        }
        return ArtisanRecipes.catalogue(level, module).stream()
          .filter(r -> bloques.contains(plat(r)) && ArtisanRecipes.state(cuisine, module, r) == RecipeLevels.State.ON)
          .map(MenuCuisine::plat).findFirst().orElse("");
    }

    /** Whether this request, or one it depends on, waits for a player. */
    private static boolean coincee(final com.minecolonies.api.colony.requestsystem.manager.IRequestManager requetes,
      final com.minecolonies.api.colony.requestsystem.request.IRequest<?> requete, final int profondeur)
    {
        final var attendu = requete.getId();
        if (requetes.getPlayerResolver().getAllAssignedRequests().contains(attendu) || requetes.getRetryingRequestResolver().getAllAssignedRequests().contains(attendu))
        {
            return true;
        }
        if (profondeur < 10)
        {
            for (final var enfant : List.copyOf(requete.getChildren()))
            {
                final var suite = requetes.getRequestForToken(enfant);
                if (suite != null && coincee(requetes, suite, profondeur + 1))
                {
                    return true;
                }
            }
        }
        return false;
    }

    static String nom(final ItemStack plat)
    {
        return BuiltInRegistries.ITEM.getKey(plat.getItem()).toString();
    }

    private static ItemStack pile(final String plat)
    {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(plat)));
    }

    /** The town's restaurants standing, with their menu. */
    private static List<Carte> restaurants(final IColony colony)
    {
        final List<Carte> restaurants = new ArrayList<>();
        for (final IBuilding building : batis(colony, Huts.COOK))
        {
            final RestaurantMenuModule module = building.getFirstModuleOccurance(RestaurantMenuModule.class);
            if (module != null)
            {
                restaurants.add(new Carte(building, module));
            }
        }
        return restaurants;
    }

    private static List<IBuilding> batis(final IColony colony, final String type)
    {
        final List<IBuilding> batis = new ArrayList<>();
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingLevel() > 0 && Huts.id(building).equals(type))
            {
                batis.add(building);
            }
        }
        return batis;
    }

    /** What the menu of a restaurant of this level may hold: the list its page offers. */
    private static Predicate<String> accepte(final int niveau)
    {
        final Set<String> plats = new HashSet<>();
        return plat -> {
            if (plats.isEmpty())
            {
                for (final ItemStorage mangeable : IColonyManager.getInstance().getCompatibilityManager().getEdibles(niveau - 1))
                {
                    plats.add(nom(mangeable.getItemStack()));
                }
            }
            return plats.contains(plat);
        };
    }

    /** What the town's best restaurant lets on its menu, or a first one when there is none yet. */
    private static Predicate<String> accepte(final IColony colony)
    {
        int niveau = 1;
        for (final Carte restaurant : restaurants(colony))
        {
            niveau = Math.max(niveau, restaurant.restaurant().getBuildingLevel());
        }
        return accepte(niveau);
    }

    private static String cle(final AbstractCraftingBuildingModule module, final ArtisanRecipes.Entry recette)
    {
        return module.getId() + "|" + recette.key();
    }

    private static String plat(final ArtisanRecipes.Entry recette)
    {
        return nom(recette.shown().getPrimaryOutput());
    }

    /**
     * Every 100 ticks for each town, staffed or not and wherever the players are: a menu needs no loaded chunk.
     */
    public static void tick(final IColony colony)
    {
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return;
        }
        final MenuCuisine data = get(level);
        final List<IBuilding> cuisines = batis(colony, ArtisanRecipes.KITCHEN);
        if (cuisines.isEmpty() && !data.connait(colony.getID()))
        {
            return;
        }
        final List<Carte> restaurants = restaurants(colony);
        final Ville ville = data.ville(colony.getID());
        ville.garder(positions(cuisines), positions(restaurants.stream().map(Carte::restaurant).toList()));
        if (!restaurants.isEmpty())
        {
            final List<String> choisis = choisis(level, ville, cuisines);
            final List<String> chef = duChef(level, cuisines, choisis);
            for (final Carte restaurant : restaurants)
            {
                reconcilier(restaurant, ville.restaurant(restaurant.restaurant().getPosition().asLong()), choisis, chef,
                  accepte(restaurant.restaurant().getBuildingLevel()));
            }
        }
        if (ville.vide())
        {
            data.villes.remove(colony.getID());
        }
        data.setDirty();
    }

    private static Set<Long> positions(final List<IBuilding> batis)
    {
        final Set<Long> positions = new HashSet<>();
        for (final IBuilding building : batis)
        {
            positions.add(building.getPosition().asLong());
        }
        return positions;
    }

    /** The dishes players lit and that are still on, in the order they were lit. */
    private static List<String> choisis(final ServerLevel level, final Ville ville, final List<IBuilding> cuisines)
    {
        final Map<Long, Map<String, String>> allumes = new HashMap<>();
        for (final IBuilding cuisine : cuisines)
        {
            final long pos = cuisine.getPosition().asLong();
            final Set<String> voulues = ville.allumes.get(pos);
            if (voulues == null || voulues.isEmpty())
            {
                continue;
            }
            final Map<String, String> plats = new HashMap<>();
            for (final AbstractCraftingBuildingModule module : ArtisanRecipes.modules(cuisine))
            {
                final Set<String> actives = ArtisanRecipes.actives(module);
                for (final ArtisanRecipes.Entry recette : ArtisanRecipes.catalogue(level, module))
                {
                    if (voulues.contains(cle(module, recette)) && ArtisanRecipes.allumee(cuisine, actives, recette))
                    {
                        plats.put(cle(module, recette), plat(recette));
                    }
                }
            }
            allumes.put(pos, plats);
        }
        final Set<String> choisis = new LinkedHashSet<>();
        ville.allumes.forEach((pos, recettes) -> {
            for (final String recette : recettes)
            {
                final String plat = allumes.getOrDefault(pos, Map.of()).get(recette);
                if (plat != null)
                {
                    choisis.add(plat);
                }
            }
        });
        return List.copyOf(choisis);
    }

    /** The chef's own dishes, on from the start, that no player cut or chose (not what a furnace cooks: the game's filling has it). */
    private static List<String> duChef(final ServerLevel level, final List<IBuilding> cuisines, final List<String> choisis)
    {
        final Set<String> chef = new LinkedHashSet<>();
        for (final IBuilding cuisine : cuisines)
        {
            for (final AbstractCraftingBuildingModule module : ArtisanRecipes.modules(cuisine))
            {
                final Set<String> actives = ArtisanRecipes.actives(module);
                for (final ArtisanRecipes.Entry recette : ArtisanRecipes.catalogue(level, module))
                {
                    if (recette.custom() && recette.shown().getIntermediate() == Blocks.AIR && !recette.shown().getPrimaryOutput().isEmpty()
                          && ArtisanRecipes.allumee(cuisine, actives, recette))
                    {
                        chef.add(plat(recette));
                    }
                }
            }
        }
        chef.removeAll(choisis);
        return List.copyOf(chef);
    }

    /**
     * A player switched a recipe of a crafter: a kitchen's dish joins the menu, or leaves it, at once.
     *
     * @return whether he lit a dish the town's restaurant can serve
     */
    static boolean bascule(final IColony colony, final IBuilding building, final AbstractCraftingBuildingModule module, final ArtisanRecipes.Entry recette, final boolean on)
    {
        if (!(colony.getWorld() instanceof ServerLevel level) || !Huts.id(building).equals(ArtisanRecipes.KITCHEN))
        {
            return false;
        }
        final Ville ville = get(level).ville(colony.getID());
        final long pos = building.getPosition().asLong();
        if (on)
        {
            ville.allumer(pos, cle(module, recette));
            ville.restaurants.values().forEach(etat -> rallume(etat, plat(recette)));
        }
        else
        {
            ville.eteindre(pos, cle(module, recette));
        }
        tick(colony);
        return on && accepte(colony).test(plat(recette));
    }

    /**
     * A player's click on the menu page. The only place a dish is noted as taken off: a dish that disappears any other way
     * is put back.
     */
    static void geste(final IColony colony, final IBuilding building, final RestaurantMenuModule module, final ItemStack plat, final boolean ajoute)
    {
        final boolean restaurant = Huts.id(building).equals(Huts.COOK) && building.getBuildingLevel() > 0 && colony.getWorld() instanceof ServerLevel;
        if (ajoute)
        {
            if (module.getMenu().size() >= building.getBuildingLevel() * RestaurantMenuModule.STOCK_PER_LEVEL)
            {
                // Another member just took the last place: the page gets the real menu back
                module.markDirty();
                return;
            }
            module.addMenuItem(plat);
        }
        else
        {
            enlever(building, module, plat);
        }
        // The nether mine has the same page, with no kitchen behind it
        if (restaurant)
        {
            final Etat etat = get((ServerLevel) colony.getWorld()).ville(colony.getID()).restaurant(building.getPosition().asLong());
            if (ajoute)
            {
                ajouteMain(etat, nom(plat));
            }
            else
            {
                retireMain(etat, nom(plat));
            }
            tick(colony);
        }
    }

    /** Whether {@link Kitchen} has this menu to fill. */
    static boolean aRemplir(final IBuilding restaurant, final RestaurantMenuModule module)
    {
        return aRemplir(new Carte(restaurant, module), etat(restaurant));
    }

    static void remplir(final IBuilding restaurant, final RestaurantMenuModule module, final List<String> cuits)
    {
        final IColony colony = restaurant.getColony();
        if (cuits.isEmpty() || !(colony.getWorld() instanceof ServerLevel level))
        {
            return;
        }
        final MenuCuisine data = get(level);
        final Ville ville = data.ville(colony.getID());
        remplir(new Carte(restaurant, module), ville.restaurant(restaurant.getPosition().asLong()), choisis(level, ville, batis(colony, ArtisanRecipes.KITCHEN)), cuits);
        data.setDirty();
    }

    // --- What the kitchen's page shows ---

    /**
     * The dishes lit that no restaurant serves, by name: the page says what to do.
     *
     * @param plein for want of room; else those a restaurant with a place left keeps it from, for what the game cooks
     */
    static Set<String> enAttente(final IColony colony, final boolean plein)
    {
        final Set<String> attente = new HashSet<>();
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return attente;
        }
        final List<Carte> restaurants = restaurants(colony);
        final List<IBuilding> cuisines = batis(colony, ArtisanRecipes.KITCHEN);
        if (restaurants.isEmpty() || cuisines.isEmpty())
        {
            return attente;
        }
        final List<String> choisis = choisis(level, get(level).villes.getOrDefault(colony.getID(), new Ville()), cuisines);
        final List<String> allumes = new ArrayList<>(choisis);
        allumes.addAll(duChef(level, cuisines, choisis));
        final Set<String> servis = new HashSet<>();
        for (final Carte restaurant : restaurants)
        {
            servis.addAll(restaurant.plats());
            if (restaurant.plats().size() < restaurant.places() == plein)
            {
                continue;
            }
            final Etat etat = etat(restaurant.restaurant());
            final Predicate<String> accepte = accepte(restaurant.restaurant().getBuildingLevel());
            for (final String plat : allumes)
            {
                if ((etat == null || !etat.refuses.contains(plat)) && accepte.test(plat))
                {
                    attente.add(plat);
                }
            }
        }
        attente.removeAll(servis);
        return attente;
    }

    /**
     * The dish to point at for a player who has not lit any: off, within the kitchen's level, one the menu takes, and one
     * the warehouse has the ingredients of if there is any; then the one that feeds best, never a nibble like dried kelp when
     * a real meal is offered. Empty when there is none.
     */
    static String vise(final ServerLevel level, final IBuilding cuisine, final AbstractCraftingBuildingModule module)
    {
        if (!Huts.id(cuisine).equals(ArtisanRecipes.KITCHEN))
        {
            return "";
        }
        final Predicate<String> accepte = accepte(cuisine.getColony());
        final Map<Item, Integer> stock = stock(cuisine.getColony(), cuisine);
        String vise = "";
        int mieux = -1;
        for (final ArtisanRecipes.Entry recette : ArtisanRecipes.catalogue(level, module))
        {
            if (ArtisanRecipes.state(cuisine, module, recette) != RecipeLevels.State.OFF || !accepte.test(plat(recette)))
            {
                continue;
            }
            final int note = nutrition(recette) + (manque(recette, stock).isEmpty() ? 1_000 : 0);
            if (note > mieux)
            {
                mieux = note;
                vise = recette.key();
            }
        }
        return vise;
    }

    /** What the town's warehouse holds, with what was already brought to this kitchen or to its cooks, by item. */
    static Map<Item, Integer> stock(final IColony colony, final IBuilding cuisine)
    {
        final Map<Item, Integer> stock = new HashMap<>();
        compter(stock, CrateStores.warehouseRacks(colony));
        compter(stock, cuisine.getItemHandlerCap());
        cuisine.getAllAssignedCitizen().forEach(cuisinier -> compter(stock, cuisinier.getInventory()));
        return stock;
    }

    private static void compter(final Map<Item, Integer> stock, @Nullable final IItemHandler ou)
    {
        for (int slot = 0; ou != null && slot < ou.getSlots(); slot++)
        {
            final ItemStack stack = ou.getStackInSlot(slot);
            stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
    }

    /** What this stock lacks to make this recipe once, by the variant that lacks the least; empty when it can. */
    static List<ItemStack> manque(final ArtisanRecipes.Entry recette, final Map<Item, Integer> stock)
    {
        List<ItemStack> mieux = null;
        for (final IRecipeStorage variante : recette.variants())
        {
            final List<ItemStack> manque = new ArrayList<>();
            for (final ItemStorage un : variante.getCleanedInput())
            {
                final int reste = un.getAmount() - stock.getOrDefault(un.getItem(), 0);
                if (reste > 0)
                {
                    manque.add(un.getItemStack().copyWithCount(reste));
                }
            }
            mieux = mieux == null || manque.size() < mieux.size() ? manque : mieux;
        }
        return mieux == null ? List.of() : mieux;
    }

    /** Whether a restaurant of the highest level would serve it: a dish, not one of the kitchen's other recipes. */
    static Predicate<String> mangeable()
    {
        return accepte(RecipeLevels.MAX);
    }

    private static int nutrition(final ArtisanRecipes.Entry recette)
    {
        final var repas = recette.shown().getPrimaryOutput().get(net.minecraft.core.component.DataComponents.FOOD);
        return repas == null ? 0 : repas.nutrition();
    }

    /** {@link #vise} for a kitchen that is not built (UiShot): the first meal off that a first restaurant would take. */
    static boolean servable(final ArtisanRecipes.Entry recette)
    {
        return nutrition(recette) >= 5 && accepte(1).test(plat(recette));
    }

    // --- Saved with the world ---

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ListTag liste = new ListTag();
        villes.forEach((id, ville) -> {
            final CompoundTag une = new CompoundTag();
            une.putInt("ville", id);
            final ListTag cuisines = new ListTag();
            ville.allumes.forEach((pos, recettes) -> {
                final CompoundTag cuisine = new CompoundTag();
                cuisine.putLong("pos", pos);
                cuisine.put("allumes", noms(recettes));
                cuisines.add(cuisine);
            });
            une.put("cuisines", cuisines);
            final ListTag restaurants = new ListTag();
            ville.restaurants.forEach((pos, etat) -> {
                final CompoundTag restaurant = etat.save();
                restaurant.putLong("pos", pos);
                restaurants.add(restaurant);
            });
            une.put("restaurants", restaurants);
            liste.add(une);
        });
        tag.put("villes", liste);
        return tag;
    }

    static MenuCuisine load(final CompoundTag tag, @Nullable final HolderLookup.Provider provider)
    {
        final MenuCuisine data = new MenuCuisine();
        for (final Tag une : tag.getList("villes", Tag.TAG_COMPOUND))
        {
            final Ville ville = data.ville(((CompoundTag) une).getInt("ville"));
            for (final Tag cuisine : ((CompoundTag) une).getList("cuisines", Tag.TAG_COMPOUND))
            {
                final LinkedHashSet<String> recettes = new LinkedHashSet<>();
                lire((CompoundTag) cuisine, "allumes", recettes);
                ville.allumes.put(((CompoundTag) cuisine).getLong("pos"), recettes);
            }
            for (final Tag restaurant : ((CompoundTag) une).getList("restaurants", Tag.TAG_COMPOUND))
            {
                ville.restaurants.put(((CompoundTag) restaurant).getLong("pos"), Etat.load((CompoundTag) restaurant));
            }
        }
        return data;
    }

    private static ListTag noms(final Collection<String> noms)
    {
        final ListTag liste = new ListTag();
        noms.forEach(nom -> liste.add(StringTag.valueOf(nom)));
        return liste;
    }

    private static void lire(final CompoundTag tag, final String cle, final Collection<String> dans)
    {
        for (final Tag nom : tag.getList(cle, Tag.TAG_STRING))
        {
            dans.add(nom.getAsString());
        }
    }
}
