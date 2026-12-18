package com.ltz.hardware.application.service;

import com.ltz.hardware.domain.entity.PcPartProduct;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.PcPartImportOutcome;
import com.ltz.hardware.infrastructure.client.PcPartDatasetReader.Dataset;
import com.ltz.hardware.infrastructure.client.PcPartDatasetReader.Issue;
import com.ltz.hardware.infrastructure.persistence.repository.PcPartImportRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PC parça veri setini katalog ürünlerine aktarır. Her grup (en fazla 100 satır, 60 sn) kendi
 * {@code REQUIRES_NEW} işleminde çalışır; hatalı grup tamamen geri alınır ve BATCH_ROLLED_BACK olarak raporlanır,
 * sonraki gruplar devam eder. Kuru çalıştırmada (dry-run) her grup geri alınır. Gerçek çalıştırmada rapor yazılır.
 */
@Service
public class PcPartImportService {
    /** Kategori başına sayımlar; ilk dördü {@link PcPartImportOutcome} sırasını izler, {@code failed} geri alınan gruplardır. */
    public record Counts(int added, int updated, int unchanged, int skipped, int failed) { }
    /** Tüm kategorilerin sayımları, kuru çalıştırma bilgisi, veri seti revizyonu ve okuma sorunları. */
    public record Result(boolean dryRun, String revision, Map<String, Counts> categories, List<Issue> issues) { }
    /** Bir grupta işlenebilecek en fazla satır; her grup tek işlemdir ve 60 sn zaman aşımına tabidir. */
    public static final int MAX_BATCH_SIZE = 100;
    /** Geçersiz grup boyutunun hata kodu; CLI da aynı kodu kullanır. */
    public static final String INVALID_BATCH_SIZE = "INVALID_BATCH_SIZE";
    private static final int BATCH_TIMEOUT_SECONDS = 60;
    /** Sayaç dizisinde başarısız satırların yeri; öncesi {@link PcPartImportOutcome#ordinal()} indeksleridir. */
    private static final int FAILED_SLOT = PcPartImportOutcome.values().length;
    private final PcPartImportRepository repository;
    private final TransactionTemplate transaction;

    public PcPartImportService(PcPartImportRepository repository, PlatformTransactionManager manager) {
        this.repository = repository;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setTimeout(BATCH_TIMEOUT_SECONDS);
    }

    /**
     * Veri setini gruplar halinde içe aktarır. Her grup ayrı işlemdir (bir grubun hatası diğerlerini geri almaz).
     * Sorunlu veya atlanan satır varsa sonuç {@code partial} sayılır ve rapora öyle yazılır; rapor yalnız gerçek
     * çalıştırmada, kendi işleminde kaydedilir.
     */
    public Result run(Dataset dataset, int batchSize, boolean dryRun) {
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) throw new IllegalArgumentException(INVALID_BATCH_SIZE);
        Instant started = Instant.now();
        var counts = new TreeMap<String, int[]>();
        for (var category : List.of(ComponentCategory.CPU, ComponentCategory.GPU, ComponentCategory.MOTHERBOARD,
                ComponentCategory.RAM, ComponentCategory.STORAGE)) {
            counts.put(category.name(), new int[FAILED_SLOT + 1]);
        }
        var issues = new ArrayList<>(dataset.issues());
        var rows = dataset.products();
        for (int start = 0; start < rows.size(); start += batchSize) {
            var batch = rows.subList(start, Math.min(start + batchSize, rows.size()));
            try {
                var outcomes = importBatch(batch, dataset.revision(), dryRun);
                for (int index = 0; index < batch.size(); index++) counts.get(batch.get(index).category().name())[outcomes.get(index).ordinal()]++;
            } catch (DataAccessException | TransactionException _) {
                // Grup tamamen geri alındı; sonraki gruplar devam eder. SQL içeriği veya hata metni asla loglanmaz.
                for (var row : batch) counts.get(row.category().name())[FAILED_SLOT]++;
                issues.add(new Issue(batch.getFirst().category(), start + 1, "BATCH_ROLLED_BACK"));
            }
        }
        var categories = new TreeMap<String, Counts>();
        counts.forEach((key, value) -> categories.put(key, new Counts(value[0], value[1], value[2], value[3], value[FAILED_SLOT])));
        var result = new Result(dryRun, dataset.revision(), Map.copyOf(categories), List.copyOf(issues));
        boolean partial = !issues.isEmpty() || result.categories().values().stream().anyMatch(c -> c.skipped() > 0);
        if (!dryRun) transaction.executeWithoutResult(status -> repository.report(dataset.revision(), dataset.files(),
                result, partial, started));
        return result;
    }

    /** Grubu {@code REQUIRES_NEW} işleminde yazar; gerçek çalıştırmada önce içe aktarma kilidini alır, kuru çalıştırmada işlemi geri alır. */
    private List<PcPartImportOutcome> importBatch(
            List<PcPartProduct> batch, String revision, boolean dryRun) {
        return transaction.execute(status -> {
            if (!dryRun) repository.lock();
            var result = batch.stream().map(row -> repository.upsert(row, revision, dryRun)).toList();
            if (dryRun) status.setRollbackOnly();
            return result;
        });
    }
}
