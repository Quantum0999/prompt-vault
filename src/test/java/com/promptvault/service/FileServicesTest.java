package com.promptvault.service;

import com.promptvault.database.DatabaseManager;
import com.promptvault.model.Prompt;
import com.promptvault.service.AgentFileService.AgentInstall;
import com.promptvault.service.AgentFileService.AgentTarget;
import com.promptvault.service.AgentFileService.SyncStatus;
import com.promptvault.service.ContextService.BuildResult;
import com.promptvault.service.ContextService.FileNode;
import com.promptvault.service.ContextService.ScanResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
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
 * Tests for the services that work with project files: ContextService and AgentFileService.
 */
class FileServicesTest {

    @TempDir
    Path project;

    @TempDir
    Path tempFolder;

    private final ContextService contextService = new ContextService();
    private PromptService promptService;
    private AgentFileService agentService;
    private Path shop;
    private Prompt style;
    private Prompt testing;

    // ----- Context Builder ----------------------------------------------------------------

    @BeforeEach
    void createProject() throws IOException {
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Main.java"), "public class Main {}\n");
        Files.writeString(project.resolve("src/Student.java"), "public class Student {}\n");
        Files.writeString(project.resolve("README.md"), "# Demo\n");

        Files.createDirectories(project.resolve(".git"));
        Files.writeString(project.resolve(".git/config"), "[core]");
        Files.createDirectories(project.resolve("target/classes"));
        Files.writeString(project.resolve("target/classes/Main.txt"), "build output");
        Files.createDirectories(project.resolve("node_modules/lib"));
        Files.writeString(project.resolve("node_modules/lib/index.js"), "module.exports = {}");

        Files.write(project.resolve("src/Main.class"), new byte[]{(byte) 0xCA, (byte) 0xFE, 0, 0});
        Files.write(project.resolve("data.bin2"), new byte[]{'a', 0, 'b'});
    }

    private List<String> fileNames(FileNode node) {
        List<String> names = new ArrayList<>();
        for (FileNode child : node.children()) {
            if (child.directory()) {
                names.addAll(fileNames(child));
            } else {
                names.add(contextService.relativePath(project, child.path()));
            }
        }
        return names;
    }

    @Test
    void scanProject_skipsExcludedFoldersAndBinaryFiles() {
        ScanResult result = contextService.scanProject(project);

        assertEquals(List.of("src/Main.java", "src/Student.java", "README.md"), fileNames(result.getRoot()));
        assertEquals(3, result.getTextFiles());
        assertEquals(2, result.getBinaryFiles());
    }

    @Test
    void scanProject_hidesFilesLargerThanTheLimit() throws IOException {
        Files.writeString(project.resolve("huge.txt"), "x".repeat((int) ContextService.MAX_FILE_SIZE + 1));

        ScanResult result = contextService.scanProject(project);

        assertEquals(1, result.getLargeFiles());
        assertFalse(fileNames(result.getRoot()).contains("huge.txt"));
    }

    @Test
    void scanProject_hidesEarlierExports() throws IOException {
        String export = contextService.buildMarkdown(project, List.of(project.resolve("src/Main.java")), "Go").markdown();
        Files.writeString(project.resolve("demo-context.md"), export);

        ScanResult result = contextService.scanProject(project);

        assertEquals(1, result.getExports());
        assertFalse(fileNames(result.getRoot()).contains("demo-context.md"));
        assertTrue(fileNames(result.getRoot()).contains("README.md"));
    }

    @Test
    void validateProjectFolder_rejectsMissingPathsAndFiles() {
        assertThrows(IllegalArgumentException.class, () -> contextService.validateProjectFolder(""));
        assertThrows(IllegalArgumentException.class,
                () -> contextService.validateProjectFolder(project.resolve("missing").toString()));
        assertThrows(IllegalArgumentException.class,
                () -> contextService.validateProjectFolder(project.resolve("README.md").toString()));
        assertEquals(project.toAbsolutePath().normalize(), contextService.validateProjectFolder(project.toString()));
    }

    @Test
    void buildMarkdown_hasInstructionsThenEachFile() {
        List<Path> files = List.of(project.resolve("src/Main.java"), project.resolve("src/Student.java"));

        BuildResult result = contextService.buildMarkdown(project, files, "Refactor these classes.");
        String markdown = result.markdown();

        assertEquals(2, result.includedFiles());
        assertTrue(markdown.startsWith("# Project Context"));
        assertTrue(markdown.indexOf("## Instructions") < markdown.indexOf("Refactor these classes."));
        assertTrue(markdown.indexOf("## Project Files") < markdown.indexOf("### File: src/Main.java"));
        assertTrue(markdown.indexOf("### File: src/Main.java") < markdown.indexOf("### File: src/Student.java"));
        assertTrue(markdown.contains("```java\npublic class Main {}\n```"));
    }

    @Test
    void buildMarkdown_usesLongerFenceWhenFileContainsBackticks() throws IOException {
        Files.writeString(project.resolve("notes.md"), "Example:\n```\ncode\n```\n");

        String markdown = contextService.buildMarkdown(project, List.of(project.resolve("notes.md")), "").markdown();

        assertTrue(markdown.contains("````markdown\n"));
        assertTrue(markdown.contains("_No instructions provided._"));
    }

    @Test
    void buildMarkdown_skipsUnreadableFilesInsteadOfFailing() {
        Path missing = project.resolve("src/Deleted.java");

        BuildResult result = contextService.buildMarkdown(project,
                List.of(missing, project.resolve("src/Main.java")), "Go");

        assertEquals(1, result.includedFiles());
        assertEquals(1, result.skippedFiles().size());
        assertTrue(result.skippedFiles().get(0).startsWith("src/Deleted.java"));
    }

    @Test
    void scanProject_sampleProjectShowsSourcesAndHidesEverythingElse() throws IOException {
        Path sample = tempFolder.resolve("grade-tracker");
        for (String folder : List.of("src/main/java/com/example/grades", "src/test/java/com/example/grades",
                "data", "assets", "target/classes")) {
            Files.createDirectories(sample.resolve(folder));
        }
        Files.writeString(sample.resolve("src/main/java/com/example/grades/Main.java"), "public class Main {}\n");
        Files.writeString(sample.resolve("src/test/java/com/example/grades/GradeCalculatorTest.java"),
                "class GradeCalculatorTest {}\n");
        Files.writeString(sample.resolve("data/students.csv"), "name,marks\nAsha,91\n");
        Files.writeString(sample.resolve(".env"), "SECRET=example\n");
        Files.write(sample.resolve("assets/logo.png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 1, 2});
        Files.write(sample.resolve("target/classes/Main.class"), new byte[] {0, 1, 2, 3});

        ScanResult result = contextService.scanProject(sample);
        List<String> names = new ArrayList<>();
        collectNames(sample, result.getRoot(), names);

        assertTrue(names.contains("src/main/java/com/example/grades/Main.java"));
        assertTrue(names.contains("src/test/java/com/example/grades/GradeCalculatorTest.java"));
        assertTrue(names.contains("data/students.csv"));
        assertTrue(result.getBinaryFiles() >= 1);   // assets/logo.png
        for (String name : names) {
            assertFalse(name.startsWith("target/") || name.equals(".env") || name.endsWith(".png"), name);
        }
    }

    private void collectNames(Path root, FileNode node, List<String> names) {
        for (FileNode child : node.children()) {
            if (child.directory()) {
                collectNames(root, child, names);
            } else {
                names.add(contextService.relativePath(root, child.path()));
            }
        }
    }

    @Test
    void estimateTokens_isCharactersDividedByFourRoundedUp() {
        assertEquals(0, contextService.estimateTokens(""));
        assertEquals(1, contextService.estimateTokens("abc"));
        assertEquals(2, contextService.estimateTokens("abcdefgh"));
        assertEquals(3, contextService.estimateTokens("abcdefghi"));
    }

    @Test
    void exportMarkdown_writesTheFile() throws IOException {
        Path target = project.resolve("context.md");

        contextService.exportMarkdown(target, "# Project Context\n");

        assertEquals("# Project Context\n", Files.readString(target));
    }

    // ----- Agent Files --------------------------------------------------------------------

    /** For the Agent Files tests: a database, two prompts and an empty project folder called "shop". */
    @BeforeEach
    void setUpAgentFiles() throws Exception {
        DatabaseManager database = new DatabaseManager(tempFolder.resolve("test.db"));
        database.initialise();
        promptService = new PromptService(database);
        agentService = new AgentFileService(database, promptService);

        shop = Files.createDirectories(tempFolder.resolve("shop"));
        style = promptService.createPrompt(new Prompt("Code style", "", "Use 4 spaces.", "General", ""));
        testing = promptService.createPrompt(new Prompt("Testing", "", "Write JUnit 5 tests.", "Testing", ""));
    }

    private AgentInstall onlyInstall() throws SQLException {
        List<AgentInstall> installs = agentService.getInstalls();
        assertEquals(1, installs.size());
        return installs.get(0);
    }

    @Test
    void install_writesFileWithEachPromptAsASection() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style, testing));

        String file = Files.readString(shop.resolve("CLAUDE.md"));
        assertTrue(file.startsWith(AgentFileService.HEADER));
        assertTrue(file.contains("## Code style\n\nUse 4 spaces."));
        assertTrue(file.indexOf("## Code style") < file.indexOf("## Testing"));
        assertEquals(SyncStatus.IN_SYNC, agentService.getStatus(onlyInstall()));
    }

    @Test
    void install_forCopilotCreatesTheGithubFolder() throws Exception {
        agentService.install(shop, AgentTarget.COPILOT, List.of(style));

        assertTrue(Files.exists(shop.resolve(".github/copilot-instructions.md")));
    }

    @Test
    void install_requiresPromptsAndAFolder() {
        assertThrows(IllegalArgumentException.class,
                () -> agentService.install(shop, AgentTarget.CURSOR, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> agentService.install(shop.resolve("missing"), AgentTarget.CURSOR, List.of(style)));
    }

    @Test
    void editingTheFileInTheProject_isDetectedAsDrift() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        Files.writeString(shop.resolve("CLAUDE.md"), "Someone edited this by hand.");

        assertEquals(SyncStatus.PROJECT_EDITED, agentService.getStatus(onlyInstall()));
    }

    @Test
    void changingAPromptInTheVault_isDetected() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        style.setContent("Use tabs.");
        promptService.updatePrompt(style);

        assertEquals(SyncStatus.VAULT_UPDATED, agentService.getStatus(onlyInstall()));
    }

    @Test
    void deletingTheFile_isDetected() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        Files.delete(shop.resolve("CLAUDE.md"));

        assertEquals(SyncStatus.MISSING, agentService.getStatus(onlyInstall()));
    }

    @Test
    void updateFile_bringsTheFileBackInSyncAndBacksUpManualEdits() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        Files.writeString(shop.resolve("CLAUDE.md"), "Manual notes");

        Path backup = agentService.updateFile(onlyInstall());

        assertNotNull(backup);
        assertEquals("Manual notes", Files.readString(backup));
        assertEquals(SyncStatus.IN_SYNC, agentService.getStatus(onlyInstall()));
    }

    @Test
    void install_overAnExistingFileKeepsABackup() throws Exception {
        Files.writeString(shop.resolve("AGENTS.md"), "Existing team rules");
        assertTrue(agentService.wouldReplaceUntrackedFile(shop, AgentTarget.CODEX));

        Path backup = agentService.install(shop, AgentTarget.CODEX, List.of(style));

        assertEquals("Existing team rules", Files.readString(backup));
        assertFalse(agentService.wouldReplaceUntrackedFile(shop, AgentTarget.CODEX));
    }

    @Test
    void installingAgain_updatesTheSameRecordWithoutABackup() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));

        Path backup = agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style, testing));

        assertNull(backup);
        assertEquals(List.of(style.getId(), testing.getId()), onlyInstall().getPromptIds());
    }

    @Test
    void stopSyncing_forgetsTheInstallButKeepsTheFile() throws Exception {
        agentService.install(shop, AgentTarget.CURSOR, List.of(style));

        agentService.stopSyncing(onlyInstall());

        assertTrue(agentService.getInstalls().isEmpty());
        assertTrue(Files.exists(shop.resolve(".cursorrules")));
    }

    @Test
    void deletedPrompts_areLeftOutOfTheNextUpdate() throws SQLException, IOException {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style, testing));
        promptService.deletePrompt(testing.getId());

        assertEquals(SyncStatus.VAULT_UPDATED, agentService.getStatus(onlyInstall()));
        agentService.updateFile(onlyInstall());
        assertFalse(Files.readString(shop.resolve("CLAUDE.md")).contains("## Testing"));
    }

    @Test
    void updateFile_refusesWhenEveryPromptWasDeleted() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        String written = Files.readString(shop.resolve("CLAUDE.md"));
        promptService.deletePrompt(style.getId());

        assertThrows(IllegalArgumentException.class, () -> agentService.updateFile(onlyInstall()));
        assertEquals(written, Files.readString(shop.resolve("CLAUDE.md")));
    }

    @Test
    void backups_neverOverwriteAnEarlierBackup() throws Exception {
        Files.writeString(shop.resolve("CLAUDE.md"), "Original team rules");
        Path first = agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        Files.writeString(shop.resolve("CLAUDE.md"), "Later manual edits");

        Path second = agentService.updateFile(onlyInstall());

        assertEquals("Original team rules", Files.readString(first));
        assertEquals("Later manual edits", Files.readString(second));
        assertEquals("CLAUDE.md.2.bak", second.getFileName().toString());
    }

    @Test
    void agentFile_inAnOlderEncodingCanStillBeChecked() throws Exception {
        agentService.install(shop, AgentTarget.CLAUDE_CODE, List.of(style));
        Files.write(shop.resolve("CLAUDE.md"), new byte[] {'c', 'a', 'f', (byte) 0xE9});   // "café" in Latin-1

        assertEquals(SyncStatus.PROJECT_EDITED, agentService.getStatus(onlyInstall()));
    }

    @Test
    void scanProject_leavesOutSecretFiles() throws IOException {
        for (String name : List.of(".env", ".env.local", "server.pem", "id_rsa")) {
            Files.writeString(project.resolve(name), "SECRET=1\n");
        }

        List<String> names = fileNames(contextService.scanProject(project).getRoot());

        assertEquals(List.of("src/Main.java", "src/Student.java", "README.md"), names);
    }

    @Test
    void scanProject_recognisesExportsWithWindowsLineEndings() throws IOException {
        String export = contextService.buildMarkdown(project, List.of(project.resolve("src/Main.java")), "Go").markdown();
        Files.writeString(project.resolve("demo-context.md"), export.replace("\n", "\r\n"));

        assertEquals(1, contextService.scanProject(project).getExports());
    }
}
