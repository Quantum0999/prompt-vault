package com.promptvault.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Context Builder's logic: scans a project folder for text files, then packages the chosen
 * files and the instructions into one Markdown document for an AI coding assistant.
 */
public class ContextService {

    private static final String EXPORT_HEADING = "# Project Context";

    /** Files larger than this are left out because they would overwhelm an assistant's context. */
    public static final long MAX_FILE_SIZE = 512 * 1024;

    /** Stops scanning very large folders (such as a home directory) from freezing the app. */
    public static final int MAX_FILES = 5000;

    private static final Set<String> EXCLUDED_FOLDERS = Set.of(
            ".git", ".svn", ".hg", "target", "build", "out", "dist", "bin", "obj",
            "node_modules", ".idea", ".vscode", ".gradle", ".mvn", "__pycache__",
            ".venv", "venv", ".next", ".cache", "coverage");

    private static final Set<String> EXCLUDED_FILES = Set.of(".DS_Store", "Thumbs.db");

    /** Files that usually hold passwords, API keys or private keys are never included. */
    private static final Set<String> SECRET_FILES = Set.of(".env", "id_rsa", "id_dsa", "id_ecdsa", "id_ed25519");
    private static final Set<String> SECRET_EXTENSIONS = Set.of("pem", "pfx");

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "class", "jar", "war", "ear", "o", "obj", "so", "dll", "dylib", "exe", "bin", "dat",
            "png", "jpg", "jpeg", "gif", "bmp", "ico", "icns", "webp", "tiff", "psd",
            "mp3", "mp4", "wav", "mov", "avi", "mkv", "flac", "ogg",
            "zip", "tar", "gz", "tgz", "rar", "7z", "bz2", "xz",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "key", "pages", "numbers",
            "ttf", "otf", "woff", "woff2", "eot",
            "db", "sqlite", "sqlite3", "iml", "pyc", "pyo", "keystore", "jks", "p12");

    /** File extension -> language name for the Markdown code block, so the AI sees which language it is. */
    private static final Map<String, String> LANGUAGES = Map.ofEntries(
            Map.entry("java", "java"), Map.entry("kt", "kotlin"), Map.entry("py", "python"),
            Map.entry("js", "javascript"), Map.entry("jsx", "jsx"), Map.entry("ts", "typescript"),
            Map.entry("tsx", "tsx"), Map.entry("c", "c"), Map.entry("h", "c"), Map.entry("cpp", "cpp"),
            Map.entry("hpp", "cpp"), Map.entry("cs", "csharp"), Map.entry("go", "go"), Map.entry("rs", "rust"),
            Map.entry("rb", "ruby"), Map.entry("php", "php"), Map.entry("swift", "swift"),
            Map.entry("html", "html"), Map.entry("css", "css"), Map.entry("scss", "scss"),
            Map.entry("xml", "xml"), Map.entry("fxml", "xml"), Map.entry("json", "json"),
            Map.entry("yml", "yaml"), Map.entry("yaml", "yaml"), Map.entry("toml", "toml"),
            Map.entry("md", "markdown"), Map.entry("sql", "sql"), Map.entry("sh", "bash"),
            Map.entry("gradle", "groovy"), Map.entry("properties", "properties"));

    /** A file or folder found while scanning. Folders have children; files have a size. */
    public record FileNode(Path path, boolean directory, long size, List<FileNode> children) {
        public String name() {
            return path.getFileName() == null ? path.toString() : path.getFileName().toString();
        }
    }

    /** The scanned tree, plus counts of what was left out so the screen can explain it. */
    public static class ScanResult {
        private FileNode root;
        private int textFiles;
        private int largeFiles;
        private int binaryFiles;
        private int exports;
        private int unreadableFolders;
        private boolean truncated;

        public FileNode getRoot() { return root; }
        public int getTextFiles() { return textFiles; }
        public int getLargeFiles() { return largeFiles; }
        public int getBinaryFiles() { return binaryFiles; }
        public int getExports() { return exports; }
        public int getUnreadableFolders() { return unreadableFolders; }
        public boolean isTruncated() { return truncated; }
    }

    /** The generated document, how many files made it in, and the files that had to be skipped. */
    public record BuildResult(String markdown, int includedFiles, List<String> skippedFiles) {
    }

    /** Checks that the path is an existing, readable folder and returns it in absolute form. */
    public Path validateProjectFolder(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Choose a project folder first.");
        }
        Path folder;
        try {
            folder = Path.of(text.trim()).toAbsolutePath().normalize();
        } catch (Exception e) {
            throw new IllegalArgumentException("That is not a valid path.");
        }
        if (!Files.exists(folder)) {
            throw new IllegalArgumentException("The folder does not exist: " + folder);
        }
        if (!Files.isDirectory(folder)) {
            throw new IllegalArgumentException("That path is a file, not a folder.");
        }
        if (!Files.isReadable(folder)) {
            throw new IllegalArgumentException("Prompt Vault does not have permission to read that folder.");
        }
        return folder;
    }

    // ----- Scanning -------------------------------------------------------------------------

    /** Walks the project folder, skipping excluded folders, binary files, large files and earlier exports. */
    public ScanResult scanProject(Path root) {
        ScanResult result = new ScanResult();
        result.root = scanFolder(root, result);
        if (result.root == null) {
            result.root = new FileNode(root, true, 0, new ArrayList<>());
        }
        return result;
    }

    /** Scans one folder and, recursively, the folders inside it. Folders without any text file are dropped. */
    private FileNode scanFolder(Path folder, ScanResult result) {
        List<Path> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            for (Path entry : stream) {
                entries.add(entry);
            }
        } catch (IOException | SecurityException e) {
            result.unreadableFolders++;
            return null;
        }
        // Folders first, then files, each in alphabetical order.
        entries.sort(Comparator.comparing((Path p) -> !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS))
                .thenComparing(p -> p.getFileName().toString().toLowerCase()));

        List<FileNode> children = new ArrayList<>();
        for (Path entry : entries) {
            if (result.textFiles >= MAX_FILES) {
                result.truncated = true;
                break;
            }
            String name = entry.getFileName().toString();
            if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                FileNode child = EXCLUDED_FOLDERS.contains(name) ? null : scanFolder(entry, result);
                if (child != null && !child.children().isEmpty()) {
                    children.add(child);
                }
            } else if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS) && !EXCLUDED_FILES.contains(name)
                    && !isSecretFile(entry)) {
                FileNode file = scanFile(entry, result);
                if (file != null) {
                    children.add(file);
                }
            }
        }
        return new FileNode(folder, true, 0, children);
    }

    /** Returns the file, or null (and counts the reason) if it should be left out. */
    private FileNode scanFile(Path file, ScanResult result) {
        long size;
        try {
            size = Files.size(file);
        } catch (IOException e) {
            result.unreadableFolders++;
            return null;
        }
        if (isBinaryFile(file)) {
            result.binaryFiles++;
        } else if (size > MAX_FILE_SIZE) {
            result.largeFiles++;
        } else if (isPreviousExport(file)) {
            result.exports++;
        } else {
            result.textFiles++;
            return new FileNode(file, false, size, List.of());
        }
        return null;
    }

    /** .env, .env.local, .env.production, SSH private keys and certificate key files. */
    private boolean isSecretFile(Path file) {
        String name = file.getFileName().toString();
        return SECRET_FILES.contains(name) || name.startsWith(".env.") || SECRET_EXTENSIONS.contains(extensionOf(file));
    }

    /** A file is binary if its extension says so, or if its first bytes contain a zero byte. */
    private boolean isBinaryFile(Path file) {
        if (BINARY_EXTENSIONS.contains(extensionOf(file))) {
            return true;
        }
        try (InputStream input = Files.newInputStream(file)) {
            for (byte b : input.readNBytes(8000)) {
                if (b == 0) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            return false;   // Unreadable files are reported later, when the document is built.
        }
    }

    /**
     * True for a Markdown file that Prompt Vault exported earlier. Exports are often saved inside the
     * project, and including one in the next export would copy every file a second time.
     */
    private boolean isPreviousExport(Path file) {
        if (!extensionOf(file).equals("md")) {
            return false;
        }
        try (InputStream input = Files.newInputStream(file)) {
            String start = new String(input.readNBytes(40), StandardCharsets.UTF_8);
            return start.replace("\r\n", "\n").startsWith(EXPORT_HEADING + "\n\n> Project:");
        } catch (IOException e) {
            return false;
        }
    }

    // ----- Building the document ------------------------------------------------------------

    /**
     * Combines the instructions and the contents of the selected files into one Markdown document.
     * Files that cannot be read are skipped and listed in the result instead of stopping the export.
     */
    public BuildResult buildMarkdown(Path projectRoot, List<Path> files, String instructions) {
        StringBuilder fileSection = new StringBuilder();
        List<String> skipped = new ArrayList<>();
        int included = 0;

        for (Path file : files) {
            String relativePath = relativePath(projectRoot, file);
            try {
                if (Files.size(file) > MAX_FILE_SIZE) {
                    skipped.add(relativePath + " (larger than 512 KB)");
                    continue;
                }
                String content = readText(file);
                String fence = fenceFor(content);
                fileSection.append("### File: ").append(relativePath).append("\n\n")
                        .append(fence).append(LANGUAGES.getOrDefault(extensionOf(file), "")).append('\n')
                        .append(content).append(content.endsWith("\n") ? "" : "\n")
                        .append(fence).append("\n\n");
                included++;
            } catch (IOException | SecurityException e) {
                skipped.add(relativePath + " (could not be read)");
            }
        }

        String projectName = projectRoot.getFileName() == null ? projectRoot.toString() : projectRoot.getFileName().toString();
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"));
        String text = instructions == null || instructions.isBlank() ? "_No instructions provided._" : instructions.strip();
        String markdown = EXPORT_HEADING + "\n\n"
                + "> Project: `" + projectName + "` · " + included + (included == 1 ? " file" : " files")
                + " · Generated " + date + "\n\n"
                + "## Instructions\n\n" + text + "\n\n"
                + "## Project Files\n\n"
                + (included == 0 ? "_No files selected._\n" : fileSection.toString().stripTrailing() + "\n");
        return new BuildResult(markdown, included, skipped);
    }

    /** Rough estimate used by most tools: about four characters per token, rounded up. */
    public int estimateTokens(String text) {
        return text == null ? 0 : (text.length() + 3) / 4;
    }

    public void exportMarkdown(Path target, String markdown) throws IOException {
        Files.writeString(target, markdown, StandardCharsets.UTF_8);
    }

    /** The file's path inside the project, always with forward slashes, for example "src/Main.java". */
    public String relativePath(Path root, Path file) {
        try {
            return root.relativize(file).toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return file.getFileName().toString();
        }
    }

    /** Reads UTF-8 text, falling back to Latin-1 for older files with other encodings. Also used for agent files. */
    static String readText(Path file) throws IOException {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            return Files.readString(file, StandardCharsets.ISO_8859_1);
        }
    }

    /** Uses a longer code fence if the file itself contains ``` so the Markdown stays valid. */
    private String fenceFor(String content) {
        int longestRun = 0;
        int currentRun = 0;
        for (char c : content.toCharArray()) {
            currentRun = c == '`' ? currentRun + 1 : 0;
            longestRun = Math.max(longestRun, currentRun);
        }
        return "`".repeat(Math.max(3, longestRun + 1));
    }

    private String extensionOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }
}
