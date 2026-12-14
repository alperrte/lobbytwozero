package com.ltz.messaging.api.controller;

/** Gateway path standardı: {@code /api/v1/messaging/**} (StripPrefix yoktur; controller tam path'i karşılar). */
public final class MessagingApiPaths {

    public static final String BASE = "/api/v1/messaging";
    public static final String CONVERSATIONS = BASE + "/conversations";
    public static final String DIRECT_CONVERSATIONS = CONVERSATIONS + "/direct";
    public static final String GROUP_CONVERSATIONS = CONVERSATIONS + "/groups";
    public static final String CONVERSATION = CONVERSATIONS + "/{conversationId}";
    public static final String CONVERSATION_TITLE = CONVERSATION + "/title";
    public static final String PRESENCE = CONVERSATION + "/presence";
    public static final String TYPING = CONVERSATION + "/typing";
    public static final String FRIEND_PRESENCE = BASE + "/presence";
    public static final String MEMBERS = CONVERSATION + "/members";
    public static final String MEMBER = MEMBERS + "/{userId}";
    public static final String MEMBER_ROLE = MEMBER + "/role";
    public static final String LEAVE = CONVERSATION + "/leave";
    public static final String MESSAGES = CONVERSATION + "/messages";
    public static final String MESSAGE = MESSAGES + "/{messageId}";
    public static final String MESSAGE_READS = MESSAGE + "/reads";
    public static final String MESSAGE_REACTION = MESSAGE + "/reaction";
    public static final String MESSAGE_REACTIONS = MESSAGE + "/reactions";
    public static final String MESSAGE_FORWARD = MESSAGE + "/forward";
    public static final String CONVERSATION_PIN = CONVERSATION + "/pin";
    public static final String CONVERSATION_MUTE = CONVERSATION + "/mute";
    public static final String MEDIA = CONVERSATION + "/media";
    public static final String MESSAGE_SEARCH = CONVERSATION + "/search";
    public static final String PINNED_MESSAGES = CONVERSATION + "/pins";
    public static final String MESSAGE_PIN = MESSAGE + "/pin";
    public static final String READ = CONVERSATION + "/read";
    public static final String ATTACHMENTS = CONVERSATION + "/attachments";
    public static final String ATTACHMENT = ATTACHMENTS + "/{attachmentId}";
    public static final String GIFS = BASE + "/gifs";
    public static final String GIF_SEARCH = GIFS + "/search";
    public static final String GIF_TRENDING = GIFS + "/trending";
    public static final String STREAM = BASE + "/stream";
    public static final String UNREAD_COUNT = BASE + "/unread-count";

    private MessagingApiPaths() {
    }
}
