package com.eminus.model.rig;

import com.eminus.model.ModelBakery;
import com.eminus.model.PackBlocks;
import com.eminus.model.StateBaker;

public final class TestBakery {
    public static ModelBakery start(StateBaker baker) {
        return start(baker, PackBlocks.NONE);
    }

    public static ModelBakery start(StateBaker baker, PackBlocks packBlocks) {
        return ModelBakery.start(baker, packBlocks, VanillaMipBlend.BLEND);
    }

    private TestBakery() {
    }
}
