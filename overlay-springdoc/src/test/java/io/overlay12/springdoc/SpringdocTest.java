package io.overlay12.springdoc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes=SpringdocTest.App.class,properties={
    "openapi.overlay.locations=classpath:catalog.yaml",
    "openapi.overlay.springdoc.enabled=true",
    "openapi.overlay.fail-on-unmatched-target=true"
})
@AutoConfigureMockMvc
class SpringdocTest {
    @SpringBootConfiguration @EnableAutoConfiguration @Import(Orders.class)
    static class App {}

    @RestController
    static class Orders {
        @GetMapping("/orders")
        @io.swagger.v3.oas.annotations.Operation(operationId="listOrders")
        public String list() { return "ok"; }
    }

    @Autowired MockMvc mvc;

    @Test void onlyCatalogGroupIsModified() throws Exception {
        String field = "$.paths['/orders'].get['x-catalog'].domain";
        mvc.perform(get("/v3/api-docs/catalog")).andExpect(status().isOk())
            .andExpect(jsonPath(field).value("commerce"))
            .andExpect(jsonPath("$.paths['/orders'].get.responses['200']").exists());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath(field).doesNotExist())
            .andExpect(jsonPath("$.paths['/orders'].get.operationId").value("listOrders"));
    }
}

