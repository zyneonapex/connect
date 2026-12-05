package com.zyneonstudios.apex.connect.server.user;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Profile and settings in the data export.
 */
@Component
class ProfileData implements PersonalData {

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Creates the component.
     *
     * @param users database access for users
     */
    ProfileData(UserRepository users) {
        this.users = users;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "profile.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("profile", users.findById(userId).map(UserRecord::toProfile).orElse(null));
        data.put("settings", users.findSettings(userId).orElse(null));
        return data;
    }
}
