package com.ivan.jiraclone;

import com.ivan.jiraclone.Repository.CommentRepository;
import com.ivan.jiraclone.dto.AddCommentRequest;
import com.ivan.jiraclone.dto.CommentDTO;
import com.ivan.jiraclone.model.Comment;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.service.AuditLogService;
import com.ivan.jiraclone.service.CommentService;
import com.ivan.jiraclone.service.IssueService;
import com.ivan.jiraclone.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.security.Principal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CommentServiceTest {

    private CommentService commentService;
    private UserService userService;
    private CommentRepository commentRepository;
    private IssueService issueService;
    private Principal principal;

    @BeforeEach
    public void setUp(){
        commentRepository = Mockito.mock(CommentRepository.class);
        userService = Mockito.mock(UserService.class);
        issueService = Mockito.mock(IssueService.class);
        principal = Mockito.mock(Principal.class);
        commentService = new CommentService(commentRepository, userService, issueService, Mockito.mock(AuditLogService.class));
    }

    @Test
    void getCommentsByIssueId(){
        Comment comment = new Comment();
        comment.setId(1L);
        comment.setContent("Test comment");
        comment.setIssue(new Issue());

        Pageable page = PageRequest.of(0, 5);
        Mockito.when(commentRepository.findByIssueId(1L, page)).thenReturn(new PageImpl<>(List.of(comment)));
        List<CommentDTO> commentsDto = commentService.getCommentsByIssueId(1L, page, principal).getContent();

        assertEquals(1, commentsDto.size());
        assertEquals("Test comment", commentsDto.get(0).getContent());
    }

    @Test
    void getAllComments(){
        Comment comment = new Comment();
        comment.setId(1L);
        comment.setContent("Test comment");
        comment.setIssue(new Issue());
        Mockito.when(principal.getName()).thenReturn("ivan");
        Mockito.when(commentRepository.findVisibleTo("ivan")).thenReturn(java.util.List.of(comment));
        List<CommentDTO> commentsDto = commentService.getAllComments(principal);
        assertEquals(1, commentsDto.size());
        assertEquals("Test comment", commentsDto.get(0).getContent());
    }

    @Test
    void deleteCommentById(){
        User author = new User();
        author.setId(1L);
        author.setUsername("ivan");
        author.setRole("ADMIN");

        Comment comment = new Comment();
        comment.setId(1L);
        comment.setContent("Test comment");
        comment.setIssue(new Issue());
        comment.setAuthor(author);

        Mockito.when(principal.getName()).thenReturn("ivan");
        Mockito.when(userService.findByUsername("ivan")).thenReturn(author);
        Mockito.when(commentRepository.findById(1L)).thenReturn(java.util.Optional.of(comment));

        commentService.deleteCommentById(1L, principal);

        Mockito.verify(commentRepository, Mockito.times(1)).deleteById(1L);
    }

    @Test
    void addComment(){
        Principal principal = Mockito.mock(Principal.class);
        Mockito.when(principal.getName()).thenReturn("ivan");

        User user = new User();
        user.setId(1L);
        user.setUsername("ivan");

        Issue issue = new Issue();
        issue.setId(1L);

        AddCommentRequest request = new AddCommentRequest();
        request.setContent("Test comment");
        request.setIssueId(1L);

        Comment comment = new Comment();
        comment.setId(1L);
        comment.setContent("Test comment");
        comment.setIssue(issue);
        comment.setAuthor(user);
        comment.setCreatedAt(java.time.LocalDateTime.now());

        Mockito.when(userService.findByUsername("ivan")).thenReturn(user);
        Mockito.when(issueService.getIssueById(1L, principal)).thenReturn(issue);
        Mockito.when(commentRepository.save(Mockito.any(Comment.class))).thenReturn(comment);

        commentService.addComment(request, principal);

        Mockito.verify(commentRepository, Mockito.times(1)).save(Mockito.any(Comment.class));
    }
}