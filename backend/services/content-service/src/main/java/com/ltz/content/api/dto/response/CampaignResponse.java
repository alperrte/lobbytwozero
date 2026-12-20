package com.ltz.content.api.dto.response;

import java.time.Instant;

import com.ltz.content.domain.enums.CampaignStatus;

/**
 * Kampanya içeriğinin geçerliliği (FR-CONT-02); {@code status} saklanmaz, yanıtın üretildiği andaki durumdur. İçerik kampanya
 * değilse yanıtlarda bu nesne null döner.
 */
public record CampaignResponse(Instant startsAt, Instant endsAt, CampaignStatus status) {
}
