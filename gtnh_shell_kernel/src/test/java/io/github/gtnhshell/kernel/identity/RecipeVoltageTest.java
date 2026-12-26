package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 有效配方档位换算：GT 阈值、单仓 1A 特例、双 HV 升到 EV、跨档上限。 */
class RecipeVoltageTest {

    @Test
    void tierThresholdsMatchGtUtility() {
        assertEquals(0L, RecipeVoltage.tierIndex(8L));
        assertEquals(1L, RecipeVoltage.tierIndex(9L));
        assertEquals(1L, RecipeVoltage.tierIndex(32L));
        assertEquals(2L, RecipeVoltage.tierIndex(33L));
        assertEquals(2L, RecipeVoltage.tierIndex(128L));
        assertEquals(3L, RecipeVoltage.tierIndex(129L));
        assertEquals(3L, RecipeVoltage.tierIndex(512L));
        assertEquals(4L, RecipeVoltage.tierIndex(513L));
        assertEquals(4L, RecipeVoltage.tierIndex(1024L));
        assertEquals(4L, RecipeVoltage.tierIndex(2048L));
        assertEquals(5L, RecipeVoltage.tierIndex(2049L));
        assertEquals(5L, RecipeVoltage.tierIndex(8192L));
        assertEquals(6L, RecipeVoltage.tierIndex(8193L));
        assertEquals(15L, RecipeVoltage.tierIndex(2147483649L));
    }

    @Test
    void singleOrdinaryHvHatchGetsOneAmp() {
        // setProcessingLogicPower 对单个普通仓且无特殊仓只给 1A，不能用能源仓标称的 2A。
        assertEquals("HV", RecipeVoltage.effectiveTier(512L, 1L, 1));
    }

    @Test
    void twoOrdinaryHvHatchesReachEv() {
        // 两仓各按 maxWorkingAmperesIn=2A 汇总，512V×4A=2048 EU/t，档位是 EV。
        assertEquals("EV", RecipeVoltage.effectiveTier(512L, 4L, 1));
    }

    @Test
    void extraHvHatchesDoNotExceedRecipeTierSkip() {
        // 三仓总功率 3072 EU/t，但默认 maxTierSkips=1 把单配方原始 EU/t 限制在 2048，仍是 EV。
        assertEquals("EV", RecipeVoltage.effectiveTier(512L, 6L, 1));
        // 关掉跨档后，原始配方 EU/t 最高只能到 512，HV 就是顶点。
        assertEquals("HV", RecipeVoltage.effectiveTier(512L, 4L, 0));
    }

    @Test
    void maxAllowedRecipeEUtMatchesGtCalculator() {
        assertEquals(2048L, RecipeVoltage.maxAllowedRecipeEUt(512L, 1));
        assertEquals(Long.MAX_VALUE, RecipeVoltage.maxAllowedRecipeEUt(512L, Integer.MAX_VALUE));
    }

    @Test
    void noPowerIsUnknown() {
        assertEquals("unknown", RecipeVoltage.effectiveTier(0L, 1L, 1));
        assertEquals("unknown", RecipeVoltage.effectiveTier(512L, 0L, 1));
    }
}
