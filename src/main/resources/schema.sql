-- Runs at startup to create the H2 videos table used by the Video entity.
-- Each row has a UUID, a required title, and a unique YouTube link.
CREATE TABLE videos (
    id UUID PRIMARY KEY,
    title VARCHAR(250) NOT NULL,
    youtube_url VARCHAR(100) NOT NULL UNIQUE
);
