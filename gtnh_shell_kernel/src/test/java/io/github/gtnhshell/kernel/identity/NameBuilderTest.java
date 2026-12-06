package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 名字编排的纯逻辑测试：类型进名字、等级后缀、同名编号、方块缺失。 */
class NameBuilderTest {

    /** 造一个身份，只关心名字与等级两列。 */
    private static BlockIdentity identity(String displayName, String tier) {
        return new BlockIdentity("gregtech:gt.blockmachines", 0, "te", "key", displayName, tier);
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
}
