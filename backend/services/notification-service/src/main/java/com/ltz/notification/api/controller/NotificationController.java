package com.ltz.notification.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.notification.api.dto.response.NotificationPageResponse;
import com.ltz.notification.api.dto.response.UnreadCountResponse;
import com.ltz.notification.application.service.CommunityNotificationHandler;
import com.ltz.notification.application.service.NotificationPage;
import com.ltz.notification.application.service.NotificationService;
import com.ltz.notification.infrastructure.persistence.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

/** Oturumdaki kullanıcının bildirimleri. Başkasının bildirimi okunamaz ve değiştirilemez. */
@RestController
@RequestMapping("/api/v1/notification/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notifications;

    @GetMapping
    public NotificationPageResponse list(@AuthenticationPrincipal Jwt token,
                                         @RequestParam(defaultValue = "false") boolean unread,
                                         @RequestParam(required = false) String cursor,
                                         @RequestParam(defaultValue = "20") int limit) {
        NotificationPage page = notifications.list(AuthenticatedUser.id(token), unread, cursor, limit);
        return new NotificationPageResponse(page.items().stream()
                .map(row -> new NotificationPageResponse.Item(row.id(), row.type(), row.subjectId(),
                        row.conversationType(),
                        CommunityNotificationHandler.hidesActor(row.type()) ? null : row.actorId(), row.count(),
                        row.read(), row.createdAt(), row.updatedAt(), event(row.event()),
                        community(row.community()), news(row.news()), hardware(row.hardware())))
                .toList(), page.nextCursor());
    }

    private static NotificationPageResponse.Community community(NotificationRepository.CommunityDetails details) {
        return details == null ? null
                : new NotificationPageResponse.Community(details.postId(), details.commentId(), details.reply());
    }

    private static NotificationPageResponse.News news(NotificationRepository.NewsDetails details) {
        return details == null ? null
                : new NotificationPageResponse.News(details.contentId(), details.commentId(), details.reply());
    }

    private static NotificationPageResponse.Hardware hardware(NotificationRepository.HardwareDetails details) {
        return details == null ? null
                : new NotificationPageResponse.Hardware(details.productName(), details.dealTitle());
    }

    private static NotificationPageResponse.Event event(NotificationRepository.EventDetails details) {
        return details == null ? null : new NotificationPageResponse.Event(details.title(), details.startsAt(),
                details.endsAt(), details.minutesUntilStart(), details.scheduleChanged());
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt token) {
        return new UnreadCountResponse(notifications.unreadCount(AuthenticatedUser.id(token)));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        notifications.markRead(AuthenticatedUser.id(token), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) UUID subjectId) {
        notifications.markAllRead(AuthenticatedUser.id(token), subjectId);
    }
}
