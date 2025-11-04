
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/**
 * BulkRenamer
 * -----------
 * Recursively renames all files and subfolders inside a given folder
 * (but not the folder itself) to a selected naming style:
 *  - PascalCase
 *  - camelCase
 *  - kebab-case
 *  - snake_case
 *
 * Usage (Java 17+):
 *   javac BulkRenamer.java
 *   java BulkRenamer
 *
 * Notes:
 *  - Uses only standard Java libraries.
 *  - All interaction via terminal (Scanner).
 *  - Depth-first traversal; children are processed before renaming a directory entry.
 *  - Per-directory, uses a safe two-phase rename to avoid collisions/cycles.
 */
public class BulkRenamer {

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

        System.out.println("=== Bulk Renamer ===");
        System.out.print("Enter folder path: ");
        String inputPath = sc.nextLine().trim();

        Path root = Paths.get(inputPath);
        if (!Files.exists(root)) {
            System.err.println("Error: Path does not exist.");
            return;
        }
        if (!Files.isDirectory(root)) {
            System.err.println("Error: Path is not a directory.");
            return;
        }

        NamingStyle style = promptStyle(sc);
        if (style == null) {
            System.err.println("Aborted: invalid selection.");
            return;
        }

        System.out.println("Selected style: " + style.displayName());
        System.out.println("Starting… (this will rename files and subfolders inside the folder you provided)");
        try {
            // Depth-first: process all descendants, but we won't rename the root itself.
            processDirectory(root, style, /*renameThisDir*/ false);
            System.out.println("Done.");
        } catch (IOException e) {
            System.err.println("I/O Error: " + e.getMessage());
        }
    }

    // Prompt user for naming style
    private static NamingStyle promptStyle(Scanner sc) {
        System.out.println();
        System.out.println("Choose naming style:");
        System.out.println("  1) PascalCase");
        System.out.println("  2) camelCase");
        System.out.println("  3) kebab-case");
        System.out.println("  4) snake_case");
        System.out.print("Enter 1-4: ");

        String s = sc.nextLine().trim();
        switch (s) {
            case "1": return NamingStyle.PASCAL;
            case "2": return NamingStyle.CAMEL;
            case "3": return NamingStyle.KEBAB;
            case "4": return NamingStyle.SNAKE;
            default:  return null;
        }
    }

    /**
     * Recursively process a directory:
     *  - Recurse into each child directory first.
     *  - Then perform safe, per-directory two-phase renames for all direct children.
     *  - The root directory passed in the very first call is not renamed.
     */
    private static void processDirectory(Path dir, NamingStyle style, boolean renameThisDir) throws IOException {
        // First, recurse into children that are directories
        List<Path> children = listImmediateChildren(dir);

        for (Path child : children) {
            if (Files.isDirectory(child)) {
                // Recurse; allow renaming of that directory later within its parent scope
                processDirectory(child, style, true);
            }
        }

        // Now, per-directory, compute and perform renames of direct children (files + directories)
        // We do NOT rename 'dir' itself here; that happens in its parent's pass.
        renameChildrenOfDirectory(dir, style);

        // Nothing else to do here. The 'dir' itself (if not the root) will be renamed by its parent call.
    }

    // Gather immediate children of a directory
    private static List<Path> listImmediateChildren(Path dir) throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) out.add(p);
        }
        // Sort for deterministic behavior: directories first, then files, then by name.
        out.sort((a, b) -> {
            try {
                boolean ad = Files.isDirectory(a);
                boolean bd = Files.isDirectory(b);
                if (ad != bd) return ad ? -1 : 1;
            } catch (Exception ignored) {}
            return a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString());
        });
        return out;
    }

    // Represents a planned rename within a single directory
    private static final class Plan {
        Path source;       // child path
        String finalName;  // desired final filename (no path)
        String tempName;   // optional temp name for cycle-breaking

        Plan(Path source, String finalName) {
            this.source = source;
            this.finalName = finalName;
        }
    }

    private static void renameChildrenOfDirectory(Path dir, NamingStyle style) throws IOException {
        List<Path> children = listImmediateChildren(dir);
        if (children.isEmpty()) return;

        // Existing names in this directory (lowercased for collision checks on case-insensitive FS)
        Set<String> occupiedNow = new HashSet<>();
        for (Path p : children) {
            occupiedNow.add(lower(Filename.of(p).name));
        }

        // Build final target names, ensuring uniqueness among *targets* (e.g., "a.txt" & "A.txt" on case-insensitive FS)
        Set<String> targetNamesLower = new HashSet<>();
        Map<Path, Plan> plans = new LinkedHashMap<>();

        for (Path child : children) {
            Filename fn = Filename.of(child);
            String baseTransformed = transformBaseName(fn.base, style);
            String finalName = rebuildName(baseTransformed, fn.extension, style);

            // Ensure the final target name is unique among already chosen targets
            String candidate = finalName;
            int counter = 1;
            while (targetNamesLower.contains(lower(candidate))) {
                candidate = addNumericSuffix(baseTransformed, fn.extension, style, counter++);
            }
            targetNamesLower.add(lower(candidate));
            plans.put(child, new Plan(child, candidate));
        }

        // Determine which moves are "unsafe" (target currently occupied by some other entry)
        // Safe move: final name equals current name OR final name not present in occupiedNow
        // Unsafe move: final name is present in occupiedNow AND not the same file
        List<Plan> unsafe = new ArrayList<>();
        List<Plan> safe   = new ArrayList<>();

        for (Plan plan : plans.values()) {
            String currentNameLower = lower(Filename.of(plan.source).name);
            String finalLower = lower(plan.finalName);
            boolean sameName = currentNameLower.equals(finalLower);
            boolean occupied = occupiedNow.contains(finalLower);

            if (sameName || !occupied) {
                safe.add(plan);
            } else {
                unsafe.add(plan);
            }
        }

        // Phase 1: move UNSAFE ones to unique temporary names to break cycles
        // Generate unique temp names that won't collide
        for (Plan plan : unsafe) {
            String tempName;
            int counter = 1;
            do {
                tempName = "__tmp__" + UUID.randomUUID().toString().replace("-", "") + "_" + counter++;
            } while (existsCaseInsensitive(dir, tempName));
            plan.tempName = tempName;
            move(dir.resolve(plan.source.getFileName()), dir.resolve(tempName));
            // Update occupied sets
            occupiedNow.remove(lower(Filename.of(plan.source).name));
            occupiedNow.add(lower(tempName));
        }

        // Phase 2: move SAFE ones directly to final targets
        for (Plan plan : safe) {
            Path src = plan.source;
            String finalName = plan.finalName;
            if (lower(Filename.of(src).name).equals(lower(finalName))) {
                // Name already matches (case-insensitive). If FS is case-sensitive and case differs, still move.
                if (!Filename.of(src).name.equals(plan.finalName)) {
                    move(dir.resolve(src.getFileName()), dir.resolve(finalName));
                }
            } else {
                move(dir.resolve(src.getFileName()), dir.resolve(finalName));
            }
        }

        // Phase 3: move UNSAFE temporaries to their final targets
        for (Plan plan : unsafe) {
            move(dir.resolve(plan.tempName), dir.resolve(plan.finalName));
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to);
            // Optional: on some file systems, ATOMIC_MOVE may be supported.
            // Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (FileAlreadyExistsException e) {
            throw new IOException("Target already exists: " + to);
        }
    }

    private static boolean existsCaseInsensitive(Path dir, String candidateName) throws IOException {
        // Quick path: if path exists exactly, we’re done.
        if (Files.exists(dir.resolve(candidateName))) return true;

        // Otherwise, scan directory and compare case-insensitively
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                if (lower(p.getFileName().toString()).equals(lower(candidateName))) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- Naming helpers ----

    private static String transformBaseName(String base, NamingStyle style) {
        List<String> words = splitWords(base);
        if (words.isEmpty()) return base; // fallback

        switch (style) {
            case PASCAL:
                return toPascal(words);
            case CAMEL:
                return toCamel(words);
            case KEBAB:
                return String.join("-", toLower(words));
            case SNAKE:
                return String.join("_", toLower(words));
            default:
                return base;
        }
    }

    private static String rebuildName(String transformedBase, String extension, NamingStyle style) {
        if (extension.isEmpty()) return transformedBase;
        return transformedBase + "." + extension; // preserve original extension casing
    }

    private static String addNumericSuffix(String baseTransformed, String ext, NamingStyle style, int n) {
        String suffix;
        switch (style) {
            case KEBAB: suffix = "-" + n; break;
            case SNAKE: suffix = "_" + n; break;
            default:    suffix = String.valueOf(n); break; // Pascal/camel: append bare number
        }
        return ext.isEmpty() ? (baseTransformed + suffix) : (baseTransformed + suffix + "." + ext);
    }

    private static List<String> splitWords(String name) {
        // Handle hidden files like ".gitignore": base would be "gitignore" already (handled in Filename.of)
        // Normalize separators to spaces
        String s = name;

        // Insert spaces between lower->UPPER and acronym->Title transitions
        s = s.replaceAll("([a-z\\d])([A-Z])", "$1 $2");
        s = s.replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2");

        // Replace any non-alphanumeric with spaces
        s = s.replaceAll("[^A-Za-z0-9]+", " ");

        String[] parts = s.trim().split("\\s+");
        List<String> words = new ArrayList<>();
        for (String p : parts) {
            if (!p.isEmpty()) words.add(p);
        }
        return words;
    }

    private static String toPascal(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            sb.append(capitalize(w.toLowerCase(Locale.ROOT)));
        }
        return sb.toString();
    }

    private static String toCamel(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            String w = words.get(i).toLowerCase(Locale.ROOT);
            if (i == 0) sb.append(w);
            else sb.append(capitalize(w));
        }
        return sb.toString();
    }

    private static List<String> toLower(List<String> words) {
        List<String> out = new ArrayList<>(words.size());
        for (String w : words) out.add(w.toLowerCase(Locale.ROOT));
        return out;
    }

    private static String capitalize(String w) {
        if (w.isEmpty()) return w;
        if (w.length() == 1) return w.toUpperCase(Locale.ROOT);
        return Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    private enum NamingStyle {
        PASCAL("PascalCase"),
        CAMEL("camelCase"),
        KEBAB("kebab-case"),
        SNAKE("snake_case");

        private final String display;

        NamingStyle(String display) { this.display = display; }
        public String displayName() { return display; }
    }

    // Simple helper to parse file name into base + extension and handle dotfiles gracefully
    private static final class Filename {
        final String name;      // full name (e.g., "photo.JPG", ".gitignore")
        final String base;      // without extension (e.g., "photo", ".gitignore" -> "gitignore")
        final String extension; // without dot (e.g., "JPG", ".gitignore" -> "")

        private Filename(String name, String base, String extension) {
            this.name = name;
            this.base = base;
            this.extension = extension;
        }

        static Filename of(Path p) {
            String name = p.getFileName().toString();

            // Handle names like ".gitignore" (leading dot, no extension)
            if (name.startsWith(".") && name.indexOf('.', 1) < 0) {
                return new Filename(name, name.substring(1), "");
            }

            int idx = name.lastIndexOf('.');
            if (idx <= 0 || idx == name.length() - 1) {
                return new Filename(name, name, "");
            } else {
                String base = name.substring(0, idx);
                String ext = name.substring(idx + 1);
                return new Filename(name, base, ext);
            }
        }
    }
}