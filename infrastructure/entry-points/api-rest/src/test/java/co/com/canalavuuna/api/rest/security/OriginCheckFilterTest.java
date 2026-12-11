package co.com.canalavuuna.api.rest.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OriginCheckFilterTest {

    private final OriginCheckFilter filter = new OriginCheckFilter(List.of("https://canal.example"));

    @Test
    void writeFromAnotherOriginIsRejected() throws Exception {
        MockHttpServletResponse response = run("POST", "/api/admin/links", "https://evil.example");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"code\":\"ADM-0405\"");
    }

    @Test
    void writeFromTheFrontendPasses() throws Exception {
        assertThat(run("DELETE", "/api/admin/links/1", "https://canal.example").getStatus()).isEqualTo(200);
    }

    @Test
    void readsAndRequestsWithoutOriginPass() throws Exception {
        assertThat(run("GET", "/api/admin/me", "https://evil.example").getStatus()).isEqualTo(200);
        assertThat(run("POST", "/api/admin/links", null).getStatus()).isEqualTo(200);
        assertThat(run("POST", "/api/public/anything", "https://evil.example").getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse run(String method, String uri, String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        if (origin != null) {
            request.addHeader("Origin", origin);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
