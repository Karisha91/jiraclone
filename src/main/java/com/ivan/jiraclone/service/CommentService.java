package com.ivan.jiraclone.service;


import com.ivan.jiraclone.Repository.CommentRepository;
import com.ivan.jiraclone.dto.AddCommentRequest;
import com.ivan.jiraclone.dto.CommentDTO;
import com.ivan.jiraclone.exception.ResourceNotFoundException;
import com.ivan.jiraclone.exception.UnauthorizedException;
import com.ivan.jiraclone.model.Comment;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.Project;
import com.ivan.jiraclone.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;


import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final UserService userService;
    private final IssueService issueService;

    public CommentService(CommentRepository commentRepository, UserService userService, IssueService issueService) {
        this.commentRepository = commentRepository;
        this.userService = userService;
        this.issueService = issueService;
    }

    public Page<CommentDTO> getCommentsByIssueId(Long issueId, Pageable pageable, Principal principal){
        issueService.getIssueById(issueId, principal);
        Page<Comment> comments = commentRepository.findByIssueId(issueId, pageable);
        return comments.map(this::convertCommentToDTO);

    }

    public List<CommentDTO> getAllComments(Principal principal){
        List<Comment> comments = commentRepository.findVisibleTo(principal.getName());
        List<CommentDTO> commentDTOs = new ArrayList<>();
        for(Comment comment : comments){
            commentDTOs.add(convertCommentToDTO(comment));
        }
       return commentDTOs;
    }

    public CommentDTO convertCommentToDTO(Comment comment) {
        CommentDTO commentDTO = new CommentDTO();
        commentDTO.setId(comment.getId());
        commentDTO.setCreatedAt(comment.getCreatedAt());
        commentDTO.setContent(comment.getContent());
        commentDTO.setAuthor(comment.getAuthor() != null ? comment.getAuthor().getUsername() : null);
        commentDTO.setAuthorAvatarUrl(comment.getAuthor() != null ? comment.getAuthor().getAvatarUrl() : null);
        return commentDTO;

    }

    public void deleteCommentById(Long id , Principal principal){
        String username = principal.getName();
        User user = userService.findByUsername(username);
        Comment comment = commentRepository.findById(id).orElseThrow(() ->  new ResourceNotFoundException("Comment not found with id: " + id));
        // Answers 404 if the comment is in a workspace the person does not belong to
        issueService.getIssueById(comment.getIssue().getId(), principal);
        boolean isAuthor = comment.getAuthor() != null && comment.getAuthor().getId().equals(user.getId());
        if(user.getRole().equals("ADMIN") || isAuthor){
            commentRepository.deleteById(id);
        }
        else{
            throw new UnauthorizedException("You are not authorized to delete this comment");
        }

    }


    public CommentDTO addComment(AddCommentRequest request, Principal principal) {
        Issue issue = issueService.getIssueById(request.getIssueId(), principal);
        Comment comment = new Comment();
        String username = principal.getName();
        User user = userService.findByUsername(username);
        comment.setAuthor(user);
        comment.setCreatedAt(java.time.LocalDateTime.now());
        comment.setIssue(issue);
        comment.setContent(request.getContent());
        return convertCommentToDTO(commentRepository.save(comment));

    }


}
