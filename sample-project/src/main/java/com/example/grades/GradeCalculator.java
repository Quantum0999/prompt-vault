package com.example.grades;

import java.util.List;

/**
 * Turns a list of marks into an average and a letter grade.
 */
public class GradeCalculator {

    public double average(List<Integer> marks) {
        if (marks.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (int mark : marks) {
            total += mark;
        }
        return (double) total / marks.size();
    }

    public String letterGrade(double average) {
        if (average >= 85) {
            return "A";
        } else if (average >= 70) {
            return "B";
        } else if (average >= 55) {
            return "C";
        } else if (average >= 40) {
            return "D";
        }
        return "F";
    }
}
