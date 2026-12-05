package cn.myfrank.citygen.road.junction;

import java.util.UUID;

/** A carriageway entry/exit cross-section where a road enters a junction. */
public record JunctionApproach(UUID roadId, double station, boolean atStart) { }
