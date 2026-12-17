package com.ltz.notification.application.port;

import java.util.UUID;

/** Çağıran kullanıcının doğrulanmış kimliği (yalnız JWT {@code sub}). */
public interface CurrentUserPort {

	UUID requireUserId();
}
