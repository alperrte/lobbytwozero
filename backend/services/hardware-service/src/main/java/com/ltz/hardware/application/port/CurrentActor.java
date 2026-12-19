package com.ltz.hardware.application.port;

import java.util.UUID;

/**
 * İstek sahibini güvenilir kaynaktan (SecurityContext) verir. İstemci başlığına veya gövdesine güvenilmez;
 * hesap silme çiti varsa erişim reddedilir.
 */
public interface CurrentActor {
    UUID requireUserId();
}
