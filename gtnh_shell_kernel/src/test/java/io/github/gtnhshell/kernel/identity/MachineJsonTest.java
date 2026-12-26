package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** 机器身份 JSON 字段契约：绑定列表与探针共用同一组键与取值格式。 */
class MachineJsonTest {

    @Test
    void writesEveryMachineIdentityField() {
        BlockIdentity bender = new BlockIdentity(
            "gregtech:gt.blockmachines",
            1,
            "te",
            "old.key",
            "Industrial Bending Machine",
            "EV",
            "卷板机",
            true,
            "0",
            "gt.recipe.metalbender",
            List.of("HV", "HV"));
        JsonObject json = new JsonObject();

        MachineJson.put(json, bender);

        assertEquals(
            "Industrial Bending Machine",
            json.get("displayName")
                .getAsString());
        assertEquals(
            "卷板机",
            json.get("machineType")
                .getAsString());
        assertTrue(
            json.get("multiblock")
                .getAsBoolean());
        assertEquals(
            "0",
            json.get("mode")
                .getAsString());
        assertEquals(
            "gt.recipe.metalbender",
            json.get("recipeMap")
                .getAsString());
        assertEquals(
            "EV",
            json.get("tier")
                .getAsString());
        JsonArray hatchTiers = json.getAsJsonArray("energyHatchTiers");
        assertEquals(2, hatchTiers.size());
        assertEquals(
            "HV",
            hatchTiers.get(0)
                .getAsString());
        assertEquals(
            "HV",
            hatchTiers.get(1)
                .getAsString());
        assertFalse(json.has("nameKey"));
    }

    @Test
    void writesNullForOptionalFieldsAndEmptyArrayForNoHatches() {
        BlockIdentity single = new BlockIdentity(
            "gregtech:gt.blockmachines",
            2,
            "te",
            "old.key",
            "Basic Bending Machine",
            "HV",
            "卷板机",
            false,
            null,
            "gt.recipe.metalbender",
            List.of());
        JsonObject json = new JsonObject();

        MachineJson.put(json, single);

        assertTrue(
            json.get("mode")
                .isJsonNull());
        assertEquals(
            0,
            json.get("energyHatchTiers")
                .getAsJsonArray()
                .size());
        assertFalse(
            json.get("multiblock")
                .getAsBoolean());
    }

    @Test
    void missingBlockUsesUnknownPlaceholder() {
        JsonObject json = new JsonObject();

        MachineJson.put(json, null);

        assertEquals(
            "unknown",
            json.get("displayName")
                .getAsString());
        assertEquals(
            "unknown",
            json.get("machineType")
                .getAsString());
        assertEquals(
            "none",
            json.get("tier")
                .getAsString());
        assertTrue(
            json.get("recipeMap")
                .isJsonNull());
    }
}
