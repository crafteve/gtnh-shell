package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 配方表到中文机型短名的映射：常用表覆盖，未收录明确报 unknown。 */
class MachineTypesTest {

    @Test
    void bendingTableIsRollingMachine() {
        assertEquals("卷板机", MachineTypes.of("gt.recipe.metalbender"));
    }

    @Test
    void formingTableIsFormingPress() {
        assertEquals("冲压机床", MachineTypes.of("gt.recipe.press"));
    }

    @Test
    void largeChemicalReactorTableIsChemicalReactor() {
        assertEquals("化学反应釜", MachineTypes.of("gt.recipe.largechemicalreactor"));
        assertEquals("真空炉", MachineTypes.of("gt.recipe.vacfurnace"));
        assertEquals("裂化机", MachineTypes.of("gt.recipe.craker"));
        assertEquals("搅拌机", MachineTypes.of("gt.recipe.multimixer"));
    }

    @Test
    void commonSingleBlockTablesAreCovered() {
        assertEquals("组装机", MachineTypes.of("gt.recipe.assembler"));
        assertEquals("合金炉", MachineTypes.of("gt.recipe.alloysmelter"));
        assertEquals("粉碎机", MachineTypes.of("gt.recipe.macerator"));
    }

    @Test
    void unknownTableIsMarkedUnknown() {
        assertEquals(MachineTypes.UNKNOWN, MachineTypes.of("gt.recipe.not_registered_yet"));
        assertEquals(MachineTypes.UNKNOWN, MachineTypes.of(""));
        assertEquals(MachineTypes.UNKNOWN, MachineTypes.of(null));
    }
}
