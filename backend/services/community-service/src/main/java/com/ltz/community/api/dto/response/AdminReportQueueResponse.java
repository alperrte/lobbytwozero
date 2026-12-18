package com.ltz.community.api.dto.response;

import java.util.List;

public record AdminReportQueueResponse(List<AdminReportGroupResponse> items, int page, boolean hasMore) {
}
