package com.eminus.render.tree;

final class TestTrees {
    private static final int EVERY_MODEL = Integer.MAX_VALUE;

    static TreeManager start(TreeBuilds builds, TreeExtent extent) {
        return start(builds, extent, NodeTable.CAPACITY);
    }

    static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity) {
        TreeManager manager = TreeManager.start(builds, extent, capacity);
        manager.modelsCovered(EVERY_MODEL);
        return manager;
    }

    private TestTrees() {
    }
}
