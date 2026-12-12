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
 * colony, skip / resume / replay, no visit before its objective, the 5 habitations placed, a visit waived when nothing is
 * left to visit, the recruiting of a 2nd player without buying, the speed-up, and that every step can be done.
 */
class ParcoursTest
{
    private static final List<String> ORDER = List.of(
      "hotel_de_ville", "hub", "entrepot", "depot", "recolte", "banque", "mine", "filons",
      "residence", "restaurant", "ferme", "bucheron", "poulailler", "hotel_de_ville_2",
      "taverne", "relais", "caserne", "tour_de_garde", "academie", "recrutement", "fin");

    /**
     * Every step with a visit, so a player who made them all is only waiting for the colony.
     */
    private static Set<String> allVisits()
    {
        final Set<String> visites = new HashSet<>();
        Parcours.steps().stream().filter(Etape::visit).forEach(e -> visites.add(e.id()));
        return visites;
    }

    private static Set<String> allObjectives()
    {
        final Set<String> objectifs = new HashSet<>();
        Parcours.steps().stream().filter(Etape::hasObjective).forEach(e -> objectifs.add(e.id()));
        return objectifs;
    }

    /**
     * The objectives and visits of every step before this one, as a first player who did them all.
     */
    private static Set<String> objectivesBefore(final String stepId)
    {
        final Set<String> objectifs = new HashSet<>();
        for (final Etape etape : Parcours.steps())
        {
            if (etape.id().equals(stepId))
            {
                break;
            }
            if (etape.hasObjective())
            {
                objectifs.add(etape.id());
            }
        }
        return objectifs;
    }

    private static Set<String> visitsBefore(final String stepId)
    {
        final Set<String> visites = new HashSet<>();
        for (final Etape etape : Parcours.steps())
        {
            if (etape.id().equals(stepId))
            {
                break;
            }
            if (etape.visit())
            {
                visites.add(etape.id());
            }
        }
        return visites;
    }

    private static String current(final Set<String> objectifs, final Set<String> visites)
    {
        final Etape etape = Parcours.current(objectifs, visites);
        return etape == null ? null : etape.id();
    }

    @Test
    void fixedOrderOfTheFiche()
    {
        assertEquals(ORDER, Parcours.steps(Parcours.Chapitre.COLONIE).stream().map(Etape::id).toList());
        assertEquals(21, Parcours.count());
        assertEquals(1, Parcours.number(Parcours.HOTEL_DE_VILLE));
        assertEquals(21, Parcours.number(Parcours.FIN));
        assertEquals(0, Parcours.number("inconnue"));
        // The bank before the mine: the Mine's Ramasser is greyed without a bank
        assertTrue(Parcours.number(Parcours.BANQUE) < Parcours.number(Parcours.MINE));
        // The level 2 buildings after the town hall's level 2, the places and the school before the recruiting
        for (final String id : List.of("taverne", "relais", "caserne", "tour_de_garde", "academie", "recrutement"))
        {
            assertTrue(Parcours.number(Parcours.HOTEL_DE_VILLE_2) < Parcours.number(id), id);
        }
        assertTrue(Parcours.number(Parcours.CASERNE) < Parcours.number(Parcours.RECRUTEMENT));
        assertTrue(Parcours.number(Parcours.ACADEMIE) < Parcours.number(Parcours.RECRUTEMENT));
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
          Map.entry("poulailler", "chickenherder"), Map.entry("hotel_de_ville_2", "townhall"), Map.entry("taverne", "tavern"),
          Map.entry("relais", "relais_commercial"), Map.entry("caserne", "barracks"), Map.entry("tour_de_garde", "guardtower"),
          Map.entry("academie", "combatacademy"));
        for (final Etape etape : Parcours.steps())
        {
            if (etape.kind() == Parcours.Kind.BUILDING)
            {
                assertEquals(expected.get(etape.id()), etape.building(), etape.id());
                assertEquals(etape.id().equals("hotel_de_ville_2") ? 2 : 1, etape.level(), etape.id());
            }
        }
        assertEquals(16, Parcours.steps().stream().filter(e -> e.kind() == Parcours.Kind.BUILDING).count());
        // Every building step but the two town hall ones is objective + visit of the building's own window (point 4)
        for (final Etape etape : Parcours.steps())
        {
            if (etape.kind() == Parcours.Kind.BUILDING)
            {
                final boolean townHall = "townhall".equals(etape.building());
                assertEquals(!townHall, etape.visit(), etape.id());
                assertEquals(townHall ? null : etape.building(), etape.visitBuilding(), etape.id());
            }
        }
        // Only the habitations count several buildings
        assertEquals(List.of("residence"), Parcours.steps().stream().filter(Etape::counts).map(Etape::id).toList());
        assertEquals(5, Parcours.byId(Parcours.RESIDENCE).count());
        // The actions' visits are their building's window; the hub is the town hall's
        assertEquals("depot_regional", Parcours.byId(Parcours.RECOLTE).visitBuilding());
        assertEquals("mine_couronnes", Parcours.byId(Parcours.FILONS).visitBuilding());
        assertEquals("combatacademy", Parcours.byId(Parcours.RECRUTEMENT).visitBuilding());
        assertEquals(Parcours.Kind.ACTION, Parcours.byId(Parcours.RECRUTEMENT).kind());
        assertEquals("townhall", Parcours.byId(Parcours.HUB).visitBuilding());
        assertNull(Parcours.byId(Parcours.FIN).visitBuilding());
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
                assertTrue(Parcours.acceptsVisit(etape.id(), objectifs, visites), etape.id());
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
        // The player built a residence before the warehouse: the guiding goes to the warehouse first
        final Set<String> objectifs = new HashSet<>(Set.of("hotel_de_ville", "residence"));
        final Set<String> visites = new HashSet<>(Set.of("hub"));
        assertEquals("entrepot", current(objectifs, visites));
        // Everything up to the Filons done: the habitations are already there, only their visit is left
        objectifs.addAll(objectivesBefore(Parcours.RESIDENCE));
        visites.addAll(visitsBefore(Parcours.RESIDENCE));
        assertEquals("residence", current(objectifs, visites));
        assertTrue(Parcours.acceptsVisit("residence", objectifs, visites));
        visites.add("residence");
        assertEquals("restaurant", current(objectifs, visites));
    }

    @Test
    void secondPlayerOfTheColonyOnlyHasTheVisits()
    {
        final Set<String> objectifs = Set.of("hotel_de_ville", "entrepot", "depot", "recolte", "banque");
        // The first player made every visit so far himself
        assertEquals("mine", current(objectifs, Set.of("hub", "entrepot", "depot", "recolte", "banque")));
        // The second has the same colony but none of the visits: the hub, then each window, nothing to build again
        final Set<String> second = new HashSet<>();
        for (final String id : List.of("hub", "entrepot", "depot", "recolte", "banque"))
        {
            assertEquals(id, current(objectifs, second));
            assertTrue(Parcours.acceptsVisit(id, objectifs, second), id);
            second.add(id);
        }
        assertEquals("mine", current(objectifs, second));
        // His visit of a building step: any building of the type, never another
        assertTrue(Parcours.visitOpenedBy(Parcours.byId(Parcours.RESIDENCE), "residence"));
        assertFalse(Parcours.visitOpenedBy(Parcours.byId(Parcours.RESIDENCE), "cook"));
        assertTrue(Parcours.visitOpenedBy(Parcours.byId(Parcours.RECOLTE), "depot_regional"));
        assertFalse(Parcours.visitOpenedBy(Parcours.byId(Parcours.HOTEL_DE_VILLE), "townhall"));
    }

    @Test
    void secondPlayerRecruitsWithoutBuying()
    {
        // The first player bought the legionary: the colony's objective is reached
        final Set<String> objectifs = allObjectives();
        final Set<String> second = visitsBefore(Parcours.RECRUTEMENT);
        assertEquals("recrutement", current(objectifs, second));
        // Opening the Académie is his visit: accepted, with no second purchase
        assertTrue(Parcours.visitOpenedBy(Parcours.byId(Parcours.RECRUTEMENT), "combatacademy"));
        assertFalse(Parcours.visitOpenedBy(Parcours.byId(Parcours.RECRUTEMENT), "barracks"));
        assertTrue(Parcours.acceptsVisit("recrutement", objectifs, second));
        second.add("recrutement");
        assertEquals("fin", current(objectifs, second));

        // Before anyone bought one, opening the Académie is no recruiting: refused
        final Set<String> without = new HashSet<>(objectifs);
        without.remove("recrutement");
        final Set<String> first = visitsBefore(Parcours.RECRUTEMENT);
        assertEquals("recrutement", current(without, first));
        assertFalse(Parcours.acceptsVisit("recrutement", without, first));
    }

    @Test
    void visitOnlyForTheCurrentStep()
    {
        final Set<String> objectifs = Set.of("hotel_de_ville");
        // A forged visit of a later step, or of a step without a visit, is refused
        assertFalse(Parcours.acceptsVisit("fin", objectifs, Set.of()));
        assertFalse(Parcours.acceptsVisit("recolte", objectifs, Set.of()));
        assertFalse(Parcours.acceptsVisit("entrepot", objectifs, Set.of("hub")));
        assertFalse(Parcours.acceptsVisit("hotel_de_ville", objectifs, Set.of()));
        assertFalse(Parcours.acceptsVisit("inconnue", objectifs, Set.of()));
        assertTrue(Parcours.acceptsVisit("hub", objectifs, Set.of()));
        // Twice: the second time changes nothing
        assertFalse(Parcours.acceptsVisit("hub", objectifs, Set.of("hub")));
    }

    @Test
    void visitRefusedBeforeTheObjective()
    {
        // The town hall's site still running: no hub (the founding no longer opens it, point 4)
        assertEquals("hotel_de_ville", current(Set.of(), Set.of()));
        assertFalse(Parcours.acceptsVisit("hub", Set.of(), Set.of()));
        // The 1st version's signature no longer makes an exception for the hub
        assertFalse(Parcours.acceptsVisit("hub", Set.of(), Set.of(), true));
        // The town hall finished: the player opens it himself
        assertTrue(Parcours.acceptsVisit("hub", Set.of("hotel_de_ville"), Set.of()));
        // The warehouse is the current step while its site runs, but its window is not a visit yet
        final Set<String> visites = Set.of("hub");
        assertEquals("entrepot", current(Set.of("hotel_de_ville"), visites));
        assertFalse(Parcours.acceptsVisit("entrepot", Set.of("hotel_de_ville"), visites));
        assertTrue(Parcours.acceptsVisit("entrepot", Set.of("hotel_de_ville", "entrepot"), visites));
        // The same for an action: no Récolte visit before the colony's first Récolte
        final Set<String> before = objectivesBefore(Parcours.RECOLTE);
        final Set<String> seen = visitsBefore(Parcours.RECOLTE);
        assertEquals("recolte", current(before, seen));
        assertFalse(Parcours.acceptsVisit("recolte", before, seen));
    }

    @Test
    void fiveHabitationsPlaced()
    {
        final Etape residence = Parcours.byId(Parcours.RESIDENCE);
        // One habitation alone never meets the step, whatever its level
        assertTrue(Parcours.objectivesReachedBy("residence", 1).isEmpty());
        assertTrue(Parcours.objectivesReachedBy("residence", 5).isEmpty());
        // 4 placed (sites at level 0, one finished): not reached
        final Map<String, List<Integer>> four = Map.of("residence", List.of(1, 0, 0, 0));
        assertEquals(4, Parcours.placed(residence, four));
        assertFalse(Parcours.objectivesReachedBy(four).contains("residence"));
        // 5 placed, all still sites: reached (placed, site finished or not)
        final Map<String, List<Integer>> five = Map.of("residence", List.of(0, 0, 0, 0, 0));
        assertEquals(5, Parcours.placed(residence, five));
        assertTrue(Parcours.objectivesReachedBy(five).contains("residence"));
        assertTrue(Parcours.objectivesReachedBy(Map.of("residence", List.of(1, 1, 1, 1, 1, 0))).contains("residence"));
        assertEquals(0, Parcours.placed(residence, Map.of()));
        assertEquals(0, Parcours.placed(Parcours.byId(Parcours.FIN), five));
        // A site at level 0 meets no level objective
        assertTrue(Parcours.objectivesReachedBy(Map.of("warehouse", List.of(0))).isEmpty());
        // Sped up until the fifth is placed
        assertTrue(Parcours.isAccelerated(Parcours.objectivesReachedBy(four), "residence", 1));
        assertFalse(Parcours.isAccelerated(Parcours.objectivesReachedBy(five), "residence", 1));
    }

    @Test
    void visitWaivedWhenNothingIsLeftToVisit()
    {
        final Etape cook = Parcours.byId(Parcours.RESTAURANT);
        final Set<String> objectifs = objectivesBefore(Parcours.FERME);
        // The Restaurant built, then demolished: nothing to open, its visit is held as done
        assertTrue(Parcours.visitWaived(cook, objectifs, Map.of("townhall", List.of(1))));
        assertTrue(Parcours.visitWaived(cook, objectifs, Map.of("cook", List.of())));
        // Still standing (even as a site being repaired): the player visits it
        assertFalse(Parcours.visitWaived(cook, objectifs, Map.of("cook", List.of(1))));
        assertFalse(Parcours.visitWaived(cook, objectifs, Map.of("cook", List.of(0))));
        // Objective not reached: the step is to build it, nothing is waived
        assertFalse(Parcours.visitWaived(cook, Set.of("hotel_de_ville"), Map.of()));
        // The Récolte's visit is the Dépôt's window: waived without a Dépôt
        assertTrue(Parcours.visitWaived(Parcours.byId(Parcours.RECOLTE), objectivesBefore(Parcours.BANQUE), Map.of()));
        // Steps without a visit, or a visit tied to no building, are never waived
        assertFalse(Parcours.visitWaived(Parcours.byId(Parcours.HOTEL_DE_VILLE), allObjectives(), Map.of()));
        assertFalse(Parcours.visitWaived(Parcours.byId(Parcours.FIN), allObjectives(), Map.of()));
    }

    @Test
    void endOfTheCourse()
    {
        final Set<String> objectifs = allObjectives();
        final Set<String> visites = allVisits();
        visites.remove("fin");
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
        // The once-only walkthroughs of tutoriel-1b are saved too, or they would come back at each restart
        for (final String id : List.of("hutte", "entrepot", "garnison", "construction", "depot", "mine", "banque", "relais",
          "caserne", "tour", "taverne"))
        {
            assertTrue(FirstOpen.isKnown(id), id);
        }
        assertEquals(FirstOpen.ALL.size(), Set.copyOf(FirstOpen.ALL).size());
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
        assertTrue(Parcours.accelerated(allObjectives()).isEmpty());
        assertEquals(16, Parcours.accelerated(Set.of()).size());
        // The new buildings of the town hall's level 2 are sped up like the others
        for (final String building : List.of("tavern", "relais_commercial", "barracks", "guardtower", "combatacademy"))
        {
            assertTrue(Parcours.isAccelerated(Set.of(), building, 1), building);
        }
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
