package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/** MoveStep.itemName：显示名按请求的契约 id 匹配，不取来源第一个非空内容。 */
class MoveStepNameTest {

    /** 构造来源视图。 */
    private static EndpointView view(EndpointView.Position... positions) {
        return new EndpointView("b-94cdc855", "箱子", true, null, List.of(positions));
    }

    /** 构造搬运请求。 */
    private static MoveRequest request(String itemId, boolean fluid) {
        return new MoveRequest(itemId, fluid, 1L, null, "b-94cdc855", "b-37db1ddf", null, null, 20, 64);
    }

    @Test
    void takesNameOfRequestedItemNotFirstContent() {
        EndpointView source = view(
            EndpointView.item("0", 23, 0, 64, Content.item("item:minecraft:iron_ingot:0", "铁锭", 23)),
            EndpointView.item("1", 32, 0, 64, Content.item("item:minecraft:gold_ore:0", "金矿石", 32)));

        assertEquals("金矿石", MoveStep.itemName(source, request("item:minecraft:gold_ore:0", false)));
    }

    @Test
    void takesFluidName() {
        EndpointView source = view(
            EndpointView.item("0", 1, 0, 64, Content.item("item:minecraft:iron_ingot:0", "铁锭", 1)),
            EndpointView.fluid("t0", 500, 1000, Content.fluid("fluid:nitrogen", "氮", 500)));

        assertEquals("氮", MoveStep.itemName(source, request("fluid:nitrogen", true)));
    }

    @Test
    void returnsNullWhenRequestedContentMissing() {
        EndpointView source = view(
            EndpointView.item("0", 1, 0, 64, Content.item("item:minecraft:iron_ingot:0", "铁锭", 1)));

        assertNull(MoveStep.itemName(source, request("item:minecraft:gold_ore:0", false)));
    }
}
