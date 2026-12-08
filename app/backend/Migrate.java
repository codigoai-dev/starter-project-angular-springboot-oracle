package app.backend;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * npm run migrate. Runs plain SQL once each: core migrations, then every feature's backend/db/migrations/*.sql
 * (required features first), then every backend/db/seed.sql. Applied files are recorded in schema_migrations.
 * Oracle can't undo table changes, so progress is also recorded per statement: fix a failed file and run again.
 */
final class Migrate {

    private record Script(String id, Path file) {
    }

    private static String setting(String name, String fallback) throws IOException {
        if (System.getenv(name) != null) return System.getenv(name);
        Path env = Path.of(".env");
        if (Files.exists(env)) {
            for (String line : Files.readAllLines(env)) {
                if (line.startsWith(name + "=")) return line.substring(name.length() + 1).strip();
            }
        }
        return fallback;
    }

    private static void visit(String id, Map<String, Manifests.Module> all, Set<String> ordered, Set<String> seen) {
        Manifests.Module module = all.get(id);
        if (module == null || !seen.add(id)) return;
        for (Object need : module.requires()) visit((String) need, all, ordered, seen);
        if (module.manifest().get("replaces") instanceof String old) visit(old, all, ordered, seen);
        ordered.add(id);
    }

    private static List<Script> scripts() throws IOException {
        Map<String, Manifests.Module> all = Manifests.features();
        Set<String> ordered = new LinkedHashSet<>();
        Set<String> seen = new HashSet<>();
        all.keySet().forEach(id -> visit(id, all, ordered, seen));
        List<Script> list = new ArrayList<>(migrations("core", Path.of("core")));
        seed("core", Path.of("core"), list);
        for (String id : ordered) list.addAll(migrations(id, Path.of("features", id)));
        for (String id : ordered) seed(id, Path.of("features", id), list);
        return list;
    }

    private static List<Script> migrations(String id, Path folder) throws IOException {
        Path dir = folder.resolve("backend/db/migrations");
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.toString().endsWith(".sql")).sorted()
                    .map(f -> new Script(id + "/" + f.getFileName().toString().replace(".sql", ""), f)).toList();
        }
    }

    private static void seed(String id, Path folder, List<Script> list) {
        Path file = folder.resolve("backend/db/seed.sql");
        if (Files.exists(file)) list.add(new Script(id + "/seed", file));
    }

    /** Statements end with ";" at the end of a line. PL/SQL blocks (begin, triggers...) end with "/" on its own line. */
    static List<String> statements(String text) {
        List<String> list = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : text.split("\\R")) {
            if (line.strip().equals("/") && !open(mask(current))) {
                if (!mask(current).isBlank()) list.add(current.toString().strip());
                current.setLength(0);
                continue;
            }
            current.append(line).append('\n');
            String code = mask(current);
            if (!open(code) && !BLOCK.matcher(code).find() && code.stripTrailing().endsWith(";")) {
                list.add(current.substring(0, code.lastIndexOf(';')).strip());
                current.setLength(0);
            }
        }
        if (!mask(current).isBlank()) list.add(current.toString().strip());
        return list;
    }

    /** The same text with comments blanked and quoted text filled in, so neither is read as SQL. Same length. */
    private static String mask(CharSequence sql) {
        return TOKEN.matcher(sql).replaceAll(found -> {
            String token = found.group();
            return (token.startsWith("-") || token.startsWith("/") ? " " : "x").repeat(token.length());
        });
    }

    /** Inside a comment or quoted text that has not ended yet. */
    private static boolean open(String code) {
        return code.contains("/*") || code.contains("'") || code.contains("\"");
    }

    private static final Pattern TOKEN = Pattern.compile(
            "--[^\\n]*|/\\*.*?\\*/|(?<![\\w$#])[nN]?[qQ]'(?:\\[.*?\\]|\\{.*?\\}|\\(.*?\\)|<.*?>|([^\\s\\[{(<]).*?\\1)'"
                    + "|'(?:[^']|'')*'|\"[^\"]*\"", Pattern.DOTALL);

    private static final Pattern BLOCK = Pattern.compile(
            "^\\s*(declare|begin|create\\s+(or\\s+replace\\s+)?((non)?editionable\\s+)?(procedure|function|trigger|package|type))\\b",
            Pattern.CASE_INSENSITIVE);

    private static void createIfMissing(Statement sql, String table) throws SQLException {
        try {
            sql.execute(table);
        } catch (SQLException error) {
            if (error.getErrorCode() != 955) throw error; // ORA-00955: it already exists
        }
    }

    static void run() throws IOException, SQLException {
        String url = setting("DATABASE_URL", "jdbc:oracle:thin:@localhost:1521/FREEPDB1");
        String user = setting("DATABASE_USER", "app");
        String password = setting("DATABASE_PASSWORD", "");
        // The lock has its own connection: Oracle commits on every table change, which would release it.
        try (Connection db = DriverManager.getConnection(url, user, password);
                Connection lock = DriverManager.getConnection(url, user, password);
                Statement sql = db.createStatement(); Statement hold = lock.createStatement()) {
            createIfMissing(sql, "create table schema_lock (id number(1) primary key)");
            try {
                sql.execute("insert into schema_lock (id) values (1)");
            } catch (SQLException error) {
                if (error.getErrorCode() != 1) throw error; // ORA-00001: the row is there
            }
            lock.setAutoCommit(false);
            // A second run waits here until the first finishes. Released when the connection closes.
            hold.execute("select id from schema_lock where id = 1 for update");
            createIfMissing(sql, "create table schema_migrations (id varchar2(200) primary key, "
                    + "applied_at timestamp default systimestamp not null)");
            Set<String> applied = new HashSet<>();
            try (var rows = sql.executeQuery("select id from schema_migrations")) {
                while (rows.next()) applied.add(rows.getString(1));
            }
            int count = 0;
            db.setAutoCommit(false);
            try (var record = db.prepareStatement("insert into schema_migrations (id) values (?)")) {
                for (Script script : scripts()) {
                    if (applied.contains(script.id())) continue;
                    List<String> statements = statements(Files.readString(script.file()));
                    for (int i = 0; i < statements.size(); i++) {
                        String step = script.id() + "#" + (i + 1);
                        if (applied.contains(step)) continue;
                        try {
                            sql.setEscapeProcessing(false);
                            sql.execute(statements.get(i));
                            record.setString(1, step);
                            record.executeUpdate();
                            db.commit();
                        } catch (SQLException error) {
                            db.rollback();
                            throw new SQLException(script.id() + " failed at statement " + (i + 1) + ": "
                                    + error.getMessage(), error);
                        }
                    }
                    record.setString(1, script.id());
                    record.executeUpdate();
                    db.commit();
                    System.out.println("applied " + script.id());
                    count++;
                }
            }
            System.out.println(count > 0 ? "Done: " + count + " applied." : "Up to date.");
        }
    }
}
