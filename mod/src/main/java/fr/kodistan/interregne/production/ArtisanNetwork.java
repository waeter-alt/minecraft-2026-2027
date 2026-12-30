package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.equipment.ModEquipmentTypes;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.Net;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The recipes page of a crafter's hut window: the client asks for a module's trade ({@link Action#OPEN}) or switches a
 * recipe, the server answers with the whole state ({@link State}, read by {@code client/hut/ArtisanRecipesScreen}). A
 * kitchen's dishes follow on the restaurant's menu ({@link MenuCuisine}), whose own page sends {@link MenuAction}.
 */
public final class ArtisanNetwork
{
    private ArtisanNetwork()
    {
    }

    /**
     * Client to server. {@code module} is the crafting module's id ("crafting", "smelting"…), {@code key} the recipe
     * switched ({@link #ON} / {@link #OFF}).
     */
    public record Action(int colony, BlockPos hut, String module, int action, String key) implements CustomPacketPayload
    {
        public static final int OPEN = 0;
        public static final int ON = 1;
        public static final int OFF = 2;
        /** Asked by the kitchen's own window: is a dish it was ordered stuck for want of ingredients ({@code bloque}). */
        public static final int BLOQUE = 3;

        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "artisan_recette"));

        public static final StreamCodec<ByteBuf, Action> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, Action::colony,
          BlockPos.STREAM_CODEC, Action::hut,
          ByteBufCodecs.stringUtf8(64), Action::module,
          ByteBufCodecs.VAR_INT, Action::action,
          ByteBufCodecs.stringUtf8(512), Action::key,
          Action::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /**
     * Client to server: a dish put on the menu or taken off it, on the menu page. Ours rather than MineColonies' own message,
     * so the server knows a player did it and the kitchen does not put the dish back.
     *
     * @param module the menu module's runtime id
     */
    public record MenuAction(int colony, BlockPos hut, int module, ItemStack plat, boolean ajoute) implements CustomPacketPayload
    {
        public static final Type<MenuAction> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "menu_plat"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MenuAction> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, MenuAction::colony,
          BlockPos.STREAM_CODEC, MenuAction::hut,
          ByteBufCodecs.VAR_INT, MenuAction::module,
          ItemStack.STREAM_CODEC, MenuAction::plat,
          ByteBufCodecs.BOOL, MenuAction::ajoute,
          MenuAction::new);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    /**
     * Server to client: a module's trade and the state of each recipe, as {@link #state} writes it.
     */
    public record State(CompoundTag state) implements CustomPacketPayload
    {
        public static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "artisan_recettes"));

        public static final StreamCodec<ByteBuf, State> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(State::new, State::state);

        @Override
        public Type<? extends CustomPacketPayload> type()
        {
            return TYPE;
        }
    }

    public static void register(final PayloadRegistrar registrar)
    {
        registrar.playToServer(Action.TYPE, Action.STREAM_CODEC, ArtisanNetwork::onAction);
        registrar.playToServer(MenuAction.TYPE, MenuAction.STREAM_CODEC, ArtisanNetwork::onMenu);
        Net.toClient(registrar, State.TYPE, State.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.ArtisanRecipesScreen.receive(p.state()));
    }

    private static void onAction(final Action payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            action(player, payload);
        }
    }

    /** What a player asked for on the recipes page. */
    public static void action(final ServerPlayer player, final Action payload)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.server.overworld());
        if (colony == null || !colony.getPermissions().isColonyMember(player) || !(colony.getWorld() instanceof ServerLevel level))
        {
            return;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(payload.hut());
        if (building == null || !ArtisanRecipes.concerns(building))
        {
            return;
        }
        if (payload.action() == Action.BLOQUE)
        {
            if (Huts.id(building).equals(ArtisanRecipes.KITCHEN))
            {
                PacketDistributor.sendToPlayer(player, new State(bloque(level, building)));
            }
            return;
        }
        final AbstractCraftingBuildingModule module = module(building, payload.module());
        if (module == null)
        {
            return;
        }
        ArtisanRecipes.sync(level, building);
        if (payload.action() == Action.ON || payload.action() == Action.OFF)
        {
            for (final ArtisanRecipes.Entry entry : ArtisanRecipes.catalogue(level, module))
            {
                if (entry.key().equals(payload.key()))
                {
                    final boolean on = payload.action() == Action.ON;
                    final RecipeLevels.State before = ArtisanRecipes.state(building, module, entry);
                    // Two members on the same page: the second click changes nothing
                    if (before == (on ? RecipeLevels.State.OFF : RecipeLevels.State.ON) && ArtisanRecipes.set(module, entry, on)
                          && MenuCuisine.bascule(colony, building, module, entry, on))
                    {
                        fr.kodistan.interregne.tutorial.Tutorial.onPlat(colony, player);
                    }
                    break;
                }
            }
        }
        PacketDistributor.sendToPlayer(player, new State(state(level, building, module, player.registryAccess())));
    }

    /** The dish ordered from this kitchen that waits for ingredients nobody has ({@code bloque}, empty for none), and its page. */
    public static CompoundTag bloque(final ServerLevel level, final IBuilding cuisine)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putLong("pos", cuisine.getPosition().asLong());
        tag.putString("bloque", "");
        for (final AbstractCraftingBuildingModule module : ArtisanRecipes.modules(cuisine))
        {
            final String plat = MenuCuisine.bloque(level, cuisine, module);
            if (!plat.isEmpty())
            {
                tag.putString("bloque", plat);
                tag.putString("module", module.getId());
                break;
            }
        }
        return tag;
    }

    private static void onMenu(final MenuAction payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            menu(player, payload);
        }
    }

    /** What a player clicked on the menu page. */
    public static void menu(final ServerPlayer player, final MenuAction payload)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.server.overworld());
        // Members only, as for the recipes, with the rank MineColonies' own message asked for
        if (colony == null || !colony.getPermissions().isColonyMember(player)
              || !colony.getPermissions().hasPermission(player, com.minecolonies.api.colony.permissions.Action.MANAGE_HUTS))
        {
            return;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(payload.hut());
        if (building != null && building.hasModule(RestaurantMenuModule.class) && building.getModule(payload.module()) instanceof RestaurantMenuModule menu)
        {
            MenuCuisine.geste(colony, building, menu, payload.plat().copyWithCount(1), payload.ajoute());
        }
    }

    @Nullable
    public static AbstractCraftingBuildingModule module(final IBuilding building, final String id)
    {
        for (final AbstractCraftingBuildingModule module : ArtisanRecipes.modules(building))
        {
            if (module.getId().equals(id))
            {
                return module;
            }
        }
        return null;
    }

    /**
     * What the recipes page shows. {@code vise} is the recipe the tutorial's arrow points at in a kitchen (empty for none), and
     * {@code a} marks a dish lit that waits for room on the menu, {@code r} one kept from the last place, {@code p} a dish
     * among the kitchen's recipes and {@code m} what neither the warehouse nor the kitchen holds for it.
     */
    public static CompoundTag state(final ServerLevel level, final IBuilding building, final AbstractCraftingBuildingModule module, final HolderLookup.Provider registries)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("colony", building.getColony().getID());
        tag.putLong("pos", building.getPosition().asLong());
        tag.putString("module", module.getId());
        tag.putInt("level", building.getBuildingLevel());
        final ListTag entries = new ListTag();
        final boolean kitchen = Huts.id(building).equals(ArtisanRecipes.KITCHEN);
        final Set<String> waiting = kitchen ? MenuCuisine.enAttente(building.getColony(), true) : Set.of();
        final Set<String> held = kitchen ? MenuCuisine.enAttente(building.getColony(), false) : Set.of();
        final var stock = kitchen ? MenuCuisine.stock(building.getColony(), building) : null;
        final var dish = kitchen ? MenuCuisine.mangeable() : null;
        tag.putBoolean("cuisine", kitchen);
        for (final ArtisanRecipes.Entry entry : ArtisanRecipes.catalogue(level, module))
        {
            final RecipeLevels.State state = ArtisanRecipes.state(building, module, entry);
            final CompoundTag one = entry(entry, state, registries);
            if (kitchen)
            {
                final String name = MenuCuisine.nom(entry.shown().getPrimaryOutput());
                one.putBoolean("a", state == RecipeLevels.State.ON && waiting.contains(name));
                one.putBoolean("r", state == RecipeLevels.State.ON && held.contains(name));
                one.putBoolean("p", dish.test(name));
                if (state != RecipeLevels.State.LOCKED)
                {
                    final ListTag missing = new ListTag();
                    MenuCuisine.manque(entry, stock).forEach(stack -> missing.add(stack.save(registries)));
                    one.put("m", missing);
                }
            }
            entries.add(one);
        }
        tag.put("entries", entries);
        tag.putString("vise", MenuCuisine.vise(level, building, module));
        return tag;
    }

    /**
     * The recipes page of a crafter type that is not built (UiShot): its real trade, the states made up (locked above
     * {@code buildingLevel}, grid recipes every third one on, the others as they start; a kitchen's dishes from the datapack
     * wait for room on the menu).
     */
    public static CompoundTag preview(final ServerLevel level, final String hutType, final int buildingLevel)
    {
        final var entry = com.minecolonies.api.IMinecoloniesAPI.getInstance().getBuildingRegistry().get(ResourceLocation.fromNamespaceAndPath("minecolonies", hutType));
        final CompoundTag tag = new CompoundTag();
        tag.putInt("level", buildingLevel);
        final ListTag entries = new ListTag();
        if (entry != null)
        {
            for (final var producer : entry.getModuleProducers())
            {
                if (com.minecolonies.api.colony.buildings.registry.BuildingEntry.produceModuleWithoutBuilding(producer.key) instanceof AbstractCraftingBuildingModule module
                      && !(module instanceof AbstractCraftingBuildingModule.Domum))
                {
                    tag.putString("module", module.getId());
                    tag.putBoolean("cuisine", hutType.equals(ArtisanRecipes.KITCHEN));
                    int i = 0;
                    for (final ArtisanRecipes.Entry recipe : ArtisanRecipes.catalogue(level, module))
                    {
                        final boolean grid = recipe.shown().getIntermediate() == Blocks.AIR && !recipe.custom();
                        final RecipeLevels.State state = recipe.level() > buildingLevel ? RecipeLevels.State.LOCKED
                                                           : grid && i++ % 3 != 0 ? RecipeLevels.State.OFF : RecipeLevels.State.ON;
                        final CompoundTag one = entry(recipe, state, level.registryAccess());
                        if (hutType.equals(ArtisanRecipes.KITCHEN))
                        {
                            one.putBoolean("a", state == RecipeLevels.State.ON && recipe.custom());
                            one.putBoolean("p", MenuCuisine.mangeable().test(MenuCuisine.nom(recipe.shown().getPrimaryOutput())));
                            if (state == RecipeLevels.State.OFF)
                            {
                                final ListTag missing = new ListTag();
                                MenuCuisine.manque(recipe, java.util.Map.of()).forEach(stack -> missing.add(stack.save(level.registryAccess())));
                                one.put("m", missing);
                            }
                            if (state == RecipeLevels.State.OFF && !tag.contains("vise") && MenuCuisine.servable(recipe))
                            {
                                tag.putString("vise", recipe.key());
                            }
                        }
                        entries.add(one);
                    }
                    break;
                }
            }
        }
        tag.put("entries", entries);
        return tag;
    }

    /**
     * One recipe: {@code k} key, {@code l} level, {@code s} state, {@code c} datapack recipe, {@code o} what it makes,
     * {@code v} what each variant takes, {@code n} the workstation or tool it needs.
     */
    static CompoundTag entry(final ArtisanRecipes.Entry entry, final RecipeLevels.State state, final HolderLookup.Provider registries)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putString("k", entry.key());
        tag.putInt("l", entry.level());
        tag.putInt("s", state.ordinal());
        tag.putBoolean("c", entry.custom());
        final IRecipeStorage shown = entry.shown();
        final List<ItemStack> outputs = shown.getPrimaryOutput().isEmpty() ? shown.getRecipeType().getOutputDisplayStacks() : List.of(shown.getPrimaryOutput());
        final ListTag out = new ListTag();
        for (final ItemStack stack : outputs)
        {
            if (!stack.isEmpty())
            {
                out.add(stack.save(registries));
            }
        }
        for (final ItemStack stack : shown.getSecondaryOutputs())
        {
            if (!stack.isEmpty() && outputs.stream().noneMatch(o -> ItemStack.isSameItem(o, stack)))
            {
                out.add(stack.save(registries));
            }
        }
        tag.put("o", out);
        final ListTag variants = new ListTag();
        for (final IRecipeStorage variant : entry.variants())
        {
            final ListTag inputs = new ListTag();
            for (final ItemStorage input : variant.getCleanedInput())
            {
                final ItemStack stack = input.getItemStack().copyWithCount(Math.max(1, input.getAmount()));
                if (!stack.isEmpty())
                {
                    inputs.add(stack.save(registries));
                }
            }
            variants.add(inputs);
        }
        tag.put("v", variants);
        // A translation key: the server speaks no language
        String needs = "";
        if (shown.getRequiredTool() != ModEquipmentTypes.none.get()
              && shown.getRequiredTool().getDisplayName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tool)
        {
            needs = tool.getKey();
        }
        else if (shown.getIntermediate() != Blocks.AIR)
        {
            needs = shown.getIntermediate().getDescriptionId();
        }
        if (!needs.isEmpty())
        {
            tag.putString("n", needs);
        }
        return tag;
    }
}
