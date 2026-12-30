package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.build.DeplacementMode.Bouton;
import fr.kodistan.interregne.client.build.DeplacementMode.Gestes;
import fr.kodistan.interregne.client.build.DeplacementMode.Gestes.Phase;
import fr.kodistan.interregne.client.build.DeplacementMode.Gestes.Suite;
import fr.kodistan.interregne.deplacement.DeplacementDemandePayload;
import fr.kodistan.interregne.deplacement.DeplacementReponsePayload;
import fr.kodistan.interregne.deplacement.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les gestes du § 6.2 de docs/oneshot/deplacer-batiment-conception.md. */
class DeplacementModeTest
{
    private static final BlockPos ICI = new BlockPos(100, 64, 200);
    private static final BlockPos LA = new BlockPos(130, 64, 210);

    private static Gestes tenu(final boolean depuisFiche)
    {
        final Gestes g = new Gestes();
        g.prendre(3, ICI, depuisFiche);
        return g;
    }

    private static DeplacementReponsePayload refus(final DeplacementDemandePayload demande)
    {
        return DeplacementReponsePayload.refus(demande, Component.literal("Une route passe ici."));
    }

    @Test
    void annulerRendLaFicheOuLesMainsVides()
    {
        final Gestes deLaFiche = tenu(true);
        assertEquals(Suite.FICHE, deLaFiche.annuler());
        assertEquals(Phase.MAINS_VIDES, deLaFiche.phase);

        final Gestes deLaVue = tenu(false);
        assertEquals(Suite.LACHE, deLaVue.annuler());
        assertEquals(Suite.QUITTER, deLaVue.annuler(), "mains vides, Échap quitte la vue");
    }

    @Test
    void validerEnvoiePuisToutAttendLaReponse()
    {
        final Gestes g = tenu(false);
        g.viser(LA, Rotation.CLOCKWISE_90);
        final DeplacementDemandePayload demande = g.valider(0);
        assertEquals(new DeplacementDemandePayload(3, ICI, LA, Rotation.CLOCKWISE_90, false, false), demande);
        assertNull(g.valider(1), "un second Entrée n'envoie pas deux fois");
        assertEquals(Suite.QUITTER, g.annuler(), "l'ordre est parti : Échap rend seulement la main au joueur");
        g.viser(ICI, Rotation.NONE);
        assertEquals(LA, g.ancre, "le bâtiment ne bouge plus pendant l'attente");
        assertEquals(Phase.ATTENTE, g.phase);
    }

    @Test
    void lAccordVideLesMains()
    {
        final Gestes g = tenu(true);
        g.viser(LA, Rotation.NONE);
        assertEquals(Suite.DEPLACE, g.repondre(DeplacementReponsePayload.accord(g.valider(0), List.of())));
        assertEquals(Phase.MAINS_VIDES, g.phase);
        // On enchaîne : la fiche d'origine est oubliée
        g.prendre(3, LA, false);
        assertEquals(Suite.LACHE, g.annuler());
    }

    @Test
    void leRefusLaisseLeBatimentEnMain()
    {
        final Gestes g = tenu(true);
        g.viser(LA, Rotation.NONE);
        assertEquals(Suite.REFUSE, g.repondre(refus(g.valider(0))));
        assertEquals(Phase.EN_MAIN, g.phase);
        assertEquals(LA, g.ancre);
        assertEquals("Une route passe ici.", g.message);
        assertNotNull(g.valider(1), "on peut réessayer");
    }

    @Test
    void lAvertissementDemandeUnSecondEntree()
    {
        final Gestes g = tenu(false);
        g.viser(LA, Rotation.NONE);
        final List<BlockPos> blocs = List.of(ICI.above());
        assertEquals(Suite.AVERTI, g.repondre(DeplacementReponsePayload.avertissement(g.valider(0), blocs)));
        assertEquals(blocs, g.blocs);
        assertEquals(Phase.EN_MAIN, g.phase);
        final DeplacementDemandePayload seconde = g.valider(1);
        assertTrue(seconde.averti());
        assertEquals(Suite.DEPLACE, g.repondre(DeplacementReponsePayload.accord(seconde, blocs)));
        // Le bâtiment suivant a ses propres blocs
        g.prendre(3, ICI, false);
        assertFalse(g.averti);
        assertEquals(List.of(), g.blocs);
    }

    @Test
    void memePlaceEtMemeSensNEnvoientRien()
    {
        final Gestes g = tenu(false);
        assertNull(g.valider(0));
        g.viser(ICI, Rotation.CLOCKWISE_90);
        assertNotNull(g.valider(0), "tourné sur place, c'est un déplacement");
    }

    @Test
    void uneReponseEnRetardNeTouchePasLeBatimentSuivant()
    {
        final Gestes g = tenu(false);
        g.viser(LA, Rotation.NONE);
        final DeplacementDemandePayload ancienne = g.valider(0);
        g.expirer(Gestes.ATTENTE_MS + 1);
        assertEquals(Phase.EN_MAIN, g.phase, "sans réponse, les boutons reviennent");
        g.annuler();
        g.prendre(3, LA, false);
        assertEquals(Suite.RIEN, g.repondre(DeplacementReponsePayload.accord(ancienne, List.of())));
        assertEquals(Phase.EN_MAIN, g.phase);
    }

    @Test
    void leControleRefuseCetEndroitSeulement()
    {
        final Gestes g = tenu(false);
        g.viser(LA, Rotation.NONE);
        assertNull(g.controler(0), "rien n'est demandé tant que le bâtiment suit la souris");
        g.pose = true;
        final DeplacementDemandePayload controle = g.controler(0);
        assertTrue(controle.controle());
        assertNull(g.controler(1));
        g.repondre(refus(controle));
        assertEquals("Une route passe ici.", g.refusIci);
        g.viser(LA.east(), Rotation.NONE);
        assertNull(g.refusIci);
        g.repondre(refus(controle));
        assertNull(g.refusIci, "la réponse parlait de l'endroit d'avant");
    }

    @Test
    void lesBlocsGenantsSuiventLeRefus()
    {
        final Gestes g = tenu(false);
        g.viser(LA, Rotation.NONE);
        g.pose = true;
        final List<BlockPos> genants = List.of(LA.above());
        g.repondre(DeplacementReponsePayload.refus(g.controler(0), Component.literal("Des blocs posés ici seraient détruits."), genants));
        assertEquals(genants, g.genants);
        g.viser(LA.east(), Rotation.NONE);
        assertEquals(List.of(), g.genants, "ils ne gênaient que l'endroit d'avant");
    }

    @Test
    void leBoutonDeLaFiche()
    {
        assertEquals(Bouton.ABSENT, DeplacementMode.bouton("townhall", 3, 5, true));
        assertEquals(Bouton.ABSENT, DeplacementMode.bouton("residence", 0, 5, true), "jamais construit");
        assertEquals(Bouton.ACTIF, DeplacementMode.bouton("residence", 2, 5, true));
        assertEquals(Bouton.TROP_LOIN, DeplacementMode.bouton("residence", 2, 5, false), "fiche ouverte de loin");
        assertEquals(Bouton.ACTIF, DeplacementMode.bouton("postbox", 0, 0, true), "sans niveau n'est pas jamais construit");
    }

    /** Une vue de bâtiment réduite à ce que la prise regarde ; {@code ville} répond pour sa ville. */
    private static IBuildingView vue(final Map<BlockPos, IBuildingView> ville, final String type, final BlockPos ici, final BlockPos parent, final int niveau,
      final boolean chantier) throws ReflectiveOperationException
    {
        final Constructor<?> entree = BuildingEntry.class.getDeclaredConstructors()[0];
        entree.setAccessible(true);
        final Object entry = entree.newInstance(ResourceLocation.fromNamespaceAndPath("minecolonies", type), null, null, null, List.of());
        final Object colonie = Proxy.newProxyInstance(IColonyView.class.getClassLoader(), new Class<?>[] {IColonyView.class},
          (proxy, method, args) -> method.getName().equals("getBuilding") ? ville.get(args[0]) : null);
        final IBuildingView vue = (IBuildingView) Proxy.newProxyInstance(IBuildingView.class.getClassLoader(), new Class<?>[] {IBuildingView.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getColony" -> colonie;
              case "getBuildingType" -> entry;
              case "getPosition", "getID" -> ici;
              case "getParent" -> parent;
              case "getBuildingLevel" -> niveau;
              case "getBuildingMaxLevel" -> 5;
              case "isBuilding" -> chantier;
              case "isRepairing", "isDeconstructing" -> false;
              default -> throw new UnsupportedOperationException(method.getName());
          });
        ville.put(ici, vue);
        return vue;
    }

    @Test
    void uneAnnexePrendLeBatimentQuiLEmmene() throws ReflectiveOperationException
    {
        final Map<BlockPos, IBuildingView> ville = new HashMap<>();
        final IBuildingView caserne = vue(ville, "barracks", ICI, BlockPos.ZERO, 3, false);
        final IBuildingView tour = vue(ville, "barrackstower", ICI.offset(8, 0, 8), ICI, 0, false);
        assertSame(caserne, DeplacementMode.racine(tour));
        assertSame(caserne, DeplacementMode.racine(caserne));
        final IBuildingView orpheline = vue(ville, "barrackstower", LA, LA.east(50), 1, false);
        assertSame(orpheline, DeplacementMode.racine(orpheline), "parent disparu : le serveur la déplace seule aussi");

        // Le bouton de la tour est celui de la caserne : son niveau à elle, et son bloc chargé, pas ceux de la tour
        assertEquals(Bouton.ACTIF, DeplacementMode.bouton(tour, ICI::equals));
        assertEquals(Bouton.TROP_LOIN, DeplacementMode.bouton(tour, tour.getPosition()::equals));
        vue(ville, "barracks", ICI, BlockPos.ZERO, 0, false);
        assertEquals(Bouton.ABSENT, DeplacementMode.bouton(tour, ou -> true), "caserne jamais construite");
        vue(ville, "barracks", ICI, BlockPos.ZERO, 3, true);
        assertEquals(Bouton.ABSENT, DeplacementMode.bouton(tour, ou -> true), "caserne en chantier");
        vue(ville, "townhall", ICI, BlockPos.ZERO, 3, false);
        assertEquals(Bouton.ABSENT, DeplacementMode.bouton(tour, ou -> true), "annexe de l'hôtel de ville");
    }

    @Test
    void quatreQuartsDeTourRamenentAuMemeEndroit()
    {
        // Largeur paire et hutte excentrée : là où un tour autour de la hutte ferait sauter le bâtiment
        final BoundingBox emprise = new BoundingBox(97, 63, 195, 106, 75, 207);
        final int x = DeplacementMode.milieu(97, 106);
        final int z = DeplacementMode.milieu(195, 207);
        for (final Rotation rotation : Rotation.values())
        {
            final BlockPos ancre = DeplacementMode.ancrePour(ICI, emprise, rotation, x, 64, z);
            final BoundingBox arrivee = new Transformation(ICI, ancre, rotation, emprise).empriseArrivee();
            assertEquals(x, DeplacementMode.milieu(arrivee.minX(), arrivee.maxX()), rotation + " en x");
            assertEquals(z, DeplacementMode.milieu(arrivee.minZ(), arrivee.maxZ()), rotation + " en z");
        }
        assertEquals(ICI, DeplacementMode.ancrePour(ICI, emprise, Rotation.NONE, x, 64, z));
    }

    @Test
    void unBatimentFixeDitPourquoi()
    {
        assertEquals("L'hôtel de ville ne se déplace pas.", DeplacementMode.fixe("townhall", 3, 5));
        assertEquals("Ce bâtiment n'est pas encore construit.", DeplacementMode.fixe("tavern", 0, 3));
        assertNull(DeplacementMode.fixe("tavern", 1, 3));
        // Une boîte aux lettres n'a pas de niveau
        assertNull(DeplacementMode.fixe("postbox", 0, 0));
    }
}
