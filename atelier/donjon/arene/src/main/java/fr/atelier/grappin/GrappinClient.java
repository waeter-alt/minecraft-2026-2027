// [claude-build] Cote client : la traction (grappin 3 : on est tire en ligne droite vers le point d'ancrage vise, sans balancier), ESPACE pour lacher
// en route, le dessin du crochet et de la corde.
package fr.atelier.grappin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import org.joml.Matrix4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GrappinClient {
    private GrappinClient() {
    }

    /** Enregistrement du dessin du crochet (bus du mod). */
    @EventBusSubscriber(modid = Grappin.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Rendus {
        static final ModelResourceLocation MODELE_TIGE = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "item/crochet_tige"));
        static final ModelResourceLocation MODELE_GRIFFE = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "item/crochet_griffe"));

        /** Le grappin en main perd sa tete tant que son porteur a un crochet lance (modele grappin_tire, voir grappin.json). */
        @SubscribeEvent
        static void proprietes(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
            // la roue du butin : Gacha Addiction ouvre cet ecran quand le serveur demande le type donjon:roue (Butin)
            xiaojin.gachaaddiction.init.client.GachaTypeClients.register(ButinRoue.TYPE,
                    type -> new xiaojin.gachaaddiction.api.client.GachaTypeClient<>(type, ButinRoueEcran::new));
            event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(Grappin.GRAPPIN.get(),
                    ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "tire"),
                    (objet, niveau, porteur, graine) -> porteur instanceof net.minecraft.world.entity.player.Player joueur
                            && !Crochet.crochetsDe(joueur).isEmpty() ? 1.0F : 0.0F));
        }

        @SubscribeEvent
        static void particules(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(Grappin.FILET_VENT.get(), FiletVent.Fournisseur::new);
            event.registerSpriteSet(Grappin.POUSSIERE_VENT.get(), PoussiereVent.Fournisseur::new);
        }

        @SubscribeEvent
        static void modeles(ModelEvent.RegisterAdditional event) {
            event.register(MODELE_TIGE);          // le crochet en vol n'est pas un objet : ses modeles doivent etre charges a part
            event.register(MODELE_GRIFFE);
            event.register(RotorVentRendu.HELICE);  // l'helice du moulinet tourne : modele a part, dessine par RotorVentRendu
            event.register(PompeRendu.VOLANT);    // le volant de la pompe tourne : modele a part, dessine par PompeRendu
        }

        @SubscribeEvent
        static void couches(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(SeraphinModele.COUCHE, SeraphinModele::creerCouche);
            event.registerLayerDefinition(GolemModele.COUCHE, GolemModele::creerCouche);
            event.registerLayerDefinition(RodeurModele.COUCHE, RodeurModele::creerCouche);
            event.registerLayerDefinition(SentinelleModele.COUCHE, SentinelleModele::creerCouche);
            event.registerLayerDefinition(BaigneurNoyeModele.COUCHE, BaigneurNoyeModele::creerCouche);
            event.registerLayerDefinition(AnguilleModele.COUCHE, AnguilleModele::creerCouche);
            event.registerLayerDefinition(CrabeRouilleModele.COUCHE, CrabeRouilleModele::creerCouche);
            event.registerLayerDefinition(MannequinModele.COUCHE, MannequinModele::creerCouche);
            event.registerLayerDefinition(PrecepteurModele.COUCHE, PrecepteurModele::creerCouche);
            event.registerLayerDefinition(ArcherModele.COUCHE, ArcherModele::creerCouche);
            event.registerLayerDefinition(ScaphandrierModele.COUCHE, ScaphandrierModele::creerCouche);
            event.registerLayerDefinition(PorteRendu.COUCHE, PorteGeometrie::creerCouche);
            event.registerLayerDefinition(LevierRendu.COUCHE, LevierGeometrie::creerCouche);
            event.registerLayerDefinition(ClocheRendu.COUCHE, ClocheGeometrie::creerCouche);
            event.registerLayerDefinition(CasierRendu.COUCHE, CasierGeometrie::creerCouche);
            event.registerLayerDefinition(CoffreRacinesRendu.COUCHE, CoffreRacinesGeometrie::creerCouche);
            event.registerLayerDefinition(CoffreStationRendu.COUCHE, CoffreStationGeometrie::creerCouche);
            event.registerLayerDefinition(CoffreSoufflesRendu.COUCHE, CoffreSoufflesGeometrie::creerCouche);
            event.registerLayerDefinition(LevierStationRendu.COUCHE, LevierStationGeometrie::creerCouche);
            event.registerLayerDefinition(ValveStationRendu.COUCHE, ValveStationGeometrie::creerCouche);
            event.registerLayerDefinition(PorteStationRendu.COUCHE, PorteStationGeometrie::creerCouche);
            event.registerLayerDefinition(LeviathanModele.COUCHE, LeviathanModele::creerCouche);
            event.registerLayerDefinition(RocModele.COUCHE, RocModele::creerCouche);
        }

        @SubscribeEvent
        static void rendus(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Grappin.CROCHET.get(), RenduCrochet::new);
            event.registerEntityRenderer(Grappin.PLUME.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);   // la plume n'est que sa traînee de particules
            event.registerEntityRenderer(Grappin.SERAPHIN.get(), SeraphinRendu::new);
            event.registerEntityRenderer(Grappin.GRAINE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);   // la graine n'est que sa traînee de particules
            event.registerEntityRenderer(Grappin.GOLEM.get(), GolemRendu::new);
            event.registerEntityRenderer(Grappin.RODEUR.get(), RodeurRendu::new);
            event.registerEntityRenderer(Grappin.JEUNE_RODEUR.get(), JeuneRodeurRendu::new);
            event.registerEntityRenderer(Grappin.SENTINELLE.get(), MonstresDonjonRendu.Sentinelle::new);
            event.registerEntityRenderer(Grappin.BAIGNEUR.get(), MonstresDonjonRendu.Baigneur::new);
            event.registerEntityRenderer(Grappin.ANGUILLE.get(), MonstresDonjonRendu.AnguilleRendu::new);
            event.registerEntityRenderer(Grappin.CRABE.get(), MonstresDonjonRendu.Crabe::new);
            event.registerEntityRenderer(Grappin.MANNEQUIN.get(), MonstresDonjonRendu.MannequinRendu::new);
            event.registerEntityRenderer(Grappin.PRECEPTEUR.get(), MonstresDonjonRendu.PrecepteurRendu::new);
            event.registerEntityRenderer(Grappin.ARCHER.get(), MonstresDonjonRendu.Archer::new);
            event.registerEntityRenderer(Grappin.SCAPHANDRIER.get(), ScaphandrierRendu::new);
            event.registerEntityRenderer(Grappin.HARPON.get(), ScaphandrierRendu.Harpon::new);
            event.registerEntityRenderer(DonjonBlocs.PORTE.get(), PorteRendu::new);
            event.registerBlockEntityRenderer(DonjonBlocs.LEVIER_ENTITE.get(), LevierRendu::new);
            event.registerBlockEntityRenderer(DonjonBlocs.CLOCHE_ENTITE.get(), ClocheRendu::new);
            event.registerBlockEntityRenderer(DonjonBlocs.CASIER_ENTITE.get(), CasierRendu::new);
            event.registerBlockEntityRenderer(DonjonBlocs.COFFRE_RACINES_ENTITE.get(), CoffreRacinesRendu::new);
            event.registerBlockEntityRenderer(DonjonBlocs.COFFRE_STATION_ENTITE.get(), CoffreStationRendu::new);
            event.registerBlockEntityRenderer(IlesBlocs.COFFRE_SOUFFLES_ENTITE.get(), CoffreSoufflesRendu::new);
            event.registerBlockEntityRenderer(StationBlocs.POMPE_ENTITE.get(), PompeRendu::new);
            event.registerBlockEntityRenderer(IlesBlocs.ROTOR_VENT_ENTITE.get(), RotorVentRendu::new);
            event.registerBlockEntityRenderer(StationBlocs.LEVIER_ENTITE.get(), LevierStationRendu::new);
            event.registerBlockEntityRenderer(StationBlocs.VALVE_ENTITE.get(), ValveStationRendu::new);
            event.registerEntityRenderer(Grappin.CRISTAL.get(), CristalMarinRendu::new);
            event.registerEntityRenderer(StationBlocs.PORTE.get(), PorteStationRendu::new);
            event.registerEntityRenderer(Grappin.LEVIATHAN.get(), LeviathanRendu::new);
            event.registerEntityRenderer(Grappin.ROC.get(), RocRendu::new);
            event.registerEntityRenderer(Grappin.PLUME_ROC.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);   // comme la plume du Seraphin
        }
    }

    /** La traction, calculee chez le joueur a chaque tick (bus du jeu) : accroche, on est tire en ligne droite vers le point d'ancrage vise, sans balancier ; on s'arrete a ARRIVEE blocs de lui. */
    @EventBusSubscriber(modid = Grappin.MODID, value = Dist.CLIENT)
    public static final class Traction {
        private static int crochetId = -1;              // crochet qui nous tire
        private static double vitesse = 0;              // vitesse de traction du tick precedent (montee progressive au depart)
        private static double plusProche = 1.0E9;       // plus petite distance au crochet depuis l'accroche
        private static int sansProgres = 0;             // ticks de suite sans se rapprocher : un bloc nous bloque, on lache
        private static boolean elan = false;            // on lache avec ESPACE : on garde sa vitesse et on saute

        static Crochet crochetAccroche(LocalPlayer joueur) {
            List<Crochet> l = joueur.level().getEntitiesOfClass(Crochet.class, joueur.getBoundingBox().inflate(Reglages.PORTEE.get() + 10),
                    c -> c.estAccroche() && c.getOwner() == joueur);
            return l.isEmpty() ? null : l.get(0);
        }

        private static void lacher() {
            PacketDistributor.sendToServer(new LacherPayload());     // le serveur supprime le crochet
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Pre event) {
            LocalPlayer joueur = Minecraft.getInstance().player;
            if (joueur == null || Minecraft.getInstance().isPaused()) {
                return;
            }
            Crochet c = crochetAccroche(joueur);
            if (Minecraft.getInstance().options.keyUse.isDown() || !crochetsLances(joueur)) {
                relache = false;
            } else if (!relache) {                          // le clic droit est relache alors qu'un crochet existe : on le lache, en vol comme accroche
                relache = true;
                lacher();
            }
            boolean touche = TouchesDonjon.LACHER.isDown() && Minecraft.getInstance().screen == null;
            boolean appuiEspace = touche && !espaceAvant;
            espaceAvant = touche;
            if (c == null) {
                if (crochetId != -1) {                      // le crochet vient de se detacher
                    if (elan) {                             // lache avec ESPACE : on garde sa vitesse (reglable) et on saute
                        Vec3 v = joueur.getDeltaMovement().scale(Reglages.CONSERVATION.get());
                        joueur.setDeltaMovement(v.x, v.y + Reglages.SAUT.get(), v.z);
                    }
                    crochetId = -1;
                    vitesse = 0;
                    elan = false;
                }
                return;
            }
            Vec3 vers = c.position().subtract(joueur.getBoundingBox().getCenter());
            double d = vers.length();
            if (c.getId() != crochetId) {                   // nouvelle accroche
                crochetId = c.getId();
                vitesse = 0;
                plusProche = d;
                sansProgres = 0;
                elan = false;
            }
            if (appuiEspace) {                              // ESPACE : lacher en route, avec son elan
                elan = true;
                lacher();
                return;
            }
            double arrivee = Reglages.ARRIVEE.get();
            if (d <= arrivee + 0.05) {                      // arrive : on s'arrete a cote de l'ancrage, le crochet se detache, la gravite reprend
                joueur.setDeltaMovement(Vec3.ZERO);
                joueur.fallDistance = 0;
                lacher();
                return;
            }
            if (d < plusProche - 0.02) {
                plusProche = d;
                sansProgres = 0;
            } else if (++sansProgres > 10) {                // un bloc nous retient : on lache plutot que de rester colle
                lacher();
                return;
            }
            vitesse = Math.min(Reglages.VITESSE_TRACTION.get(), vitesse + Reglages.ACCELERATION.get());
            double v = Math.min(vitesse, Math.max(0.12, (d - arrivee) * 0.4));      // on ralentit en arrivant
            joueur.setDeltaMovement(vers.scale(v / d));
            joueur.fallDistance = 0;
        }

        private static boolean espaceAvant = false;         // etat d'ESPACE au tick precedent : on ne lache qu'a l'appui, pas en le maintenant
        private static boolean relache = false;             // le clic droit a ete relache et le lacher est deja demande (un seul message par lancer)
        private static boolean boutonAvant = false;         // etat du clic droit a la fin du tick precedent : sert a ignorer la repetition d'un clic maintenu

        private static boolean crochetsLances(LocalPlayer joueur) {
            return !joueur.level().getEntitiesOfClass(Crochet.class, joueur.getBoundingBox().inflate(Reglages.PORTEE.get() + 10), k -> k.getOwner() == joueur).isEmpty();
        }

        @SubscribeEvent
        static void finDeTick(ClientTickEvent.Post event) {
            boutonAvant = Minecraft.getInstance().options.keyUse.isDown();
        }

        /** Le jeu repete le clic droit tant qu'on le maintient : avec le grappin, maintenir ne doit pas relancer sans cesse (il faut un nouvel appui). */
        @SubscribeEvent
        static void clic(InputEvent.InteractionKeyMappingTriggered event) {
            LocalPlayer joueur = Minecraft.getInstance().player;
            if (event.isUseItem() && boutonAvant && joueur != null && joueur.getItemInHand(event.getHand()).getItem() instanceof GrappinItem) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
    }

    /** Le crochet en vol : le modele 3D donjon:item/crochet (griffes vers +X), tourne comme une fleche dans le sens du vol. */
    static class RenduCrochet extends EntityRenderer<Crochet> {
        private static final float ECHELLE_CROCHET = 0.75F;
        private static final float CHARNIERE_X = 2 / 16F, CHARNIERE_Y = 1 / 16F;

        RenduCrochet(EntityRendererProvider.Context contexte) {
            super(contexte);
        }

        @Override
        public ResourceLocation getTextureLocation(Crochet crochet) {
            return TextureAtlas.LOCATION_BLOCKS;
        }

        @Override
        public void render(Crochet crochet, float lacet, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partiel, crochet.yRotO, crochet.getYRot()) - 90.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partiel, crochet.xRotO, crochet.getXRot())));
            pose.scale(ECHELLE_CROCHET, ECHELLE_CROCHET, ECHELLE_CROCHET);
            var modeles = Minecraft.getInstance().getModelManager();
            var objets = Minecraft.getInstance().getItemRenderer();
            objets.render(crochet.getItem(), ItemDisplayContext.NONE, false, pose, tampons, lumiere, OverlayTexture.NO_OVERLAY,
                    modeles.getModel(Rendus.MODELE_TIGE));
            // Les 4 griffes : la meme griffe, un quart de tour autour de la tige chaque fois, repliee autour de sa charniere selon
            // le moment du vol (Griffes.ouverture : elles s'ouvrent apres le tir et serrent l'ancrage a l'accroche).
            float vol = crochet.tickCount + partiel;
            float accroche = crochet.accrocheA() < 0 ? 0 : crochet.tickCount - crochet.accrocheA() + partiel;
            float replie = (1 - Griffes.ouverture(vol, crochet.estAccroche(), accroche)) * Griffes.ANGLE_REPLIE;
            BakedModel griffe = modeles.getModel(Rendus.MODELE_GRIFFE);
            for (int k = 0; k < 4; k++) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(90 * k));
                pose.translate(CHARNIERE_X, CHARNIERE_Y, 0);                  // charniere au collier : (10, 9, 8) dans le modele, centre en (8, 8, 8)
                pose.mulPose(Axis.ZP.rotationDegrees(replie));               // repliee vers l'arriere, le long de la tige
                pose.translate(-CHARNIERE_X, -CHARNIERE_Y, 0);
                objets.render(crochet.getItem(), ItemDisplayContext.NONE, false, pose, tampons, lumiere, OverlayTexture.NO_OVERLAY, griffe);
                pose.popPose();
            }
            pose.popPose();
            super.render(crochet, lacet, partiel, pose, tampons, lumiere);
            Entity lanceur = crochet.getOwner();
            if (lanceur == null) {
                return;
            }
            Vec3 main = lanceur.getRopeHoldPosition(partiel);
            Vec3 ici = crochet.getPosition(partiel);
            Vec3 d = main.subtract(ici);
            double[][] pts = Corde.points(d.x, d.y, d.z, Corde.mou(crochet.estAccroche(), d.length()), Corde.SEGMENTS);
            // Lumiere prise aux deux bouts et melangee le long de la corde, comme la laisse : visible dans le noir sans briller.
            BlockPos bc = BlockPos.containing(ici), bm = BlockPos.containing(main);
            int blocC = crochet.level().getBrightness(LightLayer.BLOCK, bc), blocM = crochet.level().getBrightness(LightLayer.BLOCK, bm);
            int cielC = crochet.level().getBrightness(LightLayer.SKY, bc), cielM = crochet.level().getBrightness(LightLayer.SKY, bm);
            double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
            float demi = Corde.LARGEUR / 2;
            float ox = horiz < 1.0E-4 ? demi : (float) (-d.z / horiz) * demi;
            float oz = horiz < 1.0E-4 ? 0 : (float) (d.x / horiz) * demi;
            VertexConsumer corde = tampons.getBuffer(RenderType.leash());
            Matrix4f m = pose.last().pose();
            bande(corde, m, pts, ox, 0, oz, blocC, blocM, cielC, cielM, false);      // bande a plat, du crochet a la main
            bande(corde, m, pts, 0, demi, 0, blocC, blocM, cielC, cielM, true);      // bande debout, de la main au crochet : le meme tampon (triangle strip) enchaine les deux bandes sans triangle parasite, comme la laisse
        }

        /** Une bande de la corde (triangle strip), deux tons de brun en alternance pour l'effet tresse. */
        private static void bande(VertexConsumer c, Matrix4f m, double[][] pts, float ox, float oy, float oz, int blocC, int blocM, int cielC, int cielM, boolean envers) {
            for (int k = 0; k < pts.length; k++) {
                int i = envers ? pts.length - 1 - k : k;
                float t = (float) i / (pts.length - 1);
                int lum = LightTexture.pack((int) Mth.lerp(t, blocC, blocM), (int) Mth.lerp(t, cielC, cielM));
                int r = i % 2 == 0 ? 139 : 105, g = i % 2 == 0 ? 105 : 78, b = i % 2 == 0 ? 70 : 50;
                float x = (float) pts[i][0], y = (float) pts[i][1], z = (float) pts[i][2];
                c.addVertex(m, x - ox, y - oy, z - oz).setColor(r, g, b, 255).setLight(lum);
                c.addVertex(m, x + ox, y + oy, z + oz).setColor(r, g, b, 255).setLight(lum);
            }
        }
    }
}
