package com.ltz.performance.api.dto.response;

/**
 * Toplu oturum silme sonucu: silinen oturum sayısı.
 */
public record DeletedSessionsResponse(int deletedSessions) { }
