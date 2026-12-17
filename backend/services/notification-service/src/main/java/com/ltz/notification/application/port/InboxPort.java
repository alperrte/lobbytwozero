package com.ltz.notification.application.port;

import java.util.UUID;

/** Gelen olay tekilleştirme kaydı; olayın iş etkisiyle aynı transaction'da yazılır. */
public interface InboxPort {

	/** Olay ilk kez işleniyorsa {@code true}; daha önce işlendiyse {@code false}. */
	boolean markProcessed(UUID eventId, String eventType, String producer);
}
