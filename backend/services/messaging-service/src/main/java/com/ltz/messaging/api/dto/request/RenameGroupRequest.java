package com.ltz.messaging.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Grup oluşturmadaki başlık kuralıyla aynı: kırpılarak kaydedilir, kontrol karakteri içeremez. */
public record RenameGroupRequest(@NotBlank @Size(max = 100) @Pattern(regexp = "[^\\p{Cntrl}]*") String title) {
}
