package com.ltz.recommendation.application.service;

import java.util.Set;
import java.util.TreeSet;

/**
 * Etkinlik ve oyuncu önerisinin ortak küme benzerliği hesabı; kayan nokta kullanmaz, bu yüzden
 * sonuçlar her çalışmada aynıdır (deterministik sıralama için gereklidir).
 */
final class SetSimilarity {
    private static final long PERCENT = 100L;

    private SetSimilarity() { }

    /** Birleşim boşsa 0; aksi halde 0..100 tamsayı yüzde. */
    static long jaccard(Set<String> shared, Set<String> left, Set<String> right) {
        Set<String> union = new TreeSet<>(left);
        union.addAll(right);
        return union.isEmpty() ? 0 : shared.size() * PERCENT / union.size();
    }

    /** Sıralı (TreeSet) kesişim; çıktı sırası girdi sırasından bağımsızdır. */
    static Set<String> intersection(Set<String> left, Set<String> right) {
        Set<String> shared = new TreeSet<>(left);
        shared.retainAll(right);
        return shared;
    }
}
