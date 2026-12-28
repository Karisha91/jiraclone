package com.ivan.jiraclone.dto;


import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChangePasswordRequest {

    @NotBlank
    private String newPassword;
    @NotBlank
    private String oldPassword;


}
