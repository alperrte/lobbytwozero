package com.ltz.content.api.dto.response;

import java.time.Instant;

import com.ltz.content.domain.enums.CampaignStatus;

/** Kampanya içeriğinin geçerliliği (FR-CONT-02); {@code status} yanıtın üretildiği andaki durumdur. */
public record CampaignResponse(Instant startsAt, Instant endsAt, CampaignStatus status) {
}
