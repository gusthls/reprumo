package com.reprumo.backend.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IncrementRuleTests {

	@ParameterizedTest
	@CsvSource({"0,1", "9,10", "9.999,10.999", "10,12", "20,22"})
	void appliesTheBandWhoseInclusiveThresholdContainsTheCurrentLoad(String current, String expected) {
		IncrementRule rule = new IncrementRule(IncrementRule.Type.TIERED, null, List.of(
				new IncrementRule.Band(new BigDecimal("0"), new BigDecimal("1")),
				new IncrementRule.Band(new BigDecimal("10"), new BigDecimal("2"))));
		assertThat(rule.suggestedLoad(new BigDecimal(current))).isEqualByComparingTo(expected);
	}
}
