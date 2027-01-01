package io.openems.edge.controller.ess.single;

import io.openems.edge.ess.controller.api.EssController;
import io.openems.edge.ess.controller.api.EssMode;

record PowerFlow(//
		SetPoint limitLessOrEquals, //
		SetPoint limitGreaterOrEquals) {

	PowerFlow() {
		this(null, null);
	}

	PowerFlow withLimit(EssMode mode, EssController.Limit limit) {
		if (mode == null || limit == null) {
			return this;
		}

		return switch (limit) {
		case EssController.Limit.GreaterOrEquals(int value) //
			-> this.withLimitGreaterOrEquals(mode, value);
		case EssController.Limit.LessOrEquals(int value) //
			-> this.withLimitLessOrEquals(mode, value);
		};
	}

	SetPoint applyLimits(EssMode mode, int setPointValue) {
		if (this.limitGreaterOrEquals != null && this.limitGreaterOrEquals.value() >= setPointValue) {
			return this.limitGreaterOrEquals;
		}

		if (this.limitLessOrEquals != null && this.limitLessOrEquals.value() <= setPointValue) {
			return this.limitLessOrEquals;
		}

		return new SetPoint(mode, setPointValue);
	}

	private PowerFlow withLimitLessOrEquals(EssMode mode, int value) {
		if (this.limitLessOrEquals != null && value >= this.limitLessOrEquals.value()) {
			return this;
		}

		if (this.limitGreaterOrEquals != null && value < this.limitGreaterOrEquals.value()) {
			return this;
		}

		return new PowerFlow(new SetPoint(mode, value), this.limitGreaterOrEquals);
	}

	private PowerFlow withLimitGreaterOrEquals(EssMode mode, int value) {
		if (this.limitGreaterOrEquals != null && value <= this.limitGreaterOrEquals.value()) {
			return this;
		}

		if (this.limitLessOrEquals != null && value > this.limitLessOrEquals.value()) {
			return this;
		}

		return new PowerFlow(this.limitLessOrEquals, new SetPoint(mode, value));
	}

	record SetPoint(EssMode essMode, int value) {
	}
}