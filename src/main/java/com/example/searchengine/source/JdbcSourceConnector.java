package com.example.searchengine.source;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.definition.FieldDef;
import com.example.searchengine.definition.IndexDefinition;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 범용 JDBC 소스 (MSSQL, MySQL, PostgreSQL). 읽기 전용 SELECT만 사용한다.
 *
 * 옵션(sourceOptions):
 *  url, username, passwordEnv(비밀번호를 담은 환경변수 이름), table(스키마.테이블 가능), keyColumn,
 *  updatedColumn(선택: 증분용 변경 시각), deletedColumn(선택: 소프트 삭제 표시 컬럼),
 *  map.{필드명}={컬럼명} (생략하면 필드명과 같은 컬럼)
 */
@Slf4j
@Component
public class JdbcSourceConnector implements SourceConnector {

    private static final Pattern IDENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*){0,2}$");
    private static final Pattern ENV = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
    private static final List<String> URL_PREFIXES = List.of("jdbc:sqlserver:", "jdbc:mysql:", "jdbc:postgresql:");
    private static final List<String> URL_FORBIDDEN = List.of("allowloadlocalinfile", "autodeserialize", "allowurlinlocalinfile",
            "socketfactory", "sslfactory", "loggerfile", "sslpasswordcallback", "authenticationpluginclassname");

    @Override
    public String type() {
        return "jdbc";
    }

    private record Cfg(String url, String user, String password, String table, String keyColumn, String updatedColumn,
                       String deletedColumn, Map<String, String> columns) {
    }

    // ---------- 검증/설정 ----------

    @Override
    public void validate(IndexDefinition def) {
        config(def, false);
    }

    private Cfg config(IndexDefinition def, boolean needPassword) {
        Map<String, String> o = def.sourceOptions() == null ? Map.of() : def.sourceOptions();
        String url = req(o, "url");
        String lower = url.toLowerCase(Locale.ROOT);
        if (URL_PREFIXES.stream().noneMatch(lower::startsWith)) {
            throw bad("지원하지 않는 JDBC URL입니다. jdbc:sqlserver:, jdbc:mysql:, jdbc:postgresql: 로 시작해야 합니다.");
        }
        if (URL_FORBIDDEN.stream().anyMatch(lower::contains)) {
            throw bad("보안상 허용되지 않는 JDBC URL 옵션이 포함되어 있습니다.");
        }
        String user = req(o, "username");
        String table = ident(req(o, "table"), "table");
        String key = ident(req(o, "keyColumn"), "keyColumn");
        String updated = opt(o, "updatedColumn") == null ? null : ident(o.get("updatedColumn").trim(), "updatedColumn");
        String deleted = opt(o, "deletedColumn") == null ? null : ident(o.get("deletedColumn").trim(), "deletedColumn");
        String password = "";
        String envName = opt(o, "passwordEnv");
        if (envName != null) {
            if (!ENV.matcher(envName).matches()) {
                throw bad("passwordEnv는 환경변수 이름이어야 합니다: " + envName);
            }
            String v = System.getenv(envName);
            if (v == null && needPassword) {
                throw bad("환경변수 " + envName + " 이(가) 설정되어 있지 않습니다.");
            }
            password = v == null ? "" : v;
        } else if (needPassword) {
            throw bad("passwordEnv(비밀번호를 담은 환경변수 이름)가 필요합니다. 비밀번호를 정의에 직접 저장하지 않습니다.");
        }
        Map<String, String> columns = new LinkedHashMap<>();
        for (FieldDef f : def.fields()) {
            String col = opt(o, "map." + f.name());
            columns.put(f.name(), col == null ? f.name() : ident(col, "map." + f.name()));
        }
        return new Cfg(url, user, password, table, key, updated, deleted, columns);
    }

    private static String req(Map<String, String> o, String k) {
        String v = opt(o, k);
        if (v == null) {
            throw bad("소스 옵션 '" + k + "'이(가) 필요합니다.");
        }
        return v;
    }

    private static String opt(Map<String, String> o, String k) {
        String v = o.get(k);
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String ident(String v, String label) {
        if (!IDENT.matcher(v).matches()) {
            throw bad("'" + label + "' 값이 올바른 식별자가 아닙니다 (영문/숫자/_ 와 . 만 가능): " + v);
        }
        return v;
    }

    private static AdminException bad(String m) {
        return new AdminException(HttpStatus.BAD_REQUEST, m);
    }

    private Connection open(Cfg c) {
        try {
            DriverManager.setLoginTimeout(10);
            Connection conn = DriverManager.getConnection(c.url(), c.user(), c.password());
            conn.setReadOnly(true);
            return conn;
        } catch (SQLException e) {
            log.warn("JDBC 연결 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "데이터베이스에 연결하지 못했습니다: " + e.getMessage());
        }
    }

    // ---------- SQL 구성 ----------

    /** 조회 컬럼 목록. 0번은 키, 이후 필드 컬럼, 마지막에 변경/삭제 컬럼(있으면). 별칭은 c0, c1, ... */
    private record Cols(List<String> names, int key, int updated, int deleted, Map<String, Integer> fieldIdx) {
        String select() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < names.size(); i++) {
                sb.append(i > 0 ? ", " : "").append(names.get(i)).append(" AS c").append(i);
            }
            return sb.toString();
        }
    }

    private Cols cols(Cfg c) {
        List<String> names = new ArrayList<>();
        names.add(c.keyColumn());
        Map<String, Integer> fieldIdx = new LinkedHashMap<>();
        c.columns().forEach((field, col) -> {
            int i = names.indexOf(col);
            if (i < 0) {
                names.add(col);
                i = names.size() - 1;
            }
            fieldIdx.put(field, i);
        });
        int u = -1;
        if (c.updatedColumn() != null) {
            u = names.indexOf(c.updatedColumn());
            if (u < 0) {
                names.add(c.updatedColumn());
                u = names.size() - 1;
            }
        }
        int d = -1;
        if (c.deletedColumn() != null) {
            d = names.indexOf(c.deletedColumn());
            if (d < 0) {
                names.add(c.deletedColumn());
                d = names.size() - 1;
            }
        }
        return new Cols(names, 0, u, d, fieldIdx);
    }

    // ---------- 조회 ----------

    @Override
    public long count(IndexDefinition def) {
        Cfg c = config(def, true);
        try (Connection conn = open(c); PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM " + c.table());
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw sqlError(e);
        }
    }

    @Override
    public SourceTestResult test(IndexDefinition def) {
        Cfg c = config(def, true);
        Cols cols = cols(c);
        List<Map<String, Object>> sample = new ArrayList<>();
        try (Connection conn = open(c)) {
            long count;
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM " + c.table()); ResultSet rs = ps.executeQuery()) {
                rs.next();
                count = rs.getLong(1);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT " + cols.select() + " FROM " + c.table() + " ORDER BY " + c.keyColumn())) {
                ps.setMaxRows(3);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        sample.add(toDoc(rs, cols, def));
                    }
                }
            }
            return new SourceTestResult(count, sample);
        } catch (SQLException e) {
            throw sqlError(e);
        }
    }

    @Override
    public void forEachBatch(IndexDefinition def, int batchSize, Consumer<List<Map<String, Object>>> sink) {
        Cfg c = config(def, true);
        Cols cols = cols(c);
        String base = "SELECT " + cols.select() + " FROM " + c.table();
        try (Connection conn = open(c)) {
            Object lastKey = null;
            while (true) {
                String sql = lastKey == null ? base + " ORDER BY " + c.keyColumn()
                        : base + " WHERE " + c.keyColumn() + " > ? ORDER BY " + c.keyColumn();
                List<Map<String, Object>> docs = new ArrayList<>();
                int rows = 0;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setMaxRows(batchSize);
                    ps.setFetchSize(batchSize);
                    if (lastKey != null) {
                        ps.setObject(1, lastKey);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows++;
                            lastKey = rs.getObject("c0");
                            if (cols.deleted() >= 0 && isDeleted(rs.getObject("c" + cols.deleted()))) {
                                continue;
                            }
                            docs.add(toDoc(rs, cols, def));
                        }
                    }
                }
                if (!docs.isEmpty()) {
                    sink.accept(docs);
                }
                if (rows < batchSize) {
                    return;
                }
            }
        } catch (SQLException e) {
            throw sqlError(e);
        }
    }

    // ---------- 증분 ----------

    @Override
    public boolean supportsIncremental(IndexDefinition def) {
        Map<String, String> o = def.sourceOptions() == null ? Map.of() : def.sourceOptions();
        return opt(o, "updatedColumn") != null;
    }

    @Override
    public String currentCursor(IndexDefinition def) {
        Cfg c = config(def, true);
        if (c.updatedColumn() == null) {
            return null;
        }
        try (Connection conn = open(c);
                PreparedStatement ps = conn.prepareStatement("SELECT MAX(" + c.updatedColumn() + ") FROM " + c.table());
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            Timestamp t = rs.getTimestamp(1);
            return t == null ? null : t.toLocalDateTime().toString();
        } catch (SQLException e) {
            throw sqlError(e);
        }
    }

    @Override
    public String forEachChange(IndexDefinition def, String cursor, int batchSize, Consumer<ChangeBatch> sink) {
        Cfg c = config(def, true);
        if (c.updatedColumn() == null) {
            throw bad("증분 동기화에는 소스 옵션 'updatedColumn'(변경 시각 컬럼)이 필요합니다.");
        }
        Cols cols = cols(c);
        Timestamp since;
        try {
            since = Timestamp.valueOf(LocalDateTime.parse(cursor));
        } catch (Exception e) {
            throw bad("동기화 기준값이 올바르지 않습니다. 전체 색인을 다시 실행하세요: " + cursor);
        }
        // >= 로 조회하므로 경계 시각의 행은 다시 처리된다 (색인은 멱등).
        String sql = "SELECT " + cols.select() + " FROM " + c.table() + " WHERE " + c.updatedColumn() + " >= ? ORDER BY "
                + c.updatedColumn() + ", " + c.keyColumn();
        Timestamp max = since;
        try (Connection conn = open(c); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setFetchSize(batchSize);
            ps.setTimestamp(1, since);
            List<Map<String, Object>> ups = new ArrayList<>();
            List<String> dels = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp u = rs.getTimestamp("c" + cols.updated());
                    if (u != null && u.after(max)) {
                        max = u;
                    }
                    if (cols.deleted() >= 0 && isDeleted(rs.getObject("c" + cols.deleted()))) {
                        dels.add(String.valueOf(rs.getObject("c0")));
                    } else {
                        ups.add(toDoc(rs, cols, def));
                    }
                    if (ups.size() + dels.size() >= batchSize) {
                        sink.accept(new ChangeBatch(ups, dels));
                        ups = new ArrayList<>();
                        dels = new ArrayList<>();
                    }
                }
            }
            if (!ups.isEmpty() || !dels.isEmpty()) {
                sink.accept(new ChangeBatch(ups, dels));
            }
        } catch (SQLException e) {
            throw sqlError(e);
        }
        return max.toLocalDateTime().toString();
    }

    // ---------- 변환 ----------

    private Map<String, Object> toDoc(ResultSet rs, Cols cols, IndexDefinition def) throws SQLException {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("id", String.valueOf(rs.getObject("c0")));
        for (FieldDef f : def.fields()) {
            Object v = convert(rs.getObject("c" + cols.fieldIdx().get(f.name())), f);
            if (v != null) {
                doc.put(f.name(), v);
            }
        }
        return doc;
    }

    private static boolean isDeleted(Object v) {
        if (v == null) {
            return false;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof Number n) {
            return n.doubleValue() != 0;
        }
        String s = v.toString().trim();
        return !s.isEmpty() && !s.equals("0") && !s.equalsIgnoreCase("false") && !s.equalsIgnoreCase("n");
    }

    private static Object convert(Object v, FieldDef f) throws SQLException {
        if (v == null) {
            return null;
        }
        if (v instanceof java.sql.Clob clob) {
            v = clob.getSubString(1, (int) Math.min(clob.length(), 1_000_000));
        }
        return switch (f.type()) {
            case "long", "integer" -> v instanceof Number n ? (Object) n.longValue() : parseLong(v);
            case "double" -> v instanceof Number n ? (Object) n.doubleValue() : null;
            case "boolean" -> v instanceof Boolean b ? b : (v instanceof Number n ? (Object) (n.doubleValue() != 0) : Boolean.parseBoolean(v.toString()));
            case "date" -> v instanceof Timestamp t ? t.toLocalDateTime().toString()
                    : v instanceof java.sql.Date d ? d.toLocalDate().toString() : v.toString();
            default -> v instanceof BigDecimal bd ? bd.stripTrailingZeros().toPlainString() : v.toString();
        };
    }

    private static Object parseLong(Object v) {
        try {
            return Long.parseLong(v.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private AdminException sqlError(SQLException e) {
        log.warn("JDBC 소스 조회 실패: {}", e.getMessage());
        return new AdminException(HttpStatus.BAD_GATEWAY, "데이터 소스 조회에 실패했습니다: " + e.getMessage());
    }
}
