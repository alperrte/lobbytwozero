package com.ltz.hardware.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ltz.hardware.application.mapper.HardwareReviewMapper;
import com.ltz.hardware.application.port.CurrentActor;
import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy;
import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareReview;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareProductRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewRepository;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewSearch;
import com.ltz.hardware.infrastructure.persistence.repository.HardwareReviewWriteRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

/** "Yorumlarım" ürün özeti: sayfa başına tek toplu ürün sorgusu (N+1 yok) ve güvenli null davranışı. */
class HardwareReviewServiceMineTest {
    private final UUID viewer = UUID.randomUUID();
    private final HardwareReviewRepository reviews = mock(HardwareReviewRepository.class);
    private final HardwareProductRepository products = mock(HardwareProductRepository.class);
    private final CurrentActor actor = mock(CurrentActor.class);
    private final HardwareReviewService service = new HardwareReviewService(reviews, products, actor,
            mock(HardwareReviewAudiencePolicy.class), mock(HardwareReviewSearch.class), new HardwareReviewMapper(),
            mock(HardwareReviewWriteRepository.class));

    private HardwareReview review(UUID productId) {
        var review = new HardwareReview(productId, viewer, "Text", BigDecimal.valueOf(4));
        ReflectionTestUtils.setField(review, "version", 0L);
        return review;
    }

    @Test
    void loadsAllProductsOfThePageWithOneBatchQueryAndPicksFirstActiveBrandByName() {
        var zeta = new HardwareBrand("Zeta");
        var alpha = new HardwareBrand("Alpha");
        var branded = new HardwareProduct(ComponentCategory.GPU, "Card X", null, Set.of(zeta, alpha));
        var brandless = new HardwareProduct(ComponentCategory.CPU, "Chip Y", null, Set.of());
        when(actor.requireUserId()).thenReturn(viewer);
        when(reviews.findAllByUserIdAndStatusNot(any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(
                List.of(review(branded.getId()), review(brandless.getId()), review(branded.getId()))));
        when(products.findWithBrands(anyCollection())).thenReturn(List.of(branded, brandless));

        var page = service.mine(0, 20);

        verify(products, times(1)).findWithBrands(Set.of(branded.getId(), brandless.getId()));
        verify(products, never()).findById(any());
        assertThat(page.items()).hasSize(3);
        assertThat(page.items().get(0).product().productName()).isEqualTo("Card X");
        assertThat(page.items().get(0).product().brandName()).isEqualTo("Alpha");
        assertThat(page.items().get(0).product().category()).isEqualTo(ComponentCategory.GPU);
        assertThat(page.items().get(1).product().brandName()).isNull();
        assertThat(page.items().get(2).authorId()).isEqualTo(viewer);
    }

    @Test
    void leavesProductNullWhenTheProductRowIsMissingAndSkipsTheQueryOnEmptyPage() {
        when(actor.requireUserId()).thenReturn(viewer);
        when(reviews.findAllByUserIdAndStatusNot(any(), any(), any(Pageable.class))).thenReturn(
                new PageImpl<>(List.of(review(UUID.randomUUID()))));
        when(products.findWithBrands(anyCollection())).thenReturn(List.of());

        assertThat(service.mine(0, 20).items().get(0).product()).isNull();

        when(reviews.findAllByUserIdAndStatusNot(any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.mine(0, 20).items()).isEmpty();
        verify(products, times(1)).findWithBrands(anyCollection());
    }
}
