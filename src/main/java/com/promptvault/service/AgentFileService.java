package com.promptvault.service;

import com.promptvault.database.DatabaseManager;
import com.promptvault.model.Prompt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Agent Files: writes prompts into the instruction files that AI coding assistants read (CLAUDE.md,
 * .cursorrules, ...) and remembers exactly what it wrote. Comparing that with the file on disk and with
 * the current prompts shows whether someone edited the file or the prompts changed. Only local files are used.
 */
public class AgentFileService {

    /** The instruction file each AI coding assistant reads from a project folder. */
    public enum AgentTarget {
        CLAUDE_CODE("Claude Code", "CLAUDE.md"),
        CURSOR("Cursor", ".cursorrules"),
        COPILOT("GitHub Copilot", ".github/copilot-instructions.md"),
        CODEX("Codex / AGENTS.md", "AGENTS.md");

        private final String toolName;
        private final String relativePath;

        AgentTarget(String toolName, String relativePath) {
            this.toolName = toolName;
            this.relativePath = relativePath;
        }

        public String getToolName() { return toolName; }

        /** Where the file lives inside the project, for example ".github/copilot-instructions.md". */
        public String getRelativePath() { return relativePath; }

        @Override
        public String toString() {
            return toolName + "  ·  " + relativePath;
        }
    }

    /** How an installed file compares with what Prompt Vault wrote and with the current prompts. */
    public enum SyncStatus {
        IN_SYNC("In sync"),
        PROJECT_EDITED("Edited in project"),
        VAULT_UPDATED("Prompts changed"),
        MISSING("File missing");

        private final String label;

        SyncStatus(String label) {
            this.label = label;
        }

        public String getLabel() { return label; }
    }

    /**
     * One instruction file that Prompt Vault manages, for example /projects/shop/CLAUDE.md, with the prompts
     * it contains and the exact text that was last written to it.
     */
    public static class AgentInstall {
        private int id;
        private final Path projectFolder;
        private final AgentTarget target;
        private List<Integer> promptIds;
        private String installedContent;
        private LocalDateTime installedAt;

        public AgentInstall(Path projectFolder, AgentTarget target, List<Integer> promptIds) {
            this.projectFolder = projectFolder;
            this.target = target;
            this.promptIds = new ArrayList<>(promptIds);
        }

        /** The full path of the instruction file inside the project. */
        public Path getFilePath() {
            return projectFolder.resolve(target.getRelativePath());
        }

        public String getProjectName() {
            return projectFolder.getFileName() == null ? projectFolder.toString() : projectFolder.getFileName().toString();
        }

        public int getId() { return id; }
        public Path getProjectFolder() { return projectFolder; }
        public AgentTarget getTarget() { return target; }
        public List<Integer> getPromptIds() { return promptIds; }
        public String getInstalledContent() { return installedContent; }
        public LocalDateTime getInstalledAt() { return installedAt; }
    }

    static final String HEADER = "<!-- Managed by Prompt Vault. Edit these prompts in Prompt Vault; "
            + "changes made directly in this file are reported as drift. -->";

    private final DatabaseManager database;
    private final PromptService promptService;

    public AgentFileService(DatabaseManager database, PromptService promptService) {
        this.database = database;
        this.promptService = promptService;
    }

    /** The text written to the instruction file: a short header, then each prompt as a section. */
    public String buildContent(List<Prompt> prompts) {
        StringBuilder content = new StringBuilder(HEADER).append("\n\n# Project instructions\n");
        for (Prompt prompt : prompts) {
            content.append("\n## ").append(prompt.getTitle().trim()).append("\n\n")
                    .append(prompt.getContent().strip()).append('\n');
        }
        return content.toString();
    }

    /** The prompts of an install, in the order they were chosen. Deleted prompts are skipped. */
    public List<Prompt> getPrompts(AgentInstall install) throws SQLException {
        List<Prompt> prompts = new ArrayList<>();
        for (int id : install.getPromptIds()) {
            Prompt prompt = promptService.getPrompt(id);
            if (prompt != null) {
                prompts.add(prompt);
            }
        }
        return prompts;
    }

    /** What the file would contain if it were written again now, from the current prompts. */
    public String buildCurrentContent(AgentInstall install) throws SQLException {
        return buildContent(getPrompts(install));
    }

    // ----- Installing and updating ------------------------------------------------------

    /**
     * Writes the prompts into the project's instruction file and remembers what was written.
     * Returns the ".bak" copy made of the user's own text, or null if no backup was needed.
     */
    public Path install(Path projectFolder, AgentTarget target, List<Prompt> prompts) throws IOException, SQLException {
        if (projectFolder == null || !Files.isDirectory(projectFolder)) {
            throw new IllegalArgumentException("Choose an existing project folder.");
        }
        if (prompts.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one prompt to install.");
        }
        List<Integer> ids = new ArrayList<>();
        for (Prompt prompt : prompts) {
            ids.add(prompt.getId());
        }
        Path folder = projectFolder.toAbsolutePath().normalize();
        AgentInstall install = findInstall(folder, target);
        if (install == null) {
            install = new AgentInstall(folder, target, ids);
        } else {
            install.promptIds = ids;
        }
        return writeAndSave(install, buildContent(prompts));
    }

    /** Rewrites the file from the current prompts (the "Update file", "Overwrite" and "Recreate" buttons). */
    public Path updateFile(AgentInstall install) throws IOException, SQLException {
        List<Prompt> prompts = getPrompts(install);
        if (prompts.isEmpty()) {
            throw new IllegalArgumentException("Every prompt in this file was deleted from the library. "
                    + "Choose new prompts with Edit prompts, or stop syncing to keep the file as it is.");
        }
        return writeAndSave(install, buildContent(prompts));
    }

    /** Forgets the install. The file stays in the project untouched. */
    public void stopSyncing(AgentInstall install) throws SQLException {
        database.update("DELETE FROM agent_installs WHERE id = ?", install.getId());
    }

    /**
     * Writes the file, keeping a ".bak" copy first if it holds something other than what Prompt Vault
     * last wrote (for example the user's own edits), so nothing is lost. Then saves the install.
     */
    private Path writeAndSave(AgentInstall install, String content) throws IOException, SQLException {
        Path file = install.getFilePath();
        Path backup = null;
        if (Files.exists(file)) {
            String existing = ContextService.readText(file);
            boolean writtenByUs = sameText(existing, install.getInstalledContent());
            if (!writtenByUs && !sameText(existing, content)) {
                backup = freeBackupPath(file);
                Files.copy(file, backup);
            }
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);

        install.installedContent = content;
        install.installedAt = DatabaseManager.now();
        List<String> ids = new ArrayList<>();
        for (int id : install.getPromptIds()) {
            ids.add(String.valueOf(id));
        }
        String sql = install.getId() == 0
                ? "INSERT INTO agent_installs (prompt_ids, installed_content, installed_at, project_folder, target) "
                  + "VALUES (?, ?, ?, ?, ?)"
                : "UPDATE agent_installs SET prompt_ids = ?, installed_content = ?, installed_at = ? "
                  + "WHERE project_folder = ? AND target = ?";
        database.update(sql, String.join(",", ids), content, install.installedAt.toString(),
                install.getProjectFolder().toString(), install.getTarget().name());
        install.id = findInstall(install.getProjectFolder(), install.getTarget()).getId();
        return backup;
    }

    /** The first free name of "CLAUDE.md.bak", "CLAUDE.md.2.bak", ..., so an earlier backup is never overwritten. */
    private Path freeBackupPath(Path file) {
        String name = file.getFileName().toString();
        Path backup = file.resolveSibling(name + ".bak");
        for (int i = 2; Files.exists(backup); i++) {
            backup = file.resolveSibling(name + "." + i + ".bak");
        }
        return backup;
    }

    // ----- Checking for drift -----------------------------------------------------------

    /** Compares the file on disk with what was written, then the current prompts with what was written. */
    public SyncStatus getStatus(AgentInstall install) throws IOException, SQLException {
        if (!Files.exists(install.getFilePath())) {
            return SyncStatus.MISSING;
        }
        if (!sameText(readFile(install), install.getInstalledContent())) {
            return SyncStatus.PROJECT_EDITED;
        }
        if (!sameText(buildCurrentContent(install), install.getInstalledContent())) {
            return SyncStatus.VAULT_UPDATED;
        }
        return SyncStatus.IN_SYNC;
    }

    /** The file's current text, or an empty string if it no longer exists. */
    public String readFile(AgentInstall install) throws IOException {
        Path file = install.getFilePath();
        return Files.exists(file) ? ContextService.readText(file) : "";
    }

    /** True if the file exists but was not written by Prompt Vault (so installing will replace it). */
    public boolean wouldReplaceUntrackedFile(Path projectFolder, AgentTarget target) throws SQLException {
        Path folder = projectFolder.toAbsolutePath().normalize();
        return Files.exists(folder.resolve(target.getRelativePath())) && findInstall(folder, target) == null;
    }

    /** Compares two texts, ignoring the difference between Windows and Unix line endings. */
    private boolean sameText(String a, String b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.replace("\r\n", "\n").equals(b.replace("\r\n", "\n"));
    }

    // ----- Database ---------------------------------------------------------------------

    public List<AgentInstall> getInstalls() throws SQLException {
        return queryInstalls("SELECT * FROM agent_installs ORDER BY installed_at DESC");
    }

    private AgentInstall findInstall(Path projectFolder, AgentTarget target) throws SQLException {
        List<AgentInstall> installs = queryInstalls(
                "SELECT * FROM agent_installs WHERE project_folder = ? AND target = ?",
                projectFolder.toString(), target.name());
        return installs.isEmpty() ? null : installs.get(0);
    }

    private List<AgentInstall> queryInstalls(String sql, Object... values) throws SQLException {
        List<AgentInstall> installs = new ArrayList<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = DatabaseManager.prepare(connection, sql, values);
             ResultSet results = statement.executeQuery()) {
            while (results.next()) {
                List<Integer> ids = new ArrayList<>();
                for (String part : results.getString("prompt_ids").split(",")) {
                    if (!part.isBlank()) {
                        ids.add(Integer.parseInt(part.trim()));
                    }
                }
                AgentInstall install = new AgentInstall(Path.of(results.getString("project_folder")),
                        AgentTarget.valueOf(results.getString("target")), ids);
                install.id = results.getInt("id");
                install.installedContent = results.getString("installed_content");
                install.installedAt = LocalDateTime.parse(results.getString("installed_at"));
                installs.add(install);
            }
        }
        return installs;
    }
}
