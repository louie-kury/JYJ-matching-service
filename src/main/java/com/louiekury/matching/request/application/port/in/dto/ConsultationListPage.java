package com.louiekury.matching.request.application.port.in.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;

@Getter
public class ConsultationListPage {

    @Schema(description = "매칭 요청 목록")
    private final List<ConsultationListItem> content;
    @Schema(description = "현재 페이지 번호. 0부터 시작")
    private final int page;
    @Schema(description = "페이지 크기")
    private final int size;
    @Schema(description = "조건에 맞는 전체 매칭 요청 수")
    private final long totalElements;
    @Schema(description = "전체 페이지 수")
    private final long totalPages;
    @Schema(description = "다음 페이지 존재 여부")
    private final boolean hasNext;
    @Schema(description = "조회 범위. MATCHING_REQUESTS_ONLY는 매칭 요청만 포함")
    private final String scope = "MATCHING_REQUESTS_ONLY";

    public ConsultationListPage(List<ConsultationListItem> content, int page, int size, long totalElements) {
        this.content = List.copyOf(content);
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalElements / size + (totalElements % size == 0 ? 0 : 1);
        this.hasNext = (long) page + 1 < totalPages;
    }
}
