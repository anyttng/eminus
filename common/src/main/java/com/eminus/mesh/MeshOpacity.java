package com.eminus.mesh;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.StateOpacity;
import com.eminus.cell.StateTable;

@FunctionalInterface
public interface MeshOpacity {
    StateOpacity getOpacity(int level);

    static MeshOpacity of(StateTable states, boolean areLeavesSeeThrough) {
        StateOpacity nearest = areLeavesSeeThrough ? states.getSeeThroughLeaves() : states;
        return level -> level == DetailLevel.MIN ? nearest : states;
    }
}
