package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.tutorial.Parcours.Etape;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The course's pure rules: fixed order, current step per player, objectives reached early, a second player of the same
 * colony, skip / resume / replay, the hub visit during the town hall's site, the speed-up, and that every step can be done.
 */
class ParcoursTest
{
    private static final List<String> ORDER = List.of(
      "hotel_de_ville", "hub", "entrepot", "depot", "recolte", "banque", "mine", "filons",
      "residence", "restaurant", "ferme", "bucheron", "poulailler", "hotel_de_ville_2", "fin");

    private static String current(final Set<String> objectifs, final Set<String> visites)
    {
        final Etape etape = Parcours.current(objectifs, visites);
        return etape == null ? null : etape.id();
    }

    @Test
    void fixedOrderOfTheFiche()
    {
        assertEquals(ORDER, Parcours.steps(Parcours.Chapitre.COLONIE).stream().map(Etape::id).toList());
        assertEquals(15, Parcours.count());
        assertEquals(1, Parcours.number(Parcours.HOTEL_DE_VILLE));
        assertEquals(15, Parcours.number(Parcours.FIN));
        assertEquals(0, Parcours.number("inconnue"));
        // The bank before the mine: the Mine's Ramasser is greyed without a bank
        assertTrue(Parcours.number(Parcours.BANQUE) < Parcours.number(Parcours.MINE));
        assertEquals(Parcours.Chapitre.DEFENSE, Parcours.Chapitre.COLONIE.next());
        assertEquals(Parcours.Chapitre.ATTAQUE, Parcours.Chapitre.DEFENSE.next());
        assertNull(Parcours.Chapitre.ATTAQUE.next());
    }

    @Test
    void buildingObjectives()
    {
        final Map<String, String> expected = Map.ofEntries(
          Map.entry("hotel_de_ville", "townhall"), Map.entry("entrepot", "warehouse"), Map.entry("depot", "depot_regional"),
          Map.entry("banque", "banque_regionale"), Map.entry("mine", "mine_couronnes"), Map.entry("residence", "residence"),
          Map.entry("restaurant", "cook"), Map.entry("ferme", "farmer"), Map.entry("bucheron", "lumberjack"),
          Map.entry("poulailler", "chickenherder"), Map.entry("hotel_de_ville_2", "townhall"));
        for (final Etape etape : Parcours.steps())
        {
            if (etape.kind() == Parcours.Kind.BUILDING)
            {
                assertEquals(expected.get(etape.id()), etape.building(), etape.id());
                assertEquals(etape.id().equals("hotel_de_ville_2") ? 2 : 1, etape.level(), etape.id());
            }
        }
        assertEquals(11, Parcours.steps().stream().filter(e -> e.kind() == Parcours.Kind.BUILDING).count());
    }

    @Test
    void everyStepCanBeDone()
    {
        for (final Etape etape : Parcours.steps())
        {
            assertTrue(etape.hasObjective() || etape.visit(), etape.id() + " n'a aucun moyen d'être validée");
            if (etape.kind() == Parcours.Kind.BUILDING)
            {
                assertNotNull(etape.building(), etape.id());
                assertTrue(etape.level() >= 1, etape.id());
            }
        }
        // Walking the whole course with only what each step asks reaches the end
        final Set<String> objectifs = new HashSet<>();
        final Set<String> visites = new HashSet<>();
        int guard = 0;
        Etape etape;
        while ((etape = Parcours.current(objectifs, visites)) != null)
        {
            assertTrue(guard++ < 100, "le parcours ne finit pas");
            if (etape.hasObjective())
            {
                objectifs.add(etape.id());
            }
            if (etape.visit())
            {
                assertTrue(Parcours.acceptsVisit(etape.id(), objectifs, visites, true), etape.id());
                visites.add(etape.id());
            }
        }
        assertTrue(Parcours.objectivesDone(objectifs));
    }

    @Test
    void currentStepWithoutColonyIsTheFirst()
    {
        assertEquals("hotel_de_ville", current(Set.of(), Set.of()));
    }

    @Test
    void objectiveReachedEarlyIsSkipped()
    {
        // The player built a residence before the warehouse: the guiding goes to the warehouse, then skips the residence
        final Set<String> objectifs = new HashSet<>(Set.of("hotel_de_ville", "residence"));
        final Set<String> visites = new HashSet<>(Set.of("hub"));
        assertEquals("entrepot", current(objectifs, visites));
        objectifs.addAll(Set.of("entrepot", "depot", "recolte", "banque", "mine", "filons"));
        visites.addAll(Set.of("recolte", "filons"));
        assertEquals("restaurant", current(objectifs, visites));
    }

    @Test
    void secondPlayerOfTheColonyOnlyHasTheVisits()
    {
        final Set<String> objectifs = Set.of("hotel_de_ville", "entrepot", "depot", "recolte", "banque");
        // The first player made the hub visit and the Récolte himself
        assertEquals("mine", current(objectifs, Set.of("hub", "recolte")));
        // The second has the same colony but none of the visits: the hub, then the Dépôt's window, nothing to build again
        final Set<String> second = new HashSet<>();
        assertEquals("hub", current(objectifs, second));
        second.add("hub");
        assertEquals("recolte", current(objectifs, second));
        assertTrue(Parcours.acceptsVisit("recolte", objectifs, second, true));
        second.add("recolte");
        assertEquals("mine", current(objectifs, second));
    }

    @Test
    void visitOnlyForTheCurrentStep()
    {
        final Set<String> objectifs = Set.of("hotel_de_ville");
        // A forged visit of a later step, or of a step without a visit, is refused
        assertFalse(Parcours.acceptsVisit("fin", objectifs, Set.of(), true));
        assertFalse(Parcours.acceptsVisit("recolte", objectifs, Set.of(), true));
        assertFalse(Parcours.acceptsVisit("entrepot", objectifs, Set.of("hub"), true));
        assertFalse(Parcours.acceptsVisit("inconnue", objectifs, Set.of(), true));
        assertTrue(Parcours.acceptsVisit("hub", objectifs, Set.of(), true));
        // Twice: the second time changes nothing
        assertFalse(Parcours.acceptsVisit("hub", objectifs, Set.of("hub"), true));
    }

    @Test
    void hubVisitAcceptedDuringTheTownHallSite()
    {
        // Step 1 still running (town hall not finished), but its site exists: the hub opened by the founding counts
        assertTrue(Parcours.acceptsVisit("hub", Set.of(), Set.of(), true));
        // No town hall at all: refused
        assertFalse(Parcours.acceptsVisit("hub", Set.of(), Set.of(), false));
        // Once the town hall is done, the player is already past the hub
        assertEquals("entrepot", current(Set.of("hotel_de_ville"), Set.of("hub")));
        // The exception is only for the hub
        assertFalse(Parcours.acceptsVisit("recolte", Set.of(), Set.of(), true));
    }

    @Test
    void endOfTheCourse()
    {
        final Set<String> objectifs = new HashSet<>();
        Parcours.steps().stream().filter(Etape::hasObjective).forEach(e -> objectifs.add(e.id()));
        final Set<String> visites = new HashSet<>(Set.of("hub", "recolte", "filons"));
        assertEquals("fin", current(objectifs, visites));
        visites.add("fin");
        assertNull(current(objectifs, visites));
    }

    @Test
    void skipResumeReplay()
    {
        final TutorialData data = new TutorialData();
        final UUID id = UUID.randomUUID();
        final TutorialData.Colony colony = data.colony("minecraft:overworld|1", "a");
        data.reach(colony, "hotel_de_ville");
        final TutorialData.Player player = data.player(id);
        data.visit(player, "hub");
        data.see(player, FirstOpen.CATALOGUE);

        data.setPasse(player, true);
        assertTrue(player.passe());
        // Skipping keeps the colony's progress and the player's visits
        assertEquals("entrepot", current(colony.objectifs(), player.visites()));

        data.setPasse(player, false);
        assertFalse(player.passe());

        data.setPasse(player, true);
        data.visit(player, "fin");
        assertTrue(player.finLue());
        data.replay(player);
        assertFalse(player.passe());
        assertFalse(player.finLue());
        assertTrue(player.visites().isEmpty());
        assertTrue(player.vus().isEmpty());
        // Nothing is demolished: the colony's objectives stay, the player has the hub visit again
        assertTrue(colony.objectifs().contains("hotel_de_ville"));
        assertEquals("hub", current(colony.objectifs(), player.visites()));
    }

    @Test
    void firstOpenSeenOnce()
    {
        final TutorialData data = new TutorialData();
        final TutorialData.Player player = data.player(UUID.randomUUID());
        assertTrue(data.see(player, FirstOpen.ARBRE));
        assertFalse(data.see(player, FirstOpen.ARBRE));
        assertTrue(FirstOpen.isKnown(FirstOpen.BOUTIQUE));
        assertFalse(FirstOpen.isKnown("table_de_liaison"));
    }

    @Test
    void speedUpOnlyForObjectivesNotReached()
    {
        assertTrue(Parcours.isAccelerated(Set.of(), "townhall", 1));
        assertTrue(Parcours.isAccelerated(Set.of(), "warehouse", 1));
        // A level the course does not ask is not sped up
        assertFalse(Parcours.isAccelerated(Set.of(), "warehouse", 2));
        assertFalse(Parcours.isAccelerated(Set.of(), "baker", 1));
        // The second warehouse is not
        assertFalse(Parcours.isAccelerated(Set.of("entrepot"), "warehouse", 1));
        // The town hall's level 2 still is once its level 1 is done
        assertTrue(Parcours.isAccelerated(Set.of("hotel_de_ville"), "townhall", 2));
        // Nothing once every objective is reached
        final Set<String> all = new HashSet<>();
        Parcours.steps().stream().filter(Etape::hasObjective).forEach(e -> all.add(e.id()));
        assertTrue(Parcours.accelerated(all).isEmpty());
        assertEquals(11, Parcours.accelerated(Set.of()).size());
    }

    @Test
    void speedArithmetic()
    {
        assertEquals(8, TutorialSpeed.apply(30, true));
        assertEquals(13, TutorialSpeed.apply(52, true));
        assertEquals(30, TutorialSpeed.apply(30, false));
        // At least 5 s, never longer than the base
        assertEquals(5, TutorialSpeed.apply(12, true));
        assertEquals(3, TutorialSpeed.apply(3, true));
        // The course's waiting time: 10 sites at level 1, 1 at level 2
        assertEquals(93, 10 * TutorialSpeed.apply(30, true) + TutorialSpeed.apply(52, true));
    }

    @Test
    void existingBuildingsMeetObjectives()
    {
        // A colony met for the first time with a town hall at level 2 and a warehouse
        final Set<String> reached = Parcours.objectivesReachedBy(Map.of("townhall", List.of(2), "warehouse", List.of(1, 3)));
        assertEquals(Set.of("hotel_de_ville", "hotel_de_ville_2", "entrepot"), reached);
        assertTrue(Parcours.objectivesReachedBy("townhall", 0).isEmpty());
    }

    @Test
    void colonyEntryResetWhenTheIdIsReused()
    {
        final TutorialData data = new TutorialData();
        final String key = "minecraft:overworld|3";
        final TutorialData.Colony first = data.colony(key, "ancienne");
        data.reach(first, "entrepot");
        assertTrue(data.reward(first, "entrepot"));
        assertFalse(data.reward(first, "entrepot"));
        assertSame(first, data.colony(key, "ancienne"));

        // Same id, another colony: nothing is inherited
        final TutorialData.Colony second = data.colony(key, "nouvelle");
        assertTrue(second.objectifs().isEmpty());
        assertTrue(second.recompensees().isEmpty());

        data.reset(key, "nouvelle");
        assertTrue(data.colony(key, "nouvelle").objectifs().isEmpty());
        data.forget(key);
        assertNull(data.colonyIfPresent(key));
    }

    @Test
    void waitingCratesAndSaving()
    {
        final TutorialData data = new TutorialData();
        final String key = "minecraft:overworld|1";
        final TutorialData.Colony colony = data.colony(key, "jour-12");
        data.reach(colony, "hotel_de_ville");
        data.reward(colony, "hotel_de_ville");
        data.queueCrates(colony, "bois", 1);
        data.queueCrates(colony, "pierre", 2);
        data.unqueueCrates(colony, "pierre", 1);
        assertEquals(2, colony.caissesEnAttenteTotal());
        data.setHorsTuto(colony, true);
        final UUID id = UUID.randomUUID();
        final TutorialData.Player player = data.player(id);
        data.visit(player, "hub");
        data.see(player, FirstOpen.HDV);
        data.setPasse(player, true);
        data.visit(player, "fin");

        final TutorialData loaded = TutorialData.load(data.save(new CompoundTag(), null), null);
        final TutorialData.Colony back = loaded.colonyIfPresent(key);
        assertNotNull(back);
        assertEquals("jour-12", back.repere());
        assertEquals(Set.of("hotel_de_ville"), back.objectifs());
        assertEquals(Set.of("hotel_de_ville"), back.recompensees());
        assertEquals(Map.of("bois", 1, "pierre", 1), back.caissesEnAttente());
        assertTrue(back.horsTuto());
        assertFalse(back.fini());
        final TutorialData.Player p = loaded.playerIfPresent(id);
        assertNotNull(p);
        assertEquals(Set.of("hub", "fin"), p.visites());
        assertEquals(Set.of(FirstOpen.HDV), p.vus());
        assertTrue(p.passe());
        assertTrue(p.finLue());
    }
}
