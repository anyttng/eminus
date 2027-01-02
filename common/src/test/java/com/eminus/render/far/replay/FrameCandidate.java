package com.eminus.render.far.replay;

import com.eminus.render.tree.output.RenderList;

public interface FrameCandidate {
    String getName();

    void sort(FrameScene scene, RenderList list);

    void write(FrameScene scene);

    WrittenCommands read();
}
