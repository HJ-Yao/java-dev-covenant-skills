import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import javax.lang.model.element.Modifier;
import javax.tools.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** Read-only VER-003 evidence from source declarations and optional Maven reports. Requires JDK 17+. */
public final class CheckTests {
    private static final String USAGE =
        "java -Dfile.encoding=UTF-8 CheckTests.java ROOT [--reports] [--limit N] [--offset N]";
    private static final Set<String> TEST_MARKERS = Set.of(
        "Test", "RepeatedTest", "ParameterizedTest", "TestFactory", "TestTemplate", "Testable");
    private record Source(Path file, Path module, String pkg, String name, long line) {
        String qualified() { return pkg.isEmpty() ? name : pkg + "." + name; }
    }
    private record Test(Source source, Set<String> methods, Set<String> imports, Set<String> constructed) {}
    private record Key(Path module, String type) {}
    private static class Totals {
        int passed, failed, errors, skipped, unverified, missingClasses, missingMethods, stale;
        @Override public String toString() {
            return "passed=" + passed + " failed=" + failed + " errors=" + errors + " skipped=" + skipped
                + " unverified=" + unverified + " missingClasses=" + missingClasses
                + " missingMethods=" + missingMethods + " staleReports=" + stale;
        }
    }

    private final Map<String, List<Source>> production = new HashMap<>();
    private final Map<Path, List<Source>> applications = new HashMap<>();
    private final Map<Key, Test> tests = new LinkedHashMap<>();
    private final Map<Key, Set<String>> reported = new HashMap<>();
    private final Map<Path, Long> changed = new HashMap<>();
    private final List<Path> sources = new ArrayList<>();
    private final List<Path> reports = new ArrayList<>();
    private final Totals unit = new Totals();
    private final Totals integration = new Totals();
    private Path root;
    private boolean checkReports;
    private int limit = 20;
    private int offset;
    private int violations;
    private int reviews;
    private int matched;

    public static void main(String[] args) {
        try {
            if (args.length == 1 && args[0].equals("--help")) {
                System.out.println(USAGE + "\nRead-only. Report freshness uses file times. "
                    + "Exit 0 clean, 1 violations, 2 input/error, 3 review required.");
                return;
            }
            System.exit(new CheckTests().run(args));
        } catch (Exception error) {
            System.err.println("ERROR\t" + error.getMessage() + "\n" + USAGE);
            System.exit(2);
        }
    }

    private int run(String[] args) throws Exception {
        if (args.length == 0 || args[0].isBlank()) throw new IllegalArgumentException("Missing project root");
        root = Path.of(args[0]).toRealPath();
        if (!Files.isDirectory(root)) throw new IllegalArgumentException("Expected a directory");
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--reports" -> checkReports = true;
                case "--limit" -> limit = Integer.parseInt(args[++i]);
                case "--offset" -> offset = Integer.parseInt(args[++i]);
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        if (offset < 0 || limit < 1) throw new IllegalArgumentException("Invalid pagination");
        Set<String> excluded = Set.of(".git", ".gradle", ".idea", ".svn", "build", "out", "node_modules");
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (dir.equals(root)) return FileVisitResult.CONTINUE;
                Path module = moduleOf(dir);
                if (module != null) {
                    Path relative = module.relativize(dir);
                    if (relative.startsWith("src/main") || relative.startsWith("src/test")) return FileVisitResult.CONTINUE;
                }
                if (excluded.contains(dir.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                if (dir.endsWith("target") && !checkReports) return FileVisitResult.SKIP_SUBTREE;
                if (dir.getParent().endsWith("target") && !dir.endsWith("surefire-reports")
                    && !dir.endsWith("failsafe-reports")) return FileVisitResult.SKIP_SUBTREE;
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (attrs.isRegularFile()) index(file);
                return FileVisitResult.CONTINUE;
            }
        });
        Collections.sort(sources);
        Collections.sort(reports);
        if (sources.isEmpty()) throw new IllegalArgumentException("No Java sources found under src");
        parseSources();
        for (Test test : tests.values()) compare(test);
        if (tests.isEmpty()) issue(false, root, 1, "No test types identified");
        if (checkReports) {
            for (Path report : reports) readReport(report);
            checkCoverage();
            System.out.println("SUREFIRE\t" + unit);
            System.out.println("FAILSAFE\t" + integration);
        }
        long next = (long) offset + limit;
        if (next < violations + reviews) System.out.println("NEXT\t--offset " + next + " --limit " + limit);
        System.out.printf("SUMMARY files=%d violations=%d review=%d tests=%d matched=%d reports=%s%n",
            sources.size(), violations, reviews, tests.size(), matched, checkReports ? reports.size() : "off");
        return violations > 0 ? 1 : reviews > 0 ? 3 : 0;
    }

    private void issue(boolean violation, Path file, long line, String reason) {
        int index = reviews + violations;
        if (violation) violations++;
        else reviews++;
        if (index >= offset && index - offset < limit) {
            String path = file.equals(root) ? "." : root.relativize(file).toString().replace('\\', '/');
            System.out.printf("%s\tVER-003\t%s:%d\t%s%n", violation ? "VIOLATION" : "REVIEW",
                path.replaceAll("\\p{Cntrl}", "?"), line, reason.replaceAll("\\p{Cntrl}", " "));
        }
    }

    private void index(Path file) throws IOException {
        String filename = file.getFileName().toString();
        Path parent = file.getParent();
        if (checkReports && filename.startsWith("TEST-") && filename.endsWith(".xml")
            && (parent.endsWith("target/surefire-reports") || parent.endsWith("target/failsafe-reports"))) {
            reports.add(file);
            return;
        }
        if (filename.equals("pom.xml")) changed.merge(parent, Files.getLastModifiedTime(file).toMillis(), Math::max);
        Path module = moduleOf(file);
        if (module == null) return;
        Path relative = module.relativize(file);
        if (checkReports) changed.merge(module, Files.getLastModifiedTime(file).toMillis(), Math::max);
        if (filename.endsWith(".java")) sources.add(file);
        else if (relative.startsWith("src/test/java")) issue(true, file, 1, "Test resource belongs in src/test/resources");
    }

    private Path moduleOf(Path file) {
        Path relative = root.relativize(file);
        for (int index = 0; index < relative.getNameCount() - 1; index++) {
            if (relative.getName(index).toString().equals("src")) {
                return index == 0 ? root : root.resolve(relative.subpath(0, index));
            }
        }
        return null;
    }

    // Parse only. No symbol resolution, annotation processing, project build or class loading.
    private void parseSources() throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("A full JDK is required");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (var manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"), null,
                manager.getJavaFileObjectsFromPaths(sources));
            SourcePositions positions = Trees.instance(task).getSourcePositions();
            for (CompilationUnitTree unit : task.parse()) {
                Path file = Path.of(unit.getSourceFile().toUri());
                Path module = moduleOf(file);
                Path relative = module.relativize(file);
                boolean main = relative.startsWith("src/main/java");
                boolean test = relative.startsWith("src/test/java");
                String pkg = Objects.toString(unit.getPackageName(), "");
                if (main || test) {
                    Path expected = Path.of(main ? "src/main/java" : "src/test/java").resolve(pkg.replace('.', '/'));
                    if (!expected.toString().equals(relative.getParent().toString())) {
                        issue(true, file, 1, "Package declaration requires directory " + expected);
                    }
                }
                Set<String> imports = new HashSet<>();
                unit.getImports().forEach(i -> imports.add(i.getQualifiedIdentifier().toString()));
                for (Tree declaration : unit.getTypeDecls()) {
                    if (!(declaration instanceof ClassTree type)) continue;
                    long line = unit.getLineMap().getLineNumber(positions.getStartPosition(unit, type));
                    Source source = new Source(file, module, pkg, type.getSimpleName().toString(), line);
                    classify(source, type, main, test, imports);
                }
            }
        }
        for (var diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                throw new IllegalArgumentException(diagnostic.toString());
            }
        }
    }

    private boolean annotated(ModifiersTree modifiers, Set<String> names) {
        return modifiers.getAnnotations().stream().anyMatch(annotation -> {
            String type = annotation.getAnnotationType().toString();
            return names.contains(type.substring(type.lastIndexOf('.') + 1));
        });
    }

    private void classify(Source source, ClassTree type, boolean main, boolean test, Set<String> imports) {
        Set<String> methods = new LinkedHashSet<>();
        for (Tree member : type.getMembers()) {
            if (member instanceof MethodTree method && annotated(method.getModifiers(), TEST_MARKERS)) {
                methods.add(method.getName().toString());
            }
        }
        String name = source.name();
        boolean named = name.endsWith("Test") || name.endsWith("IT");
        boolean testType = !methods.isEmpty() || test && (named || annotated(type.getModifiers(), TEST_MARKERS));
        if (main && !testType) {
            production.computeIfAbsent(name, ignored -> new ArrayList<>()).add(source);
            if (annotated(type.getModifiers(), Set.of("SpringBootApplication"))) {
                applications.computeIfAbsent(source.module(), ignored -> new ArrayList<>()).add(source);
            }
        }
        if (!testType) {
            if (!main && !test) issue(false, source.file(), source.line(), "Unrecognized Java source root");
            return;
        }
        if (!test) issue(true, source.file(), source.line(), "Test outside src/test/java");
        if (type.getModifiers().getFlags().contains(Modifier.ABSTRACT) || type.getKind() == Tree.Kind.INTERFACE) return;
        if (!named) issue(true, source.file(), source.line(), name + " must end in Test or IT");
        if (name.endsWith("Test") && annotated(type.getModifiers(), Set.of("SpringBootTest"))) {
            issue(true, source.file(), source.line(), "Spring context test must use IT");
        }
        if (type.getMembers().stream().anyMatch(m -> m instanceof ClassTree nested
            && annotated(nested.getModifiers(), Set.of("Nested")))) {
            issue(false, source.file(), source.line(), "Verify nested classes and their case reports separately");
        }
        if (!source.file().getFileName().toString().equals(name + ".java")) {
            issue(false, source.file(), source.line(), "Check test discovery for secondary type " + name);
        }
        // Referenced classes refine the review evidence. A fixture is not necessarily the tested object.
        Set<String> constructed = new TreeSet<>();
        new TreeScanner<Void, Void>() {
            @Override public Void visitNewClass(NewClassTree node, Void unused) {
                String typeName = node.getIdentifier().toString().split("<", 2)[0];
                constructed.add(typeName.substring(typeName.lastIndexOf('.')+1));
                return super.visitNewClass(node, unused);
            }
        }.scan(type,null);
        if (tests.putIfAbsent(new Key(source.module(), source.qualified()), new Test(source, methods, imports, constructed)) != null) {
            issue(true, source.file(), source.line(), "Duplicate test type " + source.qualified());
        }
    }

    private void compare(Test test) {
        Source source = test.source();
        String target = source.name().replaceFirst("(Test|IT)$", "");
        List<Source> candidates = production.getOrDefault(target, List.of());
        if (source.name().equals("ApplicationIT") && applications.containsKey(source.module())) {
            candidates = applications.get(source.module());
        }
        if (candidates.size() > 1) {
            var same = candidates.stream().filter(c -> c.module().equals(source.module()) && c.pkg().equals(source.pkg())).toList();
            if (same.size()==1 && candidates.stream().noneMatch(c -> test.imports().contains(c.qualified()))) candidates=same;
        }
        if (candidates.size() > 1) {
            var imported = candidates.stream().filter(c -> test.imports().contains(c.qualified())).toList();
            candidates = imported.isEmpty() ? candidates.stream().filter(c -> source.pkg().equals(c.pkg())).toList() : imported;
        }
        if (candidates.size() != 1) {
            var local = test.constructed().stream().flatMap(n -> production.getOrDefault(n,List.of()).stream())
                    .filter(c -> c.module().equals(source.module()) && (c.pkg().equals(source.pkg()) ||
                            test.imports().contains(c.qualified()) || test.imports().contains(c.pkg()+".*")))
                    .map(Source::qualified).sorted().limit(3).toList();
            issue(false, source.file(), source.line(), "Confirm component and package for " + source.qualified()
                    + (local.isEmpty() ? "" : "; constructs " + local));
            return;
        }
        Source owner = candidates.get(0);
        matched++;
        if (!owner.module().equals(source.module()) || !owner.pkg().equals(source.pkg())) {
            issue(true, source.file(), source.line(), source.qualified() + " must match " + owner.qualified()
                + " in " + root.relativize(owner.file()));
        }
    }

    private void readReport(Path file) throws Exception {
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        Element suite;
        try (var stream = Files.newInputStream(file)) {
            suite = factory.newDocumentBuilder().parse(stream).getDocumentElement();
        }
        if (!suite.getTagName().equals("testsuite")) throw new IllegalArgumentException("Unexpected report " + file);
        Path module = file.getParent().getParent().getParent();
        boolean isIT = file.getParent().endsWith("failsafe-reports");
        Totals totals = isIT ? integration : unit;
        long timestamp = Files.getLastModifiedTime(file).toMillis();
        if (timestamp < Math.max(changed.getOrDefault(root, 0L), changed.getOrDefault(module, 0L))) {
            totals.stale++;
            issue(false, file, 1, "Report older than module inputs or root build; excluded");
            return;
        }
        var cases = suite.getElementsByTagName("testcase");
        if (cases.getLength() == 0) issue(false, file, 1, "No test cases");
        int skipped = 0, failed = 0, errors = 0;
        for (int i = 0; i < cases.getLength(); i++) {
            Element entry = (Element) cases.item(i);
            String className = entry.getAttribute("classname").split("\\$", 2)[0];
            String method = entry.getAttribute("name");
            String methodName = method.split("[\\[(]", 2)[0];
            String detail = className + "#" + method;
            Key key = new Key(module, className);
            boolean known = tests.containsKey(key);
            boolean runner = className.endsWith(isIT ? "IT" : "Test");
            if (!known) issue(false, file, 1, "No source in module for " + detail);
            else if (!runner) issue(true, file, 1, "Wrong runner for " + detail);
            if (entry.getElementsByTagName("failure").getLength() > 0) {
                failed++;
                issue(true, file, 1, "Failed " + detail);
            } else if (entry.getElementsByTagName("error").getLength() > 0) {
                errors++;
                issue(true, file, 1, "Error " + detail);
            } else if (entry.getElementsByTagName("skipped").getLength() > 0
                || Set.of("skipped", "notrun", "disabled").contains(entry.getAttribute("status"))) {
                skipped++;
                issue(false, file, 1, "Skipped " + detail);
            } else if (known && runner && tests.get(key).methods().contains(methodName)) {
                totals.passed++;
            } else {
                totals.unverified++;
                if (known && runner) issue(false, file, 1, "Verify unmatched report case " + detail);
            }
            if (known && runner) {
                reported.computeIfAbsent(key, ignored -> new HashSet<>()).add(methodName);
            }
        }
        totals.skipped += skipped;
        totals.failed += failed;
        totals.errors += errors;
        Map.of("tests", cases.getLength(), "failures", failed, "errors", errors, "skipped", skipped)
            .forEach((metric, count) -> {
                if (suite.hasAttribute(metric) && Integer.parseInt(suite.getAttribute(metric)) != count) {
                    issue(false, file, 1, "Inconsistent report count for " + metric);
                }
            });
    }

    private void checkCoverage() {
        tests.forEach((key, test) -> {
            Source source = test.source();
            Totals totals = source.name().endsWith("IT") ? integration : unit;
            Set<String> methods = reported.get(key);
            if (methods == null) {
                totals.missingClasses++;
                issue(false, source.file(), source.line(), "No current report for " + source.qualified()
                    + "; verify discovery and intentional exclusions");
            } else if (test.methods().isEmpty()) {
                issue(false, source.file(), source.line(), "Verify inherited, nested or custom test methods");
            } else {
                for (String method : test.methods()) {
                    if (!methods.contains(method)) {
                        totals.missingMethods++;
                        issue(false, source.file(), source.line(), "No matching case for " + source.qualified()
                            + "#" + method + "; verify case names and exclusions");
                    }
                }
            }
        });
    }
}
