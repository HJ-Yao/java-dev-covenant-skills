import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.*;
import javax.xml.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** 只读检查 Maven 直接依赖及 Java 源码边界。仅解析语法树，不加载项目类和注解处理器。 */
public class CheckArchitecture {
    record Site(Path file, long line) {}
    record Dependency(Site site, String id, String scope) {}
    record Source(Site site, Pom module, String pkg, String relative) {}
    record Edge(String from, String to, Site site) {}

    /** 仅收集当前 POM 的声明，dependencyManagement 不构成依赖边。 */
    static class Pom {
        Path file;
        String group = "", artifact = "", layer = "";
        List<Dependency> dependencies = new ArrayList<>();
        Set<String> direct = new HashSet<>();
        String id() { return group + ":" + artifact; }
        String resolve(String value) {
            return value.replace("${project.groupId}", group).replace("${pom.groupId}", group);
        }
    }

    final Properties rules = new Properties();
    final Map<String, Pom> modules = new LinkedHashMap<>();
    final Set<Path> visited = new HashSet<>();
    final Map<Path, Pom> sources = new TreeMap<>();
    final Map<String, Source> owners = new HashMap<>();
    final Set<String> findings = new LinkedHashSet<>();
    final List<Edge> componentEdges = new ArrayList<>();
    Path root;

    /** 配置缺项时拒绝以空策略继续。 */
    String key(String name) {
        return Objects.requireNonNull(rules.getProperty(name), "缺少策略 " + name).trim();
    }

    Set<String> words(String name) {
        return new LinkedHashSet<>(Arrays.asList(key(name).split("\\s+")));
    }

    void report(boolean review, String rule, Site site, String reason) {
        String file = root.relativize(site.file()).toString().replace('\\', '/');
        findings.add((review ? "REVIEW" : "VIOLATION") + "\tARCH-" + rule + "\t"
            + file.replaceAll("\\p{Cntrl}", "?") + ":" + site.line() + "\t" + reason.replaceAll("\\p{Cntrl}", " "));
    }

    /** 只遍历项目内声明的模块。禁止 DTD、外部实体及越界路径。 */
    void readPom(Path file) throws Exception {
        if (!visited.add(file)) return;
        Pom pom = new Pom();
        pom.file = file;
        Site origin = new Site(file, 1);
        Map<String, String> fields = new HashMap<>();
        List<String> children = new ArrayList<>();
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
        try (InputStream input = Files.newInputStream(file)) {
            XMLStreamReader xml = factory.createXMLStreamReader(input);
            Deque<String> path = new ArrayDeque<>();
            StringBuilder value = new StringBuilder();
            String dep = "project/dependencies/dependency";
            while (xml.hasNext()) {
                int event = xml.next();
                if (event == XMLStreamConstants.DTD) throw new IOException("POM 禁止使用 DTD");
                if (event == XMLStreamConstants.START_ELEMENT) {
                    if (path.isEmpty() && !"project".equals(xml.getLocalName()))
                        throw new IOException("POM 根节点必须为 project");
                    path.add(xml.getLocalName());
                    value.setLength(0);
                } else if (xml.isCharacters()) {
                    value.append(xml.getText());
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String name = String.join("/", path);
                    String content = value.toString().trim();
                    Site site = new Site(file, xml.getLocation().getLineNumber());
                    if (name.equals("project/modules/module")) {
                        children.add(content);
                    } else if (name.equals(dep)) {
                        String id = fields.remove(dep + "/groupId") + ":" + fields.remove(dep + "/artifactId");
                        pom.dependencies.add(new Dependency(site, id, fields.remove(dep + "/scope")));
                    } else if (name.equals("project/profiles/profile/dependencies")
                            || name.equals("project/profiles/profile/modules") || name.equals("project/build/sourceDirectory")) {
                        report(true, "002", site, "核对有效 Maven 模型 " + name);
                    } else {
                        fields.put(name, content);
                    }
                    path.removeLast();
                    value.setLength(0);
                }
            }
            xml.close();
        }
        pom.group = fields.getOrDefault("project/groupId", fields.getOrDefault("project/parent/groupId", ""));
        pom.artifact = fields.getOrDefault("project/artifactId", "");
        for (String layer : words("layers")) {
            if (pom.artifact.endsWith("-" + layer) || pom.artifact.equals(layer)) pom.layer = layer;
        }
        if (pom.layer.isEmpty() && !fields.getOrDefault("project/packaging", "").equals("pom") && children.isEmpty())
            report(true, "001", origin, "无法确定模块职责 " + pom.artifact);
        if (modules.putIfAbsent(pom.id(), pom) != null || pom.group.isEmpty()
                || pom.artifact.isEmpty() || pom.id().contains("$"))
            report(true, "001", origin, "模块坐标缺失、重复或动态 " + pom.id());
        for (String child : children) {
            Path next = file.resolveSibling(child).normalize();
            if (!next.endsWith("pom.xml")) next = next.resolve("pom.xml");
            if (!next.startsWith(root) || !Files.isRegularFile(next) || !next.toRealPath().startsWith(root))
                report(true, "001", origin, "无法在项目内读取模块 " + child);
            else readPom(next.toRealPath());
        }
    }

    /** 分别核对声明方向、编译时可见性和实际依赖环。 */
    void checkModules() throws IOException {
        Set<String> missing = words("layers");
        List<Edge> edges = new ArrayList<>();
        for (Pom pom : modules.values()) {
            missing.remove(pom.layer);
            for (Dependency dependency : pom.dependencies) {
                String id = pom.resolve(dependency.id());
                if (id.contains("$") || id.startsWith("null:") || id.endsWith(":null")) {
                    report(true, "002", dependency.site(), "核对依赖坐标 " + id);
                    continue;
                }
                Pom target = modules.get(id);
                if (target == null) continue;
                edges.add(new Edge(pom.id(), id, dependency.site()));
                String scope = Objects.toString(dependency.scope(), "compile");
                if (scope.contains("$") || pom.layer.isEmpty() || target.layer.isEmpty())
                    report(true, "002", dependency.site(), "核对依赖范围或继承 " + id);
                else if (!scope.equals("test") && !words("allow." + pom.layer).contains(target.layer))
                    report(false, "002", dependency.site(), "Maven 方向越界 " + pom.artifact + " -> " + target.artifact);
                if (!Set.of("test", "runtime", "import").contains(scope)) pom.direct.add(id);
            }
            Path javaRoot = pom.file.resolveSibling("src/main/java");
            if (!Files.isDirectory(javaRoot)) continue;
            if (!javaRoot.toRealPath().startsWith(root)) throw new IOException("源码目录超出项目");
            try (Stream<Path> paths = Files.walk(javaRoot)) {
                for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                    if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && path.toRealPath().startsWith(root))
                        sources.put(path, pom);
                    else report(true, "010", new Site(path, 1), "未读取外部或链接源码");
                }
            }
        }
        if (!missing.isEmpty())
            report(true, "001", new Site(root.resolve("pom.xml"), 1), "确认存量范围，未识别模块 " + missing);
        cycles(edges, "002");
    }

    /** 每条回到起点的边均给出定位。 */
    void cycles(List<Edge> edges, String rule) {
        Map<String, Set<String>> graph = new HashMap<>();
        for (Edge edge : edges) graph.computeIfAbsent(edge.from(), k -> new HashSet<>()).add(edge.to());
        Set<String> reported = new HashSet<>();
        for (Edge edge : edges) {
            if (!reported.add(edge.from() + " -> " + edge.to())) continue;
            Set<String> seen = new HashSet<>();
            Deque<String> pending = new ArrayDeque<>(List.of(edge.to()));
            while (!pending.isEmpty()) {
                String target = pending.pop();
                if (target.equals(edge.from())) {
                    report(false, rule, edge.site(), "循环依赖 " + target + " -> " + edge.to());
                    break;
                }
                if (seen.add(target)) pending.addAll(graph.getOrDefault(target, Set.of()));
            }
        }
    }

    static boolean below(String pkg, String prefix) {
        return pkg.equals(prefix) || pkg.startsWith(prefix + ".");
    }

    /** 包声明与文件路径独立核对，按模块约定的根包段解析归属。 */
    Source source(CompilationUnitTree unit, SourcePositions positions) {
        Path path = Path.of(unit.getSourceFile().toUri());
        Pom pom = sources.get(path);
        String pkg = Objects.toString(unit.getPackageName(), "");
        Site site = new Site(path, unit.getPackage() == null ? 1 :
            unit.getLineMap().getLineNumber(positions.getStartPosition(unit, unit.getPackage())));
        String actual = pom.file.resolveSibling("src/main/java").relativize(path.getParent()).toString().replace('\\', '.').replace('/', '.');
        if (!actual.equals(pkg)) report(false, "010", site, "源码目录与包声明不符 " + pkg);
        String relative = "";
        if (!pom.layer.isEmpty() && unit.getModule() == null) {
            String expected = key("package." + pom.layer);
            int start = ("." + pkg + ".").indexOf("." + expected + ".");
            if (start < 0) report(false, "001", site, "缺少模块包段 " + expected);
            else relative = pkg.substring(start);
        }
        String[] parts = relative.split("\\.");
        if (below(relative, key("adapter"))) {
            if (parts.length < 4 || !words("adapter.roles").contains(parts[3])
                || parts.length > 4 && words("flat.roles").contains(parts[3]))
                report(false, "003", site, "适配器按上下文与职责平铺 " + relative);
        } else if (below(relative, key("dao"))) {
            if (parts.length < 4 || parts.length > 5 || !words("dao.roles").contains(parts[parts.length - 1]))
                report(false, "003", site, "DAO 分包不符 " + relative);
            else if (parts.length == 5) report(true, "003", site, "确认存在同名逻辑数据源冲突 " + relative);
        } else if (below(relative, key("config"))) {
            if (parts.length > 2 && !relative.equals(key("config") + "." + key("property")))
                report(false, "003", site, "配置子包不符 " + relative);
        } else if (below(relative, key("component"))) {
            if (parts.length < 3 || words("component.prohibited").contains(parts[2])
                || parts.length > 3 && words("component.prohibited").contains(parts[3]))
                report(false, "006", site, "组件缺少独立技术能力或按角色拆包 " + relative);
            else if (parts.length > 4 || parts.length == 4 && !words("component.subpackages").contains(parts[3]))
                report(true, "010", site, "确认子能力独立性 " + relative);
        }
        if (!relative.isEmpty()) checkConfig(unit, relative, site);
        return new Source(site, pom, pkg, relative);
    }

    /** 只在已识别的七模块生产代码中强制装配位置，测试装配不受该路径限制。 */
    void checkConfig(CompilationUnitTree unit, String pkg, Site site) {
        Set<String> imports = unit.getImports().stream().map(i -> i.getQualifiedIdentifier().toString())
            .collect(Collectors.toSet());
        for (Tree declaration : unit.getTypeDecls()) {
            if (!(declaration instanceof ClassTree type)) continue;
            for (AnnotationTree annotation : type.getModifiers().getAnnotations()) {
                String name = annotation.getAnnotationType().toString();
                for (String role : List.of("config", "property")) {
                    String tail = role.equals("property") ? "." + key("property") : "";
                    if (pkg.endsWith(tail) && pkg.substring(0, pkg.length() - tail.length()).matches(key("config.package"))) continue;
                    for (String annotationType : words(role + ".annotations")) {
                        boolean exact = annotationType.equals(name);
                        if (!exact && !annotationType.endsWith("." + name)) continue;
                        boolean known = exact || imports.contains(annotationType);
                        if (!known && imports.stream().anyMatch(i -> i.endsWith("." + name))) continue;
                        report(!known, "003", site, "核对装配位置 " + type.getSimpleName() + " @" + name + " " + pkg);
                    }
                }
            }
        }
    }

    /** 只接受仓内实际存在的类型或显式通配导入，排除相似命名的外部包。 */
    void reference(Source from, String name, Site site) {
        Source to = owners.get(name);
        while (to == null && name.contains(".")) {
            name = name.substring(0, name.lastIndexOf('.'));
            to = owners.get(name);
        }
        if (to == null || from.module().layer.isEmpty() || to.module().layer.isEmpty()) return;
        String detail = from.relative() + " -> " + name;
        String component = key("component");
        if (below(from.relative(), component)) {
            if (below(to.relative(), component)) {
                String[] left = from.relative().split("\\.");
                String[] right = to.relative().split("\\.");
                if (left.length >= 3 && right.length >= 3 && !left[2].equals(right[2]))
                    componentEdges.add(new Edge(left[2], right[2], site));
            } else if (below(to.relative(), key("dao"))) {
                report(true, "006", site, "仅技术恢复可访问对应 DAO " + detail);
                return;
            } else if (!words("component.allow").contains(to.module().layer)) {
                report(false, "006", site, "组件反向引用 " + detail);
                return;
            }
        }
        if (from.module() == to.module()) {
            if (below(from.relative(), key("context.root")) && below(to.relative(), key("context.root"))) {
                String[] caller = from.relative().split("\\.");
                String[] subject = to.relative().split("\\.");
                if (caller.length > 1 && subject.length > 2 && !caller[1].equals(subject[1])
                    && words("context.internal").contains(subject[2]))
                    report(false, "002", site, "跨上下文引用内部模型或服务 " + detail);
            }
            return;
        }
        if (!words("allow." + from.module().layer).contains(to.module().layer))
            report(false, "002", site, "源码依赖越界 " + detail);
        else if (!from.module().direct.contains(to.module().id()))
            report(true, "002", site, "未找到编译期直接依赖，核对继承和激活配置 " + detail);
    }

    /** 先索引所有源文件，再检查 import、静态导入和代码中的限定名。 */
    void parseSources() throws IOException {
        if (sources.isEmpty()) {
            report(true, "010", new Site(root.resolve("pom.xml"), 1), "未发现生产 Java 源文件");
            return;
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
            JavacTask parser = (JavacTask) compiler.getTask(null, manager, diagnostics,
                List.of("-proc:none"), null, manager.getJavaFileObjectsFromPaths(sources.keySet()));
            SourcePositions positions = Trees.instance(parser).getSourcePositions();
            Map<CompilationUnitTree, Source> units = new LinkedHashMap<>();
            for (CompilationUnitTree unit : parser.parse()) {
                Source origin = source(unit, positions);
                units.put(unit, origin);
                owners.put(origin.pkg() + ".*", origin);
                for (Tree declaration : unit.getTypeDecls()) {
                    if (declaration instanceof ClassTree type)
                        owners.put(origin.pkg() + "." + type.getSimpleName(), origin);
                }
            }
            for (Diagnostic<?> error : diagnostics.getDiagnostics()) {
                if (error.getKind() == Diagnostic.Kind.ERROR && error.getSource() instanceof JavaFileObject file)
                    report(true, "010", new Site(Path.of(file.toUri()), Math.max(1, error.getLineNumber())),
                        "当前 JDK 解析失败 " + error.getCode());
            }
            units.forEach((unit, origin) -> new TreeScanner<Void, Void>() {
                @Override
                public Void visitMemberSelect(MemberSelectTree member, Void unused) {
                    Tree base = member.getExpression();
                    while (base instanceof MemberSelectTree part) base = part.getExpression();
                    if (!(base instanceof IdentifierTree)) return super.visitMemberSelect(member, unused);
                    long offset = positions.getStartPosition(unit, member);
                    reference(origin, member.toString(), new Site(origin.site().file(),
                        offset < 0 ? 1 : unit.getLineMap().getLineNumber(offset)));
                    return null;
                }
            }.scan(unit, null));
        }
        cycles(componentEdges, "006");
    }

    /** 退出码 0 无已知问题，1 违规，2 运行失败，3 仅待复核。 */
    int run(String[] args) throws Exception {
        if (args.length == 0 || args[0].equals("--help")) {
            System.out.println("java -Dfile.encoding=UTF-8 CheckArchitecture.java <project> [--limit N] [--offset N]");
            System.out.println("只读检查 Maven reactor 与 src/main/java。0 无已知问题 1 违规 2 失败 3 仅待核实");
            return args.length == 0 ? 2 : 0;
        }
        int limit = 20, offset = 0;
        for (int index = 1; index < args.length; index += 2) {
            if (index + 1 >= args.length) throw new IllegalArgumentException("缺少参数值");
            int count = Integer.parseInt(args[index + 1]);
            switch (args[index]) {
                case "--limit" -> limit = count;
                case "--offset" -> offset = count;
                default -> throw new IllegalArgumentException("未知选项 " + args[index]);
            }
        }
        if (limit <= 0 || offset < 0) throw new IllegalArgumentException("limit 必须为正，offset 不得为负");
        Path policy = Path.of(System.getProperty("jdk.launcher.sourcefile")).resolveSibling("architecture.properties");
        try (Reader reader = Files.newBufferedReader(policy)) {
            rules.load(reader);
        }
        root = Path.of(args[0]).toRealPath();
        Path pom = root.resolve("pom.xml").toRealPath();
        if (!pom.startsWith(root)) throw new IOException("根 POM 超出项目");
        readPom(pom);
        checkModules();
        parseSources();
        findings.stream().skip(offset).limit(limit).forEach(System.out::println);
        long review = findings.stream().filter(line -> line.startsWith("REVIEW")).count();
        long violations = findings.size() - review;
        long next = (long) offset + limit;
        if (next < findings.size()) System.out.printf("NEXT --offset %d --limit %d%n", next, limit);
        System.out.printf("SUMMARY files=%d violations=%d review=%d poms=%d java=%d%n",
            visited.size() + sources.size(), violations, review, visited.size(), sources.size());
        return violations > 0 ? 1 : review > 0 ? 3 : 0;
    }

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        try {
            System.exit(new CheckArchitecture().run(args));
        } catch (Exception failure) {
            System.err.println("ERROR\t" + failure.getClass().getSimpleName() + ": " + failure.getMessage());
            System.exit(2);
        }
    }
}
