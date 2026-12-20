package com.eminus.api.v1;

/**
 * One reading of the far layer.
 *
 * @param dimension the dimension the renderer draws, as its identifier
 * @param settled   whether the far layer has nothing left to do for the camera it last saw: every cell it wants is
 *                  drawn, nothing more is asked for, and no chunk section waits to be stored. Work that only revises
 *                  terrain already drawn does not count, block changes still waiting and the rebuilds they set off
 *                  alike, since a live world never runs out of them.
 */
public record FarLayerState(String dimension, boolean settled) {
}
