package com.example.grades;

import java.util.ArrayList;
import java.util.List;

/**
 * A student and the marks they received for each assessment.
 */
public class Student {

    private final String id;
    private final String name;
    private final List<Integer> marks = new ArrayList<>();

    public Student(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public void addMark(int mark) {
        if (mark < 0 || mark > 100) {
            throw new IllegalArgumentException("Marks must be between 0 and 100");
        }
        marks.add(mark);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public List<Integer> getMarks() {
        return marks;
    }
}
