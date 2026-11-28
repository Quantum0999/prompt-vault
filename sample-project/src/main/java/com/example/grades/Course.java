package com.example.grades;

import java.util.ArrayList;
import java.util.List;

/**
 * A course with the students enrolled in it.
 */
public class Course {

    private final String code;
    private final String title;
    private final List<Student> students = new ArrayList<>();

    public Course(String code, String title) {
        this.code = code;
        this.title = title;
    }

    public void enrol(Student student) {
        // TODO: reject duplicate student ids
        students.add(student);
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public List<Student> getStudents() {
        return students;
    }
}
