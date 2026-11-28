package com.example.grades;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads students from a CSV file with the columns id,name,mark1,mark2,...
 */
public class StudentLoader {

    public static List<Student> load(Path file) throws IOException {
        List<Student> students = new ArrayList<>();
        List<String> lines = Files.readAllLines(file);
        for (int i = 1; i < lines.size(); i++) {   // skip the header row
            String[] parts = lines.get(i).split(",");
            Student student = new Student(parts[0].trim(), parts[1].trim());
            for (int j = 2; j < parts.length; j++) {
                student.addMark(Integer.parseInt(parts[j].trim()));
            }
            students.add(student);
        }
        return students;
    }
}
