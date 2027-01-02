package com.eminus.render.tree.output;

public record LevelState(int level, int nodeCount, int meshed, int undrawnMeshed, long quadCount) {
}
