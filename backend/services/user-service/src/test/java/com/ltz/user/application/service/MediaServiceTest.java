package com.ltz.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.ltz.user.application.port.ImageModeration;
import com.ltz.user.application.port.ImageInspectorPort;
import com.ltz.user.application.port.ImageInspectorPort.ProcessedImage;
import com.ltz.user.application.port.MediaStorageException;
import com.ltz.user.application.port.MediaStoragePort;
import com.ltz.user.domain.entity.UserMedia;
import com.ltz.user.domain.enums.MediaKind;
import com.ltz.user.domain.enums.MediaStatus;
import com.ltz.user.domain.exception.UserErrorCode;
import com.ltz.user.domain.exception.UserException;
import com.ltz.user.infrastructure.config.MediaProperties;
import com.ltz.user.infrastructure.persistence.repository.UserMediaRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

/** Yükleme ve kaldırmanın depo/veritabanı hata yolları: yarım kalan işlem dosya bırakmamalı. */
class MediaServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final MediaStorageException DISK = new MediaStorageException("disk", new IOException("down"));

    private final MediaStoragePort storage = mock(MediaStoragePort.class);
    private final ImageInspectorPort inspector = mock(ImageInspectorPort.class);
    private final UserMediaRepository media = mock(UserMediaRepository.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final MediaProperties properties = mock(MediaProperties.class);
    private final ProfileService profiles = mock(ProfileService.class);
    private final ImageModeration moderation = mock(ImageModeration.class);
    private final MediaService service = new MediaService(inspector, storage, media, mock(ProfileProvisioner.class),
            profiles, transactions, Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC), properties, moderation);

    /** Yüklemenin başarılı olacağı varsayılan taklit davranışlarını kurar. */
    @BeforeEach
    void allowUpload() {
        when(properties.uploadLimitPerHour()).thenReturn(10);
        when(inspector.process(any(), any(), anyString()))
                .thenReturn(new ProcessedImage("png", "image/png", new byte[] {1}, new byte[] {2}, 10, 10, 1));
    }

    /** İkinci dosya yazılamazsa ilki silinir ve depo hatası döner. */
    @Test
    void ikinciDosyaYazilamazsaIlkiSilinirVe503() {
        doNothing().doThrow(DISK).when(storage).write(anyString(), any());

        assertFails(UserErrorCode.MEDIA_STORAGE_UNAVAILABLE);

        verify(storage, times(1)).delete(anyString());
    }

    /** Eşzamanlı yükleme çakışmasında yazılan dosyalar silinir ve {@code 409} döner. */
    @Test
    void esZamanliYuklemeCakismasiDosyalariSilerVe409() {
        when(transactions.execute(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertFails(UserErrorCode.CONCURRENT_MODIFICATION);

        verify(storage, times(2)).delete(anyString());
    }

    /** Veritabanı hatası, dosya temizliği başarısız olsa da aynen yükselir. */
    @Test
    void veritabaniHatasiAynenYukselirDosyaSilinemeseBile() {
        IllegalStateException failure = new IllegalStateException("db");
        when(transactions.execute(any())).thenThrow(failure);
        doThrow(DISK).when(storage).delete(anyString());

        assertThatThrownBy(this::upload).isSameAs(failure);

        verify(storage, times(2)).delete(anyString());
    }

    /** Eski dosya silinemese de yükleme ve kaldırma başarılıdır. */
    @Test
    void eskiDosyaSilinemezseIstekYineBasariliTemizleyiciyeKalir() {
        UserMedia old = UserMedia.create(USER, MediaKind.AVATAR,
                new UserMedia.Upload("0123456789abcdef0123456789abcdef", "image/png", 2, 10, 10, 1), Instant.EPOCH);
        when(transactions.execute(any())).thenReturn(List.of(old));
        doThrow(DISK).when(storage).delete(endsWith(".png"));

        assertThatCode(this::upload).doesNotThrowAnyException();
        assertThatCode(() -> service.remove(USER, MediaKind.AVATAR)).doesNotThrowAnyException();
    }

    /** Saatlik sınır aşıldıysa görsel hiç işlenmez. */
    @Test
    void saatlikSinirAsilincaDosyaIslenmez() {
        when(media.countUploadsSince(any(), any())).thenReturn(10L);
        when(media.findByUserIdAndKindAndStatus(USER, MediaKind.AVATAR, MediaStatus.CURRENT)).thenReturn(List.of());

        assertFails(UserErrorCode.MEDIA_RATE_LIMITED);

        verify(inspector, never()).process(any(), any(), anyString());
    }

    @Test
    void rejectedImageNeverReachesStorage() {
        doThrow(new UserException(UserErrorCode.IMAGE_REJECTED)).when(moderation).check(anyString(), any());
        assertFails(UserErrorCode.IMAGE_REJECTED);
        verify(storage, never()).write(anyString(), any());
    }

    @Test
    void inspectedGifSkipsExternalCheck() {
        when(inspector.process(any(), any(), anyString()))
                .thenReturn(new ProcessedImage("gif", "image/gif", new byte[] {1}, null, 1, 1, 2));
        when(transactions.execute(any())).thenReturn(List.of());
        upload();
        verify(moderation, never()).check(anyString(), any());
    }

    /** Testlerde kullanılan avatar yüklemesi. */
    private void upload() {
        service.replace(USER, MediaKind.AVATAR, new byte[] {1}, "image/png");
    }

    /** Yüklemenin verilen hata koduyla başarısız olduğunu doğrular. */
    private void assertFails(UserErrorCode code) {
        assertThatThrownBy(this::upload).isInstanceOfSatisfying(UserException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
