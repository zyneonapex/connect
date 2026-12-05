-- Phase 1: friends, chat, reports, data export and account deletion.

-- Moderators can leave a note when they resolve or dismiss a report.
ALTER TABLE reports ADD COLUMN resolution_note varchar(1000);

-- Messages of a sender, for the data export and account deletion.
CREATE INDEX messages_sender_idx ON messages (sender_id) WHERE sender_id IS NOT NULL;
