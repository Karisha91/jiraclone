package com.ivan.jiraclone.exception;

public class PictureUploadException extends RuntimeException {

    public PictureUploadException(Throwable cause) {
        super("Could not upload the picture. Your old one is still there.", cause);
    }
}
