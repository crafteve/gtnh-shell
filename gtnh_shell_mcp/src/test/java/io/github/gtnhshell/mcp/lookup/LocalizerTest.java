package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 名字本地化：只翻成对出现的 nameKey，翻不出来保留原值。 */
class LocalizerTest {

    /** 假翻译：只有登记过的键有译文，其余原样返回。 */
    private static String fakeTranslate(String key) {
        if ("tile.chest.name".equals(key)) {
            return "箱子";
        }
        if ("item.ingotIron".equals(key)) {
            return "铁锭";
        }
        if ("gt.blockmachines.machine.metalbender.tier.03.name".equals(key)) {
            return "旧显示名";
        }
        return key;
    }

    private static Map<String, Object> object(String name, String nameKey) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", "b-1");
        map.put("name", name);
        if (nameKey != null) {
            map.put("nameKey", nameKey);
        }
        return map;
    }

    @Test
    void translatesNameWhenKeyHasEntry() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", object("箱子", "tile.chest.name"));

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("箱子", target.get("name"));
    }

    @Test
    void translatesEnglishNameToLocal() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", object("Chest", "tile.chest.name"));

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("箱子", target.get("name"));
    }

    @Test
    void keepsNameWhenKeyHasNoEntry() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", object("Input Bus", "gt.blockmachines.hatch.input_bus.tier.03.name"));

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("Input Bus", target.get("name"));
    }

    @Test
    void keepsNameWithoutKey() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", object("铁锭", null));

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("铁锭", target.get("name"));
    }

    @Test
    void walksNestedLists() {
        List<Object> bindings = new ArrayList<>();
        bindings.add(object("Chest", "tile.chest.name"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bindings", bindings);

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) localized.get("bindings");
        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) list.get(0);
        assertEquals("箱子", first.get("name"));
    }

    @Test
    void doesNotMutateInput() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> target = object("Chest", "tile.chest.name");
        result.put("target", target);

        Localizer.apply(result, LocalizerTest::fakeTranslate);

        assertEquals("Chest", target.get("name"));
    }

    @Test
    void nullResultStaysNull() {
        assertNull(Localizer.apply(null, LocalizerTest::fakeTranslate));
        assertTrue(
            Localizer.apply(new LinkedHashMap<>(), LocalizerTest::fakeTranslate)
                .isEmpty());
    }

    @Test
    void keepsComputedMachineNameEvenIfLegacyKeyPresent() {
        Map<String, Object> machine = object("卷板机-1-EV", "gt.blockmachines.machine.metalbender.tier.03.name");
        machine.put("displayName", "Basic Bender");
        machine.put("machineType", "卷板机");
        machine.put("tier", "EV");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", machine);

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("卷板机-1-EV", target.get("name"));
    }

    @Test
    void stillTranslatesNonMachineWithIdentityFields() {
        Map<String, Object> chest = object("Chest", "tile.chest.name");
        chest.put("machineType", "Chest");
        chest.put("tier", "none");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", chest);

        Map<String, Object> localized = Localizer.apply(result, LocalizerTest::fakeTranslate);

        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) localized.get("target");
        assertEquals("箱子", target.get("name"));
    }
}
