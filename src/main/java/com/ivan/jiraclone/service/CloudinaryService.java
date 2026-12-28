package com.ivan.jiraclone.service;


import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.ivan.jiraclone.exception.PictureUploadException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Slf4j
@Service
public class CloudinaryService {

    private final Cloudinary cloudinary;

    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }


    /** Returns the address of the new picture. Never null: a failure is an error, or it would erase the old picture. */
    public String upload(MultipartFile file) {
        try {
            return cloudinary.uploader().upload(file.getBytes(), ObjectUtils.emptyMap()).get("secure_url").toString();
        } catch (Exception e) {
            log.error("Could not upload a picture", e);
            throw new PictureUploadException(e);
        }
    }
}
