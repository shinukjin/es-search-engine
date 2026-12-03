package com.example.searchengine.definition;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.source.SourceRegistry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** 인덱스 정의 저장/조회. 비어 있으면 내장 샘플(products, articles)을 시드한다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IndexDefinitionService {

    public static final String DEFAULT_NAME = "products";
    private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9_-]{0,49}$");
    private static final Pattern ES_INDEX = Pattern.compile("^[a-z0-9][a-z0-9_-]{0,99}$");
    private static final Pattern FIELD = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,59}$");
    private static final Set<String> RESERVED_ES = Set.of("search_logs");

    private final IndexDefinitionRepository repository;
    private final SourceRegistry sourceRegistry;
    private final ObjectMapper objectMapper;
    private final org.springframework.core.env.Environment environment;

    public List<IndexDefinition> list() {
        seedIfEmpty();
        return repository.findAll().stream().map(this::read).sorted((a, b) -> {
            if (a.defaultIndex() != b.defaultIndex()) {
                return a.defaultIndex() ? -1 : 1;
            }
            return a.name().compareTo(b.name());
        }).toList();
    }

    public IndexDefinition get(String name) {
        seedIfEmpty();
        return repository.findById(name).map(this::read)
                .orElseThrow(() -> new AdminException(HttpStatus.NOT_FOUND, "인덱스 정의를 찾을 수 없습니다: " + name));
    }

    public IndexDefinition getDefault() {
        List<IndexDefinition> all = list();
        if (all.isEmpty()) {
            throw new AdminException(HttpStatus.NOT_FOUND,
                    "정의된 인덱스가 없습니다. 관리 화면의 '인덱스 정의'에서 만들거나 정의 파일 폴더(search.definitions-dir)에 JSON을 넣으세요.");
        }
        return all.stream().filter(IndexDefinition::defaultIndex).findFirst()
                .orElseGet(() -> all.get(0));
    }

    /** name이 비어 있으면 기본 인덱스. */
    public IndexDefinition resolve(String name) {
        return name == null || name.isBlank() ? getDefault() : get(name);
    }

    @Transactional
    public IndexDefinition save(IndexDefinition input) {
        IndexDefinition def = normalize(input);
        validate(def);
        seedIfEmpty();
        for (IndexDefinition other : repository.findAll().stream().map(this::read).toList()) {
            if (!other.name().equals(def.name()) && other.esIndex().equals(def.esIndex())) {
                throw new AdminException(HttpStatus.CONFLICT, "다른 정의(" + other.name() + ")가 같은 ES 인덱스를 사용 중입니다: " + def.esIndex());
            }
            if (def.defaultIndex() && !other.name().equals(def.name()) && other.defaultIndex()) {
                write(withDefault(other, false));
            }
        }
        write(def);
        return def;
    }

    @Transactional
    public void delete(String name) {
        IndexDefinition def = get(name);
        if (def.defaultIndex()) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "기본 인덱스는 삭제할 수 없습니다. 다른 인덱스를 기본으로 지정한 뒤 삭제하세요.");
        }
        repository.deleteById(name);
    }

    private IndexDefinition normalize(IndexDefinition d) {
        if (d == null) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "인덱스 정의 본문이 비어 있습니다.");
        }
        String name = d.name() == null ? "" : d.name().trim();
        String es = d.esIndex() == null || d.esIndex().isBlank() ? name : d.esIndex().trim();
        String label = d.label() == null || d.label().isBlank() ? name : d.label().trim();
        List<FieldDef> fields = new ArrayList<>();
        if (d.fields() != null) {
            for (FieldDef f : d.fields()) {
                String type = f.type() == null ? "" : f.type().trim();
                boolean text = "text".equals(type);
                fields.add(new FieldDef(f.name() == null ? "" : f.name().trim(), type,
                        text ? (f.analyzer() == null || f.analyzer().isBlank() ? "korean" : f.analyzer().trim()) : null,
                        f.boost() == null ? 1.0 : f.boost(), f.searchable(), text && f.autocomplete(), text && f.keyword(),
                        f.role() == null || f.role().isBlank() ? "none" : f.role().trim()));
            }
        }
        Map<String, String> opts = d.sourceOptions() == null ? Map.of() : d.sourceOptions();
        return new IndexDefinition(name, label, es, d.sourceType() == null ? "" : d.sourceType().trim(), opts, fields, d.defaultIndex());
    }

    private void validate(IndexDefinition d) {
        if (!NAME.matcher(d.name()).matches()) {
            throw bad("이름은 영문 소문자로 시작하고 소문자/숫자/_/-만 쓸 수 있습니다 (최대 50자).");
        }
        if (!ES_INDEX.matcher(d.esIndex()).matches() || RESERVED_ES.contains(d.esIndex())) {
            throw bad("ES 인덱스 이름이 올바르지 않거나 예약어입니다: " + d.esIndex());
        }
        sourceRegistry.get(d.sourceType()).validate(d);
        if (d.fields().isEmpty()) {
            throw bad("필드를 하나 이상 정의하세요.");
        }
        Set<String> names = new HashSet<>();
        boolean searchable = false;
        for (FieldDef f : d.fields()) {
            if (!FIELD.matcher(f.name()).matches() || "id".equals(f.name())) {
                throw bad("필드명이 올바르지 않습니다 (영문/숫자/_, 'id' 불가): " + f.name());
            }
            if (!names.add(f.name())) {
                throw bad("필드명이 중복됩니다: " + f.name());
            }
            if (!FieldDef.TYPES.contains(f.type())) {
                throw bad("지원하지 않는 필드 타입입니다: " + f.name() + " (" + f.type() + ")");
            }
            if (!FieldDef.ROLES.contains(f.roleOrNone())) {
                throw bad("지원하지 않는 역할입니다: " + f.name() + " (" + f.role() + ")");
            }
            if (f.boostOrOne() < 0 || f.boostOrOne() > 20) {
                throw bad("가중치는 0~20 범위여야 합니다: " + f.name());
            }
            if (f.searchable() && !("text".equals(f.type()) || "keyword".equals(f.type()))) {
                throw bad("검색 대상(searchable)은 text/keyword 타입만 가능합니다: " + f.name());
            }
            searchable |= f.searchable() && f.boostOrOne() > 0;
        }
        if (!searchable) {
            throw bad("검색 대상 필드(searchable, 가중치 > 0)가 하나 이상 필요합니다.");
        }
    }

    private AdminException bad(String message) {
        return new AdminException(HttpStatus.BAD_REQUEST, message);
    }

    private IndexDefinition withDefault(IndexDefinition d, boolean value) {
        return new IndexDefinition(d.name(), d.label(), d.esIndex(), d.sourceType(), d.sourceOptions(), d.fields(), value);
    }

    private IndexDefinition read(IndexDefinitionEntity e) {
        try {
            return objectMapper.readValue(e.getDefinitionJson(), IndexDefinition.class);
        } catch (Exception ex) {
            throw new AdminException(HttpStatus.INTERNAL_SERVER_ERROR, "인덱스 정의를 읽지 못했습니다: " + e.getName());
        }
    }

    private void write(IndexDefinition d) {
        try {
            String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(d);
            IndexDefinitionEntity entity = repository.findById(d.name()).orElseGet(() -> new IndexDefinitionEntity(d.name(), json));
            entity.update(json);
            repository.save(entity);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            throw new AdminException(HttpStatus.INTERNAL_SERVER_ERROR, "인덱스 정의 저장에 실패했습니다.");
        }
    }

    private synchronized void seedIfEmpty() {
        // 내장 샘플(products, articles)은 demo 프로파일에서만 만든다.
        if (!environment.acceptsProfiles(org.springframework.core.env.Profiles.of("demo")) || repository.count() > 0) {
            return;
        }
        write(new IndexDefinition("products", "상품", "products", "product-jpa", Map.of(), List.of(
                new FieldDef("name", "text", "korean", 3.0, true, true, false, "title"),
                new FieldDef("description", "text", "korean", 1.0, true, false, false, "body"),
                new FieldDef("brand", "text", "korean", 2.0, true, false, true, "subtitle"),
                new FieldDef("category", "keyword", null, 1.0, true, false, false, "tag"),
                new FieldDef("price", "long", null, 1.0, false, false, false, "price")), true));
        write(new IndexDefinition("articles", "기술 문서 (데모)", "articles", "demo-articles", Map.of(), List.of(
                new FieldDef("title", "text", "korean", 3.0, true, true, false, "title"),
                new FieldDef("body", "text", "korean", 1.0, true, false, false, "body"),
                new FieldDef("author", "text", "korean", 2.0, true, false, true, "subtitle"),
                new FieldDef("tag", "keyword", null, 1.0, true, false, false, "tag"),
                new FieldDef("views", "long", null, 1.0, false, false, false, "none"),
                new FieldDef("publishedAt", "date", null, 1.0, false, false, false, "date")), false));
        log.info("기본 인덱스 정의 시드 완료: products, articles");
    }
}
