import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;

/** Maintainer tool. Each skill must work when installed by itself. */
public final class SyncScripts {
    public static void main(String[] args) throws IOException {
        if (args.length != 1 || !(args[0].equals("--check") || args[0].equals("--sync"))) {
            System.err.println("Use --check to verify or --sync to update the distributed planners");
            System.exit(2);
        }
        Path dir = Path.of(System.getProperty("jdk.launcher.sourcefile")).toRealPath().getParent();
        var shared = java.util.List.of(dir.resolve("Rules.java"), dir.resolve("routes.properties"));
        int total = 0, changed = 0;
        try (var skills = Files.list(dir.getParent().resolve("skills"))) {
            for (var skill : skills.sorted().toList()) {
                if (!Files.isDirectory(skill, LinkOption.NOFOLLOW_LINKS)
                        || !Files.isRegularFile(skill.resolve("SKILL.md"))) continue;
                total++;
                Path scripts = skill.resolve("scripts");
                for (Path source : shared) {
                    byte[] expected = Files.readAllBytes(source);
                    Path copy = scripts.resolve(source.getFileName());
                    if (Files.isSymbolicLink(scripts) || Files.isSymbolicLink(copy))
                        throw new IOException("Cannot sync symlink: " + copy);
                    if (Files.exists(copy) && Arrays.equals(expected, Files.readAllBytes(copy))) continue;
                    changed++;
                    System.out.println(skill.getFileName() + "/" + source.getFileName());
                    if (args[0].equals("--sync")) {
                        Files.createDirectories(scripts);
                        Files.write(copy, expected);
                    }
                }
            }
        }
        System.out.printf("skills=%d %s=%d%n", total, args[0].equals("--check") ? "stale" : "updated", changed);
        if (total == 0 || (changed > 0 && args[0].equals("--check"))) System.exit(1);
    }
}
