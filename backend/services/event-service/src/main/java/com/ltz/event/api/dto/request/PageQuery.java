package com.ltz.event.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Ortak sayfalama parametreleri; sınırlar etkinlik listesiyle aynıdır. */
public record PageQuery(
		@Min(0)
		@Max(EventListRequest.MAX_PAGE)
		Integer page,
		@Min(1)
		@Max(EventListRequest.MAX_SIZE)
		Integer size) {

	public int pageOrDefault() {
		return page == null ? 0 : page;
	}

	public int sizeOrDefault() {
		return size == null ? EventListRequest.DEFAULT_SIZE : size;
	}
}
