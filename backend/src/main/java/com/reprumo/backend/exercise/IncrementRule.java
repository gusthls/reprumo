package com.reprumo.backend.exercise;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record IncrementRule(
		@NotNull Type type,
		@DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 3) BigDecimal increment,
		@Size(max = 20) List<@NotNull @Valid Band> bands) {

	public enum Type { MANUAL, FIXED, TIERED }

	public record Band(
			@NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal from,
			@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 3)
			BigDecimal increment) {
	}

	public IncrementRule {
		bands = bands == null ? List.of() : List.copyOf(bands);
	}

	@AssertTrue(message = "Use MANUAL without increments, FIXED with an increment, or TIERED with ordered bands starting at zero.")
	@JsonIgnore
	public boolean isConsistent() {
		if (type == null) {
			return false;
		}
		if (type == Type.MANUAL) {
			return increment == null && bands.isEmpty();
		}
		if (type == Type.FIXED) {
			return increment != null && bands.isEmpty();
		}
		if (increment != null || bands.isEmpty() || bands.getFirst().from() == null
				|| bands.getFirst().from().signum() != 0) {
			return false;
		}
		for (int i = 1; i < bands.size(); i++) {
			if (bands.get(i).from() == null || bands.get(i - 1).from() == null
					|| bands.get(i).from().compareTo(bands.get(i - 1).from()) <= 0) {
				return false;
			}
		}
		return true;
	}

	public BigDecimal suggestedLoad(BigDecimal current) {
		if (type == Type.MANUAL) {
			return null;
		}
		BigDecimal step = increment;
		if (type == Type.TIERED) {
			for (Band band : bands) {
				if (current.compareTo(band.from()) >= 0) {
					step = band.increment();
				}
			}
		}
		return current.add(step);
	}
}
