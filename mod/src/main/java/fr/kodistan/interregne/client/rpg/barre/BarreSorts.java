package fr.kodistan.interregne.client.rpg.barre;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.cite.ArcheryClient;
import fr.kodistan.interregne.mixin.client.GuiSubtitlesAccessor;
import fr.kodistan.interregne.mixin.spellengine.BarreSortsDessin;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.liaison.PlacesArme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.client.SpellEngineClient;
import net.spell_engine.client.gui.Drawable;
import net.spell_engine.client.gui.HudElement;
import net.spell_engine.client.gui.HudRenderHelper;
import net.spell_engine.client.input.Keybindings;
import net.spell_engine.client.input.SpellHotbar;
import net.spell_engine.client.input.WrappedKeybinding;
import net.spell_engine.client.util.SpellRender;
import net.spell_engine.config.HudConfig;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.container.SpellContainerSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The spell bar of the weapon in hand (docs/rpg-liaison.md, « Barre de sorts en jeu »): which key casts which spell, and
 * the drawing, places without a spell included. A spell's key follows its role, never its rank in Spell Engine's list:
 * <ul>
 * <li>the four bound spells: A E R F, whatever the other hand holds;</li>
 * <li>the weapon's own: right click, or its own key when an item in hand wants the right click (shield, food, bow);</li>
 * <li>the spells of what else is worn or held (the arena kits' grimoire or breastplate, a relic): the places the weapon leaves
 * free, then the keys after them.</li>
 * </ul>
 * The weapon's cells are drawn from the weapon itself: Spell Engine reads it again a tick late, and its list may still be the
 * last weapon's.
 */
public final class BarreSorts
{
    /** Cell of the weapon's own spell; the bound ones follow, then the worn items' spells. */
    private static final int PROPRE = 0;
    private static final int CELLULE = 20;
    private static final int HAUTEUR = 22;
    /** What the key caps need over the bar. */
    private static final int TOUCHES = 11;
    /** Our own setting of the bar's place (hud_config.json): one the player has moved stays where they put it. */
    private static final float PLACE_Y = -84;
    private static final ResourceLocation FOND = ResourceLocation.withDefaultNamespace("textures/gui/sprites/hud/hotbar.png");
    private static final ResourceLocation CADENAS = ResourceLocation.withDefaultNamespace("container/cartography_table/locked");

    /** @param cellule its place in the bar */
    private record Case(int cellule, SpellHotbar.Slot slot)
    {
    }

    private static List<Case> cases = List.of();
    /** The item they were shared out for: the wheel changes it between two ticks. */
    private static Item pour = Items.AIR;
    /** The weapon's own spell sits on its spare key now. */
    private static boolean propreDeplace;
    /** The rows over the hotbar at the last frame ({@code Gui.leftHeight}): this frame's are drawn after the bar. */
    private static int rangees = 59;

    private BarreSorts()
    {
    }

    /** In place of Spell Engine's own sharing out of the keys; true when the number of spells changed, as it answers. */
    public static boolean ranger(final SpellHotbar barre, final LocalPlayer player, final Options options)
    {
        final int avant = barre.slots.size();
        final List<SpellCast.Option> sorts = ((SpellCaster.Client) player).getCastController().displayOptions();
        final SpellHotbar.ItemUseExpectation usage = sorts.isEmpty() ? null : SpellHotbar.expectedUseStack(player);
        final PlacesArme arme = PlacesArme.de(player.getMainHandItem());
        final Set<String> portes = idsPortes(player);
        final List<Case> rangees = new ArrayList<>();
        final List<SpellHotbar.Slot> slots = new ArrayList<>();
        final List<SpellHotbar.Slot> autres = new ArrayList<>();
        final WrappedKeybinding clicDroit = new WrappedKeybinding(options.keyUse, null);
        SpellHotbar.Slot surClicDroit = usage == null ? null : new SpellHotbar.Slot(null, usage.itemStack(), clicDroit, null);
        final List<KeyMapping> touches = touches();
        int suivante = PROPRE + 1 + arme.lies().size();
        propreDeplace = false;
        for (final SpellCast.Option sort : sorts)
        {
            final String id = sort.id().toString();
            final int cellule;
            final KeyMapping touche;
            if (arme.natifs().contains(id) && rangees.stream().noneMatch(c -> c.cellule() == PROPRE))
            {
                cellule = PROPRE;
                propreDeplace = usage != null;
                touche = propreDeplace ? Keybindings.spell_hotbar_6 : options.keyUse;
            }
            else
            {
                final int liee = arme.lies().indexOf(id);
                if (liee < 0 && (!portes.contains(id) || suivante > touches.size()))
                {
                    continue;
                }
                cellule = liee >= 0 ? PROPRE + 1 + liee : suivante++;
                touche = touches.get(cellule - PROPRE - 1);
            }
            // No fallback on a hotbar digit, whatever the player's spell_hotbar_N_defer says: the digits choose the item
            final SpellHotbar.Slot slot = new SpellHotbar.Slot(sort, null, touche == options.keyUse ? clicDroit : new WrappedKeybinding(touche, null), null);
            rangees.add(new Case(cellule, slot));
            slots.add(slot);
            if (touche == options.keyUse)
            {
                surClicDroit = slot;
            }
            else if (touche.same(options.keyUse))
            {
                surClicDroit = surClicDroit == null ? slot : surClicDroit;
            }
            else if (!touche.isUnbound() && !laisseChoisirLeBloc(player, options, touche))
            {
                autres.add(slot);
            }
        }
        if (usage != null)
        {
            slots.add(surClicDroit);
        }
        cases = rangees;
        pour = player.getMainHandItem().getItem();
        barre.slots = slots;
        barre.structuredSlots = new SpellHotbar.StructuredSlots(surClicDroit, autres);
        return avant != slots.size();
    }

    /** Keys of the cells after the weapon's own spell. */
    private static List<KeyMapping> touches()
    {
        return List.of(Keybindings.spell_hotbar_1, Keybindings.spell_hotbar_2, Keybindings.spell_hotbar_3, Keybindings.spell_hotbar_4, Keybindings.spell_hotbar_5,
          Keybindings.spell_hotbar_7, Keybindings.spell_hotbar_8, Keybindings.spell_hotbar_9);
    }

    private static List<Case> cases()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getMainHandItem().is(pour) ? cases : List.of();
    }

    private static Set<String> idsPortes(final LocalPlayer player)
    {
        final Set<String> out = new HashSet<>();
        for (final SpellContainerSource.SourcedContainer source : SpellContainerSource.getSpellsOf(player).sources())
        {
            if (!source.name().equals(SpellContainerSource.MAIN_HAND.name()))
            {
                out.addAll(source.container().spell_ids());
            }
        }
        return out;
    }

    /** In creative the middle click aimed at something still picks it; a cast already begun keeps its key. */
    private static boolean laisseChoisirLeBloc(final LocalPlayer player, final Options options, final KeyMapping touche)
    {
        final HitResult vise = Minecraft.getInstance().hitResult;
        return player.isCreative() && touche.getKey().equals(options.keyPickItem.getKey()) && vise != null && vise.getType() != HitResult.Type.MISS
          && !((SpellCaster.Client) player).isCastingSpell();
    }

    /** Out of creative, that click belongs to the spell: choosing the block aimed at would put the weapon away mid-fight. */
    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class ClicMolette
    {
        private ClicMolette()
        {
        }

        @SubscribeEvent
        public static void onPick(final InputEvent.InteractionKeyMappingTriggered event)
        {
            final Minecraft mc = Minecraft.getInstance();
            if (event.isPickBlock() && propreDeplace && mc.player != null && !mc.player.isCreative()
                  && Keybindings.spell_hotbar_6.getKey().equals(mc.options.keyPickItem.getKey()))
            {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
    }

    /** The action bar and the held item's name climb with the rows of hearts, up to the bar: they go over it then. */
    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class LignesDuJeu
    {
        private static boolean montee;

        private LignesDuJeu()
        {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void avant(final RenderGuiLayerEvent.Pre event)
        {
            final boolean message = event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE);
            if (!message && !event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME))
            {
                return;
            }
            final int[] barre = RpgCompat.spellEngine() ? boite() : null;
            if (barre == null)
            {
                return;
            }
            final Gui gui = Minecraft.getInstance().gui;
            final int haut = event.getGuiGraphics().guiHeight() - hauteur(message, Math.max(gui.leftHeight, gui.rightHeight));
            if (haut < barre[3])
            {
                montee = true;
                event.getGuiGraphics().pose().pushPose();
                event.getGuiGraphics().pose().translate(0, barre[1] - (message ? 11 : 22) - haut, 0);
            }
        }

        /** Where Gui writes them (NeoForge's patch), over the screen's bottom: the message 4 pixels over its base line. */
        private static int hauteur(final boolean message, final int rangees)
        {
            return message ? Math.max(rangees + 9, 68) + 4 : Math.max(rangees, 59);
        }

        @SubscribeEvent
        public static void image(final RenderGuiEvent.Post event)
        {
            final Gui gui = Minecraft.getInstance().gui;
            rangees = Math.max(gui.leftHeight, gui.rightHeight);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void apres(final RenderGuiLayerEvent.Post event)
        {
            if (montee && (event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE) || event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME)))
            {
                montee = false;
                event.getGuiGraphics().pose().popPose();
            }
        }
    }

    /** {left, top, right, bottom} of the bar on screen now, key caps included; null without a weapon in hand. */
    @Nullable
    public static int[] boite()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator() || mc.options.hideGui)
        {
            return null;
        }
        final PlacesArme arme = PlacesArme.de(mc.player.getMainHandItem());
        final int[] bouts = bouts(arme);
        if (bouts == null)
        {
            return null;
        }
        final Vec2 coin = coin(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        return new int[] {(int) coin.x + bouts[0] * CELLULE - 1, (int) coin.y - TOUCHES, (int) coin.x + (bouts[1] + 1) * CELLULE + 3, (int) coin.y + HAUTEUR};
    }

    /** The top of {@link #boite}, or of the lines {@link LignesDuJeu} writes over it now. */
    static int haut()
    {
        final int[] barre = boite();
        final Minecraft mc = Minecraft.getInstance();
        if (barre == null)
        {
            return mc.getWindow().getGuiScaledHeight();
        }
        final GuiSubtitlesAccessor gui = (GuiSubtitlesAccessor) mc.gui;
        final int bas = mc.getWindow().getGuiScaledHeight() - barre[3];
        if (gui.interregne$nomObjet() > 0 && LignesDuJeu.hauteur(false, rangees) > bas)
        {
            return barre[1] - 22;
        }
        return gui.interregne$message() > 0 && LignesDuJeu.hauteur(true, rangees) > bas ? barre[1] - 11 : barre[1];
    }

    /** First and last cell shown, null when there is no bar. */
    @Nullable
    private static int[] bouts(final PlacesArme arme)
    {
        // The archery stand lends a bow for its own game: nothing to bind, and its score is written there
        if (ArcheryClient.locked() || !arme.arme() && arme.natifs().isEmpty() && cases().isEmpty())
        {
            return null;
        }
        final boolean propre = arme.choix() || sortPropre(arme) != null;
        int premiere = propre ? PROPRE : Integer.MAX_VALUE;
        int derniere = propre ? PROPRE : Integer.MIN_VALUE;
        if (arme.arme())
        {
            premiere = Math.min(premiere, PROPRE + 1);
            derniere = PROPRE + PlacesArme.CASES;
        }
        for (final Case each : cases())
        {
            premiere = Math.min(premiere, each.cellule());
            derniere = Math.max(derniere, each.cellule());
        }
        return premiere > derniere ? null : new int[] {premiere, derniere};
    }

    /** The weapon's own spell that is cast: some also have one that works by itself. */
    @Nullable
    private static ResourceLocation sortPropre(final PlacesArme arme)
    {
        for (final String id : arme.natifs())
        {
            final Spell sort = SpellRegistry.from(Minecraft.getInstance().level).get(ResourceLocation.parse(id));
            if (sort != null && sort.type == Spell.Type.ACTIVE)
            {
                return ResourceLocation.parse(id);
            }
        }
        return null;
    }

    /**
     * Top left of the own spell's cell: the bound ones never move, with or without it. Elsewhere the bar leaves the item's
     * name its place over the hearts (docs/rpg-liaison.md); in an arena it goes down onto them, out of the view of the fight,
     * and the name is written over it.
     */
    private static Vec2 coin(final int width, final int height)
    {
        final HudElement place = reglages().hotbar;
        if (ClientArena.inArena() && place.origin == HudElement.Origin.BOTTOM && place.offset.x == 0 && place.offset.y == PLACE_Y)
        {
            return new Vec2(width / 2f - (PlacesArme.CASES + 1) * CELLULE / 2f, height - BoiteSorts.basArene(rangees) - HAUTEUR);
        }
        return place.origin.getPoint(width, height).add(place.offset).add(new Vec2(-(PlacesArme.CASES + 1) * CELLULE / 2f, -HAUTEUR / 2f));
    }

    /** The place the player gave the bar. By name: Spell Engine keeps it in a class of a library nested in its jar, out of our compile path. */
    private static HudConfig reglages()
    {
        try
        {
            final Object gardien = SpellEngineClient.class.getField("hudConfig").get(null);
            return (HudConfig) gardien.getClass().getField("value").get(gardien);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Spell Engine : place de la barre de sorts illisible", e);
        }
    }

    public static void dessiner(final GuiGraphics g, final int width, final int height)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
        {
            return;
        }
        final PlacesArme arme = PlacesArme.de(mc.player.getMainHandItem());
        final int[] bouts = bouts(arme);
        if (bouts == null)
        {
            return;
        }
        final Vec2 coin = coin(width, height);
        final int gauche = (int) coin.x + bouts[0] * CELLULE;
        final int haut = (int) coin.y;
        final int nombre = bouts[1] - bouts[0] + 1;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(FOND, gauche, haut, 0, 0, CELLULE / 2, HAUTEUR, 182, HAUTEUR);
        for (int i = 0; i < nombre - 1; i++)
        {
            g.blit(FOND, gauche + 10 + i * CELLULE, haut, 10, 0, CELLULE, HAUTEUR, 182, HAUTEUR);
        }
        g.blit(FOND, gauche + 10 + (nombre - 1) * CELLULE, haut, 170, 0, 12, HAUTEUR, 182, HAUTEUR);
        for (int cellule = bouts[0]; cellule <= bouts[1]; cellule++)
        {
            cellule(g, mc, arme, cellule, (int) coin.x + cellule * CELLULE + 3, haut + 3);
        }
        RenderSystem.disableBlend();
        g.setColor(1, 1, 1, 1);
    }

    private static void cellule(final GuiGraphics g, final Minecraft mc, final PlacesArme arme, final int cellule, final int x, final int y)
    {
        final SpellHotbar.Slot slot = cases().stream().filter(c -> c.cellule() == cellule).map(Case::slot).findFirst().orElse(null);
        final ResourceLocation sort;
        if (slot != null)
        {
            sort = slot.option().id();
        }
        else if (cellule == PROPRE)
        {
            sort = sortPropre(arme);
        }
        else
        {
            sort = cellule - PROPRE - 1 < arme.lies().size() ? ResourceLocation.parse(arme.lies().get(cellule - PROPRE - 1)) : null;
        }
        final boolean verrou = sort == null && cellule > PROPRE + arme.places();
        final KeyMapping touche = slot != null ? slot.getKeyBinding(mc.options) : cellule == PROPRE ? mc.options.keyUse : touches().get(cellule - PROPRE - 1);
        if (sort != null)
        {
            g.blit(SpellRender.iconTexture(sort), x, y, 0, 0, 16, 16, 16, 16);
            final float recharge = slot == null ? 0
              : ((SpellCaster.Client) mc.player).getCooldownManager().getCooldownProgress(slot.spell(), mc.getTimer().getGameTimeDeltaPartialTick(true));
            if (recharge > 0)
            {
                BarreSortsDessin.interregne$recharge(g, recharge, x, y);
            }
        }
        else if (verrou)
        {
            g.fill(x, y, x + 16, y + 16, 0xA0000000);
            g.setColor(0.75f, 0.75f, 0.75f, 1);
            g.blitSprite(CADENAS, x + 3, y + 1, 10, 14);
            g.setColor(1, 1, 1, 1);
        }
        else
        {
            // An empty setting, waiting for its stone
            g.renderOutline(x + 1, y + 1, 14, 14, 0xFFE0B64A);
            g.fill(x + 2, y + 2, x + 14, y + 14, 0x30FFE08A);
        }
        final float clair = verrou ? 0.55f : 1;
        g.setColor(clair, clair, clair, 1);
        BarreSortsDessin.interregne$touche(g, mc.font, HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel.from(touche), x + 8, y - 1,
          Drawable.Anchor.CENTER, Drawable.Anchor.TRAILING);
        g.setColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
    }
}
