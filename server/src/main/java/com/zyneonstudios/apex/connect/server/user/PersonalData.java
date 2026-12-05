package com.zyneonstudios.apex.connect.server.user;

import java.util.UUID;

/**
 * A feature's share of a user's personal data. Every feature package that stores personal data
 * provides one bean, so the data export and the account deletion cover it automatically.
 */
public interface PersonalData {

    /**
     * Returns the name of the file in the export ZIP.
     *
     * @return the file name, for example {@code friends.json}
     */
    String exportFileName();

    /**
     * Collects the user's data of this feature.
     *
     * @param userId the user
     * @return an object that is written as JSON
     */
    Object export(UUID userId);

    /**
     * Prepares the deletion of the user's account, before the user row is deleted. Database rows
     * that reference the user are removed or anonymized by the database afterwards; this method
     * handles everything else, such as stored files and notifying other users.
     *
     * @param userId the user
     */
    default void beforeAccountDeletion(UUID userId) {
    }
}
