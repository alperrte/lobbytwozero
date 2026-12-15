package com.ltz.messaging.api.dto.response;

import java.util.List;

import com.ltz.messaging.application.service.PinnedMessagesView;

/** Sabitlenmiş mesajlar ve kimin sabitlediği. */
public record PinnedMessagesResponse(List<MessageResponse> items, List<PinnedMessagesView.Mark> marks) {

    public static PinnedMessagesResponse from(PinnedMessagesView view) {
        return new PinnedMessagesResponse(view.items().stream().map(MessageResponse::from).toList(), view.marks());
    }
}
