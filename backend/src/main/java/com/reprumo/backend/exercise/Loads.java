package com.reprumo.backend.exercise;

import java.math.BigDecimal;

import com.reprumo.backend.api.DomainException;

public final class Loads {

	public static final BigDecimal MAX = new BigDecimal("999999.999");

	private Loads() {
	}

	public static void validate(LoadUnit unit, BigDecimal value) {
		if (value == null || value.signum() < 0 || value.compareTo(MAX) > 0
				|| value.stripTrailingZeros().scale() > 3
				|| (unit == LoadUnit.PLATES && value.stripTrailingZeros().scale() > 0)) {
			throw DomainException.invalid("Load must be between 0 and 999999.999, with at most three decimals; plates must be whole numbers.");
		}
	}

	public static void validateRule(LoadUnit unit, IncrementRule rule) {
		if (rule.increment() != null) {
			validate(unit, rule.increment());
		}
		for (IncrementRule.Band band : rule.bands()) {
			validate(unit, band.from());
			validate(unit, band.increment());
		}
	}
}
