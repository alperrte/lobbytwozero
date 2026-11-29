package com.ltz.hardware.domain.enums;

/**
 * NEW: newest first. POPULAR: posts from the last 7 days ranked by (upvotes - downvotes)*2 + comments.
 * COMMENTED: most comments first. Every order ends with created_at DESC, id DESC for stable paging.
 */
public enum DealSort { NEW, POPULAR, COMMENTED }
