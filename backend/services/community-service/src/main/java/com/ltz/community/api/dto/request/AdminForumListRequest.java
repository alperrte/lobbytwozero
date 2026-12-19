package com.ltz.community.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import com.ltz.community.domain.enums.ForumStatus;

/** Yönetim paneli forum listesi filtresi; {@code status} verilmezse gizliler dahil tüm forumlar. */
public record AdminForumListRequest(
		ForumStatus status,
		@Min(0) @Max(1000) Integer page,
		@Min(1) @Max(50) Integer size) {
}
