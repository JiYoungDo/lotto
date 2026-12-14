package com.example.lotto;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:guide-page-test",
        "lotto.admin.username=admin",
        "lotto.admin.password=test-pass"
})
@AutoConfigureMockMvc
class GuidePageTest {

    @Autowired MockMvc mvc;

    private String html(String url) throws Exception {
        return mvc.perform(get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void guideListAndArticleReturnHtmlShell() throws Exception {
        assertTrue(html("/guide").contains("id=\"root\""));
        assertTrue(html("/guide/start").contains("id=\"root\""));
    }

    @Test
    void unknownGuideStillReturnsShellSoReactCanRedirect() throws Exception {
        assertTrue(html("/guide/no-such-guide").contains("id=\"root\""));
    }
}
