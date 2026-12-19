package dev.sluice.app;

import static org.junit.jupiter.api.Assertions.*;
import dev.sluice.app.tools.IntruderPanel;
import java.util.List;
import org.junit.jupiter.api.Test;

class IntruderTest {
    @Test void sniperAttackGeneratesCorrectCombinations() {
        String template = "§abc§:§def§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        List<String> set1 = List.of("A", "B");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.SNIPER, positions, set1, List.of(), template);
        assertEquals(4, combos.size());
        // Position 0 attacked, position 1 keeps base value "def"
        assertEquals("A", combos.get(0)[0]); assertEquals("def", combos.get(0)[1]);
        assertEquals("B", combos.get(1)[0]); assertEquals("def", combos.get(1)[1]);
        // Position 1 attacked, position 0 keeps base value "abc"
        assertEquals("abc", combos.get(2)[0]); assertEquals("A", combos.get(2)[1]);
        assertEquals("abc", combos.get(3)[0]); assertEquals("B", combos.get(3)[1]);
    }

    @Test void batteringRamSamePayloadInAllPositions() {
        String template = "§abc§:§def§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        List<String> set1 = List.of("X", "Y");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.BATTERING_RAM, positions, set1, List.of(), template);
        assertEquals(2, combos.size());
        assertEquals("X", combos.get(0)[0]); assertEquals("X", combos.get(0)[1]);
        assertEquals("Y", combos.get(1)[0]); assertEquals("Y", combos.get(1)[1]);
    }

    @Test void pitchforkPairsPayloadsFromBothSets() {
        String template = "§abc§:§def§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        List<String> set1 = List.of("A", "B", "C");
        List<String> set2 = List.of("1", "2");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.PITCHFORK, positions, set1, set2, template);
        assertEquals(2, combos.size());
        assertEquals("A", combos.get(0)[0]); assertEquals("1", combos.get(0)[1]);
        assertEquals("B", combos.get(1)[0]); assertEquals("2", combos.get(1)[1]);
    }

    @Test void clusterBombCartesianProduct() {
        String template = "§abc§:§def§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        List<String> set1 = List.of("A", "B");
        List<String> set2 = List.of("1", "2", "3");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.CLUSTER_BOMB, positions, set1, set2, template);
        assertEquals(6, combos.size());
    }

    @Test void fillTemplateReplacesPositions() {
        String template = "§user§:§pass§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        assertEquals(2, positions.size());
        String filled = IntruderPanel.AttackTab.fillTemplate(template, positions, new String[]{"admin", "secret"});
        assertEquals("admin:secret", filled);
    }
}
