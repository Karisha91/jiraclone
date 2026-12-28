package com.ivan.jiraclone;

import com.cloudinary.Uploader;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AvatarIntegrationTest extends IntegrationTest {

    private String pictureOf(Person person) {
        return get(person, "/api/users/me").json().get("avatarUrl").asText();
    }

    @Test
    void aFailedUploadKeepsTheOldPicture() throws Exception {
        String url = "https://pictures.example.com/old.png";
        Uploader uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any())).thenReturn(Map.of("secure_url", url));
        Person person = newPerson("person");
        Answer uploaded = upload(person);
        assertEquals(200, uploaded.status());
        assertEquals(url, uploaded.text());
        assertEquals(url, pictureOf(person));

        doThrow(new IOException("Cloudinary is down")).when(uploader).upload(any(), any());
        Answer failed = upload(person);
        assertEquals(502, failed.status());
        assertEquals("Could not upload the picture. Your old one is still there.", failed.text());
        assertEquals(url, pictureOf(person));

        doReturn(Map.of()).when(uploader).upload(any(), any()); // an answer without an address
        assertEquals(502, upload(person).status());
        assertEquals(url, pictureOf(person));
    }
}
