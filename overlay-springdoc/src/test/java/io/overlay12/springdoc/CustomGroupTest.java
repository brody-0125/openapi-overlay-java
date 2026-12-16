package io.overlay12.springdoc;

import io.overlay12.boot.OverlaySourceLoader;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springdoc.core.models.GroupedOpenApi;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = CustomGroupTest.App.class, properties = {
        "openapi.overlay.locations=store:/owners.yaml", "openapi.overlay.fail-on-unmatched-target=true" })
@AutoConfigureMockMvc
class CustomGroupTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(SpringdocTest.Orders.class)
    static class App {
        @Bean
        OverlaySourceLoader catalogStore() {
            return location -> new OverlaySourceLoader.Source(URI.create(location), """
                    overlay: 1.2.0
                    info: {title: Partner, version: '1'}
                    actions:
                      - {target: '$.info', update: {x-partner: true}}
                    """);
        }

        @Bean
        GroupedOpenApi partner(SpringdocOverlay overlay) {
            return GroupedOpenApi.builder().group("partner").pathsToMatch("/orders")
                    .addOpenApiCustomizer(overlay.customizer()).build();
        }

        @Bean
        GroupedOpenApi staff() {
            return GroupedOpenApi.builder().group("staff").pathsToMatch("/orders").build();
        }
    }

    @Autowired MockMvc mvc;

    @Test
    void userSelectedGroupOnly() throws Exception {
        String key = "$.info['x-partner']";
        mvc.perform(get("/v3/api-docs/partner")).andExpect(status().isOk()).andExpect(jsonPath(key).value(true));
        mvc.perform(get("/v3/api-docs/staff")).andExpect(status().isOk()).andExpect(jsonPath(key).doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath(key).doesNotExist());
        mvc.perform(get("/v3/api-docs/catalog")).andExpect(status().isNotFound());
    }
}
