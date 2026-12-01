package com.promptvault.service;

import com.promptvault.database.DatabaseManager;
import com.promptvault.model.Prompt;
import com.promptvault.model.Prompt.PromptVersion;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Everything to do with prompts:
 *   1. the library: create, read, update, delete and search prompts;
 *   2. version history: saving a changed prompt keeps its old text as a version, which can be compared and restored;
 *   3. suggestions: rule-based autocomplete while writing a prompt (no AI involved).
 */
public class PromptService {

    public static final String DEFAULT_CATEGORY = "General";

    private final DatabaseManager database;

    public PromptService(DatabaseManager database) {
        this.database = database;
        rebuildVocabulary(List.of());
    }

    // =====================================================================================
    // 1. Library
    // =====================================================================================

    public List<Prompt> getAllPrompts() throws SQLException {
        return searchPrompts("", "", false);
    }

    /** Prompts whose title, description, content or tags contain the query. An empty category means all. */
    public List<Prompt> searchPrompts(String query, String category, boolean favouritesOnly) throws SQLException {
        String pattern = "%" + escapeLike(query == null ? "" : query.trim()) + "%";
        String categoryValue = category == null ? "" : category;
        return queryPrompts("SELECT * FROM prompts WHERE (title LIKE ? ESCAPE '\\' OR content LIKE ? ESCAPE '\\' "
                        + "OR description LIKE ? ESCAPE '\\' OR tags LIKE ? ESCAPE '\\') "
                        + "AND (? = '' OR category = ?) AND (? = 0 OR favourite = 1) ORDER BY updated_at DESC",
                pattern, pattern, pattern, pattern, categoryValue, categoryValue, favouritesOnly ? 1 : 0);
    }

    public Prompt getPrompt(int id) throws SQLException {
        List<Prompt> prompts = queryPrompts("SELECT * FROM prompts WHERE id = ?", id);
        return prompts.isEmpty() ? null : prompts.get(0);
    }

    public List<Prompt> getRecentPrompts(int limit) throws SQLException {
        return queryPrompts("SELECT * FROM prompts ORDER BY updated_at DESC LIMIT ?", limit);
    }

    public List<Prompt> getFavourites(int limit) throws SQLException {
        return queryPrompts("SELECT * FROM prompts WHERE favourite = 1 ORDER BY title COLLATE NOCASE LIMIT ?", limit);
    }

    /** Each category with the number of prompts in it, in alphabetical order. */
    public Map<String, Integer> getCategoryCounts() throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = DatabaseManager.prepare(connection,
                     "SELECT category, COUNT(*) FROM prompts GROUP BY category ORDER BY category COLLATE NOCASE");
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                counts.put(results.getString(1), results.getInt(2));
            }
        }
        return counts;
    }

    public int countPrompts() throws SQLException {
        return database.queryNumber("SELECT COUNT(*) FROM prompts");
    }

    public int countFavourites() throws SQLException {
        return database.queryNumber("SELECT COUNT(*) FROM prompts WHERE favourite = 1");
    }

    /** Validates and inserts a new prompt. The generated id and timestamps are set on the object. */
    public Prompt createPrompt(Prompt prompt) throws SQLException {
        validate(prompt);
        LocalDateTime now = DatabaseManager.now();
        String sql = "INSERT INTO prompts (title, description, content, category, tags, favourite, is_example, "
                + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, prompt.getTitle().trim());
            statement.setString(2, clean(prompt.getDescription()));
            statement.setString(3, prompt.getContent());
            statement.setString(4, cleanCategory(prompt.getCategory()));
            statement.setString(5, String.join(", ", Prompt.parseTags(prompt.getTags())));
            statement.setInt(6, prompt.isFavourite() ? 1 : 0);
            statement.setInt(7, prompt.isExample() ? 1 : 0);
            statement.setString(8, now.toString());
            statement.setString(9, now.toString());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                prompt.setId(keys.getInt(1));
            }
        }
        prompt.setCreatedAt(now);
        prompt.setUpdatedAt(now);
        return prompt;
    }

    /**
     * Saves changes to an existing prompt. If the content changed, the old content is
     * stored as a version first. Both steps happen in one transaction: either both are saved or neither.
     * An edited example becomes the user's own prompt, so "Remove examples" no longer deletes it.
     */
    public void updatePrompt(Prompt prompt) throws SQLException {
        validate(prompt);
        Prompt stored = getPrompt(prompt.getId());
        if (stored == null) {
            throw new SQLException("This prompt no longer exists.");
        }
        LocalDateTime now = DatabaseManager.now();
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!stored.getContent().equals(prompt.getContent())) {
                    insertVersion(connection, prompt.getId(), stored.getContent(), "");
                }
                try (PreparedStatement statement = DatabaseManager.prepare(connection,
                        "UPDATE prompts SET title = ?, description = ?, content = ?, category = ?, tags = ?, "
                                + "favourite = ?, is_example = 0, updated_at = ? WHERE id = ?",
                        prompt.getTitle().trim(), clean(prompt.getDescription()), prompt.getContent(),
                        cleanCategory(prompt.getCategory()), String.join(", ", Prompt.parseTags(prompt.getTags())),
                        prompt.isFavourite() ? 1 : 0, now.toString(), prompt.getId())) {
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
        prompt.setExample(false);
        prompt.setUpdatedAt(now);
    }

    /** Starring is not an edit, so it does not create a version or change the timestamp. */
    public void setFavourite(int promptId, boolean favourite) throws SQLException {
        database.update("UPDATE prompts SET favourite = ? WHERE id = ?", favourite ? 1 : 0, promptId);
    }

    /** Deletes a prompt. Its versions are removed automatically by the foreign key. */
    public void deletePrompt(int promptId) throws SQLException {
        database.update("DELETE FROM prompts WHERE id = ?", promptId);
    }

    public boolean hasExamplePrompts() throws SQLException {
        return database.queryNumber("SELECT COUNT(*) FROM prompts WHERE is_example = 1") > 0;
    }

    public int removeExamplePrompts() throws SQLException {
        return database.update("DELETE FROM prompts WHERE is_example = 1");
    }

    /** Four optional, labelled example prompts. They can be removed again in Settings. */
    public void addExamplePrompts() throws SQLException {
        List<Prompt> examples = List.of(
                new Prompt("Refactor for readability", "Clean up a file without changing its behaviour.", """
                        Refactor the code I share for readability and maintainability.

                        Rules:
                        - Do not change observable behaviour or public method signatures.
                        - Prefer clear names over comments.
                        - Split methods longer than ~30 lines into well-named helpers.
                        - Remove dead code and unused imports.
                        - Keep the existing code style and formatting conventions.

                        When you are done, list each change in one line and explain why it helps.""",
                        "Refactoring", "example, cleanup"),
                new Prompt("Write unit tests", "Generate focused JUnit 5 tests for a class.", """
                        Write JUnit 5 tests for the class I provide.

                        - Cover the main success path of every public method.
                        - Add tests for edge cases: empty input, null, boundaries and invalid values.
                        - Use descriptive test names in the form methodName_condition_expectedResult.
                        - Do not mock classes that are simple value objects.
                        - Keep each test independent and under 15 lines where possible.

                        Before writing the tests, briefly list the behaviours you intend to cover.""",
                        "Testing", "example, junit"),
                new Prompt("Explain this codebase", "Get oriented in an unfamiliar project.", """
                        I am new to this project. Using the files provided:

                        1. Summarise what the application does in three sentences.
                        2. Describe the main components and how they interact.
                        3. Trace what happens for the most important user action, file by file.
                        4. Point out anything surprising, risky or inconsistent.

                        Be concrete and reference file names. Do not suggest changes yet.""",
                        "Onboarding", "example, architecture"),
                new Prompt("Debug from a stack trace", "Find the root cause before writing a fix.", """
                        I am getting the error below. Help me find the root cause.

                        - First, explain in plain language what the stack trace means.
                        - List the most likely causes, ordered by probability.
                        - For each cause, tell me what to check to confirm or rule it out.
                        - Only then propose the smallest fix, and explain why it works.

                        Error:
                        <paste the stack trace here>""",
                        "Debugging", "example, errors"));
        for (Prompt example : examples) {
            example.setExample(true);
            createPrompt(example);
        }
    }

    private void validate(Prompt prompt) {
        if (prompt.getTitle() == null || prompt.getTitle().isBlank()) {
            throw new IllegalArgumentException("Give the prompt a title.");
        }
        if (prompt.getContent() == null || prompt.getContent().isBlank()) {
            throw new IllegalArgumentException("The prompt content cannot be empty.");
        }
        if (prompt.getTitle().trim().length() > 200) {
            throw new IllegalArgumentException("Keep the title under 200 characters.");
        }
    }

    /** Runs a SELECT on the prompts table and turns every row into a Prompt object. */
    private List<Prompt> queryPrompts(String sql, Object... values) throws SQLException {
        List<Prompt> prompts = new ArrayList<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = DatabaseManager.prepare(connection, sql, values);
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                Prompt prompt = new Prompt(results.getString("title"), results.getString("description"),
                        results.getString("content"), results.getString("category"), results.getString("tags"));
                prompt.setId(results.getInt("id"));
                prompt.setFavourite(results.getInt("favourite") == 1);
                prompt.setExample(results.getInt("is_example") == 1);
                prompt.setCreatedAt(LocalDateTime.parse(results.getString("created_at")));
                prompt.setUpdatedAt(LocalDateTime.parse(results.getString("updated_at")));
                prompts.add(prompt);
            }
        }
        return prompts;
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private String cleanCategory(String category) {
        return clean(category).isEmpty() ? DEFAULT_CATEGORY : clean(category);
    }

    /** Escapes the LIKE wildcards so a search for "100%" finds the literal text. */
    private String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // =====================================================================================
    // 2. Version history
    // =====================================================================================

    /**
     * One line of a line-by-line comparison, in the style of "git diff":
     * type is '+' (added), '-' (removed) or ' ' (unchanged). The line numbers are 0 where the line is absent.
     */
    public record DiffLine(char type, String text, int oldNumber, int newNumber) {
    }

    /** All saved versions of a prompt, newest first. */
    public List<PromptVersion> getVersions(int promptId) throws SQLException {
        List<PromptVersion> versions = new ArrayList<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = DatabaseManager.prepare(connection,
                     "SELECT * FROM prompt_versions WHERE prompt_id = ? ORDER BY version_number DESC", promptId);
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                versions.add(new PromptVersion(results.getInt("id"), results.getInt("version_number"),
                        results.getString("content"), results.getString("note"),
                        LocalDateTime.parse(results.getString("saved_at"))));
            }
        }
        return versions;
    }

    public int countVersions(int promptId) throws SQLException {
        return database.queryNumber("SELECT COUNT(*) FROM prompt_versions WHERE prompt_id = ?", promptId);
    }

    public int countAllVersions() throws SQLException {
        return database.queryNumber("SELECT COUNT(*) FROM prompt_versions");
    }

    /** Prompt id -> number of saved versions, for every prompt that has any, in a single query. */
    public Map<Integer, Integer> countVersionsByPrompt() throws SQLException {
        Map<Integer, Integer> counts = new HashMap<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = DatabaseManager.prepare(connection,
                     "SELECT prompt_id, COUNT(*) FROM prompt_versions GROUP BY prompt_id");
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                counts.put(results.getInt(1), results.getInt(2));
            }
        }
        return counts;
    }

    /** Saves the content as the prompt's next version, using the caller's connection (and transaction). */
    private void insertVersion(Connection connection, int promptId, String content, String note) throws SQLException {
        int nextNumber;
        try (PreparedStatement statement = DatabaseManager.prepare(connection,
                "SELECT COALESCE(MAX(version_number), 0) + 1 FROM prompt_versions WHERE prompt_id = ?", promptId);
             ResultSet results = statement.executeQuery()) {
            results.next();   // COALESCE makes sure there is always one row
            nextNumber = results.getInt(1);
        }
        try (PreparedStatement statement = DatabaseManager.prepare(connection,
                "INSERT INTO prompt_versions (prompt_id, version_number, content, note, saved_at) VALUES (?, ?, ?, ?, ?)",
                promptId, nextNumber, content, note, DatabaseManager.now().toString())) {
            statement.executeUpdate();
        }
    }

    /** Restores an old version. The current content is saved as a new version first, so nothing is lost. */
    public void restoreVersion(int promptId, PromptVersion version) throws SQLException {
        if (version.isCurrent()) {
            throw new IllegalArgumentException("This is already the current version.");
        }
        Prompt prompt = getPrompt(promptId);
        if (prompt == null) {
            throw new SQLException("The prompt no longer exists.");
        }
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                insertVersion(connection, promptId, prompt.getContent(),
                        "Saved before restoring version " + version.getVersionNumber());
                try (PreparedStatement statement = DatabaseManager.prepare(connection,
                        "UPDATE prompts SET content = ?, updated_at = ? WHERE id = ?",
                        version.getContent(), DatabaseManager.now().toString(), promptId)) {
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * Compares two texts line by line, using the longest common subsequence (LCS) of their lines.
     * Lines only in the old text are removed ('-'), lines only in the new text are added ('+').
     */
    public List<DiffLine> compareLines(String oldText, String newText) {
        String[] oldLines = splitLines(oldText);
        String[] newLines = splitLines(newText);
        int n = oldLines.length;
        int m = newLines.length;

        // common[i][j] = length of the longest common subsequence of oldLines[i..] and newLines[j..]
        int[][] common = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                if (oldLines[i].equals(newLines[j])) {
                    common[i][j] = common[i + 1][j + 1] + 1;
                } else {
                    common[i][j] = Math.max(common[i + 1][j], common[i][j + 1]);
                }
            }
        }

        // Walk through both texts, following the table to decide what changed. i and j count lines used so far.
        List<DiffLine> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n || j < m) {
            if (i < n && j < m && oldLines[i].equals(newLines[j])) {
                i++;
                j++;
                result.add(new DiffLine(' ', oldLines[i - 1], i, j));
            } else if (j == m || (i < n && common[i + 1][j] >= common[i][j + 1])) {
                i++;
                result.add(new DiffLine('-', oldLines[i - 1], i, 0));
            } else {
                j++;
                result.add(new DiffLine('+', newLines[j - 1], 0, j));
            }
        }
        return result;
    }

    private String[] splitLines(String text) {
        return text == null || text.isEmpty() ? new String[0] : text.split("\\R", -1);
    }

    // =====================================================================================
    // 3. Suggestions: deterministic autocomplete, like the IDEs before AI assistants
    //   "/"  a snippet, for example /rules expands to a rules checklist
    //   "@"  a file name from the project open in the Context Builder
    //   else a word already used in your prompts, most frequently used first
    // =====================================================================================

    /** One entry in the suggestion list: what it shows, what it inserts and a small grey detail. */
    public record Suggestion(String label, String insertText, String detail) {
    }

    private static final Map<String, String> SNIPPETS = new LinkedHashMap<>();

    static {
        SNIPPETS.put("/rules", "Rules:\n- \n- \n- ");
        SNIPPETS.put("/steps", "Steps:\n1. \n2. \n3. ");
        SNIPPETS.put("/format", "Output format:\n- Start with a one-line summary.\n- Then list each change with a short reason.");
        SNIPPETS.put("/done", "Definition of done:\n- The code compiles and all tests pass.\n- No behaviour changes outside the requested scope.");
        SNIPPETS.put("/tests", "Write tests that cover:\n- the main success path\n- edge cases (empty, null, boundaries)\n- invalid input");
        SNIPPETS.put("/review", "Review this code for:\n- correctness\n- readability\n- performance\n- security");
        SNIPPETS.put("/context", "Context:\n- Language and framework: \n- What the code does: \n- What I want changed: ");
        SNIPPETS.put("/constraints", "Constraints:\n- Do not change public method signatures.\n- Do not add new dependencies.");
    }

    /** A starting vocabulary so suggestions work before the library has many prompts. */
    private static final List<String> BASE_WORDS = List.of(
            "refactor", "readability", "maintainability", "performance", "implementation", "implement",
            "function", "functions", "method", "methods", "variable", "variables", "parameter", "parameters",
            "exception", "exceptions", "validation", "documentation", "dependency", "dependencies",
            "architecture", "component", "components", "interface", "database", "requirements",
            "behaviour", "explain", "describe", "summarise", "summary", "example", "examples",
            "should", "without", "existing", "following", "consistent", "unit tests", "edge cases",
            "acceptance criteria", "step by step", "best practices", "error handling");

    /** Lower-case word -> how many times it is used. A TreeMap keeps the words sorted, so a prefix is a range. */
    private final TreeMap<String, Integer> wordCounts = new TreeMap<>();
    private final List<String> projectFiles = new ArrayList<>();

    /** Recounts every word in the library. Titles count double because they are deliberate wording. */
    public void rebuildVocabulary(List<Prompt> prompts) {
        wordCounts.clear();
        for (String word : BASE_WORDS) {
            wordCounts.put(word, 1);
        }
        for (Prompt prompt : prompts) {
            addWords(prompt.getTitle(), 2);
            addWords(prompt.getDescription(), 1);
            addWords(prompt.getContent(), 1);
        }
    }

    private void addWords(String text, int weight) {
        if (text == null) {
            return;
        }
        for (String word : text.toLowerCase().split("[^a-z0-9_'-]+")) {
            if (word.length() >= 4 && Character.isLetter(word.charAt(0))) {
                wordCounts.merge(word, weight, Integer::sum);
            }
        }
    }

    /** Remembers the files of the project open in the Context Builder, for "@" suggestions. */
    public void setProjectFiles(List<String> relativePaths) {
        projectFiles.clear();
        projectFiles.addAll(relativePaths);
    }

    /** The word directly before the caret: everything back to the last space or line break. */
    public static String currentToken(String text, int caret) {
        if (text == null || caret <= 0 || caret > text.length()) {
            return "";
        }
        int start = caret;
        while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
            start--;
        }
        return text.substring(start, caret);
    }

    /** The list opens by itself after "/" or "@", or after 3 letters (Ctrl+Space opens it any time). */
    public static boolean shouldTrigger(String token) {
        return token.startsWith("/") || token.startsWith("@") || token.length() >= 3;
    }

    /** Returns at most {@code limit} suggestions for the word being typed. */
    public List<Suggestion> suggest(String token, int limit) {
        List<Suggestion> results = new ArrayList<>();
        if (token == null || token.isEmpty()) {
            return results;
        }
        if (token.startsWith("/")) {
            for (Map.Entry<String, String> snippet : SNIPPETS.entrySet()) {
                if (snippet.getKey().startsWith(token.toLowerCase()) && results.size() < limit) {
                    String firstLine = snippet.getValue().split("\n")[0];
                    results.add(new Suggestion(snippet.getKey(), snippet.getValue(), firstLine));
                }
            }
        } else if (token.startsWith("@")) {
            suggestFiles(token.substring(1).toLowerCase(), limit, results);
        } else {
            suggestWords(token, limit, results);
        }
        return results;
    }

    /** Files whose name starts with the text come first, then files whose path merely contains it. */
    private void suggestFiles(String query, int limit, List<Suggestion> results) {
        List<String> nameMatches = new ArrayList<>();
        List<String> pathMatches = new ArrayList<>();
        for (String path : projectFiles) {
            if (fileName(path).toLowerCase().startsWith(query)) {
                nameMatches.add(path);
            } else if (path.toLowerCase().contains(query)) {
                pathMatches.add(path);
            }
        }
        nameMatches.addAll(pathMatches);
        for (String path : nameMatches.subList(0, Math.min(limit, nameMatches.size()))) {
            results.add(new Suggestion(fileName(path), "@" + path, path));
        }
    }

    private String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Words starting with the typed text, most used first, then alphabetically. */
    private void suggestWords(String typed, int limit, List<Suggestion> results) {
        String prefix = typed.toLowerCase();
        List<Map.Entry<String, Integer>> ranked =
                new ArrayList<>(wordCounts.subMap(prefix, prefix + Character.MAX_VALUE).entrySet());
        ranked.removeIf(entry -> entry.getKey().equals(prefix));
        ranked.sort((a, b) -> a.getValue().equals(b.getValue())
                ? a.getKey().compareTo(b.getKey()) : b.getValue() - a.getValue());

        for (Map.Entry<String, Integer> entry : ranked.subList(0, Math.min(limit, ranked.size()))) {
            String word = entry.getKey();
            if (Character.isUpperCase(typed.charAt(0))) {   // "Refa" -> "Refactor"
                word = Character.toUpperCase(word.charAt(0)) + word.substring(1);
            }
            results.add(new Suggestion(word, word, entry.getValue() == 1 ? "" : "×" + entry.getValue()));
        }
    }
}
