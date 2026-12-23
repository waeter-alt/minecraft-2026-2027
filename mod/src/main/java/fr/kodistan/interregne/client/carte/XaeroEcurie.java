package fr.kodistan.interregne.client.carte;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ecurie.ExpositionClient;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import xaero.map.WorldMap;
import xaero.map.element.render.ElementReader;
import xaero.map.element.render.ElementRenderInfo;
import xaero.map.element.render.ElementRenderLocation;
import xaero.map.element.render.ElementRenderProvider;
import xaero.map.element.render.ElementRenderer;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.map.gui.CursorBox;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

/**
 * The marker of the player's town Écurie on Xaero's World Map: one element, read from the exhibition the server sent
 * ({@link ExpositionClient}), drawn with the hut's 16x16 icon on the hut block, with "Écurie de ta ville · niv. N" on hover.
 * Uses Xaero's types everywhere: never subscribed to any bus, only {@link XaeroCrochet} calls it, once Xaero is known to
 * be loaded. No mixin, only Xaero's public element API.
 */
final class XaeroEcurie
{
    private static final ResourceLocation ICONE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/carte/ecurie.png");
    /** Drawn size of the icon on the map, before Xaero's own scale for the screen. */
    private static final int TAILLE = 20;
    private static final int DEMI = TAILLE / 2;

    private XaeroEcurie()
    {
    }

    /** Adds the marker to Xaero's render handler; false while Xaero has not created it yet. */
    static boolean essayer()
    {
        if (WorldMap.mapElementRenderHandler == null)
        {
            return false;
        }
        final Contexte contexte = new Contexte();
        WorldMap.mapElementRenderHandler.add(new Rendu(contexte, new Fournisseur(), new Lecteur()));
        return true;
    }

    /** What the frame needs to know: the dimension the map shows, taken in {@code preRender}. */
    static final class Contexte
    {
        private ResourceKey<Level> dimension;
    }

    /** At most one element: the town's Écurie, if the server sent one. */
    static final class Fournisseur extends ElementRenderProvider<EcurieExpositionPayload, Contexte>
    {
        private EcurieExpositionPayload suivant;

        @Override
        public void begin(final ElementRenderLocation location, final Contexte contexte)
        {
            suivant = ExpositionClient.ecurie();
        }

        @Override
        public boolean hasNext(final ElementRenderLocation location, final Contexte contexte)
        {
            return suivant != null;
        }

        @Override
        public EcurieExpositionPayload getNext(final ElementRenderLocation location, final Contexte contexte)
        {
            final EcurieExpositionPayload ecurie = suivant;
            suivant = null;
            return ecurie;
        }

        @Override
        public void end(final ElementRenderLocation location, final Contexte contexte)
        {
            suivant = null;
        }
    }

    static final class Lecteur extends ElementReader<EcurieExpositionPayload, Contexte, Rendu>
    {
        @Override
        public boolean isHidden(final EcurieExpositionPayload ecurie, final Contexte contexte)
        {
            return contexte.dimension == null || !contexte.dimension.equals(ecurie.dimension());
        }

        @Override
        public double getRenderX(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return ecurie.hutte().getX() + 0.5;
        }

        @Override
        public double getRenderZ(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return ecurie.hutte().getZ() + 0.5;
        }

        @Override
        public int getInteractionBoxLeft(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return -DEMI;
        }

        @Override
        public int getInteractionBoxRight(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return DEMI;
        }

        @Override
        public int getInteractionBoxTop(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return -DEMI;
        }

        @Override
        public int getInteractionBoxBottom(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return DEMI;
        }

        @Override
        public int getRenderBoxLeft(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return -DEMI;
        }

        @Override
        public int getRenderBoxRight(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return DEMI;
        }

        @Override
        public int getRenderBoxTop(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return -DEMI;
        }

        @Override
        public int getRenderBoxBottom(final EcurieExpositionPayload ecurie, final Contexte contexte, final float partialTicks)
        {
            return DEMI;
        }

        @Override
        public int getLeftSideLength(final EcurieExpositionPayload ecurie, final Minecraft mc)
        {
            return 9 + mc.font.width(getMenuName(ecurie));
        }

        @Override
        public String getMenuName(final EcurieExpositionPayload ecurie)
        {
            return survol(ecurie).getString();
        }

        @Override
        public String getFilterName(final EcurieExpositionPayload ecurie)
        {
            return getMenuName(ecurie);
        }

        @Override
        public int getMenuTextFillLeftPadding(final EcurieExpositionPayload ecurie)
        {
            return 0;
        }

        @Override
        public int getRightClickTitleBackgroundColor(final EcurieExpositionPayload ecurie)
        {
            return 0xFF6B4A2B;
        }

        @Override
        public boolean shouldScaleBoxWithOptionalScale()
        {
            return true;
        }

        @Override
        public boolean isInteractable(final ElementRenderLocation location, final EcurieExpositionPayload ecurie)
        {
            return location == ElementRenderLocation.WORLD_MAP;
        }

        @Override
        public boolean isRightClickValid(final EcurieExpositionPayload ecurie)
        {
            return false;
        }

        @Override
        public ArrayList<RightClickOption> getRightClickOptions(final EcurieExpositionPayload ecurie, final IRightClickableElement cible)
        {
            return new ArrayList<>();
        }

        @Override
        public CursorBox getTooltip(final EcurieExpositionPayload ecurie, final Contexte contexte, final boolean surMenu)
        {
            return new CursorBox(survol(ecurie));
        }

        private static Component survol(final EcurieExpositionPayload ecurie)
        {
            return Component.translatable("interregne.ecurie.carte.survol", ecurie.niveau());
        }
    }

    static final class Rendu extends ElementRenderer<EcurieExpositionPayload, Contexte, Rendu>
    {
        Rendu(final Contexte contexte, final Fournisseur fournisseur, final Lecteur lecteur)
        {
            super(contexte, fournisseur, lecteur);
        }

        @Override
        public boolean shouldRender(final ElementRenderLocation location, final boolean ombre)
        {
            return location == ElementRenderLocation.WORLD_MAP;
        }

        @Override
        public void preRender(final ElementRenderInfo info, final MultiBufferSource.BufferSource tampons,
          final MultiTextureRenderTypeRendererProvider textures, final boolean ombre)
        {
            context.dimension = info.mapDimension;
        }

        @Override
        public void postRender(final ElementRenderInfo info, final MultiBufferSource.BufferSource tampons,
          final MultiTextureRenderTypeRendererProvider textures, final boolean ombre)
        {
        }

        @Override
        public void renderElementShadow(final EcurieExpositionPayload ecurie, final boolean survole, final float echelle,
          final double partielX, final double partielZ, final ElementRenderInfo info, final GuiGraphics graphics,
          final MultiBufferSource.BufferSource tampons, final MultiTextureRenderTypeRendererProvider textures)
        {
        }

        /** The pose is already on the element (Xaero translated it to the rounded screen point): only the rest and the scale. */
        @Override
        public boolean renderElement(final EcurieExpositionPayload ecurie, final boolean survole, final double profondeur,
          final float echelle, final double partielX, final double partielZ, final ElementRenderInfo info, final GuiGraphics graphics,
          final MultiBufferSource.BufferSource tampons, final MultiTextureRenderTypeRendererProvider textures)
        {
            final PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(partielX, partielZ, profondeur);
            pose.scale(echelle, echelle, 1.0F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            graphics.blit(ICONE, -DEMI, -DEMI, TAILLE, TAILLE, 0.0F, 0.0F, 16, 16, 16, 16);
            pose.popPose();
            return false;
        }
    }
}
