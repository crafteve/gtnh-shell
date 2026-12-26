package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 名字编排的纯逻辑测试：按配方表机型命名、多方块前缀、有效档位后缀、同名编号、未知保留。 */
class NameBuilderTest {

    /** 造一个身份，只关心名字与等级两列。 */
    private static BlockIdentity identity(String displayName, String tier) {
        return new BlockIdentity("gregtech:gt.blockmachines", 0, "te", "key", displayName, tier);
    }

    /** 造一个带完整机器字段的身份。 */
    private static BlockIdentity machine(String machineType, boolean multiblock, String tier, String recipeMap) {
        return new BlockIdentity(
            "gregtech:gt.blockmachines",
            0,
            "te",
            "key",
            "Original Display Name",
            tier,
            machineType,
            multiblock,
            null,
            recipeMap,
            java.util.List.of());
    }

    @Test
    void nameCarriesTypeAndTier() {
        List<String> names = NameBuilder.assign(Collections.singletonList(identity("基础卷板机", "LV")));

        assertEquals(Collections.singletonList("基础卷板机-1-LV"), names);
    }

    @Test
    void sameTypeAndTierGetsSerial() {
        List<String> names = NameBuilder
            .assign(Arrays.asList(identity("基础卷板机", "LV"), identity("基础卷板机", "LV"), identity("基础卷板机", "MV")));

        assertEquals(Arrays.asList("基础卷板机-1-LV", "基础卷板机-2-LV", "基础卷板机-1-MV"), names);
    }

    @Test
    void blockWithoutTierHasNoSuffix() {
        List<String> names = NameBuilder.assign(Collections.singletonList(identity("箱子", "none")));

        assertEquals(Collections.singletonList("箱子-1"), names);
    }

    @Test
    void missingBlockFallsBackToUnknown() {
        List<String> names = NameBuilder.assign(Collections.singletonList(null));

        assertEquals(Collections.singletonList("unknown-1"), names);
    }

    @Test
    void singleMachineUsesRecipeTableTypeAndEffectiveTier() {
        List<String> names = NameBuilder
            .assign(Collections.singletonList(machine("卷板机", false, "HV", "gt.recipe.metalbender")));

        assertEquals(Collections.singletonList("卷板机-1-HV"), names);
    }

    @Test
    void multiblockGetsPrefixTypeAndEffectiveTier() {
        List<String> names = NameBuilder
            .assign(Collections.singletonList(machine("卷板机", true, "EV", "gt.recipe.metalbender")));

        assertEquals(Collections.singletonList("多方块-卷板机-1-EV"), names);
    }

    @Test
    void singleAndMultiblockWithSameTypeAndTierNumberSeparately() {
        List<String> names = NameBuilder.assign(
            Arrays.asList(
                machine("卷板机", false, "HV", "gt.recipe.metalbender"),
                machine("卷板机", true, "HV", "gt.recipe.metalbender"),
                machine("卷板机", true, "HV", "gt.recipe.metalbender")));

        assertEquals(Arrays.asList("卷板机-1-HV", "多方块-卷板机-1-HV", "多方块-卷板机-2-HV"), names);
    }

    @Test
    void unknownRecipeMapStillUsesUnknownTypeAndTierSuffix() {
        List<String> names = NameBuilder
            .assign(Collections.singletonList(machine("unknown", false, "EV", "gt.recipe.mystery")));

        assertEquals(Collections.singletonList("unknown-1-EV"), names);
    }

    @Test
    void invalidIdentityKeepsUnknownMachineTypeAndTier() {
        List<String> names = NameBuilder.assign(Collections.singletonList(machine("unknown", true, "unknown", null)));

        assertEquals(Collections.singletonList("多方块-unknown-1-unknown"), names);
    }
}
