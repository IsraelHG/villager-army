package com.villagerarmy.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/** Gets the ground under a test ready before anyone has to walk on it. */
final class TestGround {
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(20);

    private TestGround() {}

    /**
     * Waits until everyone on the first {@code size} blocks of the test can move. The test server ticks as fast as
     * it can, so in a new world a short test could be over before its chunks were ready.
     */
    static void await(GameTestHelper helper, int size) {
        ServerLevel level = helper.getLevel();
        long deadline = System.nanoTime() + TIMEOUT;
        for (int x = 0; x < size + 15; x += 15) {
            for (int z = 0; z < size + 15; z += 15) {
                BlockPos pos = helper.absolutePos(new BlockPos(Math.min(x, size - 1), 0, Math.min(z, size - 1)));
                while (!level.isPositionEntityTicking(pos)) {
                    if (System.nanoTime() > deadline) throw new IllegalStateException("The chunk at " + pos + " never got ready");
                    if (!level.getChunkSource().pollTask()) LockSupport.parkNanos(100_000L);
                }
            }
        }
    }
}
