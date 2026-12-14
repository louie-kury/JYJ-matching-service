package com.louiekury.matching.request.application.port.in.dto;

import java.util.List;
import lombok.Getter;

@Getter
public class ConsultationListPage {

    private final List<ConsultationListItem> content;
    private final int page;
    private final int size;
    private final long totalElements;
    private final long totalPages;
    private final boolean hasNext;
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
