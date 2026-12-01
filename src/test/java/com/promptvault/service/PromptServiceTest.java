package com.promptvault.service;

import com.promptvault.database.DatabaseManager;
import com.promptvault.model.Prompt.PromptVersion;
import com.promptvault.model.Prompt;
import com.promptvault.service.PromptService.DiffLine;
import com.promptvault.service.PromptService.Suggestion;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for PromptService: the prompt library, version history and suggestions.
 */
class PromptServiceTest {

    @TempDir
    Path tempFolder;

    private DatabaseManager database;
    private PromptService promptService;

    @BeforeEach
    void setUp() throws SQLException {
    database = new DatabaseManager(tempFolder.resolve("test.db"));
    database.initialise();
    promptService = new PromptService(database);
    }

    // ----- Library ------------------------------------------------------------------------

    private Prompt newPrompt(String title, String content) {
        return new Prompt(title, "A description", content, "Testing", "java, junit");
    }

    @Test
    void createPrompt_assignsIdAndTimestamps() throws SQLException {
        Prompt prompt = promptService.createPrompt(newPrompt("Write tests", "Write JUnit tests."));

        assertTrue(prompt.getId() > 0);
        assertNotNull(prompt.getCreatedAt());
        Prompt stored = promptService.getPrompt(prompt.getId());
        assertEquals("Write tests", stored.getTitle());
        assertEquals("Testing", stored.getCategory());
        assertEquals(List.of("java", "junit"), Prompt.parseTags(stored.getTags()));
    }

    @Test
    void createPrompt_rejectsEmptyTitleAndContent() {
        assertThrows(IllegalArgumentException.class, () -> promptService.createPrompt(newPrompt("  ", "Content")));
        assertThrows(IllegalArgumentException.class, () -> promptService.createPrompt(newPrompt("Title", "   ")));
    }

    @Test
    void createPrompt_usesGeneralWhenCategoryIsBlankAndCleansTags() throws SQLException {
        Prompt prompt = new Prompt("Title", "", "Content", "", " a ,, b ,");
        promptService.createPrompt(prompt);

        Prompt stored = promptService.getPrompt(prompt.getId());
        assertEquals(PromptService.DEFAULT_CATEGORY, stored.getCategory());
        assertEquals("a, b", stored.getTags());
    }

    @Test
    void updatePrompt_savesPreviousContentAsVersion() throws SQLException {
        Prompt prompt = promptService.createPrompt(newPrompt("Refactor", "Version one"));

        prompt.setContent("Version two");
        promptService.updatePrompt(prompt);

        assertEquals("Version two", promptService.getPrompt(prompt.getId()).getContent());
        assertEquals(1, promptService.countVersions(prompt.getId()));
        assertEquals("Version one", promptService.getVersions(prompt.getId()).get(0).getContent());
    }

    @Test
    void updatePrompt_withoutContentChange_doesNotCreateVersion() throws SQLException {
        Prompt prompt = promptService.createPrompt(newPrompt("Refactor", "Same content"));

        prompt.setTitle("Renamed");
        promptService.updatePrompt(prompt);

        assertEquals("Renamed", promptService.getPrompt(prompt.getId()).getTitle());
        assertEquals(0, promptService.countVersions(prompt.getId()));
    }

    @Test
    void searchPrompts_matchesTitleContentAndTags() throws SQLException {
        promptService.createPrompt(newPrompt("Explain code", "Summarise the architecture"));
        promptService.createPrompt(new Prompt("Debug", "", "Read the stack trace", "Debugging", "errors"));

        assertEquals(1, promptService.searchPrompts("explain", "", false).size());
        assertEquals(1, promptService.searchPrompts("ARCHITECTURE", "", false).size());
        assertEquals(1, promptService.searchPrompts("errors", "", false).size());
        assertEquals(2, promptService.searchPrompts("", "", false).size());
        assertEquals(0, promptService.searchPrompts("nothing like this", "", false).size());
    }

    @Test
    void searchPrompts_treatsPercentAsLiteralText() throws SQLException {
        promptService.createPrompt(newPrompt("Coverage", "Reach 100% coverage"));
        promptService.createPrompt(newPrompt("Other", "Reach 100 points"));

        assertEquals(1, promptService.searchPrompts("100%", "", false).size());
    }

    @Test
    void searchPrompts_filtersByCategoryAndFavourites() throws SQLException {
        Prompt first = promptService.createPrompt(newPrompt("First", "Content"));
        promptService.createPrompt(new Prompt("Second", "", "Content", "Debugging", ""));
        promptService.setFavourite(first.getId(), true);

        assertEquals(1, promptService.searchPrompts("", "Debugging", false).size());
        List<Prompt> favourites = promptService.searchPrompts("", "", true);
        assertEquals(1, favourites.size());
        assertEquals("First", favourites.get(0).getTitle());
        assertEquals(List.of("Debugging", "Testing"), List.copyOf(promptService.getCategoryCounts().keySet()));
    }

    @Test
    void deletePrompt_alsoDeletesItsVersions() throws SQLException {
        Prompt prompt = promptService.createPrompt(newPrompt("Temporary", "One"));
        prompt.setContent("Two");
        promptService.updatePrompt(prompt);

        promptService.deletePrompt(prompt.getId());

        assertNull(promptService.getPrompt(prompt.getId()));
        assertEquals(0, promptService.countAllVersions());
    }

    @Test
    void examplePrompts_canBeAddedAndRemovedWithoutTouchingOwnPrompts() throws SQLException {
        promptService.createPrompt(newPrompt("Mine", "My own prompt"));

        promptService.addExamplePrompts();
        assertTrue(promptService.hasExamplePrompts());
        assertEquals(5, promptService.countPrompts());

        promptService.removeExamplePrompts();
        assertFalse(promptService.hasExamplePrompts());
        assertEquals(1, promptService.countPrompts());
    }

    @Test
    void editedExample_becomesYourOwnAndSurvivesRemovingExamples() throws SQLException {
        promptService.addExamplePrompts();
        Prompt edited = promptService.getAllPrompts().get(0);
        edited.setContent(edited.getContent() + "\n- My own extra rule.");
        promptService.updatePrompt(edited);

        promptService.removeExamplePrompts();

        assertEquals(1, promptService.countPrompts());
        assertFalse(promptService.getPrompt(edited.getId()).isExample());
    }

    @Test
    void dataPersistsWhenTheDatabaseIsOpenedAgain() throws SQLException {
        promptService.createPrompt(newPrompt("Persistent", "Still here"));
        database.saveSetting("theme", "DARK");

        DatabaseManager reopened = new DatabaseManager(tempFolder.resolve("test.db"));
        reopened.initialise();
        PromptService service = new PromptService(reopened);

        assertEquals("Persistent", service.getAllPrompts().get(0).getTitle());
        assertEquals("DARK", reopened.getSetting("theme", "LIGHT"));
    }

    // ----- Versions -----------------------------------------------------------------------

    private Prompt promptWithHistory() throws SQLException {
        Prompt prompt = promptService.createPrompt(new Prompt("Prompt", "", "first", "General", ""));
        prompt.setContent("second");
        promptService.updatePrompt(prompt);
        prompt.setContent("third");
        promptService.updatePrompt(prompt);
        return prompt;
    }

    @Test
    void getVersions_returnsNewestFirstWithIncreasingNumbers() throws SQLException {
        Prompt prompt = promptWithHistory();

        List<PromptVersion> versions = promptService.getVersions(prompt.getId());

        assertEquals(2, versions.size());
        assertEquals(2, versions.get(0).getVersionNumber());
        assertEquals("second", versions.get(0).getContent());
        assertEquals(1, versions.get(1).getVersionNumber());
        assertEquals("first", versions.get(1).getContent());
    }

    @Test
    void restoreVersion_keepsCurrentContentAsNewVersion() throws SQLException {
        Prompt prompt = promptWithHistory();
        PromptVersion oldest = promptService.getVersions(prompt.getId()).get(1);

        promptService.restoreVersion(prompt.getId(), oldest);

        assertEquals("first", promptService.getPrompt(prompt.getId()).getContent());
        List<PromptVersion> versions = promptService.getVersions(prompt.getId());
        assertEquals(3, versions.size());
        assertEquals("third", versions.get(0).getContent());
        assertTrue(versions.get(0).getNote().contains("restoring version 1"));
    }

    @Test
    void restoreVersion_rejectsTheCurrentEntry() throws SQLException {
        Prompt prompt = promptWithHistory();
        PromptVersion current = PromptVersion.current(promptService.getPrompt(prompt.getId()));

        assertThrows(IllegalArgumentException.class, () -> promptService.restoreVersion(prompt.getId(), current));
    }

    @Test
    void countVersionsByPrompt_groupsCounts() throws SQLException {
        Prompt prompt = promptWithHistory();
        promptService.createPrompt(new Prompt("No history", "", "text", "General", ""));

        assertEquals(2, promptService.countVersionsByPrompt().get(prompt.getId()));
        assertEquals(1, promptService.countVersionsByPrompt().size());
    }

    @Test
    void compareLines_marksAddedAndRemovedLines() {
        List<DiffLine> diff = promptService.compareLines("a\nb\nc", "a\nc\nd");

        assertEquals(List.of(
                new DiffLine(' ', "a", 1, 1),
                new DiffLine('-', "b", 2, 0),
                new DiffLine(' ', "c", 3, 2),
                new DiffLine('+', "d", 0, 3)), diff);
    }

    @Test
    void compareLines_handlesInsertedLineWithoutMarkingTheRestAsChanged() {
        List<DiffLine> diff = promptService.compareLines("one\ntwo\nthree", "zero\none\ntwo\nthree");

        assertEquals(new DiffLine('+', "zero", 0, 1), diff.get(0));
        assertEquals(3, diff.stream().filter(line -> line.type() == ' ').count());
    }

    @Test
    void compareLines_handlesEmptyTexts() {
        assertEquals(0, promptService.compareLines("", "").size());
        assertEquals(List.of(new DiffLine('+', "new", 0, 1)), promptService.compareLines("", "new"));
        assertEquals(List.of(new DiffLine('-', "old", 1, 0)), promptService.compareLines("old", null));
    }

    // ----- Suggestions --------------------------------------------------------------------

    /** Gives the suggestions a small, known vocabulary. */
    private PromptService suggestions() {
    promptService.rebuildVocabulary(List.of(
            new Prompt("Repository review", "", "Review the repository. Check the repository layout.", "General", ""),
            new Prompt("Report", "", "Write a report about the release.", "General", "")));
    return promptService;
    }

    private List<String> labels(List<Suggestion> suggestions) {
        return suggestions.stream().map(Suggestion::label).toList();
    }

    @Test
    void words_areRankedByHowOftenTheyAreUsed() {
        List<String> words = labels(suggestions().suggest("rep", 6));

        assertEquals("repository", words.get(0));   // title (x2) + content (x2) = 4
        assertTrue(words.contains("report"));
    }

    @Test
    void words_followTheCapitalisationTyped() {
        assertEquals("Repository", suggestions().suggest("Rep", 1).get(0).label());
    }

    @Test
    void words_skipTheExactWordAlreadyTyped() {
        assertFalse(labels(suggestions().suggest("report", 6)).contains("report"));
    }

    @Test
    void baseVocabulary_worksWithAnEmptyLibrary() {
        promptService.rebuildVocabulary(List.of());

        assertTrue(labels(suggestions().suggest("refa", 6)).contains("refactor"));
        assertTrue(labels(suggestions().suggest("edge", 6)).contains("edge cases"));
    }

    @Test
    void slash_suggestsSnippetsThatInsertABlock() {
        List<Suggestion> snippets = suggestions().suggest("/ru", 6);

        assertEquals(1, snippets.size());
        assertEquals("Rules:", snippets.get(0).detail());
        assertTrue(snippets.get(0).insertText().startsWith("Rules:\n- "));
        assertEquals(8, suggestions().suggest("/", 20).size());
    }

    @Test
    void at_suggestsProjectFilesByNameThenByPath() {
        promptService.setProjectFiles(List.of("src/Main.java", "src/Student.java", "docs/student-notes.md", "pom.xml"));

        List<Suggestion> files = suggestions().suggest("@stu", 6);

        assertEquals(List.of("Student.java", "student-notes.md"), labels(files));
        assertEquals("@src/Student.java", files.get(0).insertText());
        assertEquals(List.of("Main.java", "Student.java"), labels(suggestions().suggest("@src/", 6)));
    }

    @Test
    void suggestionsRespectTheLimit() {
        assertEquals(2, suggestions().suggest("/", 2).size());
    }

    @Test
    void currentToken_isTheWordBeforeTheCaret() {
        String text = "Please refac the code";

        assertEquals("refac", PromptService.currentToken(text, 12));
        assertEquals("", PromptService.currentToken(text, 7));
        assertEquals("", PromptService.currentToken("", 0));
    }

    @Test
    void triggerRules_matchClassicAutocomplete() {
        assertFalse(PromptService.shouldTrigger("re"));
        assertTrue(PromptService.shouldTrigger("ref"));
        assertTrue(PromptService.shouldTrigger("/"));
        assertTrue(PromptService.shouldTrigger("@"));
    }
}
