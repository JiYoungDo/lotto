package com.example.lotto;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 가설 요청 메모 한 장: 회원이 "이런 방식으로 번호를 뽑고 싶다"고 적어 두면 모두가 보고, 관리자가 만들면 '개발 완료'로 표시한다. */
@Entity
@Table(name = "hypothesis_request")
public class HypothesisRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String author;          // 글쓴이 아이디 (응답에는 닉네임만)

    @Column(nullable = false, length = 40)
    private String title;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime doneAt;   // 개발 완료로 표시한 시각 (null = 아직)

    @Column(length = 100)
    private String doneNote;        // 관리자 한마디 (예: "가설 분석 7번으로 추가했어요")

    protected HypothesisRequest() {}

    public HypothesisRequest(String author, String title, String content) {
        this.author = author;
        this.title = title;
        this.content = content;
        this.createdAt = LocalDateTime.now(Member.ZONE);
    }

    public Long getId() { return id; }
    public String getAuthor() { return author; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getDoneAt() { return doneAt; }
    public String getDoneNote() { return doneNote; }
    public boolean isDone() { return doneAt != null; }

    public void markDone(String note) {
        this.doneAt = LocalDateTime.now(Member.ZONE);
        this.doneNote = note;
    }

    public void reopen() {
        this.doneAt = null;
        this.doneNote = null;
    }
}
