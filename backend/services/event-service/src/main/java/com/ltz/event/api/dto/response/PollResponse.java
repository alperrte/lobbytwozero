package com.ltz.event.api.dto.response;

import java.util.List;
import java.util.UUID;

/**
 * Oylama (EVT-20, karar 15B). {@code results} yalnız etkinlik tamamlanınca doludur; öncesinde (ve iptal edilen
 * etkinlikte) null'dır, toplam oy sayısı da gösterilmez. {@code myVoteOptionId} yalnız isteği yapanın kendi oyudur;
 * kimin neye oy verdiği hiçbir yanıtta dönmez.
 */
public record PollResponse(
		UUID eventId,
		String question,
		List<Option> options,
		UUID myVoteOptionId,
		boolean votingOpen,
		Results results) {

	public record Option(UUID id, String label) {
	}

	public record Results(long totalVotes, List<OptionResult> options) {
	}

	public record OptionResult(UUID optionId, long votes) {
	}
}
