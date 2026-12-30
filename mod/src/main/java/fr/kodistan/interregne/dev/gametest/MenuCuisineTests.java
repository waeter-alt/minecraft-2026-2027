package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.production.ArtisanNetwork;
import fr.kodistan.interregne.production.ArtisanRecipes;
import fr.kodistan.interregne.production.Kitchen;
import fr.kodistan.interregne.production.MenuCuisine;
import fr.kodistan.interregne.production.RecipeLevels;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A dish lit in the kitchen joins the restaurant's menu: real MineColonies towns, kitchens and restaurants set down by
 * hand, players asking as the two pages do. The rules themselves are in {@code MenuCuisineTest}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class MenuCuisineTests
{
    private static final List<Item> CRUS = List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.MUTTON, Items.COD);
    private static final Set<Item> CUITS = Set.of(Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN, Items.COOKED_MUTTON, Items.COOKED_COD);

    private MenuCuisineTests()
    {
    }

    /** Towns and players put away at the end, whatever happened. */
    private static final class Scene implements AutoCloseable
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final ServerPlayer player;
        IColony town;
        private final List<ServerPlayer> players = new ArrayList<>();
        private final List<BlockPos> placed = new ArrayList<>();

        Scene(final GameTestHelper helper, final String name)
        {
            this.helper = helper;
            level = helper.getLevel();
            player = joueur();
            fonder(name);
        }

        ServerPlayer joueur()
        {
            final ServerPlayer joueur = OrPorteTests.joueur(helper, 0);
            players.add(joueur);
            return joueur;
        }

        void fonder(final String name)
        {
            town = AdminTests.town(helper, player, name, new BlockPos(2, 2, 2));
        }

        IBuilding hut(final Block block, final int x, final int niveau)
        {
            final BlockPos pos = helper.absolutePos(new BlockPos(x, 2, 6));
            poser(pos, block.defaultBlockState());
            block.setPlacedBy(level, pos, level.getBlockState(pos), null, ItemStack.EMPTY);
            IBuilding building = town.getBuildingManager().getBuilding(pos);
            if (building == null && level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding entity)
            {
                building = town.getBuildingManager().addNewBuilding(entity, level);
            }
            ok(building != null, "hutte non enregistrée : " + block);
            building.setBuildingLevel(niveau);
            return building;
        }

        void demolir(final IBuilding building)
        {
            level.removeBlock(building.getPosition(), false);
            town.getBuildingManager().removeBuilding(building, Set.of());
            ok(town.getBuildingManager().getBuilding(building.getPosition()) == null, "la hutte est démolie");
        }

        IItemHandler etagere(final IBuilding building, final int x)
        {
            final BlockPos pos = helper.absolutePos(new BlockPos(x, 2, 9));
            poser(pos, ModBlocks.blockRack.defaultBlockState());
            if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityRack rack))
            {
                throw new GameTestAssertException("pas d'étagère MineColonies posée");
            }
            rack.updateItemStorage();
            building.addContainerPosition(pos);
            return rack.getInventory();
        }

        private void poser(final BlockPos pos, final BlockState state)
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(pos, state, Block.UPDATE_ALL);
            placed.add(pos);
        }

        IBuilding cuisine()
        {
            final IBuilding cuisine = hut(ModBlocks.blockHutKitchen, 6, 1);
            ArtisanRecipes.resync(cuisine);
            ArtisanNetwork.action(player, new ArtisanNetwork.Action(town.getID(), cuisine.getPosition(), "crafting", ArtisanNetwork.Action.OPEN, ""));
            return cuisine;
        }

        IBuilding restaurant()
        {
            return hut(ModBlocks.blockHutCook, 9, 1);
        }

        /** A warehouse holding one stack of each raw meat. */
        IItemHandler entrepot()
        {
            final IItemHandler racks = etagere(hut(ModBlocks.blockHutWareHouse, 12, 1), 12);
            CRUS.forEach(cru -> ItemHandlerHelper.insertItemStacked(racks, new ItemStack(cru, 64), false));
            return racks;
        }

        void clic(final ServerPlayer qui, final IBuilding cuisine, final ArtisanRecipes.Entry recette, final boolean on)
        {
            ArtisanNetwork.action(qui, new ArtisanNetwork.Action(town.getID(), cuisine.getPosition(), "crafting",
              on ? ArtisanNetwork.Action.ON : ArtisanNetwork.Action.OFF, recette.key()));
        }

        void menu(final ServerPlayer qui, final IBuilding restaurant, final Item plat, final boolean ajoute)
        {
            ArtisanNetwork.menu(qui, new ArtisanNetwork.MenuAction(town.getID(), restaurant.getPosition(),
              carte(restaurant).getProducer().getRuntimeID(), new ItemStack(plat), ajoute));
        }

        /** The dishes a kitchen of this level can be told to make: off, and taken by the menu. */
        List<ArtisanRecipes.Entry> plats(final IBuilding cuisine)
        {
            final Set<Item> mangeables = new java.util.HashSet<>();
            for (final ItemStorage plat : IColonyManager.getInstance().getCompatibilityManager().getEdibles(0))
            {
                mangeables.add(plat.getItem());
            }
            return ArtisanRecipes.catalogue(level, crafting(cuisine)).stream()
              .filter(r -> ArtisanRecipes.state(cuisine, crafting(cuisine), r) == RecipeLevels.State.OFF && mangeables.contains(plat(r))).toList();
        }

        CompoundTag page(final IBuilding cuisine)
        {
            return ArtisanNetwork.state(level, cuisine, crafting(cuisine), level.registryAccess());
        }

        @Override
        public void close()
        {
            if (town != null)
            {
                EcoTests.drain(RegionalTreasury.get(level.getServer()), town);
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            placed.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
            players.forEach(ArenaSessionTests::leave);
        }
    }

    private static AbstractCraftingBuildingModule crafting(final IBuilding cuisine)
    {
        final AbstractCraftingBuildingModule module = ArtisanNetwork.module(cuisine, "crafting");
        ok(module != null, "la cuisine a une page de recettes");
        return module;
    }

    private static RestaurantMenuModule carte(final IBuilding restaurant)
    {
        return restaurant.getFirstModuleOccurance(RestaurantMenuModule.class);
    }

    private static Item plat(final ArtisanRecipes.Entry recette)
    {
        return recette.shown().getPrimaryOutput().getItem();
    }

    private static Set<Item> servis(final IBuilding restaurant)
    {
        final Set<Item> servis = new java.util.HashSet<>();
        carte(restaurant).getMenu().forEach(plat -> servis.add(plat.getItem()));
        return servis;
    }

    private static boolean attend(final CompoundTag page, final ArtisanRecipes.Entry recette)
    {
        for (final Tag tag : page.getList("entries", Tag.TAG_COMPOUND))
        {
            if (((CompoundTag) tag).getString("k").equals(recette.key()))
            {
                return ((CompoundTag) tag).getBoolean("a");
            }
        }
        throw new GameTestAssertException(recette.key() + " absent de la page");
    }

    private static int compte(final IItemHandler racks, final Item item)
    {
        int total = 0;
        for (int slot = 0; slot < racks.getSlots(); slot++)
        {
            total += racks.getStackInSlot(slot).is(item) ? racks.getStackInSlot(slot).getCount() : 0;
        }
        return total;
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    /**
     * A level 1 kitchen offers dishes (their list goes in the log), the page points at one of them, lighting it passes
     * the step, and it joins the menu of a restaurant built afterwards, that has no cook. Cut, it leaves.
     */
    @GameTest(template = "empty", batch = "menuCuisine1")
    public static void cuisineAvantRestaurant(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "CuisineAvant"))
        {
            final IBuilding cuisine = s.cuisine();
            final List<ArtisanRecipes.Entry> plats = s.plats(cuisine);
            InterregneMod.LOGGER.info("Plats d'une cuisine de niveau 1 acceptés par un menu de niveau 1 ({}) : {}", plats.size(),
              plats.stream().map(r -> r.key() + " -> " + plat(r)).toList());
            ok(!plats.isEmpty(), "une cuisine de niveau 1 doit offrir au moins un plat");
            final String vise = s.page(cuisine).getString("vise");
            final ArtisanRecipes.Entry recette = plats.stream().filter(r -> r.key().equals(vise)).findFirst()
              .orElseThrow(() -> new GameTestAssertException("plat visé hors de la liste : « " + vise + " »"));
            final var repas = recette.shown().getPrimaryOutput().get(net.minecraft.core.component.DataComponents.FOOD);
            ok(repas != null && repas.nutrition() >= 5, "la flèche propose un vrai repas, pas une bouchée : " + plat(recette));

            final ServerPlayer etranger = s.joueur();
            s.clic(etranger, cuisine, recette, true);
            ok(ArtisanRecipes.state(cuisine, crafting(cuisine), recette) == RecipeLevels.State.OFF, "un inconnu n'allume rien");
            ok(!Tutorial.entry(s.level.getServer(), s.town).actions().contains(Parcours.PLAT), "l'étape n'est pas faite d'avance");

            s.clic(s.player, cuisine, recette, true);
            ok(ArtisanRecipes.state(cuisine, crafting(cuisine), recette) == RecipeLevels.State.ON, "le plat est allumé");
            ok(Tutorial.entry(s.level.getServer(), s.town).actions().contains(Parcours.PLAT), "l'étape du plat est faite");
            ok(!attend(s.page(cuisine), recette), "sans restaurant, la page ne dit rien");
            ok(!s.page(cuisine).getString("vise").equals(vise), "un plat allumé n'est plus visé");

            final IBuilding restaurant = s.restaurant();
            ok(restaurant.getAllAssignedCitizen().isEmpty(), "le restaurant n'a pas de cuisinier");
            MenuCuisine.tick(s.town);
            ok(servis(restaurant).equals(Set.of(plat(recette))), "le plat rejoint le menu : " + servis(restaurant));

            // Rebuilt on the same spot: the menu fills again
            s.demolir(restaurant);
            MenuCuisine.tick(s.town);
            final IBuilding rebati = s.restaurant();
            MenuCuisine.tick(s.town);
            ok(servis(rebati).equals(Set.of(plat(recette))), "restaurant reconstruit : " + servis(rebati));

            s.clic(s.player, cuisine, recette, false);
            ok(servis(rebati).isEmpty(), "le plat éteint quitte le menu : " + servis(rebati));

            s.clic(s.player, cuisine, recette, true);
            ok(servis(rebati).contains(plat(recette)), "rallumé, il revient");
            s.demolir(cuisine);
            MenuCuisine.tick(s.town);
            ok(servis(rebati).isEmpty(), "cuisine démolie : son plat quitte le menu");
        }
        helper.succeed();
    }

    /**
     * The restaurant first, its menu filled by the game: the dish takes one of the game's places, the meats taken off by
     * hand stay off, a dish taken off comes back only once lit again, an emptied menu fills itself.
     */
    @GameTest(template = "empty", batch = "menuCuisine2")
    public static void restaurantAvantCuisine(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "RestaurantAvant"))
        {
            s.entrepot();
            final IBuilding restaurant = s.restaurant();
            Kitchen.tick(restaurant);
            ok(servis(restaurant).equals(CUITS), "le jeu remplit le menu : " + servis(restaurant));

            final IBuilding cuisine = s.cuisine();
            final List<ArtisanRecipes.Entry> plats = s.plats(cuisine).stream().filter(r -> !CUITS.contains(plat(r))).toList();
            ok(!plats.isEmpty(), "il faut un plat");
            final ArtisanRecipes.Entry recette = plats.get(0);
            s.clic(s.player, cuisine, recette, true);
            ok(servis(restaurant).size() == 5 && servis(restaurant).contains(plat(recette)), "le plat choisi prend une place du jeu : " + servis(restaurant));
            ok(!attend(s.page(cuisine), recette), "servi : pas de message");

            // A stranger's click changes nothing
            final Item viande = servis(restaurant).stream().filter(CUITS::contains).findFirst().orElseThrow();
            s.menu(s.joueur(), restaurant, viande, false);
            ok(servis(restaurant).contains(viande), "un inconnu ne touche pas au menu");

            for (final Item cuit : CUITS)
            {
                if (servis(restaurant).contains(cuit))
                {
                    s.menu(s.player, restaurant, cuit, false);
                }
            }
            for (int i = 0; i < 3; i++)
            {
                MenuCuisine.tick(s.town);
                Kitchen.tick(restaurant);
            }
            final Set<Item> reste = servis(restaurant);
            ok(reste.contains(plat(recette)) && !reste.contains(viande), "les viandes retirées ne reviennent pas : " + reste);

            for (final Item servi : servis(restaurant))
            {
                s.menu(s.player, restaurant, servi, false);
            }
            ok(servis(restaurant).isEmpty(), "le menu est vidé à la main : " + servis(restaurant));
            MenuCuisine.tick(s.town);
            Kitchen.tick(restaurant);
            ok(servis(restaurant).equals(CUITS), "un menu vide se remplit : " + servis(restaurant));

            s.clic(s.player, cuisine, recette, false);
            s.clic(s.player, cuisine, recette, true);
            ok(servis(restaurant).contains(plat(recette)), "éteint puis rallumé, il revient");
        }
        helper.succeed();
    }

    /** A menu full of the player's own dishes: the lit dish waits, the page says so, and it enters once a place is free. */
    @GameTest(template = "empty", batch = "menuCuisine3")
    public static void menuPleinDuJoueur(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "MenuPlein"))
        {
            final IBuilding restaurant = s.restaurant();
            final Set<Item> siens = Set.of(Items.APPLE, Items.CARROT, Items.MELON_SLICE, Items.SWEET_BERRIES, Items.COOKED_SALMON);
            siens.forEach(plat -> s.menu(s.player, restaurant, plat, true));
            ok(servis(restaurant).equals(siens), "le joueur compose son menu : " + servis(restaurant));
            s.menu(s.player, restaurant, Items.GLOW_BERRIES, true);
            ok(servis(restaurant).equals(siens), "pas de sixième plat");

            final IBuilding cuisine = s.cuisine();
            final ArtisanRecipes.Entry recette = s.plats(cuisine).stream().filter(r -> !siens.contains(plat(r))).findFirst()
              .orElseThrow(() -> new GameTestAssertException("il faut un plat"));
            s.clic(s.player, cuisine, recette, true);
            ok(servis(restaurant).equals(siens), "un plat du joueur n'est jamais remplacé : " + servis(restaurant));
            ok(attend(s.page(cuisine), recette), "la page dit que le menu est complet");

            s.menu(s.player, restaurant, Items.APPLE, false);
            ok(servis(restaurant).contains(plat(recette)), "une place se libère : le plat entre");
            ok(!attend(s.page(cuisine), recette), "le message disparaît");
        }
        helper.succeed();
    }

    /** Cut, a dish takes its order with it: MineColonies left it open, and the restaurant got 16 of a dish it no longer serves. */
    @GameTest(template = "empty", batch = "menuCuisine3b")
    public static void platCoupeCommandeAnnulee(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "PlatCoupe"))
        {
            final IBuilding restaurant = s.restaurant();
            final IBuilding cuisine = s.cuisine();
            final Set<Item> pris = new HashSet<>();
            final List<ArtisanRecipes.Entry> deux = s.plats(cuisine).stream().filter(r -> pris.add(plat(r))).limit(2).toList();
            deux.forEach(r -> s.clic(s.player, cuisine, r, true));
            // The game orders the dish or its raw form, at random: until both are there
            for (int i = 0; i < 40 && !(commande(restaurant, plat(deux.get(0))) && commande(restaurant, plat(deux.get(1)))); i++)
            {
                carte(restaurant).onColonyTick(s.town);
            }
            ok(commande(restaurant, plat(deux.get(0))) && commande(restaurant, plat(deux.get(1))), "le restaurant commande ses plats");
            s.clic(s.player, cuisine, deux.get(0), false);
            ok(!commande(restaurant, plat(deux.get(0))), "la commande du plat coupé est annulée");
            ok(commande(restaurant, plat(deux.get(1))), "celle de l'autre plat reste");
            s.menu(s.player, restaurant, plat(deux.get(1)), false);
            ok(!commande(restaurant, plat(deux.get(1))), "retiré depuis le restaurant, pareil");
            carte(restaurant).onColonyTick(s.town);
            ok(!commande(restaurant, plat(deux.get(0))) && !commande(restaurant, plat(deux.get(1))), "et rien ne revient");
        }
        helper.succeed();
    }

    /** The kitchen's own window: the dish the restaurant ordered and whose ingredients nobody has. */
    @GameTest(template = "empty", batch = "menuCuisine3d")
    public static void laCuisineDitLePlatBloque(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "PlatBloque"))
        {
            final IBuilding restaurant = s.restaurant();
            final IBuilding cuisine = s.cuisine();
            ok(cuisine.getFirstModuleOccurance(com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule.class)
              .assignCitizen(s.town.getCitizenManager().createAndRegisterCivilianData()), "un chef");
            ok(ArtisanNetwork.bloque(s.level, cuisine).getString("bloque").isEmpty(), "rien de commandé");
            final ArtisanRecipes.Entry plat = s.plats(cuisine).getFirst();
            s.clic(s.player, cuisine, plat, true);
            for (int i = 0; i < 40 && !commande(restaurant, plat(plat)); i++)
            {
                carte(restaurant).onColonyTick(s.town);
            }
            ok(commande(restaurant, plat(plat)), "le restaurant commande le plat");
            final CompoundTag dit = ArtisanNetwork.bloque(s.level, cuisine);
            ok(dit.getString("bloque").equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(plat(plat)).toString())
              && dit.getString("module").equals("crafting"), "la cuisine nomme son plat : " + dit + arbre(s.town, restaurant));
            s.clic(s.player, cuisine, plat, false);
            ok(ArtisanNetwork.bloque(s.level, cuisine).getString("bloque").isEmpty(), "coupé, il n'attend plus rien");
        }
        helper.succeed();
    }

    /** The restaurant's orders and all they depend on, with who has each: what a failure says. */
    private static String arbre(final IColony ville, final IBuilding restaurant)
    {
        final StringBuilder texte = new StringBuilder();
        restaurant.getOpenRequestsByRequestableType().values().forEach(jetons -> jetons.forEach(jeton -> branche(ville, jeton, 1, texte)));
        return texte.toString();
    }

    private static void branche(final IColony ville, final com.minecolonies.api.colony.requestsystem.token.IToken<?> jeton, final int marge, final StringBuilder texte)
    {
        final var manager = ville.getRequestManager();
        final var requete = manager.getRequestForToken(jeton);
        if (requete != null && marge < 8)
        {
            texte.append(" | ").append(">".repeat(marge)).append(requete.getShortDisplayString().getString()).append(' ').append(requete.getState());
            try
            {
                texte.append(' ').append(manager.getResolverForRequest(jeton).getClass().getSimpleName());
            }
            catch (final RuntimeException e)
            {
                texte.append(" personne");
            }
            List.copyOf(requete.getChildren()).forEach(enfant -> branche(ville, enfant, marge + 1, texte));
        }
    }

    private static boolean commande(final IBuilding restaurant, final Item plat)
    {
        return restaurant.getOpenRequestsByRequestableType().values().stream().flatMap(java.util.Collection::stream)
          .map(jeton -> restaurant.getColony().getRequestManager().getRequestForToken(jeton))
          .anyMatch(r -> r != null && r.getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.MinimumStack voulu && voulu.getStack().is(plat));
    }

    /** What the page says of a recipe: a dish or not, and what the warehouse lacks for it. */
    @GameTest(template = "empty", batch = "menuCuisine3c")
    public static void laPageDitCeQuiManque(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "CeQuiManque"))
        {
            final IBuilding cuisine = s.cuisine();
            final IItemHandler placard = cuisine.getTileEntity().getInventory();
            final IItemHandler racks = s.entrepot();
            final ArtisanRecipes.Entry recette = s.plats(cuisine).getFirst();
            final CompoundTag vide = ligne(s.page(cuisine), recette);
            ok(vide.getBoolean("p") && !vide.getList("m", Tag.TAG_COMPOUND).isEmpty(), "un plat, sans ses ingrédients");
            recette.shown().getCleanedInput().forEach(i -> ItemHandlerHelper.insertItemStacked(racks, i.getItemStack().copyWithCount(i.getAmount()), false));
            ok(ligne(s.page(cuisine), recette).getList("m", Tag.TAG_COMPOUND).isEmpty(), "plus rien ne manque");
            // Once a courier has taken them to the kitchen they are no longer in the warehouse, and still not missing
            recette.shown().getCleanedInput().forEach(i -> {
                for (int reste = i.getAmount(), slot = 0; slot < racks.getSlots() && reste > 0; slot++)
                {
                    if (racks.getStackInSlot(slot).is(i.getItem()))
                    {
                        final ItemStack pris = racks.extractItem(slot, reste, false);
                        reste -= pris.getCount();
                        ItemHandlerHelper.insertItemStacked(placard, pris, false);
                    }
                }
                ok(compte(racks, i.getItem()) == 0 || CRUS.contains(i.getItem()), "l'entrepôt n'en a plus");
            });
            ok(ligne(s.page(cuisine), recette).getList("m", Tag.TAG_COMPOUND).isEmpty(), "livré à la cuisine : rien ne manque");
            int autres = 0;
            for (final Tag tag : s.page(cuisine).getList("entries", Tag.TAG_COMPOUND))
            {
                autres += ((CompoundTag) tag).getBoolean("p") ? 0 : 1;
            }
            ok(autres > 0, "les meubles et le lait sont à part");
        }
        helper.succeed();
    }

    private static CompoundTag ligne(final CompoundTag page, final ArtisanRecipes.Entry recette)
    {
        for (final Tag tag : page.getList("entries", Tag.TAG_COMPOUND))
        {
            if (((CompoundTag) tag).getString("k").equals(recette.key()))
            {
                return (CompoundTag) tag;
            }
        }
        throw new GameTestAssertException(recette.key() + " absent de la page");
    }

    /** The last place is kept for what the game cooks: the dish that does not get it must not say the menu is full. */
    @GameTest(template = "empty", batch = "menuCuisine3")
    public static void placeReserveeNestPasUnMenuPlein(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "PlaceReservee"))
        {
            final IBuilding restaurant = s.restaurant();
            final IBuilding cuisine = s.cuisine();
            final Set<Item> pris = new HashSet<>();
            final List<ArtisanRecipes.Entry> cinq = s.plats(cuisine).stream().filter(r -> pris.add(plat(r))).limit(5).toList();
            ok(cinq.size() == 5, "il faut cinq plats : " + cinq.size());
            cinq.forEach(r -> s.clic(s.player, cuisine, r, true));
            ok(servis(restaurant).size() == 4, "une place reste au jeu : " + servis(restaurant));
            ok(cinq.stream().noneMatch(r -> attend(s.page(cuisine), r)), "le menu n'est pas plein, la page ne dit pas le contraire");
            int retenus = 0;
            for (final Tag tag : s.page(cuisine).getList("entries", Tag.TAG_COMPOUND))
            {
                retenus += ((CompoundTag) tag).getBoolean("r") ? 1 : 0;
            }
            ok(retenus >= 1, "la page dit que la place est gardée");
        }
        helper.succeed();
    }

    /** A dish that is never made does not stop the cooking of the players' surplus. */
    @GameTest(template = "empty", batch = "menuCuisine4")
    public static void surplusCuitAvecUnPlatJamaisFabrique(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "Surplus"))
        {
            final IBuilding restaurant = s.restaurant();
            s.menu(s.player, restaurant, Items.COOKED_BEEF, true);
            final IItemHandler placard = s.etagere(restaurant, 9);
            ItemHandlerHelper.insertItemStacked(placard, new ItemStack(Items.COOKED_BEEF, 64 * carte(restaurant).getExpectedStock()), false);
            final IBuilding cuisine = s.cuisine();
            final ArtisanRecipes.Entry recette = s.plats(cuisine).stream().filter(r -> plat(r) != Items.COOKED_BEEF).findFirst()
              .orElseThrow(() -> new GameTestAssertException("il faut un plat"));
            s.clic(s.player, cuisine, recette, true);
            ok(servis(restaurant).contains(plat(recette)), "le plat est au menu, jamais fabriqué");

            s.entrepot();
            final IItemHandler racks = CrateStores.warehouseRacks(s.town);
            final int avant = compte(racks, Items.BEEF) + compte(racks, Items.PORKCHOP);
            Kitchen.cookSurplus(s.town, restaurant);
            ok(compte(racks, Items.BEEF) + compte(racks, Items.PORKCHOP) < avant, "le surplus est cuit pour les joueurs");

            // The player's own dish, never made: the restaurant still waits for it, as before
            s.menu(s.player, restaurant, Items.COOKED_RABBIT, true);
            final int cru = CRUS.stream().mapToInt(item -> compte(racks, item)).sum();
            Kitchen.cookSurplus(s.town, restaurant);
            ok(CRUS.stream().mapToInt(item -> compte(racks, item)).sum() == cru, "un plat du joueur en manque passe avant le surplus");
        }
        helper.succeed();
    }

    /** The chef's dishes, on from level 4: they take the room left, replace nothing, and give way to a chosen dish. */
    @GameTest(template = "empty", batch = "menuCuisine5")
    public static void platsDuChefEnSecondRang(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "Chef"))
        {
            final IBuilding cuisine = s.cuisine();
            final AbstractCraftingBuildingModule module = crafting(cuisine);
            cuisine.setBuildingLevel(4);
            module.checkForWorkerSpecificRecipes();
            ArtisanRecipes.sync(s.level, cuisine);
            final Set<Item> chef = new java.util.HashSet<>();
            for (final ArtisanRecipes.Entry recette : ArtisanRecipes.catalogue(s.level, module))
            {
                if (recette.custom() && ArtisanRecipes.state(cuisine, module, recette) == RecipeLevels.State.ON)
                {
                    chef.add(plat(recette));
                }
            }
            InterregneMod.LOGGER.info("Plats du chef allumés d'office au niveau 4 ({}) : {}", chef.size(), new TreeSet<>(chef.stream().map(Item::toString).toList()));
            ok(chef.size() > 5, "les plats du chef sont allumés d'office : " + chef);

            final IBuilding restaurant = s.restaurant();
            MenuCuisine.tick(s.town);
            ok(servis(restaurant).size() == 4 && chef.containsAll(servis(restaurant)), "ils laissent une place : " + servis(restaurant));
            s.entrepot();
            Kitchen.tick(restaurant);
            MenuCuisine.tick(s.town);
            ok(servis(restaurant).equals(CUITS), "le menu du jeu passe avant eux, comme si le restaurant était venu le premier : " + servis(restaurant));

            final ArtisanRecipes.Entry recette = s.plats(cuisine).stream().filter(r -> !CUITS.contains(plat(r)) && !chef.contains(plat(r))).findFirst()
              .orElseThrow(() -> new GameTestAssertException("il faut un plat"));
            s.clic(s.player, cuisine, recette, true);
            ok(servis(restaurant).contains(plat(recette)) && servis(restaurant).stream().noneMatch(chef::contains), "le plat choisi entre, eux attendent : " + servis(restaurant));
        }
        helper.succeed();
    }

    /** A town deleted, another founded under the same id: nothing of the first one's menu is left. */
    @GameTest(template = "empty", batch = "menuCuisine6")
    public static void villeRefondeeAuMemeNumero(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper, "Ancienne"))
        {
            s.entrepot();
            final IBuilding restaurant = s.restaurant();
            Kitchen.tick(restaurant);
            CUITS.stream().limit(3).forEach(plat -> s.menu(s.player, restaurant, plat, false));
            final IBuilding cuisine = s.cuisine();
            s.clic(s.player, cuisine, s.plats(cuisine).get(0), true);
            final int id = s.town.getID();
            ok(MenuCuisine.knows(s.level.getServer(), id), "la ville a des plats retirés et allumés");

            IColonyManager.getInstance().deleteColonyByWorld(id, false, s.level);
            s.town = null;
            s.placed.forEach(pos -> s.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
            s.fonder("Nouvelle");
            // MineColonies hands freed ids out in turn: those other tests freed before come first
            for (int i = 0; i < 100 && s.town.getID() != id; i++)
            {
                IColonyManager.getInstance().deleteColonyByWorld(s.town.getID(), false, s.level);
                s.fonder("Nouvelle");
            }
            ok(s.town.getID() == id, "MineColonies redonne le numéro " + id + " : " + s.town.getID());
            ok(!MenuCuisine.knows(s.level.getServer(), id), "la nouvelle ville n'hérite de rien");
            s.entrepot();
            final IBuilding neuf = s.restaurant();
            s.cuisine();
            MenuCuisine.tick(s.town);
            Kitchen.tick(neuf);
            ok(servis(neuf).equals(CUITS), "son menu se remplit en entier : " + servis(neuf));
        }
        helper.succeed();
    }

    /** The server's own loop, nobody calling the rules: a restaurant with no cook serves the dish within 5 s. */
    @GameTest(template = "empty", batch = "menuCuisine7", timeoutTicks = 200)
    public static void laBoucleServeurSertSansCuisinier(final GameTestHelper helper)
    {
        final Scene s = new Scene(helper, "Boucle");
        final IBuilding restaurant;
        final Item plat;
        try
        {
            final IBuilding cuisine = s.cuisine();
            final ArtisanRecipes.Entry recette = s.plats(cuisine).get(0);
            plat = plat(recette);
            s.clic(s.player, cuisine, recette, true);
            restaurant = s.restaurant();
            ok(servis(restaurant).isEmpty(), "rien au menu au départ");
        }
        catch (final RuntimeException e)
        {
            s.close();
            throw e;
        }
        helper.runAfterDelay(105, () -> {
            try (s)
            {
                ok(servis(restaurant).contains(plat), "servi en 5 s, sans cuisinier : " + servis(restaurant));
            }
            helper.succeed();
        });
    }
}
