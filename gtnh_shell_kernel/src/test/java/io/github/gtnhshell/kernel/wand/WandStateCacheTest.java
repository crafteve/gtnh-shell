package io.github.gtnhshell.kernel.wand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.console.Binding;

/** 绑定杖客户端缓存的纯逻辑测试：只认当前配对身份，不可用快照也会替换旧数据。 */
class WandStateCacheTest {

    @BeforeEach
    void clearBefore() {
        WandStateCache.clear();
    }

    @AfterEach
    void clearAfter() {
        WandStateCache.clear();
    }

    @Test
    void returnsOnlySnapshotMatchingWandPairing() {
        WandState state = available("console-a", 0, 10, 70, 20, 3);

        assertNull(WandStateCache.find("console-a", 0, 10, 70, 20));
        WandStateCache.accept(state);

        assertEquals(state, WandStateCache.find("console-a", 0, 10, 70, 20));
        assertNull(WandStateCache.find("console-b", 0, 10, 70, 20));
        assertNull(WandStateCache.find("console-a", -1, 10, 70, 20));
        assertNull(WandStateCache.find("console-a", 0, 11, 70, 20));
        assertNull(WandStateCache.find("console-a", 0, 10, 71, 20));
        assertNull(WandStateCache.find("console-a", 0, 10, 70, 21));
    }

    @Test
    void laterSnapshotReplacesPreviousConsole() {
        WandState first = available("console-a", 0, 10, 70, 20, 1);
        WandState second = available("console-b", -1, 4, 80, -6, 2);
        WandStateCache.accept(first);

        WandStateCache.accept(second);

        assertNull(WandStateCache.find("console-a", 0, 10, 70, 20));
        assertEquals(second, WandStateCache.find("console-b", -1, 4, 80, -6));
    }

    @Test
    void unavailableSnapshotClearsStaleCountsForSameWand() {
        WandState available = available("console-a", 0, 10, 70, 20, 3);
        WandState missing = WandState.unavailable("console-a", 0, 10, 70, 20);
        WandStateCache.accept(available);

        WandStateCache.accept(missing);

        WandState found = WandStateCache.find("console-a", 0, 10, 70, 20);
        assertEquals(missing, found);
        assertEquals(false, found.available());
        assertEquals(
            0,
            found.bindings()
                .size());
    }

    @Test
    void ignoreNullAndClearDropsSnapshot() {
        WandState state = available("console-a", 0, 10, 70, 20, 1);
        WandStateCache.accept(state);

        WandStateCache.accept(null);
        assertEquals(state, WandStateCache.find("console-a", 0, 10, 70, 20));

        WandStateCache.clear();
        assertNull(WandStateCache.find("console-a", 0, 10, 70, 20));
    }

    private static WandState available(String id, int dim, int x, int y, int z, int revision) {
        return new WandState(id, true, dim, x, y, z, revision, List.of(new Binding("b-1", dim, x + 1, y, z)));
    }
}
