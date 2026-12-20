package com.ltz.hardware.infrastructure.security;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HardwareRequestBodyLimitFilterTest {
    private static final String IMAGE = "/api/v1/hardware/deal-posts/" + UUID.randomUUID() + "/image";
    private final HardwareRequestBodyLimitFilter filter = new HardwareRequestBodyLimitFilter(JsonMapper.builder().build(), 2560 * 1024L);

    private MockHttpServletRequest request(String path, String type, int size) {
        var request = new MockHttpServletRequest("PUT", path);
        request.setServletPath(path);
        request.setContentType(type);
        request.setContent(new byte[size]);
        return request;
    }

    private MockFilterChain run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return chain;
    }

    @Test
    void rejectsNonPositiveImageRequestLimit() {
        var mapper = JsonMapper.builder().build();
        assertThatThrownBy(() -> new HardwareRequestBodyLimitFilter(mapper, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dealImageMultipartReachesContainerUnread() throws Exception {
        var request = request(IMAGE, "multipart/form-data; boundary=x", 1024 * 1024);
        var chain = run(request, new MockHttpServletResponse());
        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(request.getInputStream().readAllBytes()).hasSize(1024 * 1024);
    }

    @Test
    void oversizedDealImageIsRejectedBeforeReading() throws Exception {
        var response = new MockHttpServletResponse();
        var chain = run(request(IMAGE, "multipart/form-data; boundary=x", 2560 * 1024 + 1), response);
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("REQUEST_TOO_LARGE");
    }

    @Test
    void exemptionDoesNotCoverOtherPathsOrTypes() throws Exception {
        for (var request : new MockHttpServletRequest[] {request(IMAGE, "application/json", 17 * 1024),
            request("/api/v1/hardware/deal-posts/x/image", "multipart/form-data", 17 * 1024),
            request("/api/v1/hardware/deal-posts/" + UUID.randomUUID(), "multipart/form-data", 17 * 1024)}) {
            var response = new MockHttpServletResponse();
            assertThat(run(request, response).getRequest()).isNull();
            assertThat(response.getStatus()).isEqualTo(413);
        }
    }
}
