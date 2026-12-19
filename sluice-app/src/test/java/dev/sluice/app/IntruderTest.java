package dev.sluice.app;

import static org.junit.jupiter.api.Assertions.*;
import dev.sluice.app.tools.IntruderPanel;
import java.util.List;
import org.junit.jupiter.api.Test;

class IntruderTest {
    @Test void sniperAttackGeneratesCorrectCombinations() {
        List<int[]> positions = List.of(new int[]{0, 3}, new int[]{4, 7});
        List<String> set1 = List.of("A", "B");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.SNIPER, positions, set1, List.of());
        // Sniper: for each position, cycle set1 (other positions blank)
        assertEquals(4, combos.size()); // 2 positions * 2 payloads
        assertEquals("A", combos.get(0)[0]); assertEquals("", combos.get(0)[1]);
        assertEquals("B", combos.get(1)[0]); assertEquals("", combos.get(1)[1]);
        assertEquals("", combos.get(2)[0]); assertEquals("A", combos.get(2)[1]);
        assertEquals("", combos.get(3)[0]); assertEquals("B", combos.get(3)[1]);
    }

    @Test void batteringRamSamePayloadInAllPositions() {
        List<int[]> positions = List.of(new int[]{0, 3}, new int[]{4, 7});
        List<String> set1 = List.of("X", "Y");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.BATTERING_RAM, positions, set1, List.of());
        assertEquals(2, combos.size());
        assertEquals("X", combos.get(0)[0]); assertEquals("X", combos.get(0)[1]);
        assertEquals("Y", combos.get(1)[0]); assertEquals("Y", combos.get(1)[1]);
    }

    @Test void pitchforkPairsPayloadsFromBothSets() {
        List<int[]> positions = List.of(new int[]{0, 3}, new int[]{4, 7});
        List<String> set1 = List.of("A", "B", "C");
        List<String> set2 = List.of("1", "2");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.PITCHFORK, positions, set1, set2);
        assertEquals(2, combos.size()); // min(3, 2)
        assertEquals("A", combos.get(0)[0]); assertEquals("1", combos.get(0)[1]);
        assertEquals("B", combos.get(1)[0]); assertEquals("2", combos.get(1)[1]);
    }

    @Test void clusterBombCartesianProduct() {
        List<int[]> positions = List.of(new int[]{0, 3}, new int[]{4, 7});
        List<String> set1 = List.of("A", "B");
        List<String> set2 = List.of("1", "2", "3");
        var combos = IntruderPanel.AttackTab.generateCombinations(
                IntruderPanel.AttackType.CLUSTER_BOMB, positions, set1, set2);
        assertEquals(6, combos.size()); // 2 * 3
    }

    @Test void fillTemplateReplacesPositions() {
        String template = "§user§:§pass§";
        List<int[]> positions = IntruderPanel.AttackTab.findPositions(template);
        assertEquals(2, positions.size());
        String filled = IntruderPanel.AttackTab.fillTemplate(template, positions, new String[]{"admin", "secret"});
        assertEquals("admin:secret", filled);
    }
}
