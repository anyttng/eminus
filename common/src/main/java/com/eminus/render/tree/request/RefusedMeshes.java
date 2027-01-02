package com.eminus.render.tree.request;

import java.util.List;

import com.eminus.render.tree.node.TreeNode;

import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;

public final class RefusedMeshes {
    private final ReferenceLinkedOpenHashSet<TreeNode> nodes = new ReferenceLinkedOpenHashSet<>();

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public void add(TreeNode node) {
        nodes.add(node);
    }

    public List<TreeNode> take() {
        List<TreeNode> taken = List.copyOf(nodes);
        nodes.clear();
        return taken;
    }
}
