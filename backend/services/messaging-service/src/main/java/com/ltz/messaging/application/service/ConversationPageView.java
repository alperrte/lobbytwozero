package com.ltz.messaging.application.service;

import java.util.List;

/** Sohbet listesinin bir sayfası; {@code nextCursor} null ise son sayfa. */
public record ConversationPageView(List<ConversationSummaryView> items, String nextCursor) {
}
