package com.ivan.jiraclone.dto;

import lombok.Data;

import java.time.Instant;
@Data
public class CommentDTO {

    private Long id;
    private String content;
    private Instant createdAt;
    private String author;
    private String authorAvatarUrl;

}
