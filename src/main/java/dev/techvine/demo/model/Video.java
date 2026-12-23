/*
 * Maps one row in the H2 videos table to a Java object.
 * Video() lets Hibernate create an entity when it reads a row.
 * getId(), getTitle(), and getYoutubeUrl() expose the fields returned as JSON.
 */
package dev.techvine.demo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "videos")
public class Video {
    @Id
    private UUID id;
    private String title;

    @Column(name = "youtube_url")
    private String youtubeUrl;

    /** Gives JPA a way to create the entity when it loads a row. */
    protected Video() {}

    /** Returns the video's UUID. */
    public UUID getId() {
        return id;
    }

    /** Returns the video's title. */
    public String getTitle() {
        return title;
    }

    /** Returns the video's YouTube link. */
    public String getYoutubeUrl() {
        return youtubeUrl;
    }
}
