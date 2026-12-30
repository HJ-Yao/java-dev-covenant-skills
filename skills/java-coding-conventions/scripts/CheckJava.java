import com.sun.source.doctree.*;
import com.sun.source.tree.*;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.format.*;
import java.util.*;
import javax.lang.model.element.*;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.ElementFilter;
import javax.tools.*;

/** Source checks plus optional compiler resolution. No project build or annotation processing. */
public final class CheckJava {
    private final Properties rules = new Properties();
    private final int vertical, width, indent, limit, offset;
    private final DateTimeFormatter date;
    private int violations, reviews;
    private final Set<String> inherited = new HashSet<>();

    public static void main(String[] args) {
        String usage = "java -Dfile.encoding=UTF-8 CheckJava.java <directory|file.java> [--classpath PATH] [--limit 20] [--offset 0]";
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println(usage);
            return;
        }
        try {
            String classpath = null;
            if (args.length % 2 != 1) throw new IllegalArgumentException(usage);
            int limit = 20, offset = 0;
            for (int i = 1; i < args.length; i += 2) {
                switch (args[i]) {
                    case "--classpath" -> classpath = args[i + 1];
                    case "--limit" -> limit = Integer.parseInt(args[i + 1]);
                    case "--offset" -> offset = Integer.parseInt(args[i + 1]);
                    default -> throw new IllegalArgumentException(usage);
                }
            }
            if (limit <= 0 || offset < 0 || args[0].isBlank()) throw new IllegalArgumentException(usage);
            System.exit(new CheckJava(limit, offset).run(Path.of(args[0]).toRealPath(), classpath));
        } catch (Exception e) {
            System.err.println("ERROR\t" + e);
            System.exit(2);
        }
    }

    private CheckJava(int limit, int offset) throws IOException {
        this.limit = limit;
        this.offset = offset;
        Path script = Path.of(System.getProperty("jdk.launcher.sourcefile")).toRealPath();
        try (var reader = Files.newBufferedReader(script.resolveSibling("java-checks.properties"))) {
            rules.load(reader);
        }
        vertical = positive("parameters.vertical");
        width = positive("line.width");
        indent = positive("indent.spaces");
        date = new DateTimeFormatterBuilder().appendPattern(rule("date.pattern"))
                .parseDefaulting(java.time.temporal.ChronoField.ERA, 1).toFormatter(Locale.ROOT)
                .withResolverStyle(ResolverStyle.STRICT);
    }

    private String rule(String key) {
        String value = rules.getProperty(key, "").strip();
        if (value.isEmpty()) throw new IllegalArgumentException("Missing rule: " + key);
        return value;
    }

    private int positive(String key) {
        int value = Integer.parseInt(rule(key));
        if (value < 1) throw new IllegalArgumentException("Invalid rule: " + key);
        return value;
    }

    private int run(Path input, String classpath) throws IOException {
        var files = new ArrayList<Path>();
        var ignored = Set.of(rule("ignore.directories").split(","));
        List<String> roots = Arrays.asList((rule("source.roots") + "," + rule("test.roots")).split(","));
        Files.walkFileTree(input, new SimpleFileVisitor<Path>() {
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                String path = "/" + dir.toString().replace('\\', '/') + "/";
                if (roots.stream().anyMatch(root -> path.contains("/" + root + "/"))) return FileVisitResult.CONTINUE;
                if (!dir.equals(input) && (ignored.contains(dir.getFileName().toString())
                        || dir.endsWith("scripts") && Files.isRegularFile(dir.resolveSibling("SKILL.md"))))
                    return FileVisitResult.SKIP_SUBTREE;
                return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile() && file.toString().endsWith(".java")) files.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        if (files.isEmpty()) throw new IllegalArgumentException("No Java sources: " + input);
        Collections.sort(files);
        Path base = Files.isDirectory(input) ? input : input.getParent();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (var manager = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8)) {
            if (classpath != null) resolve(compiler, manager, files, base, classpath);
            for (Path file : files) {
                String path = base.relativize(file).toString().replace('\\', '/');
                var errors = new DiagnosticCollector<JavaFileObject>();
                JavacTask task = (JavacTask) compiler.getTask(null, manager, errors,
                        List.of("-proc:none"), null, manager.getJavaFileObjects(file));
                CompilationUnitTree unit = task.parse().iterator().next();
                var error = errors.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).findFirst();
                if (error.isPresent()) {
                    report(true, "PARSE", path, error.get().getLineNumber(), "Skipped file: " + error.get().getCode());
                    continue;
                }
                new Source(unit, DocTrees.instance(task), path).inspect(file.getParent());
            }
        }
        int total = violations + reviews;
        System.out.printf("SUMMARY files=%d violations=%d review=%d offset=%d limit=%d%n",
                files.size(), violations, reviews, offset, limit);
        if (total - offset > limit) System.out.printf("NEXT --offset %d --limit %d%n", offset + limit, limit);
        return violations > 0 ? 1 : reviews > 0 ? 3 : 0;
    }

    /** Only trust javac's actual override relation, never a name match or an inferred classpath. */
    private void resolve(JavaCompiler compiler, StandardJavaFileManager manager, List<Path> files,
                         Path base, String classpath) throws IOException {
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var task = (JavacTask) compiler.getTask(null, manager, diagnostics,
                List.of("-proc:none", "-classpath", classpath, "-implicit:none"), null, manager.getJavaFileObjectsFromPaths(files));
        var units = task.parse();
        var trees = DocTrees.instance(task);
        task.analyze();
        var errors = diagnostics.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).toList();
        if (!errors.isEmpty()) {
            report(true, "CODE-004", ".", 1, "Symbol resolution incomplete: " + errors.size() +
                    " diagnostics, first " + errors.get(0).getCode() + ". Verify overrides manually");
            return;
        }
        var elements = task.getElements();
        for (var unit : units) {
            String path = base.relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\','/');
            new TreePathScanner<Void,Void>() {
                @Override public Void visitMethod(MethodTree declaration, Void unused) {
                    long pos = trees.getSourcePositions().getStartPosition(unit, declaration);
                    if (pos < 0 || declaration.getReturnType() == null ||
                            trees.getSourcePositions().getEndPosition(unit, declaration) < 0 ||
                            !(trees.getElement(getCurrentPath()) instanceof ExecutableElement method) ||
                            !(method.getEnclosingElement() instanceof TypeElement owner)) return super.visitMethod(declaration, unused);
                    var parents = new ArrayDeque<javax.lang.model.type.TypeMirror>(task.getTypes().directSupertypes(owner.asType()));
                    Set<Element> visited = new HashSet<>();
                    List<ExecutableElement> overridden = new ArrayList<>();
                    while (!parents.isEmpty()) {
                        var parent = parents.remove();
                        if (!(task.getTypes().asElement(parent) instanceof TypeElement type) || !visited.add(type)) continue;
                        parents.addAll(task.getTypes().directSupertypes(parent));
                        for (var candidate : ElementFilter.methodsIn(type.getEnclosedElements())) {
                            if (elements.overrides(method,candidate,owner)) overridden.add(candidate);
                        }
                    }
                    if (overridden.isEmpty()) return super.visitMethod(declaration,unused);
                    if (method.getAnnotation(Override.class) == null)
                        report(false,"CODE-004",path,unit.getLineMap().getLineNumber(pos),"Missing @Override: " + method.getSimpleName());
                    if (overridden.size()==1 && complete(overridden.get(0), trees.getDocCommentTree(overridden.get(0))))
                        inherited.add(path+":"+pos);
                    return super.visitMethod(declaration, unused);
                }
            }.scan(unit,null);
        }
    }

    private static boolean complete(ExecutableElement method, DocCommentTree doc) {
        if (doc==null || doc.getFullBody().isEmpty() || doc.toString().contains("{@inheritDoc")) return false;
        Set<String> names = new HashSet<>();
        method.getTypeParameters().forEach(t -> names.add("<" + t.getSimpleName() + ">"));
        method.getParameters().forEach(p -> names.add(p.getSimpleName().toString()));
        Set<String> thrown = new HashSet<>();
        method.getThrownTypes().forEach(t -> thrown.add(simple(t.toString())));
        boolean returns = method.getReturnType().getKind()==TypeKind.VOID;
        for (DocTree tag : doc.getBlockTags()) {
            if (tag instanceof ParamTree p && !p.getDescription().isEmpty())
                names.remove(p.isTypeParameter() ? "<"+p.getName()+">" : p.getName().toString());
            if (tag instanceof ThrowsTree t && !t.getDescription().isEmpty()) thrown.remove(simple(t.getExceptionName().getSignature()));
            if (tag instanceof com.sun.source.doctree.ReturnTree r && !r.getDescription().isEmpty()) returns=true;
        }
        return names.isEmpty() && thrown.isEmpty() && returns;
    }

    private static String simple(String name) { return name.substring(name.lastIndexOf('.')+1); }

    private void report(boolean review, String id, String path, long line, String reason) {
        int index = violations + reviews - offset;
        if (review) reviews++; else violations++;
        if (index >= 0 && index < limit)
            System.out.printf("%s\t%s\t%s:%d\t%s%n", review ? "REVIEW" : "VIOLATION", id,
                    path.replaceAll("[\\t\\r\\n]", "?"), Math.max(1, line), reason);
    }

    private final class Source extends TreePathScanner<Void, Void> {
        final CompilationUnitTree unit;
        final DocTrees docs;
        final String path, pkg, text;
        final String[] lines;
        boolean testing;
        final Set<String> imports = new HashSet<>();

        Source(CompilationUnitTree unit, DocTrees docs, String path) throws IOException {
            this.unit = unit;
            this.docs = docs;
            this.path = path;
            pkg = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
            text = unit.getSourceFile().getCharContent(false).toString();
            lines = text.split("\\r\\n|\\r|\\n", -1);
            for (var imp : unit.getImports()) imports.add(imp.getQualifiedIdentifier().toString());
        }

        void inspect(Path parent) {
            String dir = "/" + parent.toString().replace('\\', '/') + "/";
            String suffix = "/" + pkg.replace('.', '/') + "/";
            boolean match = pkg.isEmpty() || dir.endsWith(suffix);
            String roots = rule("source.roots") + "," + rule("test.roots");
            for (String root : roots.split(",")) {
                int pos = dir.lastIndexOf("/" + root + "/");
                if (pos >= 0) {
                    testing = Arrays.asList(rule("test.roots").split(",")).contains(root);
                    match = dir.substring(pos + root.length() + 1).equals(pkg.isEmpty() ? "/" : suffix);
                    break;
                }
            }
            if (!match) fail("CODE-004", unit.getPackage() == null ? unit : unit.getPackage(), "Package does not match source path: " + pkg);
            scan(unit, null);
        }

        int start(Tree node) { return (int) docs.getSourcePositions().getStartPosition(unit, node); }
        int end(Tree node) { return (int) docs.getSourcePositions().getEndPosition(unit, node); }
        int line(int pos) { return (int) unit.getLineMap().getLineNumber(Math.max(0, pos)); }
        void fail(String id, Tree tree, String reason) { report(false, id, path, line(start(tree)), reason); }
        void review(String id, Tree tree, String reason) { report(true, id, path, line(start(tree)), reason); }

        boolean component(ClassTree owner, VariableTree field) {
            // javac exposes explicit record components as non-static fields during parse().
            return owner.getKind() == Tree.Kind.RECORD && !field.getModifiers().getFlags().contains(Modifier.STATIC);
        }

        @Override public Void visitClass(ClassTree type, Void unused) {
            String name = type.getSimpleName().toString();
            if (name.isEmpty()) return super.visitClass(type, unused);
            if (type.getKind() == Tree.Kind.INTERFACE && !name.startsWith(rule("interface.prefix")))
                fail("CODE-004", type, "Interface prefix must be " + rule("interface.prefix") + ": " + name);
            var components = new ArrayList<VariableTree>();
            int previous = -1;
            for (Tree member : type.getMembers()) {
                if (!(member instanceof VariableTree field) || start(field) < 0) continue;
                if (component(type, field)) {
                    components.add(field);
                } else if (!enumValue(type, field)) {
                    if (line(start(field)) <= previous)
                        fail("CODE-004", field, "Declare each field separately on its own line");
                    previous = line(end(field) - 1);
                }
            }
            if (!testing) {
                configuration(type, name, "config");
                configuration(type, name, "property");
            }
            layout(type, components);
            document(type, name, type.getTypeParameters(), components);
            return super.visitClass(type, unused);
        }

        boolean enumValue(ClassTree type, VariableTree field) {
            return type.getKind() == Tree.Kind.ENUM && field.getInitializer() instanceof NewClassTree
                    && end(field.getType()) < 0;
        }

        void configuration(ClassTree type, String name, String role) {
            for (var annotation : type.getModifiers().getAnnotations()) {
                String declared = annotation.getAnnotationType().toString();
                for (String qualified : rule(role + ".annotations").split(",")) {
                    if (!qualified.equals(declared) && !qualified.endsWith("." + declared)) continue;
                    boolean known = qualified.equals(declared) || imports.contains(qualified);
                    if (!known && imports.stream().anyMatch(i -> i.endsWith("." + declared))) continue;
                    String suffix = rule(role + ".suffix");
                    if (!known) review("CFG-001", type, "Resolve annotation: " + declared);
                    else if (!name.endsWith(suffix)) fail("CFG-001", type, name + " must end in " + suffix);
                }
            }
        }

        @Override public Void visitVariable(VariableTree field, Void unused) {
            if (getCurrentPath().getParentPath().getLeaf() instanceof ClassTree type && !component(type, field))
                document(field, field.getName().toString(), List.of(), List.of());
            return super.visitVariable(field, unused);
        }

        @Override public Void visitMethod(MethodTree method, Void unused) {
            var explicit = method.getParameters().stream().filter(p -> end(p) >= 0).toList();
            layout(method, explicit);
            // Compact constructors can document the implicit component names declared by the record.
            document(method, method.getName().toString(), method.getTypeParameters(), method.getParameters());
            return super.visitMethod(method, unused);
        }

        void layout(Tree owner, List<? extends VariableTree> params) {
            if (params.isEmpty()) return;
            int first = start(params.get(0));
            int last = end(params.get(params.size() - 1));
            int open = text.lastIndexOf('(', first - 1), close = text.indexOf(')', last);
            if (open < start(owner) || close < 0 || close >= end(owner)) {
                review("CODE-004", owner, "Verify parameter boundaries");
                return;
            }
            int header = line(open);
            String declaration = lines[header - 1];
            int base = declaration.length() - declaration.stripLeading().length();
            // Stop at the declaration delimiter. A long inline body is not a long parameter list.
            int declarationEnd = close + 1;
            if (owner instanceof MethodTree method)
                declarationEnd = method.getBody() == null ? end(method) : start(method.getBody()) + 1;
            else {
                int brace = text.indexOf('{', close);
                if (brace > close) declarationEnd = brace + 1;
            }
            int column = (int) unit.getLineMap().getStartPosition(header);
            int length = line(declarationEnd - 1) == header ? text.codePointCount(column, declarationEnd)
                    : declaration.codePointCount(0, declaration.length());
            if (params.size() < vertical && length <= width) return;
            int previous = header;
            for (int i = 0; i < params.size(); i++) {
                VariableTree param = params.get(i);
                int from = line(start(param)), to = line(end(param) - 1);
                String row = lines[from - 1];
                if (from <= previous || !row.startsWith(" ".repeat(base + indent))
                        || row.length() - row.stripLeading().length() != base + indent
                        || i + 1 < params.size() && !lines[to - 1].stripTrailing().endsWith(",")) {
                    fail("CODE-004", param, "Place each parameter on a separate line with +" + indent + " spaces and trailing separator");
                    return;
                }
                previous = to;
            }
            String closing = lines[line(close) - 1];
            if (line(close) <= previous || !closing.startsWith(" ".repeat(base) + ")"))
                fail("CODE-004", owner, "Align closing parenthesis with declaration");
        }

        void document(Tree node, String name, List<? extends TypeParameterTree> types,
                      List<? extends VariableTree> params) {
            var doc = docs.getDocCommentTree(getCurrentPath());
            if (doc == null) {
                boolean value = node instanceof VariableTree field &&
                        enumValue((ClassTree) getCurrentPath().getParentPath().getLeaf(), field);
                fail(value ? "COM-005" : "COM-001", node, "Missing Javadoc: " + name);
            } else if (doc.getFullBody().isEmpty()) {
                fail("COM-001", node, "Missing Javadoc summary: " + name);
            }
            if (node instanceof ClassTree) {
                var tags = doc == null ? List.<DocTree>of() : doc.getBlockTags();
                if (tags.stream().noneMatch(tag -> tag instanceof AuthorTree author && !author.getName().isEmpty()))
                    fail("COM-003", node, "Missing @author: " + name);
                var dates = tags.stream().filter(t -> t instanceof UnknownBlockTagTree tag &&
                        tag.getTagName().equals("date")).toList();
                if (dates.size() != 1 || !validDate(dates.get(0).toString().substring("@date".length()).strip()))
                    fail("COM-003", node, "Require one valid @date " + rule("date.pattern") + ": " + name);
            }
            if (doc == null) return;
            if (node instanceof MethodTree && doc.toString().contains("{@inheritDoc")) {
                if (!inherited.contains(path+":"+start(node))) review("COM-012", node, "Check inherited contract: " + name);
                return;
            }
            if (node instanceof MethodTree method) {
                boolean returns = method.getReturnType()!=null &&
                        !(method.getReturnType() instanceof PrimitiveTypeTree t && t.getPrimitiveTypeKind()==TypeKind.VOID);
                int count=0;
                var tags=new ArrayList<DocTree>(doc.getBlockTags());
                tags.addAll(doc.getFullBody());
                Set<String> declared=new HashSet<>();
                for (DocTree tag:tags) {
                    if (tag instanceof com.sun.source.doctree.ReturnTree r) {
                        count++;
                        if (r.getDescription().isEmpty()) fail("COM-001",node,"Empty @return: "+name);
                    } else if (tag instanceof ThrowsTree t) {
                        String exception=t.getExceptionName().getSignature();
                        if (t.getDescription().isEmpty()) fail("COM-001",node,"Empty @throws: "+exception);
                        declared.add(exception);
                    }
                }
                if (count!=(returns ? 1 : 0)) fail("COM-001",node,"Inconsistent @return with signature: "+name);
                for (var type:method.getThrows()) {
                    String exception = (type instanceof AnnotatedTypeTree a ? a.getUnderlyingType() : type).toString();
                    if (declared.contains(exception)) continue;
                    if (declared.stream().noneMatch(t->simple(t).equals(simple(exception))))
                        fail("COM-001",node,"Missing @throws "+exception+": "+name);
                    else if (exception.contains(".") && !declared.contains(simple(exception)))
                        review("COM-001",node,"Resolve @throws type: "+exception);
                }
            }
            var missing = new LinkedHashSet<String>();
            for (var t : types) missing.add("<" + t.getName() + ">");
            for (var p : params) missing.add(p.getName().toString());
            for (DocTree tag : doc.getBlockTags()) {
                if (tag instanceof ParamTree p) {
                    String key = p.isTypeParameter() ? "<" + p.getName() + ">" : p.getName().toString();
                    if (!missing.remove(key) || p.getDescription().isEmpty() || p.toString().contains(" @param "))
                        fail("COM-001", node, "Unexpected, duplicate, empty or combined @param: " + key);
                }
            }
            if (node instanceof MethodTree method)
                for (var p : method.getParameters()) if (end(p) < 0) missing.remove(p.getName().toString());
            if (!missing.isEmpty()) fail("COM-001", node, "Missing @param for " + String.join(", ", missing));
        }

        boolean validDate(String value) {
            try {
                return LocalDate.parse(value, date).getYear() > 0;
            } catch (DateTimeParseException e) {
                return false;
            }
        }
    }
}
