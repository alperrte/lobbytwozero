package com.ltz.performance.application.port;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Paylaşılan deneyimlerde yazar kimliğinin kime gösterilebileceğine User Service karar verir. User DB'sine erişilmez;
 * yalnız User'ın toplu profil kartı sözleşmesi kullanılır.
 */
public interface AuthorDirectory {
    /**
     * İzleyicinin kartını görebildiği yazarları döner. Kartı dönmeyen yazar (olmayan, yasaklı, devre dışı veya izleyiciyle
     * engel ilişkisi olan) kümede yer almaz. User'a ulaşılamıyorsa ya da yanıt belirsizse boş küme döner (kapalı
     * başarısızlık): liste yine çizilir, yalnız yazar kimliği verilmez.
     */
    Set<UUID> visibleAuthors(String authorization, Collection<UUID> authorIds);
}
