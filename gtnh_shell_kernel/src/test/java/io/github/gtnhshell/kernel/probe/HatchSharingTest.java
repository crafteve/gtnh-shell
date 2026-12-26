package io.github.gtnhshell.kernel.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.identity.HatchIds;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchPos;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchSharing;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SharedMachine;

/** 共用仓匹配按完整坐标，不按会撞号的短哈希。 */
class HatchSharingTest {

    @Test
    void collidingShortHashesRemainDistinctByFullCoordinates() {
        int ax = -400;
        int ay = 64;
        int az = 43;
        int bx = -399;
        int by = 64;
        int bz = -129;
        String shortA = HatchIds.of(ax, ay, az);
        String shortB = HatchIds.of(bx, by, bz);
        assertEquals(shortA, shortB);
        assertEquals("h-052f", shortA);
        HatchSharing sharing = new HatchSharing(
            Map.of(
                new HatchPos(ax, ay, az),
                List.of(new SharedMachine("b-2", "机器甲", shortA)),
                new HatchPos(bx, by, bz),
                List.of(new SharedMachine("b-3", "机器乙", shortB))),
            2,
            List.of());
        assertEquals(
            "b-2",
            sharing.sharedAt(ax, ay, az)
                .get(0)
                .id());
        assertEquals(
            "b-3",
            sharing.sharedAt(bx, by, bz)
                .get(0)
                .id());
        assertEquals(
            1,
            sharing.sharedAt(ax, ay, az)
                .size());
        assertEquals(
            1,
            sharing.sharedAt(bx, by, bz)
                .size());
        assertEquals(
            shortA,
            sharing.sharedAt(ax, ay, az)
                .get(0)
                .hatch());
        assertTrue(
            sharing.sharedAt(0, 0, 0)
                .isEmpty());
        assertTrue(
            sharing.sharedAt(ax, ay, az + 1)
                .isEmpty());
        assertTrue(
            HatchSharing.NONE.sharedAt(0, 0, 0)
                .isEmpty());
    }
}
