package com.example.lotto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:request-test",
        "lotto.admin.username=admin",
        "lotto.admin.password=test-pass"
})
@AutoConfigureMockMvc
class HypothesisRequestTest {

    @Autowired MockMvc mvc;
    @Autowired MemberRepository members;
    @Autowired HypothesisRequestRepository repo;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        for (String name : new String[]{"req_a", "req_b", "req_c", "req_d", "req_e", "req_f"}) {
            if (!members.existsByUsername(name)) members.save(TestMembers.user(name, encoder));
        }
        repo.deleteAllInBatch();
    }

    // 같은 회원은 10초에 한 번만 쓸 수 있어서 테스트마다 다른 회원을 쓴다

    private ResultActions write(String username, String title, String content) throws Exception {
        return mvc.perform(post("/api/requests").with(csrf()).with(user(username).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"" + title + "\",\"content\":\"" + content + "\"}"));
    }

    private Long firstId() { return repo.findAll().get(0).getId(); }

    @Test
    void 누구나_읽고_회원만_쓴다() throws Exception {
        mvc.perform(post("/api/requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"t\",\"content\":\"c\"}")).andExpect(status().isUnauthorized());

        write("req_a", "홀짝 3:3만", "홀수 3개 짝수 3개 조합만 뽑고 싶어요").andExpect(status().isCreated())
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.done").value(false));

        mvc.perform(get("/api/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests.length()").value(1))
                .andExpect(jsonPath("$.requests[0].title").value("홀짝 3:3만"))
                .andExpect(jsonPath("$.requests[0].mine").value(false))
                .andExpect(jsonPath("$.requests[0].author").doesNotExist());
    }

    @Test
    void 빈_제목은_거절() throws Exception {
        write("req_f", " ", "내용").andExpect(status().isBadRequest());
    }

    @Test
    void 관리자만_개발_완료로_표시하고_완료되면_맨_뒤로() throws Exception {
        write("req_c", "첫 요청", "내용").andExpect(status().isCreated());
        Long first = firstId();
        write("req_d", "둘째 요청", "내용").andExpect(status().isCreated());

        mvc.perform(patch("/api/admin/requests/" + first).with(csrf()).with(user("req_d").roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}")).andExpect(status().isForbidden());

        mvc.perform(patch("/api/admin/requests/" + first).with(csrf()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true,\"note\":\"가설 7번으로 추가\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.done").value(true))
                .andExpect(jsonPath("$.doneNote").value("가설 7번으로 추가"));

        mvc.perform(get("/api/requests"))
                .andExpect(jsonPath("$.requests[0].title").value("둘째 요청"))
                .andExpect(jsonPath("$.requests[1].title").value("첫 요청"))
                .andExpect(jsonPath("$.requests[1].done").value(true));

        // 완료된 요청은 글쓴이도 지울 수 없음, 관리자는 가능
        mvc.perform(delete("/api/requests/" + first).with(csrf()).with(user("req_c").roles("USER"))).andExpect(status().isBadRequest());

        // 되돌리기
        mvc.perform(patch("/api/admin/requests/" + first).with(csrf()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"done\":false}"))
                .andExpect(jsonPath("$.done").value(false))
                .andExpect(jsonPath("$.doneNote").doesNotExist());
    }

    @Test
    void 본인_요청만_지운다() throws Exception {
        write("req_e", "요청", "내용").andExpect(status().isCreated());
        Long id = firstId();
        mvc.perform(delete("/api/requests/" + id).with(csrf()).with(user("req_f").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/requests/" + id).with(csrf()).with(user("req_e").roles("USER"))).andExpect(status().isOk());
    }
}
