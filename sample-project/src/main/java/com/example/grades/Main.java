package com.example.grades;

import java.nio.file.Path;
import java.util.List;

/**
 * Loads students from a CSV file and prints a grade report.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        Path file = Path.of(args.length > 0 ? args[0] : "data/students.csv");
        List<Student> students = StudentLoader.load(file);

        Course course = new Course("CS101", "Introduction to Programming");
        for (Student student : students) {
            course.enrol(student);
        }

        ReportPrinter printer = new ReportPrinter(new GradeCalculator());
        printer.print(course);
    }
}
