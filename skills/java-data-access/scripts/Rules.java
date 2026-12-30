import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;

/** Offline planner for one installed skill and its explicitly declared dependencies. */
public final class Rules {
    private static final List<String> PHASES = List.of("analyze","model","design","code","test","deploy");
    private static final Pattern HEADER = Pattern.compile("^ {0,3}(#{1,6})\\s+(.+)$");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})(.*)$");
    private static final Pattern META = Pattern.compile("<!-- (rule) (.+?) -->");
    private static final Pattern WORD = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]*");
    private enum Status { PENDING, PASSED, FAILED, UNVERIFIED, NOT_APPLICABLE }
    private record Rule(String id, String phase, String when, List<String> needs, String check,
                        String owner, String source, String body) {}
    private record Signal(String fact, String test) {}
    private final Properties routes = new Properties();
    private final Properties state = new Properties();
    private final Map<String,String> options = new LinkedHashMap<>();
    private final Map<String,Rule> catalog = new LinkedHashMap<>();
    private final Map<String,Rule> plan = new LinkedHashMap<>();
    private final Set<String> facts = new TreeSet<>(), missing = new TreeSet<>();
    private final Map<String,Path> installed = new LinkedHashMap<>(), active = new LinkedHashMap<>();
    private final List<Signal> signals = new ArrayList<>();
    private Path dir, project;
    private String action;
    private boolean stale;

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }
    private static String digest(String value) {
        return digest(value.getBytes(StandardCharsets.UTF_8));
    }
    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }
    private static List<String> csv(String value) {
        if (value.isBlank()) return List.of();
        var terms = List.of(value.split(",", -1));
        for (String term : terms) require(WORD.matcher(term).matches(), "Invalid identifier: " + term);
        return terms;
    }
    private static Map<String,String> fields(String line, String... keys) {
        Map<String,String> map = new HashMap<>();
        for (String pair : line.split("\\s+")) {
            int eq = pair.indexOf('=');
            require(eq > 0 && eq < pair.length()-1, "Invalid attribute: " + pair);
            String key = pair.substring(0,eq);
            require(Arrays.asList(keys).contains(key) && map.put(key,pair.substring(eq+1)) == null,
                    "Invalid or duplicate key: " + key);
        }
        return map;
    }
    private static String need(Map<String,String> map, String key) {
        require(map.containsKey(key) && !map.get(key).isBlank(), "Missing " + key);
        return map.get(key);
    }
    private final Set<String> vocabulary = new TreeSet<>();
    /** A comma separates alternatives. A plus joins requirements within one alternative. */
    private boolean matches(String expression) {
        if (expression.equals("*")) return true;
        boolean hit = false;
        for (String branch : expression.split(",",-1)) {
            boolean all = true;
            for (String fact : branch.split("\\+",-1)) {
                require(WORD.matcher(fact).matches(),"Invalid fact in " + expression);
                vocabulary.add(fact);
                all &= facts.contains(fact);
            }
            hit |= all;
        }
        return hit;
    }
    private void add(String owner, Path file, String parent, String heading, int line,
                     Map<String,String> fields, String text) {
        String body = text.strip();
        if (body.isEmpty() && fields == null) return;
        String source = file.getFileName() + ":" + line;
        require(fields != null && !body.isEmpty(), "Missing rule or body: " + source);
        String id = need(fields,"id"), phase = need(fields,"phase"), when = need(fields,"on");
        require(WORD.matcher(id).matches() && PHASES.contains(phase), "Invalid rule " + source);
        matches(when);
        var deps = csv(fields.getOrDefault("needs",""));
        String check = fields.getOrDefault("check","");
        csv(check);
        String title = (parent.isEmpty() ? "" : parent + "\n") + heading;
        Rule rule = new Rule(id,phase,when,deps,check,owner,source,title + "\n" + body + "\n");
        require(catalog.putIfAbsent(id,rule)==null, "Duplicate id: " + id);
    }
    private void parse(Path path, String owner) throws IOException {
        var lines = Files.readAllLines(path);
        String fence = null, parent = "", heading = "";
        Map<String,String> meta = null;
        StringBuilder body = new StringBuilder();
        int start = 0;
        boolean enabled = false;
        for (int n=0; n<lines.size(); n++) {
            String line = lines.get(n);
            var f = FENCE.matcher(line);
            var h = HEADER.matcher(line);
            if (fence != null) {
                if (f.matches() && f.group(1).startsWith(fence) && f.group(2).isBlank()) fence=null;
            } else if (f.matches()) {
                fence=f.group(1);
            } else if (h.matches() && h.group(1).length()<=3) {
                if (enabled) add(owner,path,heading.startsWith("### ") ? parent : "",heading,start,meta,body.toString());
                if (h.group(1).length()<=2) {
                    parent=line;
                    enabled=h.group(1).length()==2 && !Set.of("目录","参考","工具与来源").contains(h.group(2).strip());
                }
                heading=line;
                start=n+1;
                meta=null;
                body.setLength(0);
                continue;
            } else if (line.startsWith("<!-- rule")) {
                var tag=META.matcher(line);
                require(enabled && tag.matches() && meta==null && body.toString().isBlank(),
                        "Misplaced rule " + path + ":" + (n+1));
                meta=fields(tag.group(2),"id","on","phase","check","needs");
                continue;
            }
            if (enabled) body.append(line).append('\n');
        }
        require(fence==null, "Unclosed fence in " + path);
        if (enabled) add(owner,path,heading.startsWith("### ") ? parent : "",heading,start,meta,body.toString());
    }
    private void load(Path folder, Set<String> chain) throws IOException {
        String name=folder.getFileName().toString();
        require(chain.add(name),"Skill cycle " + chain + " -> " + name);
        if (active.putIfAbsent(name,folder)==null) {
            String entry=Files.readString(folder.resolve("SKILL.md"));
            require(entry.lines().anyMatch(l->l.strip().equals("name: "+name)), "Unexpected skill: "+folder);
            try (var refs=Files.list(folder.resolve("references"))) {
                for (Path p:refs.sorted().toList()) if (p.toString().endsWith(".md")
                        && Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) parse(p,name);
            }
            var links = Pattern.compile("(?m)^\\| `([a-z][a-z0-9-]+)` \\| ").matcher(entry);
            while (links.find()) {
                String child=links.group(1);
                String condition=routes.getProperty("route."+child);
                require(condition!=null,"Missing routing policy: "+child);
                if (!matches(condition)) continue;
                Path path=installed.getOrDefault(child,folder.resolveSibling(child));
                if (Files.isRegularFile(path.resolve("SKILL.md"))) load(path.toAbsolutePath().normalize(),chain);
                else missing.add(child);
            }
        }
        chain.remove(name);
    }

    private void include(String id, Map<String,Rule> output, Set<String> stack) {
        if (output.containsKey(id)) return;
        Rule rule=catalog.get(id);
        require(rule!=null,"Missing dependency "+id);
        require(stack.add(id),"Rule cycle: "+stack+" -> "+id);
        for (String dep:rule.needs) {
            include(dep,output,stack);
            require(PHASES.indexOf(catalog.get(dep).phase)<=PHASES.indexOf(rule.phase),"Late prerequisite for "+id);
            require(catalog.get(dep).owner.equals(rule.owner),"Rule dependency crosses skill boundary: "+id);
        }
        stack.remove(id);
        output.put(id,rule);
    }

    /** The inventory is advisory. Presence of a library alone never enables its rules. */
    private void inventory() throws IOException {
        var paths=new TreeMap<String,String>();
        var candidates=new TreeMap<String,String>();
        var extensions=new TreeMap<String,Integer>();
        Files.walkFileTree(project,new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path path,BasicFileAttributes attr) {
                if (path.equals(project)) return FileVisitResult.CONTINUE;
                String name=path.getFileName().toString();
                boolean inSource=project.relativize(path).toString().replace('\\','/').matches("(.*/)?src/(main|test)(/.*)?");
                if (!inSource && (Set.of(".git",".gradle",".idea",".agents",".claude","out","build","target","node_modules").contains(name)
                        || Files.isRegularFile(path.resolve("SKILL.md")))) return FileVisitResult.SKIP_SUBTREE;
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path path,BasicFileAttributes attr) throws IOException {
                if (!attr.isRegularFile()) return FileVisitResult.CONTINUE;
                String name=project.relativize(path).toString().replace('\\','/');
                String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
                if (!Set.of("java","kt","xml","gradle","kts","properties","yml","yaml","sql","json","md","conf","sh","toml","proto").contains(ext)
                        && !path.getFileName().toString().startsWith("Dockerfile")) return FileVisitResult.CONTINUE;
                extensions.merge(ext,1,Integer::sum);
                byte[] bytes=Files.readAllBytes(path);
                String text=new String(bytes,StandardCharsets.UTF_8);
                paths.put(name,digest(bytes));
                if (!ext.equals("md")) for (Signal sig:signals) {
                    if (vocabulary.contains(sig.fact) && !facts.contains(sig.fact) && (name.contains(sig.test) || text.contains(sig.test)))
                        candidates.putIfAbsent(sig.fact,name);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        var changed=new TreeSet<>(paths.keySet());
        for (String prop:state.stringPropertyNames()) if(prop.startsWith("file.")) changed.add(prop.substring(5));
        changed.removeIf(k->Objects.equals(paths.get(k),state.getProperty("file."+k)));
        String fingerprint=digest(paths.toString());
        stale=!fingerprint.equals(state.getProperty("projectHash"));
        if (action.equals("plan") || stale) {
            System.out.println("Inventory "+extensions+" candidates="+String.join(",",candidates.keySet()));
            if (options.containsKey("--details")) candidates.forEach((f,p)->System.out.println(f+" "+p));
            if (state.containsKey("projectHash") && stale) {
                System.out.println("Changed="+changed.size());
                changed.stream().limit(options.containsKey("--details") ? changed.size() : 8)
                    .forEach(n->System.out.println((paths.containsKey(n) ? "+/~ " : "- ")+n));
            }
        }
        if (action.equals("plan")) {
            state.keySet().removeIf(k->k.toString().startsWith("file."));
            paths.forEach((k,v)->state.setProperty("file."+k,v));
            state.setProperty("projectHash",fingerprint);
        }
    }


    private String get(String key) {return state.getProperty(key,"");}
    private String version(Rule rule) {
        return digest(rule.toString());
    }
    private boolean read(Rule rule) {
        return get("read."+rule.id).equals(version(rule));
    }
    private void loadSession(Path base) throws IOException {
        boolean fresh=action.equals("plan") && !options.containsKey("--session");
        if (fresh) {
            dir=Files.createTempDirectory("java-rules-").toAbsolutePath();
            state.setProperty("entry",base.toString());
            state.setProperty("root",Path.of(options.getOrDefault("--project",".")).toAbsolutePath().normalize().toString());
        } else {
            dir=Path.of(need(options,"--session")).toAbsolutePath().normalize();
            Path file=dir.resolve("session.properties");
            require(dir.getFileName().toString().startsWith("java-rules-")
                    && Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS),"Invalid session: "+file);
            try (Reader input=Files.newBufferedReader(file)) {state.load(input);}
            require(get("entry").equals(base.toString()),"Use original entry: "+get("entry"));
        }
        project=Path.of(get("root"));
        require(Files.isDirectory(project),"Invalid project: "+project);
        if (options.containsKey("--project")) require(Files.isSameFile(project,Path.of(options.get("--project"))),"Project mismatch");
        String roots=options.getOrDefault("--with",get("with"));
        for (String root:roots.split(Pattern.quote(File.pathSeparator))) if (!root.isBlank()) {
            Path folder=Path.of(root).toAbsolutePath().normalize();
            installed.put(folder.getFileName().toString(),folder);
        }
        state.setProperty("with",String.join(File.pathSeparator,installed.values().stream().map(Path::toString).toList()));
        facts.addAll(csv(get("facts")));
        facts.addAll(csv(options.getOrDefault("--facts","")));
        state.setProperty("facts",String.join(",",facts));
    }

    private void save() throws IOException {
        Path file=Files.createTempFile(dir,"pending-",".tmp");
        try {
            try (Writer output=Files.newBufferedWriter(file)) { state.store(output,"Local rule evidence"); }
            Files.move(file,dir.resolve("session.properties"),StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(file); }
    }

    private void acknowledge() {
        if (!options.containsKey("--ack")) return;
        require(get("signature").equals(digest(facts+"|"+active+"|"+missing+"|"+plan.values()+"|"+new TreeMap<>(routes))),"Plan changed. Re-plan without --ack");
        require(!get("receipt").isEmpty() && get("receipt").equals(options.get("--ack")),"Invalid or stale page receipt");
        for (String id:csv(get("sent"))) state.setProperty("read."+id,version(plan.get(id)));
        state.remove("receipt");
        state.remove("sent");
    }
    private void emit() {
        String filter=options.getOrDefault("--phase","");
        require(filter.isEmpty() || PHASES.contains(filter),"Unknown phase");
        Set<String> replay=new HashSet<>(csv(options.getOrDefault("--again","")));
        require(plan.keySet().containsAll(replay),"Replay must be in plan");
        List<Rule> pending=plan.values().stream().filter(r->replay.isEmpty()?!read(r):replay.contains(r.id)).toList();
        if (pending.isEmpty()) { System.out.println("END all pages acknowledged"); return; }
        String phase=pending.get(0).phase;
        if (!filter.isEmpty()) {
            require(PHASES.indexOf(filter)<=PHASES.indexOf(phase),"Read earlier phase: "+phase);
            phase=filter;
        }
        int limit=Integer.parseInt(options.getOrDefault("--limit","4800"));
        require(limit>0,"Expected positive budget");
        var sent=new ArrayList<String>();
        var result=new StringBuilder();
        for (Rule r:pending) {
            if (!phase.equals(r.phase)) break;
            String section="["+r.id+" "+r.source+"]\n"+r.body;
            if (result.length()+section.length()>limit && !sent.isEmpty()) break;
            sent.add(r.id);
            result.append(section);
        }
        if (sent.isEmpty()) {System.out.println("END "+phase);return;}
        String token=UUID.randomUUID().toString().replace("-","").substring(0,12);
        state.setProperty("receipt",token);
        state.setProperty("sent",String.join(",",sent));
        String next=!replay.isEmpty()?"resume":sent.size()<pending.size()?pending.get(sent.size()).phase:"record";
        System.out.print(result);
        System.out.println("END "+phase+" --ack "+token+" NEXT "+next);
    }
    private void record() {
        var via=new TreeSet<>(csv(options.getOrDefault("--via","semantic")));
        Status status=Status.valueOf(need(options,"--status"));
        String evidence=need(options,"--evidence").strip();
        require(!evidence.isBlank() && status!=Status.PENDING,"Evidence and a decision required");
        Set<String> ids=new LinkedHashSet<>();
        for (String term:need(options,"--ids").split(",",-1)) {
            if (term.startsWith("@")) {
                var group=plan.values().stream().filter(r->r.phase.equals(term.substring(1))).map(Rule::id).toList();
                require(!group.isEmpty(),"Unknown or empty group "+term);
                ids.addAll(group);
            } else ids.add(term);
        }
        for (String id:ids) {
            Rule r=plan.get(id);
            require(r!=null,"Unplanned rule "+id);
            if (status==Status.PASSED || status==Status.NOT_APPLICABLE) require(read(r),"Unacknowledged "+id);
            if (status==Status.PASSED) {
                require(via.contains("semantic") && via.containsAll(csv(r.check)), id+" needs semantic,"+r.check);
                require(evidence.length()>=3,"Supply a source or verification reference");
                require(get("status."+id).isEmpty() || options.containsKey("--replace"),"Already assessed "+id+"; use --replace after recheck");
            }
            state.setProperty("status."+id,status.name());
            state.setProperty("proof."+id,String.join(",",via)+" "+evidence);
        }
        System.out.println(status+" "+ids.size());
    }
    private void clearEvidence() {
        state.keySet().removeIf(k->k.toString().startsWith("status.") || k.toString().startsWith("proof."));
    }
    private int report() {
        var counts=new EnumMap<Status,Integer>(Status.class);
        for (Status status:Status.values()) counts.put(status,0);
        int unread=0;
        for (String phase:PHASES) {
            var todo=new ArrayList<String>();
            var verified=new TreeSet<String>();
            int size=0;
            for (Rule r:plan.values()) if (phase.equals(r.phase)) {
                size++;
                String label=get("status."+r.id);
                Status value=label.isEmpty() || get("proof."+r.id).isEmpty()? Status.PENDING : Status.valueOf(label);
                if (!read(r)) unread++;
                counts.merge(value,1,Integer::sum);
                if (value==Status.PENDING || !read(r)) todo.add(r.id);
                if (!r.check.isEmpty()) verified.addAll(csv(r.check));
                if (options.containsKey("--details") || value!=Status.PENDING && value!=Status.PASSED)
                    System.out.println(r.id+" "+value+" "+get("proof."+r.id));
            }
            if (size>0) System.out.println(phase+" "+size+" via=semantic"+(verified.isEmpty()?"":","+String.join(",",verified))
                    +(todo.isEmpty()?"":" remaining="+String.join(",",todo)));
        }
        System.out.println("skills="+active.keySet()+" rules="+plan.size()+" unread="+unread+" "+counts);
        if (!missing.isEmpty()) System.out.println("MISSING "+missing);
        boolean complete=!plan.isEmpty() && missing.isEmpty() && unread==0
                && counts.get(Status.PASSED)+counts.get(Status.NOT_APPLICABLE)==plan.size();
        return complete?0:1;
    }

    private int run(String[] args) throws IOException {
        require(args.length>0,"plan | read | record | report | --check | --list");
        action=args[0];
        Set<String> allowed=switch(action) {
            case "plan" -> Set.of("--session","--facts","--project","--with","--details","--ack");
            case "read" -> Set.of("--session","--ack","--phase","--limit","--again");
            case "record" -> Set.of("--session","--ack","--ids","--status","--evidence","--via","--replace","--batch");
            case "report" -> Set.of("--session","--ack","--details");
            case "--check","--list" -> Set.of();
            default -> throw new IllegalArgumentException("Unknown action "+action);
        };
        for (int i=1;i<args.length;i++) {
            String k=args[i];
            require(allowed.contains(k) && !options.containsKey(k),"Unknown or duplicate argument "+k);
            if (k.equals("--details") || k.equals("--replace")) options.put(k,"true");
            else {
                require(++i<args.length && !args[i].startsWith("--"),"Missing value "+k);
                options.put(k,args[i]);
            }
        }
        Path base=Path.of(System.getProperty("jdk.launcher.sourcefile")).toAbsolutePath().normalize().getParent().getParent();
        try (Reader input=Files.newBufferedReader(base.resolve("scripts/routes.properties"))) { routes.load(input); }
        for (String k:routes.stringPropertyNames()) if (k.startsWith("signal.")) {
            for (String term:routes.getProperty(k).split(",")) signals.add(new Signal(k.substring(7),term));
        }
        boolean inspect=action.startsWith("--");
        if (!inspect) loadSession(base);
        load(base,new LinkedHashSet<>());
        Map<String,Rule> checked=new LinkedHashMap<>();
        for (Rule rule:catalog.values()) include(rule.id,checked,new LinkedHashSet<>());
        require(!checked.isEmpty(),"No rules found");
        if (inspect) {
            if (action.equals("--list")) for (Rule r:catalog.values())
                System.out.println(r.id+" "+r.phase+" "+r.when+" "+r.source);
            System.out.println("OK rules="+checked.size()+" facts="+vocabulary.size());
            return 0;
        }
        var unknown=new TreeSet<>(facts);
        unknown.removeAll(vocabulary);
        require(unknown.isEmpty() || !missing.isEmpty(),"Unknown facts "+unknown+"; check --list in the relevant skill");
        for (String phase:PHASES) for (Rule rule:catalog.values())
            if (rule.phase.equals(phase) && matches(rule.when)) include(rule.id,plan,new LinkedHashSet<>());
        String signature=digest(facts+"|"+active+"|"+missing+"|"+plan.values()+"|"+new TreeMap<>(routes));
        boolean changed=!signature.equals(get("signature"));
        if (changed && !action.equals("plan")) throw new IllegalArgumentException("Scope or rule changed. Re-run plan with --session");
        acknowledge();
        if (changed) {state.remove("receipt");state.remove("sent");}
        if (!action.equals("read")) inventory();
        if (stale && !action.equals("plan")) throw new IllegalArgumentException("Project changed. Run plan --session again with new facts before recording evidence");
        if (changed || stale) clearEvidence();
        state.setProperty("signature",signature);
        int result=0;
        if (action.equals("plan")) {
            System.out.println("SESSION "+dir);
            if (plan.isEmpty()) System.out.println("No applicable rule. Check --facts");
            report();
        }
        if (action.equals("read")) emit();
        if (action.equals("record")) {
            if (!options.containsKey("--batch")) record();
            else {
                require(options.keySet().stream().allMatch(k -> Set.of("--session","--batch","--ack","--replace").contains(k)),
                        "Batch cannot be combined with individual decision fields");
                List<String> decisions=Files.readAllLines(Path.of(need(options,"--batch")));
                require(!decisions.isEmpty(),"Empty batch");
                for (String line:decisions) {
                    String[] parts=line.split("\\s+",4);
                    require(parts.length==4,"Expected: ids status via evidence");
                    options.put("--ids",parts[0]);
                    options.put("--status",parts[1]);
                    options.put("--via",parts[2]);
                    options.put("--evidence",parts[3]);
                    record();
                }
            }
        }
        if (action.equals("report")) result=report();
        save();
        return missing.isEmpty()?result:1;
    }
    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out,true,StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err,true,StandardCharsets.UTF_8));
        try {System.exit(new Rules().run(args));}
        catch (Exception ex) {System.err.println("Rules: "+ex); System.exit(2);}
    }
}
