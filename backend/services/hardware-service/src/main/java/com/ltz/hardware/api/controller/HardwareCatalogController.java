package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.ArchiveCatalogEntryRequest;
import com.ltz.hardware.api.dto.request.CreateHardwareBrandRequest;
import com.ltz.hardware.api.dto.request.CreateHardwareProductRequest;
import com.ltz.hardware.api.dto.request.HardwareCatalogFilter;
import com.ltz.hardware.api.dto.request.PagingLimits;
import com.ltz.hardware.api.dto.request.UpdateHardwareBrandRequest;
import com.ltz.hardware.api.dto.request.UpdateHardwareProductRequest;
import com.ltz.hardware.api.dto.response.HardwareBrandResponse;
import com.ltz.hardware.api.dto.response.HardwareCatalogFacetsResponse;
import com.ltz.hardware.api.dto.response.HardwareCatalogPageResponse;
import com.ltz.hardware.api.dto.response.HardwareProductResponse;
import com.ltz.hardware.application.service.HardwareBrandService;
import com.ltz.hardware.application.service.HardwareCatalogFacetService;
import com.ltz.hardware.application.service.HardwareCatalogService;
import com.ltz.hardware.domain.enums.ComponentCategory;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.propertyeditors.CustomCollectionEditor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HW-10/HW-11: Marka ve genel ürün (model) kataloğunun yönetimi, filtreli listesi ve filtre seçenekleri (facet).
 * Okuma (GET) her doğrulanmış kullanıcıya açıktır; marka ve ürün oluşturma, güncelleme ve arşivleme katalog
 * yazma yetkisi ({@code hardware:catalog:write}) ister. Bu ayrım güvenlik yapılandırmasında HTTP yöntemine göre
 * yapılır.
 */
@RestController
@RequestMapping("/api/v1/hardware/catalog")
public class HardwareCatalogController {
    /** Facet değerleri nadiren değiştiği için yanıtın özel önbellekte tutulabileceği süre. */
    private static final Duration FACETS_CACHE_MAX_AGE = Duration.ofMinutes(5);

    private final HardwareBrandService brands;
    private final HardwareCatalogService products;
    private final HardwareCatalogFacetService facets;

    public HardwareCatalogController(HardwareBrandService brands, HardwareCatalogService products,
            HardwareCatalogFacetService facets) {
        this.brands = brands;
        this.products = products;
        this.facets = facets;
    }

    @PostMapping("/brands")
    @Operation(summary = "HW-10: Yetkili katalog yöneticisi marka oluşturur")
    public ResponseEntity<HardwareBrandResponse> createBrand(@Valid @RequestBody CreateHardwareBrandRequest request) {
        var response = brands.create(request);
        return created("/brands/" + response.id(), response);
    }

    @PutMapping("/brands/{id}")
    @Operation(summary = "HW-10: Marka adını güncel sürümle değiştirir")
    public ResponseEntity<HardwareBrandResponse> updateBrand(@PathVariable UUID id,
            @Valid @RequestBody UpdateHardwareBrandRequest request) {
        return ok(brands.update(id, request));
    }

    @DeleteMapping("/brands/{id}")
    @Operation(summary = "HW-10: Markayı referanslarını koruyarak arşivler")
    public ResponseEntity<Void> archiveBrand(@PathVariable UUID id,
            @Valid @RequestBody ArchiveCatalogEntryRequest request) {
        brands.archive(id, request);
        return archived();
    }

    @GetMapping("/brands/{id}")
    @Operation(summary = "HW-10: Aktif markayı doğrulanmış kullanıcıya sunar")
    public ResponseEntity<HardwareBrandResponse> brand(@PathVariable UUID id) { return ok(brands.detail(id)); }

    @GetMapping("/brands")
    @Operation(summary = "HW-10: Aktif markaları sabit sıralı sayfalar")
    public ResponseEntity<HardwareCatalogPageResponse<HardwareBrandResponse>> brands(
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size) {
        return ok(brands.list(page, size));
    }

    @PostMapping("/products")
    @Operation(summary = "HW-10: Marka bağımsız genel model oluşturur")
    public ResponseEntity<HardwareProductResponse> createProduct(@Valid @RequestBody CreateHardwareProductRequest request) {
        var response = products.create(request);
        return created("/products/" + response.id(), response);
    }

    @PutMapping("/products/{id}")
    @Operation(summary = "HW-10: Modeli ve opsiyonel üretici seçeneklerini değiştirir")
    public ResponseEntity<HardwareProductResponse> updateProduct(@PathVariable UUID id,
            @Valid @RequestBody UpdateHardwareProductRequest request) {
        return ok(products.update(id, request));
    }

    @DeleteMapping("/products/{id}")
    @Operation(summary = "HW-10: Modeli mevcut profil referanslarını koruyarak arşivler")
    public ResponseEntity<Void> archiveProduct(@PathVariable UUID id,
            @Valid @RequestBody ArchiveCatalogEntryRequest request) {
        products.archive(id, request);
        return archived();
    }

    @GetMapping("/products/{id}")
    @Operation(summary = "HW-10: Model ve opsiyonel aktif üreticileri döndürür")
    public ResponseEntity<HardwareProductResponse> product(@PathVariable UUID id) { return ok(products.detail(id)); }

    @GetMapping("/products")
    @Operation(summary = "HW-11: Aktif modelleri model, marka, kategori ve kayıtlı teknik alanlarla filtreler")
    public ResponseEntity<HardwareCatalogPageResponse<HardwareProductResponse>> products(
            @Valid @ModelAttribute HardwareCatalogFilter filter,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE) @Min(0) @Max(PagingLimits.MAX_PAGE) int page,
            @RequestParam(defaultValue = PagingLimits.DEFAULT_PAGE_SIZE) @Min(1) @Max(PagingLimits.MAX_PAGE_SIZE) int size,
            @RequestParam(defaultValue = "false") boolean discovery) {
        return ok(products.list(filter, page, size, discovery));
    }

    @GetMapping("/facets")
    @Operation(summary = "HW-11: Kategorideki kayitli teknik degerleri filtre secenekleri olarak listeler")
    public ResponseEntity<HardwareCatalogFacetsResponse> facets(@RequestParam ComponentCategory category) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(FACETS_CACHE_MAX_AGE).cachePrivate())
                .body(facets.facets(category));
    }

    /**
     * Tekrarlanan parametreler liste olur; tek bir değer virgül içerse bile bölünmez
     * (yonga adı gibi değerler virgül taşıyabilir).
     */
    @InitBinder
    void keepCommasInsideListValues(WebDataBinder binder) {
        binder.registerCustomEditor(List.class, new CustomCollectionEditor(ArrayList.class));
    }

    private static <T> ResponseEntity<T> ok(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(value);
    }

    private static <T> ResponseEntity<T> created(String path, T value) {
        return ResponseEntity.created(URI.create("/api/v1/hardware/catalog" + path))
                .cacheControl(CacheControl.noStore().cachePrivate()).body(value);
    }

    private static ResponseEntity<Void> archived() {
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build();
    }
}
