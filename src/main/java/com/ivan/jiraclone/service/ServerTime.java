package com.ivan.jiraclone.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Times are saved in the time zone of the server, without saying which one. */
final class ServerTime {

    private ServerTime() {
    }

    static Instant toInstant(LocalDateTime time) {
        return time == null ? null : time.atZone(ZoneId.systemDefault()).toInstant();
    }
}
