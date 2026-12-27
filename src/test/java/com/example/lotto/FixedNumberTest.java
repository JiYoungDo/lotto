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

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fixed-test",
        "lotto.admin.username=admin",
        "lotto.admin.password=test-pass"
})
@AutoConfigureMockMvc
class FixedNumberTest {

    @Autowired MockMvc mvc;
    @Autowired MemberRepository members;
    @Autowired TicketRepository tickets;
    @Autowired DrawRepository draws;
    @Autowired PasswordEncoder encoder;
    @Autowired GeneratedSetRepository generated;
    @Autowired FixedSetRepository fixedSets;
    @Autowired FixedCheckRepository checks;

    @BeforeEach
    void setUp() {
        tickets.deleteAllInBatch();
        generated.deleteAllInBatch();
        fixedSets.deleteAllInBatch();
        checks.deleteAllInBatch();
        draws.deleteAllInBatch();
        for (int r = 1; r <= 10; r++) draws.save(new Draw(r, 1 + r, 10 + r, 20 + r, 25 + r, 30 + r, 34 + r));
        for (String n : new String[]{"weekly", "other"}) {
            if (!members.existsByUsername(n)) members.save(TestMembers.user(n, encoder));
        }
    }

    private ResultActions addFixed(String who, String numbers) throws Exception {
        return mvc.perform(post("/api/my/fixed").with(csrf()).with(user(who).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"numbers\":" + numbers + ",\"memo\":\"생일\"}"));
    }

    private ResultActions answer(String who, int round, boolean purchased) throws Exception {
        return mvc.perform(post("/api/my/fixed/rounds/" + round).with(csrf()).with(user(who).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"purchased\":" + purchased + "}"));
    }

    private ResultActions saveTicket(String who, String numbers) throws Exception {
        return mvc.perform(post("/api/my/tickets").with(csrf()).with(user(who).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"sets\":[" + numbers + "]}"));
    }

    @Test
    void 고정_번호는_다른_회원이_저장할_수_없고_슬롯을_쓴다() throws Exception {
        addFixed("weekly", "[7,3,15,22,40,41]").andExpect(status().isCreated());
        addFixed("weekly", "[5,9,17,28,33,44]").andExpect(status().isCreated());

        // 같은 조합은 한 명만 고정
        addFixed("other", "[3,7,15,22,40,41]").andExpect(status().isBadRequest());
        // 다른 회원은 이번 회차에 저장할 수 없다
        saveTicket("other", "[3,7,15,22,40,41]").andExpect(status().isBadRequest());

        // 선점 중인 고정 번호도 슬롯을 쓰고, 조합 현황에서 소진으로 센다
        mvc.perform(get("/api/my/tickets").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.nextUsed").value(2))
                .andExpect(jsonPath("$.nextFixed").value(2));
        mvc.perform(get("/api/draws/pool"))
                .andExpect(jsonPath("$.fixedReserved").value(2))
                .andExpect(jsonPath("$.cases[0].used").value(2));

        // 이번 회차 질문: 11회도 2줄로 샀나요?
        mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.sets.length()").value(2))
                .andExpect(jsonPath("$.prompts.length()").value(1))
                .andExpect(jsonPath("$.prompts[0].round").value(11))
                .andExpect(jsonPath("$.prompts[0].count").value(2));

        // 샀다고 하면 11회 번호로 저장되고, 슬롯은 그대로
        answer("weekly", 11, true).andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(2));
        answer("weekly", 11, true).andExpect(status().isBadRequest());   // 두 번은 못 답함
        mvc.perform(get("/api/my/tickets").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.tickets.length()").value(2))
                .andExpect(jsonPath("$.tickets[0].caseNo").value(TicketService.FIXED_CASE))
                .andExpect(jsonPath("$.nextUsed").value(2));
        mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.prompts.length()").value(0))
                .andExpect(jsonPath("$.sets[0].bought").value(1));
    }

    @Test
    void 안_샀다고_하면_그_회차_선점이_풀린다() throws Exception {
        addFixed("weekly", "[3,7,15,22,40,41]").andExpect(status().isCreated());
        answer("weekly", 11, false).andExpect(status().isOk());

        mvc.perform(get("/api/my/tickets").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.nextUsed").value(0));
        saveTicket("other", "[3,7,15,22,40,41]").andExpect(status().isCreated());

        // 다음 회차(12회)가 되면 다시 선점하고 다시 묻는다
        draws.save(new Draw(11, 1, 2, 3, 4, 5, 6));
        saveTicket("other", "[3,7,15,22,40,41]").andExpect(status().isBadRequest());
        mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.prompts.length()").value(1))
                .andExpect(jsonPath("$.prompts[0].round").value(12));
    }

    @Test
    void 답하지_않고_추첨이_지나면_지난_회차도_묻는다() throws Exception {
        addFixed("weekly", "[3,7,15,22,40,41]").andExpect(status().isCreated());
        draws.save(new Draw(11, 3, 7, 15, 30, 31, 32));

        String body = mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.prompts.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        List<Integer> rounds = com.jayway.jsonpath.JsonPath.read(body, "$.prompts[*].round");
        assertEquals(List.of(12, 11), rounds);

        answer("weekly", 11, true).andExpect(status().isOk());
        mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.sets[0].history[0].round").value(11))
                .andExpect(jsonPath("$.sets[0].history[0].matchCount").value(3));
        answer("weekly", 10, true).andExpect(status().isBadRequest());   // 그보다 지난 회차는 안 됨
    }

    @Test
    void 고정_번호는_열_줄까지_지우면_선점이_풀린다() throws Exception {
        for (int i = 0; i < FixedService.MAX_FIXED; i++) {
            addFixed("weekly", "[1,2,3,4,5," + (10 + i) + "]").andExpect(status().isCreated());
        }
        addFixed("weekly", "[1,2,3,4,5,40]").andExpect(status().isBadRequest());

        Long id = fixedSets.findByMemberIdOrderByIdAsc(members.findByUsername("weekly").orElseThrow().getId()).get(0).getId();
        mvc.perform(delete("/api/my/fixed/" + id).with(csrf()).with(user("other").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/my/fixed/" + id).with(csrf()).with(user("weekly").roles("USER"))).andExpect(status().isOk());
        saveTicket("other", "[1,2,3,4,5,10]").andExpect(status().isCreated());
    }

    @Test
    void 다른_회원이_이번_회차에_저장한_조합은_고정할_수_없다() throws Exception {
        saveTicket("other", "[3,7,15,22,40,41]").andExpect(status().isCreated());
        addFixed("weekly", "[3,7,15,22,40,41]").andExpect(status().isBadRequest());
        // 본인이 저장해 둔 조합은 고정할 수 있고 슬롯이 더 들지 않는다
        saveTicket("weekly", "[1,2,3,4,5,6]").andExpect(status().isCreated());
        addFixed("weekly", "[1,2,3,4,5,6]").andExpect(status().isCreated());
        mvc.perform(get("/api/my/tickets").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.nextUsed").value(1));
        // 이미 저장돼 있어 이번 회차는 묻지 않는다
        mvc.perform(get("/api/my/fixed").with(user("weekly").roles("USER")))
                .andExpect(jsonPath("$.prompts.length()").value(0));
    }
}
