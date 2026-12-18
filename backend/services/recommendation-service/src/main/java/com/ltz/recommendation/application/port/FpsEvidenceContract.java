package com.ltz.recommendation.application.port;

/**
 * Performance FPS kanıt sözleşmesinin sabitleri; üretici (estimator) ve doğrulayıcı (reader) aynı
 * değerleri kullanır.
 */
public interface FpsEvidenceContract {
    String FPS_EVIDENCE_CONTRACT = "fps-evidence-v1";
    String FPS_EVIDENCE_SOURCE = "AUTHENTICATED_DEVICE";
    String FPS_CONTEXT_VERIFICATION = "OWNER_SNAPSHOT_DEVICE_DECLARATION";
    String FPS_EVIDENCE_METHOD = "SESSION_MEDIAN_P10_P90_IQR_1_5_V1";
}
