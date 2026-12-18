package com.eminus.cell;

@FunctionalInterface
public interface LevelOpacity {
    StateOpacity getOpacity(int level);

    static LevelOpacity of(StateTable states, boolean areLeavesSeeThrough) {
        StateOpacity nearest = areLeavesSeeThrough ? states.getSeeThroughLeaves() : states;
        return level -> level == DetailLevel.MIN ? nearest : states;
    }
}
