package com.example.searchengine.definition;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 기동 시 search.definitions-dir 폴더의 *.json 인덱스 정의를 읽어 등록한다.
 * 이미 같은 이름의 정의가 있으면 건너뛴다(관리 화면에서 수정한 값을 덮어쓰지 않는다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefinitionFileLoader implements ApplicationRunner {

    private final IndexDefinitionService definitionService;
    private final ObjectMapper objectMapper;

    @Value("${search.definitions-dir:./config/indexes}")
    private String dir;

    @Override
    public void run(ApplicationArguments args) {
        File folder = new File(dir);
        File[] files = folder.isDirectory() ? folder.listFiles((d, n) -> n.endsWith(".json")) : null;
        if (files == null || files.length == 0) {
            log.info("인덱스 정의 파일 없음: {}", folder.getAbsolutePath());
            return;
        }
        Arrays.sort(files, Comparator.comparing(File::getName));
        Set<String> existing = definitionService.list().stream().map(IndexDefinition::name).collect(Collectors.toSet());
        for (File f : files) {
            try {
                IndexDefinition def = objectMapper.readValue(f, IndexDefinition.class);
                if (existing.contains(def.name())) {
                    log.info("인덱스 정의 건너뜀(이미 존재): {} ({})", def.name(), f.getName());
                    continue;
                }
                definitionService.save(def);
                existing.add(def.name());
                log.info("인덱스 정의 등록: {} ({})", def.name(), f.getName());
            } catch (Exception e) {
                log.warn("인덱스 정의 파일 처리 실패 {}: {}", f.getName(), e.getMessage());
            }
        }
    }
}
