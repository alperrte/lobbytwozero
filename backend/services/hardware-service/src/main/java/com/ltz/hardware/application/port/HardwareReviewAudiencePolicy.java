package com.ltz.hardware.application.port;

import java.util.Set;
import java.util.UUID;

/** Karar yalnız verilen tam yazar kümesi içindir; adaylar sayfalama öncesinde alınır. */
public interface HardwareReviewAudiencePolicy {
    /** Karardaki engelli yazar kümesinin üst sınırı; aşan karar geçersizdir, böylece sorgu ve bellek boyutu sınırlı kalır. */
    int MAX_AUTHORS = 1000;
    /**
     * Yorum yazarı kitlesi kararı. {@code allowOthers} false ise yalnız kullanıcının kendi yorumu görünür; true ise
     * {@code blockedAuthors} dışındaki yazarlar da görünür.
     */
    record Decision(boolean allowOthers, Set<UUID> blockedAuthors) {
        public Decision {
            if (blockedAuthors == null || blockedAuthors.size() > MAX_AUTHORS) {
                throw new IllegalArgumentException("Geçersiz görünürlük kararı");
            }
            blockedAuthors = Set.copyOf(blockedAuthors);
        }
        /** Görüntüleyici kendi yorumunu daima görür; başkasının yorumu için karar izin vermeli ve yazar engelli olmamalıdır. */
        public boolean permits(UUID viewer, UUID author) {
            return viewer.equals(author) || (allowOthers && !blockedAuthors.contains(author));
        }
        /** Karar alınamadığında kullanılan güvenli (fail closed) karar: başkalarının yorumu görünmez. */
        public static Decision denyOthers() { return new Decision(false, Set.of()); }
    }
    Decision evaluate(UUID viewerId, Set<UUID> authors);
}
