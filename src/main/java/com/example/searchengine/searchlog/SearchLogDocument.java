package com.example.searchengine.searchlog;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Mapping;
import org.springframework.data.elasticsearch.annotations.Setting;

/** 검색 로그 분석용 ES 문서. 설정/매핑은 resources/elasticsearch/search-log-*.json. */
@Document(indexName = SearchLogDocument.INDEX_NAME, createIndex = false)
@Setting(settingPath = "elasticsearch/search-log-settings.json")
@Mapping(mappingPath = "elasticsearch/search-log-mappings.json")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchLogDocument {

    public static final String INDEX_NAME = "search_logs";

    @Id
    private String id;

    private String indexName;
    private String keyword;
    private Long resultCount;
    private Instant searchedAt;
    private Boolean zeroResult;
}
