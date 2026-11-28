package com.example.grades;

/**
 * Prints one line per student with their average and letter grade.
 */
public class ReportPrinter {

    private final GradeCalculator calculator;

    public ReportPrinter(GradeCalculator calculator) {
        this.calculator = calculator;
    }

    public void print(Course course) {
        System.out.println(course.getCode() + " - " + course.getTitle());
        System.out.println("-".repeat(40));
        for (Student student : course.getStudents()) {
            double average = calculator.average(student.getMarks());
            System.out.printf("%-20s %6.1f  %s%n", student.getName(), average, calculator.letterGrade(average));
        }
    }
}
