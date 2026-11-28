package com.promptvault.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A reusable prompt stored in the library.
 */
public class Prompt {

    private int id;
    private String title = "";
    private String description = "";
    private String content = "";
    private String category = "General";
    private String tags = "";
    private boolean favourite;
    private boolean example;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Prompt() {
    }

    public Prompt(String title, String description, String content, String category, String tags) {
        this.title = title;
        this.description = description;
        this.content = content;
        this.category = category;
        this.tags = tags;
    }

    /** A prompt that has not been saved to the database yet has id 0. */
    public boolean isNew() {
        return id == 0;
    }

    /** Splits a comma-separated tag string into a clean list, ignoring blanks. */
    public static List<String> parseTags(String tags) {
        List<String> result = new ArrayList<>();
        if (tags == null) {
            return result;
        }
        for (String tag : tags.split(",")) {
            if (!tag.isBlank()) {
                result.add(tag.trim());
            }
        }
        return result;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public boolean isFavourite() { return favourite; }
    public void setFavourite(boolean favourite) { this.favourite = favourite; }
    public boolean isExample() { return example; }
    public void setExample(boolean example) { this.example = example; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    /** Combo boxes and check-box lists show a prompt by its title. */
    @Override
    public String toString() {
        return title;
    }

    /**
     * A snapshot of a prompt's content, taken just before the content was changed.
     * The special "current" entry stands for the prompt's live text, so it can be compared like a version.
     */
    public static class PromptVersion {

        private static final int CURRENT_ID = -1;

        private final int id;
        private final int versionNumber;
        private final String content;
        private final String note;
        private final LocalDateTime savedAt;

        public PromptVersion(int id, int versionNumber, String content, String note, LocalDateTime savedAt) {
            this.id = id;
            this.versionNumber = versionNumber;
            this.content = content;
            this.note = note;
            this.savedAt = savedAt;
        }

        public static PromptVersion current(Prompt prompt) {
            return new PromptVersion(CURRENT_ID, 0, prompt.getContent(), "", prompt.getUpdatedAt());
        }

        public boolean isCurrent() { return id == CURRENT_ID; }
        public String getLabel() { return isCurrent() ? "Current" : "Version " + versionNumber; }
        public int getVersionNumber() { return versionNumber; }
        public String getContent() { return content; }
        public String getNote() { return note; }
        public LocalDateTime getSavedAt() { return savedAt; }

        @Override
        public String toString() {
            return getLabel();
        }
    }
}
