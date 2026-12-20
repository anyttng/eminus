package com.eminus.model;

import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

final class CountingRandom extends SingleThreadedRandomSource {
    private int drawCount;

    CountingRandom() {
        super(0L);
    }

    @Override
    public int next(int bits) {
        drawCount++;
        return super.next(bits);
    }

    void restart(long seed) {
        setSeed(seed);
        drawCount = 0;
    }

    boolean hasDrawn() {
        return drawCount > 0;
    }
}
