package com.eminus.render.tree.node;

import java.util.Collection;
import java.util.function.Consumer;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.OccupancyMask;
import com.eminus.render.arena.ArenaDemand;
import com.eminus.render.arena.ArenaPressure;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import org.jspecify.annotations.Nullable;

public final class NodeTable {
    public static final int CAPACITY = 1 << 16;

    private static final long WHOLE_PERCENT = 100L;

    private final Long2ObjectOpenHashMap<TreeNode> nodes = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<TreeNode> roots = new Long2ObjectOpenHashMap<>();
    private final ArenaPressure pressure = new ArenaPressure();

    private int capacity;

    public NodeTable(int capacity) {
        this.capacity = capacity;
    }

    public static int capacity(int lowestLevel, float focalPixels, int subdivisionPixels, int farRenderCells,
            int levelHeightBlocks) {
        long cellCount = 0;
        for (int level = Math.max(lowestLevel, DetailLevel.MIN); level <= DetailLevel.MAX; level++) {
            cellCount += (long) ArenaDemand.columnCount(level, focalPixels, subdivisionPixels, farRenderCells)
                    * Math.ceilDiv(levelHeightBlocks, DetailLevel.blocksPerCell(level));
        }

        long wanted = Math.ceilDiv(cellCount * WHOLE_PERCENT, ArenaPressure.HIGH_WATER_PERCENT);
        return Math.clamp(wanted, CAPACITY, Integer.MAX_VALUE);
    }

    public int getSize() {
        return nodes.size();
    }

    public int getCapacity() {
        return capacity;
    }

    public void resize(int capacity) {
        this.capacity = capacity;
        updatePressure();
    }

    public int free() {
        return Math.max(0, capacity - nodes.size());
    }

    public boolean isUnderPressure() {
        return pressure.isHolding();
    }

    public boolean isPastLowWater() {
        return pressure.isPastLowWater();
    }

    @Nullable public TreeNode get(long key) {
        return nodes.get(key);
    }

    public Collection<TreeNode> getAll() {
        return nodes.values();
    }

    public Collection<TreeNode> getRoots() {
        return roots.values();
    }

    public TreeNode root(long key) {
        TreeNode node = nodes.get(key);
        if (node == null) {
            node = TreeNode.root(key);
            nodes.put(key, node);
            roots.put(key, node);
            updatePressure();
        }

        return node;
    }

    @Nullable public TreeNode child(TreeNode parent, int octant) {
        if (free() == 0) {
            return null;
        }

        long key = CellKey.child(parent.getKey(), octant);
        TreeNode child = new TreeNode(key, parent, octant);
        nodes.put(key, child);
        parent.attach(child);
        updatePressure();
        return child;
    }

    public void remove(TreeNode node, Consumer<TreeNode> removed) {
        TreeNode parent = node.getParent();
        if (parent == null) {
            roots.remove(node.getKey());
        } else {
            parent.detach(node.getOctant());
        }

        removeSubtree(node, removed);
        updatePressure();
    }

    private void updatePressure() {
        pressure.tryUpdate(nodes.size(), capacity, false);
    }

    private void removeSubtree(TreeNode node, Consumer<TreeNode> removed) {
        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            TreeNode child = node.getChild(octant);
            if (child != null) {
                removeSubtree(child, removed);
            }
        }

        nodes.remove(node.getKey());
        removed.accept(node);
    }
}
