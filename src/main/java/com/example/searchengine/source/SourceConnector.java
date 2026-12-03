package com.example.searchengine.source;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.definition.IndexDefinition;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;

/** 색인할 원본 데이터를 읽는 커넥터. 문서 Map에는 반드시 "id"가 있어야 한다. */
public interface SourceConnector {

    /** 인덱스 정의의 sourceType 값. */
    String type();

    long count(IndexDefinition def);

    /** 전체 데이터를 batchSize 단위로 sink에 전달한다. */
    void forEachBatch(IndexDefinition def, int batchSize, Consumer<List<Map<String, Object>>> sink);

    /** 정의 저장 시 소스 옵션을 검증한다. 문제가 있으면 AdminException(400). */
    default void validate(IndexDefinition def) {
    }

    /** 연결과 설정을 시험한다. 실패하면 AdminException. */
    default SourceTestResult test(IndexDefinition def) {
        return new SourceTestResult(count(def), List.of());
    }

    default boolean supportsIncremental(IndexDefinition def) {
        return false;
    }

    /** 현재 소스의 변경 기준값(예: 변경 시각 최대값). 증분을 지원하지 않으면 null. */
    default String currentCursor(IndexDefinition def) {
        return null;
    }

    /**
     * cursor 이후 변경된 행을 batchSize 단위로 전달한다. 반환값은 다음 cursor.
     * 같은 변경 시각의 행이 다시 올 수 있으므로 sink는 멱등하게 처리해야 한다.
     */
    default String forEachChange(IndexDefinition def, String cursor, int batchSize, Consumer<ChangeBatch> sink) {
        throw new AdminException(HttpStatus.BAD_REQUEST, "이 데이터 소스는 증분 동기화를 지원하지 않습니다: " + type());
    }

    /** 증분 한 묶음: 추가/수정할 문서와 삭제할 id. */
    record ChangeBatch(List<Map<String, Object>> upserts, List<String> deletes) {
    }

    record SourceTestResult(long count, List<Map<String, Object>> sample) {
    }
}
