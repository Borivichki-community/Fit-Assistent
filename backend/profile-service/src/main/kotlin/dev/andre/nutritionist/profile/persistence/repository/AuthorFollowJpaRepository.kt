package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.AuthorFollowEntity
import dev.andre.nutritionist.profile.persistence.entity.AuthorFollowKey
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

interface AuthorFollowersCount {
    val authorId: String
    val followers: Long
}

@Repository
interface AuthorFollowJpaRepository : JpaRepository<AuthorFollowEntity, AuthorFollowKey> {
    @Query(
        """
        SELECT f.key.authorId AS authorId, COUNT(f) AS followers
        FROM AuthorFollowEntity f
        WHERE f.key.authorId IN :authorIds
        GROUP BY f.key.authorId
        """,
    )
    fun countFollowers(
        @Param("authorIds") authorIds: Collection<String>,
    ): List<AuthorFollowersCount>

    @Query(
        """
        SELECT f.key.authorId FROM AuthorFollowEntity f
        WHERE f.key.followerId = :followerId AND f.key.authorId IN :authorIds
        """,
    )
    fun followedAuthors(
        @Param("followerId") followerId: String,
        @Param("authorIds") authorIds: Collection<String>,
    ): List<String>

    @Query(
        """
        SELECT f.key.authorId FROM AuthorFollowEntity f
        WHERE f.key.followerId = :followerId
        ORDER BY f.createdAt DESC, f.key.authorId
        """,
    )
    fun following(
        @Param("followerId") followerId: String,
        page: Pageable,
    ): List<String>

    /** Повторная подписка ничего не меняет. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            INSERT INTO author_follows (follower_id, author_id, created_at)
            VALUES (:followerId, :authorId, now())
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun follow(
        @Param("followerId") followerId: String,
        @Param("authorId") authorId: String,
    )

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM AuthorFollowEntity f WHERE f.key.followerId = :followerId AND f.key.authorId = :authorId")
    fun unfollow(
        @Param("followerId") followerId: String,
        @Param("authorId") authorId: String,
    )
}
