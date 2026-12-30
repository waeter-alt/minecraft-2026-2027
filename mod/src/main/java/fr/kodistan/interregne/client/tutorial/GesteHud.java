package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientCrateStock;
import fr.kodistan.interregne.client.build.BaguettePortee;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.tutorial.conseils.ManqueCaisses;
import fr.kodistan.interregne.client.tutorial.conseils.Monde;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The gesture under the crosshair (conception tuto-refonte 3.2): a mouse with the right button lit, or a key cap, and a
 * few words, on a dark pill. Chosen by {@link Monde#geste} (pure) from what the player holds and aims at; shown only when
 * there is a gesture to make now. It fades in, and its lit button breathes so the eye catches it without reading.
 */
public final class GesteHud
{
    private static final ResourceLocation WAND = ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold");
    private static final ResourceLocation TOWN_HALL_BLOCK = ResourceLocation.fromNamespaceAndPath("minecolonies", "blockhuttownhall");
    private static final long ENTREE_MS = 220;
    /** Under this height, the icon of the weapon's spell (spell_engine/hud_config.json) comes up to where the gesture is. */
    private static final int PLACE_SOUS_LE_VISEUR = 290;

    @Nullable
    private static Geste dernier;
    private static long depuis;
    /** Where the gesture was drawn at this frame, {x0, y0, x1, y1}, or null. */
    @Nullable
    private static int[] boite;

    private static final ManqueCaisses MANQUE = new ManqueCaisses();
    @Nullable
    private static Boolean manqueForce;

    private GesteHud()
    {
    }

    /** The task the card writes: the followed one, or the one that brings what it misses ({@link Cartes#tacheAffichee}). */
    @Nullable
    public static Parcours.Tache tache()
    {
        return Cartes.tacheAffichee(ClientTutorial.tache(), ClientTutorial.etat(), sansCaisse());
    }

    /** « Vends une caisse » is followed and the town has none. */
    static boolean sansCaisse()
    {
        final Parcours.Tache suivie = ClientTutorial.tache();
        if (suivie == null || !Parcours.VENTE_CAISSE.equals(suivie.cle()))
        {
            MANQUE.oublier();
            return false;
        }
        if (manqueForce != null)
        {
            return manqueForce;
        }
        int caisses = 0;
        for (final Crate each : Crate.values())
        {
            caisses += ClientCrateStock.get(each);
        }
        return MANQUE.lire(caisses, ClientTutorial.loinDeChezSoi(), Util.getMillis());
    }

    /** Captures: no crate to sell held (true, false), or read from the town (null). */
    public static void forcerManque(@Nullable final Boolean value)
    {
        manqueForce = value;
    }

    /**
     * Whether the gesture « Ouvrir ⟨the target⟩ » is on screen now: the world arrow then steps aside (naif-2, 092).
     */
    static boolean ouvrirAffiche()
    {
        final Geste geste = dernier;
        final String cible = cibleType();
        return geste != null && cible != null && geste.souris() == Geste.Souris.DROIT && geste.texte().equals("Ouvrir " + Monde.nom(cible));
    }

    /** The words of the gesture on screen now, « 3 : Prendre le sceptre », or « aucun » (test tools). */
    public static String affiche()
    {
        final Geste geste = dernier;
        return geste == null ? "aucun" : (geste.touche() == null ? "" : geste.touche() + " : ") + geste.texte() + (geste.discret() ? " (pâle)" : "");
    }

    /** The gesture on screen now, {x0, y0, x1, y1}, or null: the edge arrow keeps off it. */
    @Nullable
    static int[] boite()
    {
        return boite;
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        boite = null;
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null || !ClientTutorial.actif())
        {
            dernier = null;
            return;
        }
        final boolean dessus = g.guiHeight() < PLACE_SOUS_LE_VISEUR && !net.spell_engine.client.input.SpellHotbar.INSTANCE.slots.isEmpty();
        // Over the crosshair is the gate's hint: with no room left for both, the one for what he aims at stays
        final Geste geste = dessus && fr.kodistan.interregne.client.walls.HerseHint.visible() ? null
          : fr.kodistan.interregne.client.walls.HerseHint.sansConflit(Monde.geste(contexte(minecraft)));
        final long now = Util.getMillis();
        if (geste == null)
        {
            dernier = null;
            return;
        }
        if (!geste.equals(dernier))
        {
            dernier = geste;
            depuis = now;
        }
        dessiner(g, minecraft.font, g.guiWidth(), g.guiHeight(), geste, Dessin.doux((now - depuis) / (float) ENTREE_MS), now, dessus);
    }

    /**
     * The world's facts for {@link Monde#geste}: the wand, what is aimed at, the target, whether the player is stuck.
     */
    static Contexte contexte(final Minecraft minecraft)
    {
        final Map<String, String> faits = new HashMap<>();
        final String baguette = baguette(minecraft);
        // No gesture for a wand that would stay closed here
        if (baguette != null && BaguettePortee.refus() == null)
        {
            faits.put("baguette", baguette);
        }
        // Not the task's building before the card told the task (T1): the gesture stays pale
        final String cible = CarteHud.annoncee() ? cibleType() : null;
        faits.put("attente", CarteHud.attente() ? "oui" : "non");
        if (cible != null)
        {
            faits.put("cible", cible);
        }
        final String vise = vise(minecraft, cible);
        if (vise != null)
        {
            faits.put("vise", vise);
            final IBuildingView aimed = fr.kodistan.interregne.client.colony.ClicMurs.vise();
            if (aimed != null)
            {
                faits.put("viseNom", fr.kodistan.interregne.client.catalogue.CatalogueIndex.buildingName(aimed.getBuildingType() == null ? "" : aimed.getBuildingType().getRegistryName().getPath(),
                  net.minecraft.network.chat.Component.translatable(aimed.getBuildingDisplayName()).getString()));
            }
        }
        final Parcours.Tache tache = tache();
        final boolean aBatir = !ClientTutorial.villeFondee() || tache != null && tache.type() == Parcours.Tache.Type.BATIR;
        faits.put("caleMonde", Secours.caleMonde(aBatir, Secours.depuisMonde()) ? "oui" : "non");
        faits.put("loin", ClientTutorial.loinDeChezSoi() ? "oui" : "non");
        faits.putAll(PremierChevalClient.faits());
        faits.putAll(ClientTutorial.faitsFondation());
        final int sortie = ClientTutorial.sortieCite();
        if (sortie > 0)
        {
            faits.put(fr.kodistan.interregne.client.tutorial.conseils.Cartes.SORTIE, Integer.toString(sortie));
        }
        return new Contexte(ClientTutorial.etat(), ClientTutorial.suivi(), tache, Set.of(), faits, false, ClientTutorial.villeFondee(), ClientTutorial.etat().vus());
    }

    /** {@code main}, or the key that leads to the wand: its slot's, the inventory's, the hands' swap; null without a wand. */
    @Nullable
    private static String baguette(final Minecraft minecraft)
    {
        final Inventory inv = minecraft.player.getInventory();
        if (wand(minecraft.player.getMainHandItem()))
        {
            return "main";
        }
        final int place = caseDuSceptre(minecraft);
        if (place >= 0)
        {
            // The digit row by its digit: on an AZERTY keyboard the 7 is « È », read as the inventory's E on a key cap
            final com.mojang.blaze3d.platform.InputConstants.Key touche = minecraft.options.keyHotbarSlots[place].getKey();
            return touche.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM && touche.getValue() == org.lwjgl.glfw.GLFW.GLFW_KEY_1 + place
                     ? Integer.toString(place + 1) : touche.getDisplayName().getString();
        }
        for (int i = Inventory.getSelectionSize(); i < inv.items.size(); i++)
        {
            if (wand(inv.getItem(i)))
            {
                return minecraft.options.keyInventory.getTranslatedKeyMessage().getString();
            }
        }
        return wand(minecraft.player.getOffhandItem()) ? minecraft.options.keySwapOffhand.getTranslatedKeyMessage().getString() : null;
    }

    /** The slot of the hotbar that holds the wand, the one in hand first, or -1. */
    static int caseDuSceptre(final Minecraft minecraft)
    {
        final Inventory inv = minecraft.player.getInventory();
        if (wand(inv.getSelected()))
        {
            return inv.selected;
        }
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            if (wand(inv.getItem(i)))
            {
                return i;
            }
        }
        return -1;
    }

    private static boolean wand(final ItemStack stack)
    {
        return !stack.isEmpty() && WAND.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /**
     * The building type the followed task sends the player into, as the world arrow does.
     */
    @Nullable
    static String cibleType()
    {
        final Parcours.Tache tache = tache();
        if (tache == null)
        {
            return null;
        }
        if (tache.cle().equals(Parcours.REPOUSSE) && ClientTutorial.phaseRivale() == fr.kodistan.interregne.network.RivaleSyncPayload.AUCUNE
              && !ClientTutorial.loinDeChezSoi())
        {
            // The arrow only brings him home; there, nothing to open before the rival comes
            return null;
        }
        return switch (tache.type())
        {
            // The map opens by its key from anywhere; the arrow only leads to its other way in
            case OUVRIR -> !tache.cle().equals(Parcours.CARTE) ? tache.cle() : fr.kodistan.interregne.client.commerce.MapKey.touche() == null ? "townhall" : null;
            case ACTION -> switch (tache.cle())
            {
                case Parcours.RECOLTE -> "depot_regional";
                case Parcours.FILONS -> "mine_couronnes";
                case Parcours.RECRUTEMENT -> "combatacademy";
                case Parcours.ROUTE, Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET -> "relais_commercial";
                case Parcours.PLAT -> "kitchen";
                // The binôme is invited from the town hall's Membres page
                case Parcours.INVITATION, Parcours.SOIN -> "townhall";
                // Done with the wand, which opens in the town only
                case Parcours.CHEMIN, Parcours.TERRASSEMENT, Parcours.MURAILLE, Parcours.DECORE -> horsDeSaVille() ? "townhall" : null;
                // The war act: its own hub page, the rival's town hall, or nothing during its assault
                default -> fr.kodistan.interregne.client.tutorial.conseils.Cartes.cibleGuerre(tache.cle(), ClientTutorial.phaseRivale(), tache.cle().equals(Parcours.CONQUETE) && ClientTutorial.relancer());
            };
            // Far from home (back from the rival's ruins), or where the wand stays closed: the arrow leads back to the town hall
            case BATIR -> tache.nombre() == 1 && tache.niveau() > 1 && !CarteHud.chantierNiveau2() ? tache.cle()
              : ClientTutorial.loinDeChezSoi() || horsDeSaVille() ? "townhall" : null;
        };
    }

    static boolean horsDeSaVille()
    {
        return ClientTutorial.villeFondee() && BaguettePortee.refus() != null;
    }

    /**
     * What the crosshair is on, within reach: the target building ({@code cible}), or {@code nom} for a town hall block of a
     * town not named yet.
     */
    @Nullable
    static String vise(final Minecraft minecraft, @Nullable final String cible)
    {
        if (minecraft.level == null)
        {
            return null;
        }
        final HitResult hit = minecraft.hitResult;
        final BlockPos pos = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
        if (pos != null && !ClientTutorial.villeFondee()
              && TOWN_HALL_BLOCK.equals(BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(pos).getBlock())))
        {
            return "nom";
        }
        // The building a right click opens now, the wand in hand (8.15: any block of it, its rules met; T2: the target from
        // afar, the air over its roof included; naif-3: any building of the town), or the target's hut block, whatever he holds
        final IBuildingView aimed = fr.kodistan.interregne.client.colony.ClicMurs.vise();
        if (aimed != null && aimed.getBuildingType() != null)
        {
            return aimed.getBuildingType().getRegistryName().getPath();
        }
        final IBuildingView view = cible == null ? null : ClientTutorial.building(cible);
        return view != null && pos != null && view.getPosition().equals(pos) ? cible : null;
    }

    // --- Drawing ---

    static void dessiner(final GuiGraphics g, final Font font, final int width, final int height, final Geste geste, final float entree, final long now)
    {
        dessiner(g, font, width, height, geste, entree, now, false);
    }

    private static void dessiner(final GuiGraphics g, final Font font, final int width, final int height, final Geste geste, final float entree, final long now,
      final boolean dessus)
    {
        if (geste.discret())
        {
            // Another building than the task's: a small pale line under the crosshair, no pill, no mouse
            final String ligne = "Clic droit : " + Character.toLowerCase(geste.texte().charAt(0)) + geste.texte().substring(1);
            final int lx = (width - font.width(ligne)) / 2;
            final int ly = dessus ? height / 2 - 20 : height / 2 + 16;
            g.drawString(font, ligne, lx, ly, Dessin.alpha(0xFFF3E6C4, 0.6f * entree), true);
            // The edge arrow's label keeps clear of it too (« Pont-levis · 320 blocs » ran over it, finitions)
            boite = new int[] {lx, ly - 1, lx + font.width(ligne), ly + 10};
            return;
        }
        final float pulse = 0.5f + 0.5f * Mth.sin(now / 220f);
        final int iconW = geste.souris() != null ? Dessin.SOURIS_W : Dessin.largeurTouche(font, geste.touche());
        final int iconH = geste.souris() != null ? Dessin.SOURIS_H : 13;
        final int textW = font.width(geste.texte());
        final int w = 6 + iconW + 6 + textW + 7;
        final int h = Math.max(iconH, 9) + 8;
        final int x = (width - w) / 2;
        int y = (dessus ? height / 2 - 12 - h : height / 2 + 14) + Math.round((1 - entree) * 6);
        // Never over the quest card nor the plate of a change of task (P9): just under them
        for (final int[] each : CarteHud.boites())
        {
            if (x < each[2] + 4 && each[0] - 4 < x + w && y < each[3] + 4 && each[1] - 4 < y + h)
            {
                y = each[3] + 4;
            }
        }
        boite = new int[] {x, y, x + w, y + h};
        g.pose().pushPose();
        // A dark pill: reads over the sky, the grass and the snow alike
        final int fill = Dessin.alpha(0xC0141008, entree);
        g.fill(x + 2, y, x + w - 2, y + h, fill);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x, y + 2, x + w, y + h - 2, fill);
        final int edge = Dessin.alpha(Dessin.GOLD_DARK, entree * 0.8f);
        g.fill(x + 2, y, x + w - 2, y + 1, edge);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, edge);
        final int iy = y + (h - iconH) / 2;
        if (geste.souris() != null)
        {
            Dessin.souris(g, x + 6, iy, geste.souris() == Geste.Souris.DROIT ? Dessin.Bouton.DROIT : Dessin.Bouton.GAUCHE, pulse);
        }
        else
        {
            Dessin.touche(g, font, x + 6, iy, geste.touche(), pulse > 0.5f);
        }
        g.drawString(font, geste.texte(), x + 6 + iconW + 6, y + (h - 8) / 2, Dessin.alpha(0xFFF3E6C4, Math.max(0.3f, entree)), true);
        g.pose().popPose();
    }
}
