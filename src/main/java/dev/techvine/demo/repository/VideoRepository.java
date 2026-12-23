/*
 * Searches the H2 video catalog through Spring Data JPA.
 * findByTitle() sets the result order and calls the search method.
 * findByTitleContainingIgnoreCase() matches part of a title in any letter case.
 */
package dev.techvine.demo.repository;

import dev.techvine.demo.model.Video;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VideoRepository extends JpaRepository<Video, UUID> {
    /** Returns title matches in alphabetical order, using UUID to break ties. */
    default List<Video> findByTitle(String query) {
        Sort order = Sort.by(Sort.Order.asc("title").ignoreCase(), Sort.Order.asc("id"));
        return findByTitleContainingIgnoreCase(query, order);
    }

    /** Spring Data builds the case-insensitive title search from this method name. */
    List<Video> findByTitleContainingIgnoreCase(String title, Sort order);
}
