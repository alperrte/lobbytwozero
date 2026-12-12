package com.ltz.recommendation.infrastructure.security;

import java.util.List;
import java.util.function.Predicate;

/** Entegrasyon testlerinin kaydettiği istek yollarını eşleştiren yüklemler. */
final class RequestPaths {

    private RequestPaths() { }

    /** Eşzamanlı yazılan istek listesinin o anki kopyası. */
    static List<String> snapshot(List<String> requests) {
        synchronized (requests) {
            return List.copyOf(requests);
        }
    }

    static Predicate<String> containing(String text) {
        return path -> path.contains(text);
    }

    static Predicate<String> ending(String suffix) {
        return path -> path.endsWith(suffix);
    }
}
