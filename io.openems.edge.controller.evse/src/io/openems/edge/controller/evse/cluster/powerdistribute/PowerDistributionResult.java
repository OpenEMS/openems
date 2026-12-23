package io.openems.edge.controller.evse.cluster.powerdistribute;

public record PowerDistributionResult(RunParams params, int setPointInWatt, int idealSetPointInWatt) {
}
