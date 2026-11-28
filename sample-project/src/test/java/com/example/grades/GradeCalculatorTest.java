package com.example.grades;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GradeCalculatorTest {

    private final GradeCalculator calculator = new GradeCalculator();

    @Test
    void average_ofEmptyList_isZero() {
        assertEquals(0, calculator.average(List.of()));
    }

    @Test
    void average_ofMarks_isMean() {
        assertEquals(75.0, calculator.average(List.of(70, 80)));
    }

    @Test
    void letterGrade_usesBoundaries() {
        assertEquals("A", calculator.letterGrade(85));
        assertEquals("B", calculator.letterGrade(84.9));
        assertEquals("F", calculator.letterGrade(39.9));
    }
}
